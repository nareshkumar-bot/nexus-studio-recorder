package com.nexus.studiorecorder.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.nexus.studiorecorder.MainActivity
import com.nexus.studiorecorder.R
import com.nexus.studiorecorder.data.AppPrefs
import kotlin.math.abs

class FloatingOverlayService : Service() {
    private lateinit var wm: WindowManager
    private var rootLayout: LinearLayout? = null
    private var closeTarget: FrameLayout? = null
    private var brushOverlay: FrameLayout? = null
    private var pillBar: LinearLayout? = null
    private var timerBadge: TextView? = null
    private var pauseBtn: TextView? = null
    private var isExpanded = false
    private var wasRecording = false
    private var bubbleDpSize = 44
    private lateinit var bubbleParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private val uiTicker = object : Runnable {
        override fun run() {
            val rec = RecordingState.isRecording.value
            val paused = RecordingState.isPaused.value
            if (rec) {
                timerBadge?.visibility = View.VISIBLE
                timerBadge?.text = RecordingState.formatDuration(RecordingState.elapsedSeconds.value)
                if (!wasRecording) {
                    isExpanded = false; pillBar?.visibility = View.GONE
                    snapToEdge(dim = true)
                }
            } else {
                timerBadge?.visibility = View.GONE
                if (wasRecording) rootLayout?.alpha = 1f
            }
            wasRecording = rec
            pauseBtn?.text = if (paused) "▶" else "⏸"
            handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null; override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        bubbleDpSize = when (AppPrefs(this).loadConfig().bubbleSize) {
            "Large" -> 56; "Medium" -> 48; else -> 42
        }
        setupCloseTarget()
        setupFloatingBubble()
        RecordingState.isOverlayRunning.value = true
        handler.post(uiTicker)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun snapToEdge(dim: Boolean = RecordingState.isRecording.value) {
        val screenW = resources.displayMetrics.widthPixels
        bubbleParams.x = if (bubbleParams.x + dp(bubbleDpSize) / 2 < screenW / 2) 0 else screenW - dp(bubbleDpSize)
        rootLayout?.let {
            it.alpha = if (dim && !isExpanded) 1f else 1f
            try { wm.updateViewLayout(it, bubbleParams) } catch (_: Exception) {}
        }
    }
    private fun setupCloseTarget() {
        val target = FrameLayout(this).apply {
            visibility = View.GONE
            addView(TextView(this@FloatingOverlayService).apply {
                text = "✕"; textSize = 20f; setTextColor(Color.parseColor("#6B7280")); gravity = Gravity.CENTER
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#E6F3F0FF")); setStroke(dp(2), Color.parseColor("#C4B5FD")) }
            }, FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER))
        }
        closeTarget = target
        wm.addView(target, WindowManager.LayoutParams(dp(72), dp(72), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = dp(44) })
    }

    private fun setupFloatingBubble() {
        val container = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val bubbleWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_nexus)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(dp(2), Color.WHITE) }
            clipToOutline = true
            elevation = dp(6).toFloat()
        }
        timerBadge = TextView(this).apply {
            text = "00:00"; textSize = 9f; setTypeface(Typeface.DEFAULT_BOLD); setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; visibility = View.GONE; setPadding(dp(5), dp(1), dp(5), dp(1))
            background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(Color.parseColor("#DC2626")) }
        }
        bubbleWrap.addView(iconView, LinearLayout.LayoutParams(dp(bubbleDpSize), dp(bubbleDpSize)))
        bubbleWrap.addView(timerBadge, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.WHITE) }
            elevation = dp(6).toFloat()
        }
        fun btn(t: String, hex: String, click: () -> Unit) = TextView(this).apply {
            text = t; textSize = 15f; setTextColor(Color.parseColor(hex)); gravity = Gravity.CENTER
            setPadding(dp(9), dp(5), dp(9), dp(5)); setOnClickListener { click() }
        }
        pauseBtn = btn("⏸", "#5B21B6") {
            if (RecordingState.isRecording.value) {
                val act = if (RecordingState.isPaused.value) ScreenRecordService.ACTION_RESUME else ScreenRecordService.ACTION_PAUSE
                startService(Intent(this, ScreenRecordService::class.java).apply { action = act })
            }
        }
        pill.addView(pauseBtn)
        pill.addView(btn("■", "#DC2626") {
            if (RecordingState.isRecording.value) startService(Intent(this, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_STOP })
            else startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); putExtra("trigger_record", true) })
        })
        pill.addView(btn("📷", "#6D28D9") {
            if (RecordingState.isRecording.value) startService(Intent(this, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_SCREENSHOT })
            else startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); putExtra("trigger_screenshot", true) })
        })
        pill.addView(btn("🖌", "#4F46E5") { toggleBrushOverlay() })
        pill.addView(btn("⚙", "#312E81") {
            startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); putExtra("open_tab", "settings") })
        })
        pillBar = pill
        container.addView(bubbleWrap)
        container.addView(pill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)).apply { leftMargin = dp(6) })

        bubbleParams = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = dp(240) }

        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
        bubbleWrap.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { ix = bubbleParams.x; iy = bubbleParams.y; tx = ev.rawX; ty = ev.rawY; moved = false; container.alpha = 1f; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - tx).toInt(); val dy = (ev.rawY - ty).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true; closeTarget?.visibility = View.VISIBLE
                        bubbleParams.x = ix + dx; bubbleParams.y = iy + dy
                        wm.updateViewLayout(container, bubbleParams)
                    }; true
                }
                MotionEvent.ACTION_UP -> {
                    closeTarget?.visibility = View.GONE
                    val h = resources.displayMetrics.heightPixels; val w = resources.displayMetrics.widthPixels
                    if (moved && ev.rawY > h - dp(130) && abs(ev.rawX - w / 2f) < dp(85)) stopSelf()
                    else if (!moved) { isExpanded = !isExpanded; if (isExpanded) { pill.visibility = View.VISIBLE; pill.alpha = 0f; pill.scaleX = 0.75f; pill.animate().alpha(1f).scaleX(1f).setDuration(180).start() } else { pill.animate().alpha(0f).scaleX(0.75f).setDuration(140).withEndAction { pill.visibility = View.GONE }.start() }; container.alpha = 1f }
                    else snapToEdge()
                    true
                }
                else -> false
            }
        }
        rootLayout = container
        wm.addView(container, bubbleParams)
    }
    private fun toggleBrushOverlay() {
        if (brushOverlay != null) {
            try { wm.removeView(brushOverlay) } catch (_: Exception) {}
            brushOverlay = null; RecordingState.isBrushActive.value = false; return
        }
        val drawCanvas = BrushDrawView(this)
        val wrapper = FrameLayout(this).apply {
            addView(drawCanvas, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            val bar = LinearLayout(this@FloatingOverlayService).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.parseColor("#E6FFFFFF")) }
                addView(TextView(this@FloatingOverlayService).apply { text = "Clear"; setTextColor(Color.parseColor("#6D28D9")); setPadding(dp(12), dp(4), dp(12), dp(4)); setOnClickListener { drawCanvas.clear() } })
                addView(TextView(this@FloatingOverlayService).apply { text = "Done ✕"; setTextColor(Color.parseColor("#DC2626")); setPadding(dp(12), dp(4), dp(12), dp(4)); setOnClickListener { toggleBrushOverlay() } })
            }
            addView(bar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(48) })
        }
        brushOverlay = wrapper; RecordingState.isBrushActive.value = true
        wm.addView(wrapper, WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT))
    }

    override fun onDestroy() {
        handler.removeCallbacks(uiTicker)
        RecordingState.isOverlayRunning.value = false; RecordingState.isBrushActive.value = false
        rootLayout?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        closeTarget?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        brushOverlay?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }

    private class BrushDrawView(context: Context) : View(context) {
        private val path = Path()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7C3AED"); strokeWidth = 10f
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        override fun onDraw(canvas: Canvas) { super.onDraw(canvas); canvas.drawPath(path, paint) }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_DOWN) path.moveTo(e.x, e.y)
            else if (e.action == MotionEvent.ACTION_MOVE) path.lineTo(e.x, e.y)
            invalidate(); return true
        }
        fun clear() { path.reset(); invalidate() }
    }
}
