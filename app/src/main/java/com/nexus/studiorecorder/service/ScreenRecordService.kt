package com.nexus.studiorecorder.service

import android.Manifest
import android.app.*
import android.content.*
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
import android.os.*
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
import java.util.concurrent.Executors

class ScreenRecordService : Service() {

    companion object {
        const val ACTION_START = "com.nexus.ACTION_START"
        const val ACTION_PAUSE = "com.nexus.ACTION_PAUSE"
        const val ACTION_RESUME = "com.nexus.ACTION_RESUME"
        const val ACTION_STOP = "com.nexus.ACTION_STOP"
        const val ACTION_SCREENSHOT = "com.nexus.ACTION_SCREENSHOT"
        const val ACTION_SINGLE_SCREENSHOT = "com.nexus.ACTION_SINGLE_SCREENSHOT"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "nexus_recorder_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private var mediaProjection: MediaProjection? = null
    private var mediaRecorder: MediaRecorder? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var tempOutputFile: File? = null
    private var lastError = ""
    private val handler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val timerRunnable = object : Runnable {
        override fun run() {
            if (RecordingState.isRecording.value && !RecordingState.isPaused.value) {
                RecordingState.elapsedSeconds.value += 1
            }
            if (RecordingState.isRecording.value) handler.postDelayed(this, 1000L)
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() { stopRecording() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else { @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_RESULT_DATA) }
        when (intent?.action) {
            ACTION_START -> if (code == Activity.RESULT_OK && data != null && !RecordingState.isRecording.value) startRecording(code, data) else stopSelf()
            ACTION_SINGLE_SCREENSHOT -> if (code == Activity.RESULT_OK && data != null) takeStandaloneScreenshot(code, data) else stopSelf()
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecording()
            ACTION_SCREENSHOT -> captureScreenshotFromProjection(stopAfter = false)
        }
        return START_NOT_STICKY
    }
    private fun startForegroundSafe(text: String, wantMic: Boolean): Boolean {
        val channel = NotificationChannel(CHANNEL_ID, "Nexus Screen Recorder", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val notif = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (wantMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    startForeground(NOTIFICATION_ID, notif,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
                    return true
                } catch (_: Exception) {}
            }
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            return false
        }
        startForeground(NOTIFICATION_ID, notif)
        return wantMic
    }

    private fun hasEnoughStorage(): Boolean = try {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes > 100L * 1024L * 1024L
    } catch (_: Exception) { true }

    private fun startRecording(resultCode: Int, data: Intent) {
        val cfg = AppPrefs(this).loadConfig()
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val micAllowed = startForegroundSafe("Starting recording...", hasMic && cfg.audioSource != "Mute")
        if (!hasEnoughStorage()) {
            Toast.makeText(this, "Low storage (< 100 MB free). Free up space!", Toast.LENGTH_LONG).show()
            stopRecording(); return
        }
        val useAudio = hasMic && cfg.audioSource != "Mute" && micAllowed

        try {
            val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = pm.getMediaProjection(resultCode, data)
            mediaProjection?.registerCallback(projectionCallback, handler)

            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(metrics)
            val isLow = cfg.recordingMode.startsWith("Low")
            val isGaming = cfg.recordingMode.startsWith("Gaming")

            val (baseW, baseH) = when {
                isLow -> 720 to 1280
                cfg.resolution.startsWith("720p") -> 720 to 1280
                cfg.resolution.startsWith("2K") -> 1440 to 2560
                cfg.resolution.startsWith("4K") -> 2160 to 3840
                else -> 1080 to 1920
            }
            val land = when (cfg.orientation) {
                "Landscape" -> true; "Portrait" -> false
                else -> metrics.widthPixels > metrics.heightPixels
            }
            val w = (if (land) maxOf(baseW, baseH) else minOf(baseW, baseH)) / 2 * 2
            val h = (if (land) minOf(baseW, baseH) else maxOf(baseW, baseH)) / 2 * 2
            val fps = when {
                isLow -> 30
                cfg.fps == "Auto" -> if (isGaming) 60 else 30
                else -> cfg.fps.substringBefore(" ").toIntOrNull()?.coerceIn(24, 120) ?: 30
            }
            val mbps = when {
                isLow -> 4
                cfg.bitrateLabel == "Auto" -> if (isGaming) 10 else 6
                else -> cfg.bitrateLabel.substringBefore(" ").toIntOrNull()?.coerceIn(1, 32) ?: 6
            }

            var recW = w; var recH = h
            var prepared = prepareRecorderOnly(w, h, fps, mbps * 1_000_000, useAudio)
            if (!prepared) { recW = if (land) 1280 else 720; recH = if (land) 720 else 1280; prepared = prepareRecorderOnly(recW, recH, 30, 5_000_000, useAudio) }
            if (!prepared) prepared = prepareRecorderOnly(recW, recH, 30, 4_000_000, false)
            if (!prepared) {
                Toast.makeText(this, "Prepare error: $lastError", Toast.LENGTH_LONG).show()
                stopRecording(); return
            }

            virtualDisplay = mediaProjection?.createVirtualDisplay("NexusRec", recW, recH, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, mediaRecorder?.surface, null, null)
            mediaRecorder?.start()

            RecordingState.isRecording.value = true
            RecordingState.isPaused.value = false
            RecordingState.elapsedSeconds.value = 0L
            handler.removeCallbacks(timerRunnable)
            handler.postDelayed(timerRunnable, 1000L)
            updateNotification("Recording active")
            Toast.makeText(this, "Recording started!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Rec error: ${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_LONG).show()
            stopRecording()
        }
    }

    private fun prepareRecorderOnly(w: Int, h: Int, fps: Int, bitrate: Int, useAudio: Boolean): Boolean {
        return try {
            try { mediaRecorder?.release() } catch (_: Exception) {}
            tempOutputFile?.delete()
            val outFile = File(cacheDir, "nexus_rec_${System.currentTimeMillis()}.mp4")
            tempOutputFile = outFile
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
            mediaRecorder?.apply {
                setOnErrorListener { _, _, _ -> handler.post { stopRecording() } }
                if (useAudio) setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (useAudio) { setAudioEncoder(MediaRecorder.AudioEncoder.AAC); setAudioEncodingBitRate(128000); setAudioSamplingRate(44100) }
                setVideoSize(w, h); setVideoFrameRate(fps); setVideoEncodingBitRate(bitrate)
                setOutputFile(outFile.absolutePath); prepare()
            }
            true
        } catch (e: Exception) { lastError = "${e.javaClass.simpleName}: ${e.message}"; false }
    }
    private fun getCustomFolderName(): String {
        val raw = AppPrefs(this).loadConfig().outputDir
        return raw.substringAfterLast("/").trim().ifBlank { "Nexus" }
    }

    private fun saveTempVideoToGallery(file: File): String? {
        if (!file.exists() || file.length() < 1024L) { file.delete(); return null }
        val folder = getCustomFolderName()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "Nexus_$stamp.mp4"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val vals = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$folder")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vals)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                    contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                    "Saved in Movies/$folder!"
                } else null
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), folder)
                if (!dir.exists()) dir.mkdirs()
                file.copyTo(File(dir, name), overwrite = true)
                "Saved in Movies/$folder!"
            }
        } catch (_: Exception) { null } finally { file.delete() }
    }

    private fun pauseRecording() {
        try { mediaRecorder?.pause(); RecordingState.isPaused.value = true; updateNotification("Recording paused") } catch (_: Exception) {}
    }

    private fun resumeRecording() {
        try { mediaRecorder?.resume(); RecordingState.isPaused.value = false; updateNotification("Recording active") } catch (_: Exception) {}
    }

    private fun takeStandaloneScreenshot(code: Int, data: Intent) {
        startForegroundSafe("Capturing screenshot...", false)
        val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = pm.getMediaProjection(code, data)
        mediaProjection?.registerCallback(projectionCallback, handler)
        captureScreenshotFromProjection(stopAfter = true)
    }

    private fun captureScreenshotFromProjection(stopAfter: Boolean) {
        val proj = mediaProjection ?: return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val m = DisplayMetrics(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
        val reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2)
        val disp = proj.createVirtualDisplay("NexusShot", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler)
        handler.postDelayed({
            try {
                reader.acquireLatestImage()?.use { img ->
                    val p = img.planes[0]
                    val pad = p.rowStride - p.pixelStride * m.widthPixels
                    val bmp = Bitmap.createBitmap(m.widthPixels + pad / p.pixelStride, m.heightPixels, Bitmap.Config.ARGB_8888)
                    bmp.copyPixelsFromBuffer(p.buffer)
                    val crop = Bitmap.createBitmap(bmp, 0, 0, m.widthPixels, m.heightPixels)
                    val vals = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "Nexus_Shot_${System.currentTimeMillis()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nexus")
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }
                    contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, vals)?.let { u ->
                        contentResolver.openOutputStream(u)?.use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) contentResolver.update(u, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                    }
                    bmp.recycle(); crop.recycle()
                    Toast.makeText(this, "Screenshot Saved to Pictures/Nexus!", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {} finally { disp?.release(); reader.close(); if (stopAfter) stopRecording() }
        }, 350L)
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
        val fileToSave = tempOutputFile
        tempOutputFile = null
        RecordingState.isRecording.value = false
        RecordingState.isPaused.value = false
        RecordingState.elapsedSeconds.value = 0L
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (fileToSave != null) {
            ioExecutor.execute {
                val msg = saveTempVideoToGallery(fileToSave)
                handler.post {
                    if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    RecordingState.recordingsVersion.value += 1
                    stopSelf()
                }
            }
        } else stopSelf()
    }

    private fun buildNotification(text: String): Notification {
        fun svcPi(req: Int, act: String) = PendingIntent.getService(this, req,
            Intent(this, ScreenRecordService::class.java).apply { action = act }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val openPi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val paused = RecordingState.isPaused.value
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Nexus Studio Recorder").setContentText(text).setSmallIcon(R.drawable.ic_launcher_nexus)
            .setContentIntent(openPi).setOngoing(true)
            .addAction(0, if (paused) "Resume" else "Pause", svcPi(2, if (paused) ACTION_RESUME else ACTION_PAUSE))
            .addAction(0, "Shot", svcPi(3, ACTION_SCREENSHOT))
            .addAction(0, "Stop & Save", svcPi(1, ACTION_STOP))
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }
}
