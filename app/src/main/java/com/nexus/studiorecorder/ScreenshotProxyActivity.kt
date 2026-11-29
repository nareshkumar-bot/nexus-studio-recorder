package com.nexus.studiorecorder

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.nexus.studiorecorder.data.AppPrefs
import com.nexus.studiorecorder.service.ScreenRecordService

class ScreenshotProxyActivity : ComponentActivity() {
    private var isRecordMode = false

    private val captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            val svc = Intent(this, ScreenRecordService::class.java).apply {
                action = if (isRecordMode) ScreenRecordService.ACTION_START else ScreenRecordService.ACTION_SINGLE_SCREENSHOT
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(ScreenRecordService.EXTRA_RESULT_DATA, res.data)
            }
            val cd = if (isRecordMode) AppPrefs(this).loadConfig().countdownSec else 0
            if (cd > 0) runCountdownAndStart(cd, svc) else { startSvc(svc); finish() }
        } else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isRecordMode = intent.getBooleanExtra("is_record", false)
        val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(pm.createScreenCaptureIntent())
    }

    private fun startSvc(svc: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
    }

    private fun runCountdownAndStart(seconds: Int, svc: Intent) {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        val circle = TextView(this).apply {
            textSize = 48f; setTypeface(Typeface.DEFAULT_BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#CC6D28D9")) }
        }
        val size = (120 * resources.displayMetrics.density).toInt()
        root.addView(circle, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        setContentView(root)

        val h = Handler(Looper.getMainLooper())
        var left = seconds
        val tick = object : Runnable {
            override fun run() {
                if (left > 0) {
                    circle.text = left.toString()
                    circle.scaleX = 0.5f; circle.scaleY = 0.5f; circle.alpha = 0f
                    circle.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260).start()
                    left--; h.postDelayed(this, 1000L)
                } else { startSvc(svc); finish() }
            }
        }
        h.post(tick)
    }
}
