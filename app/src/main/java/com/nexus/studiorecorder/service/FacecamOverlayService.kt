package com.nexus.studiorecorder.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class FacecamOverlayService : Service() {
    companion object {
        const val ACTION_START = "com.nexus.FACECAM_START"
        const val ACTION_STOP = "com.nexus.FACECAM_STOP"
        private const val CH_ID = "nexus_facecam_ch"
        private const val NOTIF_ID = 202
    }

    private var wm: WindowManager? = null
    private var rootView: FrameLayout? = null
    private var textureView: TextureView? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasCam || !Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        startFgNotification()
        if (rootView == null) setupOverlay()
        RecordingState.isFacecamRunning.value = true
        return START_STICKY
    }

    private fun startFgNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ID, "Facecam Overlay", NotificationManager.IMPORTANCE_LOW))
        val notif = NotificationCompat.Builder(this, CH_ID)
            .setContentTitle("Nexus Facecam Active")
            .setContentText("Front camera overlay is running")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        else startForeground(NOTIF_ID, notif)
    }
    private fun setupOverlay() {
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dp = resources.displayMetrics.density
        val size = (128 * dp).toInt()
        val lp = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = (20 * dp).toInt(); y = (160 * dp).toInt() }

        val box = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Color.BLACK)
                setStroke((3 * dp).toInt(), Color.parseColor("#7C3AED"))
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
            }
            clipToOutline = true
        }
        val tv = TextureView(this)
        box.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val closeBtn = TextView(this).apply {
            text = "×"; textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#CC111827")) }
            setOnClickListener { stopSelf() }
        }
        val cSize = (24 * dp).toInt()
        box.addView(closeBtn, FrameLayout.LayoutParams(cSize, cSize, Gravity.TOP or Gravity.END).apply {
            topMargin = (8 * dp).toInt(); marginEnd = (8 * dp).toInt()
        })

        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
        box.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { ix = lp.x; iy = lp.y; tx = ev.rawX; ty = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = ix + (ev.rawX - tx).toInt(); lp.y = iy + (ev.rawY - ty).toInt()
                    try { wm?.updateViewLayout(box, lp) } catch (_: Exception) {}; true
                }
                else -> false
            }
        }
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { openFrontCamera(st, w, h) }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        rootView = box; textureView = tv
        try { wm?.addView(box, lp) } catch (_: Exception) { stopSelf() }
    }

    @Suppress("DEPRECATION")
    private fun openFrontCamera(st: SurfaceTexture, w: Int, h: Int) {
        try {
            bgThread = HandlerThread("NexusCam").also { it.start() }
            bgHandler = Handler(bgThread!!.looper)
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            } ?: cm.cameraIdList.firstOrNull() ?: return
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
            cm.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(cam: CameraDevice) {
                    cameraDevice = cam; st.setDefaultBufferSize(640, 480)
                    val surf = Surface(st)
                    try {
                        val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surf) }
                        cam.createCaptureSession(listOf(surf), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                captureSession = s
                                try { s.setRepeatingRequest(req.build(), null, bgHandler) } catch (_: Exception) {}
                            }
                            override fun onConfigureFailed(s: CameraCaptureSession) {}
                        }, bgHandler)
                    } catch (_: Exception) {}
                }
                override fun onDisconnected(cam: CameraDevice) { cam.close() }
                override fun onError(cam: CameraDevice, err: Int) { cam.close(); stopSelf() }
            }, bgHandler)
        } catch (_: Exception) { stopSelf() }
    }

    override fun onDestroy() {
        RecordingState.isFacecamRunning.value = false
        try { captureSession?.close() } catch (_: Exception) {}
        try { cameraDevice?.close() } catch (_: Exception) {}
        try { bgThread?.quitSafely() } catch (_: Exception) {}
        try { rootView?.let { wm?.removeView(it) } } catch (_: Exception) {}
        rootView = null; super.onDestroy()
    }
}
