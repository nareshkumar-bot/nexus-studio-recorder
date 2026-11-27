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
import androidx.core.content.FileProvider
import java.io.File
import java.nio.ByteBuffer

data class RecorderConfig(
    val resolution: String = "1080p (FHD)",
    val bitrateMbps: Int = 50,
    val fps: String = "60 FPS",
    val orientation: String = "Auto",
    val audioSource: String = "Internal audio",
    val recordingMode: String = "Default",
    val floatingControls: Boolean = true,
    val themeMode: String = "Light",
    val outputDir: String = "Internal Storage / Movies / Nexus"
)

data class UserProfile(
    val isLoggedIn: Boolean = false,
    val name: String = "Nexus Creator",
    val email: String = "",
    val provider: String = "Email"
)

data class StorageInfo(
    val usedGb: Float,
    val totalGb: Float,
    val usedFraction: Float
)

data class RecordingItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long,
    val path: String? = null
)

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("nexus_studio_prefs", Context.MODE_PRIVATE)

    fun loadConfig(): RecorderConfig = RecorderConfig(
        resolution = prefs.getString("resolution", "1080p (FHD)") ?: "1080p (FHD)",
        bitrateMbps = prefs.getInt("bitrateMbps", 50),
        fps = prefs.getString("fps", "60 FPS") ?: "60 FPS",
        orientation = prefs.getString("orientation", "Auto") ?: "Auto",
        audioSource = prefs.getString("audioSource", "Internal audio") ?: "Internal audio",
        recordingMode = prefs.getString("recordingMode", "Default") ?: "Default",
        floatingControls = prefs.getBoolean("floatingControls", true),
        themeMode = prefs.getString("themeMode", "Light") ?: "Light"
    )

    fun saveConfig(c: RecorderConfig) {
        prefs.edit()
            .putString("resolution", c.resolution)
            .putInt("bitrateMbps", c.bitrateMbps)
            .putString("fps", c.fps)
            .putString("orientation", c.orientation)
            .putString("audioSource", c.audioSource)
            .putString("recordingMode", c.recordingMode)
            .putBoolean("floatingControls", c.floatingControls)
            .putString("themeMode", c.themeMode)
            .apply()
    }

    fun loadUser(): UserProfile = UserProfile(
        isLoggedIn = prefs.getBoolean("isLoggedIn", false),
        name = prefs.getString("userName", "Nexus Creator") ?: "Nexus Creator",
        email = prefs.getString("userEmail", "") ?: "",
        provider = prefs.getString("userProvider", "Email") ?: "Email"
    )

    fun registerUser(name: String, email: String, password: String): UserProfile {
        prefs.edit()
            .putBoolean("isLoggedIn", true)
            .putString("userName", name.ifBlank { "Nexus Creator" })
            .putString("userEmail", email.trim())
            .putString("savedEmail", email.trim())
            .putString("savedPassword", password)
            .putString("userProvider", "Email")
            .apply()
        return loadUser()
    }

    fun loginUser(email: String, password: String): Pair<Boolean, String> {
        val savedEmail = prefs.getString("savedEmail", null)
        val savedPass = prefs.getString("savedPassword", null)
        if (savedEmail != null && savedEmail.equals(email.trim(), ignoreCase = true) && savedPass != password) {
            return false to "Incorrect password. Try again or reset password."
        }
        val displayName = prefs.getString("userName", null)
            ?: email.substringBefore("@").replaceFirstChar { it.uppercase() }
        prefs.edit()
            .putBoolean("isLoggedIn", true)
            .putString("userName", displayName)
            .putString("userEmail", email.trim())
            .putString("savedEmail", email.trim())
            .putString("savedPassword", password)
            .putString("userProvider", "Email")
            .apply()
        return true to "Welcome back!"
    }

    fun loginWithGoogle(name: String = "Google Creator", email: String = "creator@gmail.com"): UserProfile {
        prefs.edit()
            .putBoolean("isLoggedIn", true)
            .putString("userName", name)
            .putString("userEmail", email)
            .putString("userProvider", "Google")
            .apply()
        return loadUser()
    }

    fun updateProfile(name: String, email: String): UserProfile {
        prefs.edit()
            .putString("userName", name.ifBlank { "Nexus Creator" })
            .putString("userEmail", email.trim())
            .apply()
        return loadUser()
    }

    fun resetPassword(email: String, newPassword: String) {
        prefs.edit()
            .putString("savedEmail", email.trim())
            .putString("savedPassword", newPassword)
            .apply()
    }

    fun logout() {
        prefs.edit().putBoolean("isLoggedIn", false).apply()
    }
}

object MediaUtils {
    fun getStorageInfo(): StorageInfo {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val total = stat.totalBytes.toFloat()
            val free = stat.availableBytes.toFloat()
            val used = (total - free).coerceAtLeast(0f)
            val gb = 1024f * 1024f * 1024f
            StorageInfo(
                usedGb = used / gb,
                totalGb = total / gb,
                usedFraction = if (total > 0f) (used / total).coerceIn(0f, 1f) else 0f
            )
        } catch (_: Exception) {
            StorageInfo(0f, 64f, 0f)
        }
    }

    fun listRecordings(context: Context): List<RecordingItem> {
        val list = mutableListOf<RecordingItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATA
        )
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        } else {
            "${MediaStore.Video.Media.DATA} LIKE ?"
        }
        val selectionArgs = arrayOf("%Movies/Nexus%")
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    list.add(
                        RecordingItem(
                            id = id,
                            uri = uri,
                            name = cursor.getString(nameCol) ?: "Recording.mp4",
                            durationMs = cursor.getLong(durCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            dateAdded = cursor.getLong(dateCol),
                            path = if (dataCol >= 0) cursor.getString(dataCol) else null
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun getVideoThumbnail(context: Context, uri: Uri): Bitmap? {
        return try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val bmp = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            retriever.release()
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun renameRecording(context: Context, item: RecordingItem, newName: String): Boolean {
        return try {
            val cleanName = if (newName.endsWith(".mp4", true)) newName else "$newName.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, cleanName)
            }
            context.contentResolver.update(item.uri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun deleteRecording(context: Context, item: RecordingItem): Boolean {
        return try {
            context.contentResolver.delete(item.uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun shareRecording(context: Context, item: RecordingItem) {
        val shareUri = try {
            if (item.path != null && File(item.path).exists() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                FileProvider.getUriForFile(context, "${context.packageName}.provider", File(item.path))
            } else {
                item.uri
            }
        } catch (_: Exception) {
            item.uri
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Recording").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
            val trackIndexMap = HashMap<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackIndexMap[i] = muxer.addTrack(format)
                }
            }
            muxer.start()
            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val bufferInfo = android.media.MediaCodec.BufferInfo()
            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break
                val sampleTime = extractor.sampleTime
                if (endUs > 0 && sampleTime > endUs) break
                if (sampleTime >= startUs) {
                    bufferInfo.presentationTimeUs = sampleTime - startUs
                    bufferInfo.flags = extractor.sampleFlags
                    val outTrack = trackIndexMap[extractor.sampleTrackIndex]
                    if (outTrack != null) {
                        muxer.writeSampleData(outTrack, buffer, bufferInfo)
                    }
                }
                extractor.advance()
            }
            muxer.stop()
            muxer.release()
            muxer = null
            extractor.release()

            val outName = "Nexus_Trim_${System.currentTimeMillis()}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, outName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nexus")
                }
            }
            val destUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (destUri != null) {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    tempOut.inputStream().use { inp -> inp.copyTo(out) }
                }
            }
            tempOut.delete()
            true
        } catch (_: Exception) {
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            tempOut.delete()
            false
        }
    }
}
