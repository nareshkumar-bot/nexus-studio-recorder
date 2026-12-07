package com.nexus.studiorecorder.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.view.WindowManager
import androidx.core.content.FileProvider
import java.io.File
import java.nio.ByteBuffer

data class RecorderConfig(
    val resolution: String = "1080p (FHD)",
    val bitrateLabel: String = "Auto",
    val fps: String = "Auto",
    val orientation: String = "Auto",
    val audioSource: String = "Internal audio",
    val recordingMode: String = "Default",
    val bubbleSize: String = "Small",
    val floatingControls: Boolean = true,
    val themeMode: String = "Light",
    val outputDir: String = "Internal Storage / Movies / Nexus", val countdownSec: Int = 0, val hideBubbleWhileRecording: Boolean = false, val shakeToStop: Boolean = false, val facecamEnabled: Boolean = false, val facecamShape: String = "Circle", val facecamSize: String = "Medium"
)

data class UserProfile(
    val isLoggedIn: Boolean = false,
    val name: String = "Guest Creator",
    val email: String = "",
    val provider: String = "Guest"
)

data class StorageInfo(val usedGb: Float, val totalGb: Float, val usedFraction: Float)

data class RecordingItem(
    val id: Long, val uri: Uri, val name: String,
    val durationMs: Long, val sizeBytes: Long, val dateAdded: Long, val path: String? = null
)

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("nexus_studio_prefs", Context.MODE_PRIVATE)

    fun loadConfig(): RecorderConfig = RecorderConfig(
        resolution = prefs.getString("resolution", "1080p (FHD)") ?: "1080p (FHD)",
        bitrateLabel = prefs.getString("bitrateLabel", "Auto") ?: "Auto",
        fps = prefs.getString("fps", "Auto") ?: "Auto",
        orientation = prefs.getString("orientation", "Auto") ?: "Auto",
        audioSource = prefs.getString("audioSource", "Internal audio") ?: "Internal audio",
        recordingMode = prefs.getString("recordingMode", "Default") ?: "Default",
        bubbleSize = prefs.getString("bubbleSize", "Small") ?: "Small",
        floatingControls = prefs.getBoolean("floatingControls", true),
        themeMode = prefs.getString("themeMode", "Light") ?: "Light", outputDir = prefs.getString("outputDir", "Internal Storage / Movies / Nexus") ?: "Internal Storage / Movies / Nexus", countdownSec = prefs.getInt("countdownSec", 0), hideBubbleWhileRecording = prefs.getBoolean("hideBubbleWhileRecording", false), shakeToStop = prefs.getBoolean("shakeToStop", false), facecamEnabled = prefs.getBoolean("facecamEnabled", false), facecamShape = prefs.getString("facecamShape", "Circle") ?: "Circle", facecamSize = prefs.getString("facecamSize", "Medium") ?: "Medium"
    )

    fun saveConfig(c: RecorderConfig) {
        prefs.edit()
            .putString("resolution", c.resolution).putString("bitrateLabel", c.bitrateLabel)
            .putString("fps", c.fps).putString("orientation", c.orientation)
            .putString("audioSource", c.audioSource).putString("recordingMode", c.recordingMode)
            .putString("bubbleSize", c.bubbleSize).putBoolean("floatingControls", c.floatingControls)
            .putString("themeMode", c.themeMode).putString("outputDir", c.outputDir).putInt("countdownSec", c.countdownSec).putBoolean("hideBubbleWhileRecording", c.hideBubbleWhileRecording).putBoolean("shakeToStop", c.shakeToStop).putBoolean("facecamEnabled", c.facecamEnabled).putString("facecamShape", c.facecamShape).putString("facecamSize", c.facecamSize).apply()
    }

    fun isAdFree(): Boolean = prefs.getBoolean("isAdFree", false)
    fun setAdFree(v: Boolean) { prefs.edit().putBoolean("isAdFree", v).apply() }; fun getTreeUri(): String? = prefs.getString("outputTreeUri", null); fun setTreeUri(u: String?) { prefs.edit().putString("outputTreeUri", u).apply() }

    fun loadUser(): UserProfile = UserProfile(
        isLoggedIn = prefs.getBoolean("userLoggedIn", false),
        name = prefs.getString("userName", "Guest Creator") ?: "Guest Creator",
        email = prefs.getString("userEmail", "") ?: "",
        provider = prefs.getString("userProvider", "Guest") ?: "Guest"
    )

    fun saveUser(name: String, email: String, provider: String): UserProfile {
        prefs.edit().putBoolean("userLoggedIn", true).putString("userName", name.ifBlank { "Nexus Creator" })
            .putString("userEmail", email.trim()).putString("userProvider", provider).apply()
        return loadUser()
    }

    fun logout() {
        prefs.edit().putBoolean("userLoggedIn", false).putString("userName", "Guest Creator")
            .putString("userEmail", "").putString("userProvider", "Guest").apply()
    }
}
object MediaUtils {
    val bitrateOptions = listOf(
        "Auto", "1 Mbps", "2 Mbps", "4 Mbps", "6 Mbps", "8 Mbps", "10 Mbps",
        "12 Mbps", "14 Mbps", "16 Mbps", "18 Mbps", "20 Mbps", "22 Mbps",
        "23 Mbps", "24 Mbps", "26 Mbps", "28 Mbps", "30 Mbps", "32 Mbps"
    )

    fun getFpsOptions(context: Context): List<String> {
        val base = mutableListOf("Auto", "30 FPS", "60 FPS", "90 FPS", "120 FPS", "144 FPS", "165 FPS", "185 FPS")
        try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            val maxRate = wm.defaultDisplay.supportedModes.maxOfOrNull { it.refreshRate.toInt() } ?: 60
            if (maxRate > 185) base.add("$maxRate FPS (Max)")
        } catch (_: Exception) {}
        return base
    }

    fun getStorageInfo(): StorageInfo {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val total = stat.totalBytes.toFloat()
            val used = (total - stat.availableBytes.toFloat()).coerceAtLeast(0f)
            val gb = 1024f * 1024f * 1024f
            StorageInfo(used / gb, total / gb, if (total > 0f) (used / total).coerceIn(0f, 1f) else 0f)
        } catch (_: Exception) { StorageInfo(0f, 64f, 0f) }
    }

    fun listRecordings(context: Context): List<RecordingItem> {
        val list = mutableListOf<RecordingItem>()
        val proj = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION, MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.DATA
        )
        val sel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?" else "${MediaStore.Video.Media.DATA} LIKE ?"
        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, sel,
                arrayOf("%${AppPrefs(context).loadConfig().outputDir.substringAfterLast("/").trim().ifBlank { "Nexus" }}%"), "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idC = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeC = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val dataC = c.getColumnIndex(MediaStore.Video.Media.DATA)
                while (c.moveToNext()) {
                    val id = c.getLong(idC)
                    val size = c.getLong(sizeC)
                    if (size <= 0L) continue
                    list.add(RecordingItem(id, ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                        c.getString(nameC) ?: "Nexus.mp4", c.getLong(durC), size, c.getLong(dateC),
                        if (dataC >= 0) c.getString(dataC) else null))
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun getVideoThumbnail(context: Context, uri: Uri): Bitmap? = try {
        val r = MediaMetadataRetriever(); r.setDataSource(context, uri)
        val bmp = r.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC); r.release(); bmp
    } catch (_: Exception) { null }

    fun renameRecording(context: Context, item: RecordingItem, newName: String): Boolean = try {
        val clean = if (newName.endsWith(".mp4", true)) newName else "$newName.mp4"
        context.contentResolver.update(item.uri, ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, clean) }, null, null) > 0
    } catch (_: Exception) { false }

    fun deleteRecording(context: Context, item: RecordingItem): Boolean = try {
        context.contentResolver.delete(item.uri, null, null) > 0
    } catch (_: Exception) { false }

    fun shareRecording(context: Context, item: RecordingItem) {
        val shareUri = try {
            if (item.path != null && File(item.path).exists() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
                FileProvider.getUriForFile(context, "${context.packageName}.provider", File(item.path))
            else item.uri
        } catch (_: Exception) { item.uri }
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(i, "Share Recording").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun formatFileSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024) String.format("%.2f GB", mb / 1024.0) else String.format("%.1f MB", mb)
    }
    fun trimVideo(context: Context, sourceUri: Uri, startMs: Long, endMs: Long): Boolean {
        val tempOut = File(context.cacheDir, "trimmed_${System.currentTimeMillis()}.mp4")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, sourceUri, null)
            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val map = HashMap<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i); map[i] = muxer.addTrack(fmt)
                }
            }
            muxer.start()
            val startUs = startMs * 1000L; val endUs = endMs * 1000L
            if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buf = ByteBuffer.allocate(1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                info.offset = 0; info.size = extractor.readSampleData(buf, 0)
                if (info.size < 0) break
                val t = extractor.sampleTime
                if (endUs > 0 && t > endUs) break
                if (t >= startUs) {
                    info.presentationTimeUs = t - startUs; info.flags = extractor.sampleFlags
                    map[extractor.sampleTrackIndex]?.let { muxer.writeSampleData(it, buf, info) }
                }
                extractor.advance()
            }
            muxer.stop(); muxer.release(); muxer = null; extractor.release()
            val vals = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "Nexus_Trim_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nexus")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val dest = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vals)
            if (dest != null) {
                context.contentResolver.openOutputStream(dest)?.use { out -> tempOut.inputStream().use { it.copyTo(out) } }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.update(dest, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                }
            }
            tempOut.delete(); true
        } catch (_: Exception) {
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            tempOut.delete(); false
        }
    }
}
