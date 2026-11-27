package com.nexus.studiorecorder.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.nexus.studiorecorder.MainActivity
import kotlin.math.abs

class FloatingOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var rootLayout: LinearLayout? = null
    private var closeTargetView: FrameLayout? = null
    private var brushOverlayView: FrameLayout? = null
    private var pillBar: LinearLayout? = null
    private var timerText: TextView? = null
    private var pauseBtn: TextView? = null
    private var isExpanded = false
    private lateinit var bubbleParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private val uiTicker = object : Runnable {
        override fun run() {
            val rec = RecordingState.isRecording.value
            val paused = RecordingState.isPaused.value
            timerText?.text = if (rec) RecordingState.formatDuration(RecordingState.elapsedSeconds.value) else "REC"
            pauseBtn?.text = if (paused) "▶" else "⏸"
            handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupCloseTarget()
        setupFloatingBubble()
        RecordingState.isOverlayRunning.value = true
        handler.post(uiTicker)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun setupCloseTarget() {
        val target = FrameLayout(this).apply {
            visibility = View.GONE
            val circle = TextView(this@FloatingOverlayService).apply {
                text = "✕"
                textSize = 22f
                setTextColor(Color.parseColor("#6B7280"))
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#E6F3F0FF"))
                    setStroke(dp(2), Color.parseColor("#C4B5FD"))
                }
            }
            addView(circle, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
        }
        val params = WindowManager.LayoutParams(
            dp(80), dp(80), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = dp(48) }
        closeTargetView = target
        windowManager.addView(target, params)
    }
    private fun setupFloatingBubble() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#4F46E5"))
            ).apply { shape = GradientDrawable.OVAL; setStroke(dp(2), Color.parseColor("#DDD6FE")) }
            elevation = dp(8).toFloat()
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#FB7185")) }
        }
        val nLogo = TextView(this).apply {
            text = "N"; textSize = 18f; setTypeface(Typeface.DEFAULT_BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }
        timerText = TextView(this).apply {
            text = "REC"; textSize = 10f; setTextColor(Color.parseColor("#EDE9FE")); gravity = Gravity.CENTER
        }
        bubble.addView(dot, LinearLayout.LayoutParams(dp(7), dp(7)).apply { bottomMargin = dp(1) })
        bubble.addView(nLogo)
        bubble.addView(timerText)

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(Color.WHITE) }
            elevation = dp(6).toFloat()
        }
        fun btn(label: String, hex: String, click: () -> Unit) = TextView(this).apply {
            text = label; textSize = 17f; setTextColor(Color.parseColor(hex)); gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { click() }
        }
        pauseBtn = btn("⏸", "#5B21B6") {
            if (RecordingState.isRecording.value) {
                val act = if (RecordingState.isPaused.value) ScreenRecordService.ACTION_RESUME else ScreenRecordService.ACTION_PAUSE
                startService(Intent(this, ScreenRecordService::class.java).apply { action = act })
            }
        }
        pill.addView(pauseBtn)
        pill.addView(btn("■", "#9D174D") {
            if (RecordingState.isRecording.value) {
                startService(Intent(this, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_STOP })
            } else {
                startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); putExtra("trigger_record", true) })
            }
        })
        pill.addView(btn("📷", "#6D28D9") {
            startService(Intent(this, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_SCREENSHOT })
        })
        pill.addView(btn("🖌", "#4F46E5") { toggleBrushOverlay() })
        pill.addView(btn("⚙", "#312E81") {
            startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); putExtra("open_tab", "settings") })
        })
        pillBar = pill
        container.addView(bubble, LinearLayout.LayoutParams(dp(62), dp(62)))
        container.addView(pill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(50)).apply { leftMargin = dp(6) })

        bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(16); y = dp(240) }

        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
        bubble.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { ix = bubbleParams.x; iy = bubbleParams.y; tx = ev.rawX; ty = ev.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - tx).toInt(); val dy = (ev.rawY - ty).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true; closeTargetView?.visibility = View.VISIBLE
                        bubbleParams.x = ix + dx; bubbleParams.y = iy + dy
                        windowManager.updateViewLayout(container, bubbleParams)
                    }; true
                }
                MotionEvent.ACTION_UP -> {
                    closeTargetView?.visibility = View.GONE
                    val h = resources.displayMetrics.heightPixels; val w = resources.displayMetrics.widthPixels
                    if (moved && ev.rawY > h - dp(140) && abs(ev.rawX - w / 2f) < dp(90)) stopSelf()
                    else if (!moved) { isExpanded = !isExpanded; pill.visibility = if (isExpanded) View.VISIBLE else View.GONE }
                    true
                }
                else -> false
            }
        }
        rootLayout = container
        windowManager.addView(container, bubbleParams)
    }
    private fun toggleBrushOverlay() {
        if (brushOverlayView != null) {
            try { windowManager.removeView(brushOverlayView) } catch (_: Exception) {}
            brushOverlayView = null; RecordingState.isBrushActive.value = false; return
        }
        val drawCanvas = BrushDrawView(this)
        val wrapper = FrameLayout(this).apply {
            addView(drawCanvas, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            val controls = LinearLayout(this@FloatingOverlayService).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.parseColor("#E6FFFFFF")) }
                addView(TextView(this@FloatingOverlayService).apply {
                    text = "Clear"; setTextColor(Color.parseColor("#6D28D9")); setPadding(dp(12), dp(4), dp(12), dp(4))
                    setOnClickListener { drawCanvas.clear() }
                })
                addView(TextView(this@FloatingOverlayService).apply {
                    text = "Done ✕"; setTextColor(Color.parseColor("#DC2626")); setPadding(dp(12), dp(4), dp(12), dp(4))
                    setOnClickListener { toggleBrushOverlay() }
                })
            }
            addView(controls, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(48) })
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        )
        brushOverlayView = wrapper; RecordingState.isBrushActive.value = true
        windowManager.addView(wrapper, params)
    }

    override fun onDestroy() {
        handler.removeCallbacks(uiTicker)
        RecordingState.isOverlayRunning.value = false; RecordingState.isBrushActive.value = false
        rootLayout?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        closeTargetView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        brushOverlayView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }

    private class BrushDrawView(context: Context) : View(context) {
        private val path = Path()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7C3AED"); strokeWidth = 10f
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        override fun onDraw(canvas: Canvas) { super.onDraw(canvas); canvas.drawPath(path, paint) }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> path.moveTo(event.x, event.y)
                MotionEvent.ACTION_MOVE -> path.lineTo(event.x, event.y)
            }
            invalidate(); return true
        }
        fun clear() { path.reset(); invalidate() }
    }
}
