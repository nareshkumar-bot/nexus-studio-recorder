package com.nexus.studiorecorder.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nexus.studiorecorder.MainActivity
import com.nexus.studiorecorder.R
import com.nexus.studiorecorder.data.AppPrefs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScreenRecordService : Service() {

    companion object {
        const val ACTION_START = "com.nexus.ACTION_START"
        const val ACTION_PAUSE = "com.nexus.ACTION_PAUSE"
        const val ACTION_RESUME = "com.nexus.ACTION_RESUME"
        const val ACTION_STOP = "com.nexus.ACTION_STOP"
        const val ACTION_SCREENSHOT = "com.nexus.ACTION_SCREENSHOT"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "nexus_recorder_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private var mediaProjection: MediaProjection? = null
    private var mediaRecorder: MediaRecorder? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var currentVideoUri: Uri? = null

    private val handler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            if (RecordingState.isRecording.value && !RecordingState.isPaused.value) {
                RecordingState.elapsedSeconds.value += 1
            }
            if (RecordingState.isRecording.value) {
                handler.postDelayed(this, 1000L)
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopRecording()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, -1)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != -1 && resultData != null) {
                    startRecording(resultCode, resultData)
                }
            }
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecording()
            ACTION_SCREENSHOT -> captureScreenshot()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(resultCode: Int, data: Intent) {
        createNotificationChannel()
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val config = AppPrefs(this).loadConfig()
        val useAudio = hasMic && config.audioSource != "Mute"

        val notif = buildNotification("Recording in progress...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (useAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            startForeground(NOTIFICATION_ID, notif, type)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }

        try {
            val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = pm.getMediaProjection(resultCode, data)
            mediaProjection?.registerCallback(projectionCallback, handler)

            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val density = metrics.densityDpi

            val (baseW, baseH) = when {
                config.resolution.startsWith("720p") -> 720 to 1280
                config.resolution.startsWith("1440p") -> 1440 to 2560
                config.resolution.startsWith("Native") -> metrics.widthPixels to metrics.heightPixels
                else -> 1080 to 1920
            }

            val isLandscape = when (config.orientation) {
                "Landscape" -> true
                "Portrait" -> false
                else -> metrics.widthPixels > metrics.heightPixels
            }
            val width = (if (isLandscape) maxOf(baseW, baseH) else minOf(baseW, baseH)) / 2 * 2
            val height = (if (isLandscape) minOf(baseW, baseH) else maxOf(baseW, baseH)) / 2 * 2

            val fps = when {
                config.fps.contains("30") -> 30
                config.fps.contains("90") -> 90
                config.fps.contains("120") -> 120
                config.fps.contains("Max") -> {
                    @Suppress("DEPRECATION")
                    wm.defaultDisplay.refreshRate.toInt().coerceIn(60, 120)
                }
                else -> 60
            }
            val bitrate = (config.bitrateMbps.coerceIn(4, 50)) * 1_000_000

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mediaRecorder?.apply {
                if (useAudio) {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                }
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (useAudio) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(128000)
                    setAudioSamplingRate(44100)
                }
                setVideoSize(width, height)
                setVideoFrameRate(fps)
                setVideoEncodingBitRate(bitrate)
                setupOutputFile(this)
                prepare()
            }

            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "NexusScreenRecord",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mediaRecorder?.surface,
                null,
                null
            )

            mediaRecorder?.start()
            RecordingState.isRecording.value = true
            RecordingState.isPaused.value = false
            RecordingState.elapsedSeconds.value = 0L
            handler.removeCallbacks(timerRunnable)
            handler.postDelayed(timerRunnable, 1000L)
        } catch (e: Exception) {
            Toast.makeText(this, "Recording failed: ${e.message}", Toast.LENGTH_LONG).show()
            stopRecording()
        }
    }

    private fun setupOutputFile(recorder: MediaRecorder) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "Nexus_$stamp.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nexus")
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            currentVideoUri = uri
            outputPfd = uri?.let { contentResolver.openFileDescriptor(it, "rw") }
            outputPfd?.fileDescriptor?.let { recorder.setOutputFile(it) }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Nexus")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            recorder.setOutputFile(file.absolutePath)
        }
    }

    private fun pauseRecording() {
        try {
            mediaRecorder?.pause()
            RecordingState.isPaused.value = true
            updateNotification("Recording paused")
        } catch (_: Exception) {}
    }

    private fun resumeRecording() {
        try {
            mediaRecorder?.resume()
            RecordingState.isPaused.value = false
            updateNotification("Recording in progress...")
        } catch (_: Exception) {}
    }

    private fun captureScreenshot() {
        val proj = mediaProjection
        if (proj == null) {
            Toast.makeText(this, "Start recording first to capture instant screenshots", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val reader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels, PixelFormat.RGBA_8888, 2)
            val tempDisplay = proj.createVirtualDisplay(
                "NexusShot",
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            handler.postDelayed({
                try {
                    val image = reader.acquireLatestImage()
                    if (image != null) {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * metrics.widthPixels
                        val bmp = Bitmap.createBitmap(
                            metrics.widthPixels + rowPadding / pixelStride,
                            metrics.heightPixels,
                            Bitmap.Config.ARGB_8888
                        )
                        bmp.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(bmp, 0, 0, metrics.widthPixels, metrics.heightPixels)
                        saveScreenshot(cropped)
                        image.close()
                        bmp.recycle()
                        cropped.recycle()
                        Toast.makeText(this, "Screenshot saved to Pictures/Nexus", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                } finally {
                    tempDisplay?.release()
                    reader.close()
                }
            }, 250L)
        } catch (_: Exception) {}
    }

    private fun saveScreenshot(bitmap: Bitmap) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Nexus_Shot_$stamp.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nexus")
            }
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        uri?.let {
            contentResolver.openOutputStream(it)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    private fun stopRecording() {
        handler.removeCallbacks(timerRunnable)
        try { mediaRecorder?.stop() } catch (_: Exception) {}
        try { mediaRecorder?.reset() } catch (_: Exception) {}
        try { mediaRecorder?.release() } catch (_: Exception) {}
        mediaRecorder = null
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { mediaProjection?.unregisterCallback(projectionCallback) } catch (_: Exception) {}
        try { mediaProjection?.stop() } catch (_: Exception) {}
        mediaProjection = null
        try { outputPfd?.close() } catch (_: Exception) {}
        outputPfd = null

        RecordingState.isRecording.value = false
        RecordingState.isPaused.value = false
        RecordingState.elapsedSeconds.value = 0L
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Nexus Screen Recorder",
            NotificationManager.IMPORTANCE_LOW
        )
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, ScreenRecordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Nexus Studio Recorder")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_nexus)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }
}
