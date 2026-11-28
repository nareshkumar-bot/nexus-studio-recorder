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
    private var recStopBtn: TextView? = null
    private var isExpanded = false
    private var wasRecording = false
    private var bubbleDpSize = 42
    private lateinit var bubbleParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private val uiTicker = object : Runnable {
        override fun run() {
            val rec = RecordingState.isRecording.value
            val paused = RecordingState.isPaused.value
            val hideOnRec = AppPrefs(this@FloatingOverlayService).loadConfig().hideBubbleWhileRecording
            rootLayout?.visibility = if (rec && hideOnRec) View.GONE else View.VISIBLE
            pauseBtn?.visibility = if (rec) View.VISIBLE else View.GONE
            pauseBtn?.text = if (paused) "▶" else "⏸"
            recStopBtn?.text = if (rec) "■" else "●"
            if (rec) {
                timerBadge?.visibility = View.VISIBLE
                timerBadge?.text = RecordingState.formatDuration(RecordingState.elapsedSeconds.value)
                if (!wasRecording) { isExpanded = false; pillBar?.visibility = View.GONE; snapToEdge() }
            } else {
                timerBadge?.visibility = View.GONE
            }
            wasRecording = rec
            handler.postDelayed(this, 400L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        bubbleDpSize = when (AppPrefs(this).loadConfig().bubbleSize) { "Large" -> 56; "Medium" -> 48; else -> 42 }
        setupCloseTarget()
        setupFloatingBubble()
        RecordingState.isOverlayRunning.value = true
        handler.post(uiTicker)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun snapToEdge() {
        val w = resources.displayMetrics.widthPixels
        bubbleParams.x = if (bubbleParams.x + dp(bubbleDpSize) / 2 < w / 2) 0 else w - dp(bubbleDpSize)
        rootLayout?.let { try { wm.updateViewLayout(it, bubbleParams) } catch (_: Exception) {} }
    }
