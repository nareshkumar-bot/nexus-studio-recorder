package com.nexus.studiorecorder.data

import android.content.ContentValues
import android.content.Context
import android.media.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

object VideoCompressor {
    fun compressVideo(context: Context, sourceUri: Uri, targetMbps: Int = 3): Boolean {
        val tempOut = File(context.cacheDir, "comp_${System.currentTimeMillis()}.mp4")
        val vExt = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        return try {
            vExt.setDataSource(context, sourceUri, null)
            var vTrack = -1; var aTrack = -1
            var vFmt: MediaFormat? = null; var aFmt: MediaFormat? = null
            for (i in 0 until vExt.trackCount) {
                val f = vExt.getTrackFormat(i)
                val m = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("video/") && vTrack < 0) { vTrack = i; vFmt = f }
                else if (m.startsWith("audio/") && aTrack < 0) { aTrack = i; aFmt = f }
            }
            if (vTrack < 0 || vFmt == null) return false
            vExt.selectTrack(vTrack)

            val w = vFmt.getInteger(MediaFormat.KEY_WIDTH) and 1.inv()
            val h = vFmt.getInteger(MediaFormat.KEY_HEIGHT) and 1.inv()
            val fps = if (vFmt.containsKey(MediaFormat.KEY_FRAME_RATE)) vFmt.getInteger(MediaFormat.KEY_FRAME_RATE) else 30
            val rot = if (vFmt.containsKey(MediaFormat.KEY_ROTATION)) vFmt.getInteger(MediaFormat.KEY_ROTATION) else 0
            val vMime = vFmt.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC

            val encFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, targetMbps * 1_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps.coerceIn(15, 60))
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start()
            }
            vFmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            decoder = MediaCodec.createDecoderByType(vMime).apply {
                configure(vFmt, null, null, 0); start()
            }
            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rot != 0) muxer.setOrientationHint(rot)
            runTranscode(vExt, decoder, encoder, muxer, aFmt, context, sourceUri, aTrack)
            saveCompressedToGallery(context, tempOut)
        } catch (_: Exception) {
            false
        } finally {
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop(); muxer?.release() } catch (_: Exception) {}
            try { vExt.release() } catch (_: Exception) {}
            tempOut.delete()
        }
    }
    private fun runTranscode(
        vExt: MediaExtractor, dec: MediaCodec, enc: MediaCodec, muxer: MediaMuxer,
        aFmt: MediaFormat?, context: Context, sourceUri: Uri, aTrack: Int
    ) {
        val decInfo = MediaCodec.BufferInfo(); val encInfo = MediaCodec.BufferInfo()
        var muxStarted = false; var muxV = -1; var muxA = -1
        var inDone = false; var decDone = false; var encDone = false

        while (!encDone) {
            if (!inDone) {
                val idx = dec.dequeueInputBuffer(10_000)
                if (idx >= 0) {
                    val buf = dec.getInputBuffer(idx)!!
                    val sz = vExt.readSampleData(buf, 0)
                    if (sz < 0) {
                        dec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inDone = true
                    } else {
                        dec.queueInputBuffer(idx, 0, sz, vExt.sampleTime, 0)
                        vExt.advance()
                    }
                }
            }
            if (!decDone) {
                val outIdx = dec.dequeueOutputBuffer(decInfo, 10_000)
                if (outIdx >= 0) {
                    val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val eIn = enc.dequeueInputBuffer(20_000)
                    if (eIn >= 0) {
                        if (isEos) {
                            enc.queueInputBuffer(eIn, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decDone = true
                        } else {
                            val srcImg = dec.getOutputImage(outIdx)
                            val dstImg = enc.getInputImage(eIn)
                            if (srcImg != null && dstImg != null) copyYuvImage(srcImg, dstImg)
                            srcImg?.close()
                            val cap = enc.getInputBuffer(eIn)?.capacity() ?: 0
                            enc.queueInputBuffer(eIn, 0, cap, decInfo.presentationTimeUs, 0)
                        }
                    }
                    dec.releaseOutputBuffer(outIdx, false)
                }
            }
            val eOut = enc.dequeueOutputBuffer(encInfo, 10_000)
            if (eOut == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && !muxStarted) {
                muxV = muxer.addTrack(enc.outputFormat)
                if (aFmt != null) muxA = muxer.addTrack(aFmt)
                muxer.start(); muxStarted = true
            } else if (eOut >= 0) {
                val buf = enc.getOutputBuffer(eOut)
                if (buf != null && muxStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && encInfo.size > 0) {
                    buf.position(encInfo.offset); buf.limit(encInfo.offset + encInfo.size)
                    muxer.writeSampleData(muxV, buf, encInfo)
                }
                enc.releaseOutputBuffer(eOut, false)
                if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) encDone = true
            }
        }
        if (muxStarted && aTrack >= 0 && muxA >= 0) {
            val aExt = MediaExtractor()
            try {
                aExt.setDataSource(context, sourceUri, null); aExt.selectTrack(aTrack)
                val buf = ByteBuffer.allocate(512 * 1024); val ai = MediaCodec.BufferInfo()
                while (true) {
                    ai.offset = 0; ai.size = aExt.readSampleData(buf, 0)
                    if (ai.size < 0) break
                    ai.presentationTimeUs = aExt.sampleTime; ai.flags = aExt.sampleFlags
                    muxer.writeSampleData(muxA, buf, ai); aExt.advance()
                }
            } finally { aExt.release() }
        }
    }

    private fun copyYuvImage(src: Image, dst: Image) {
        for (p in 0 until minOf(src.planes.size, dst.planes.size)) {
            val w = if (p == 0) src.width else src.width / 2
            val h = if (p == 0) src.height else src.height / 2
            val sp = src.planes[p]; val dp = dst.planes[p]
            val sb = sp.buffer; val db = dp.buffer
            for (r in 0 until h) {
                val sRow = r * sp.rowStride; val dRow = r * dp.rowStride
                for (c in 0 until w) {
                    val si = sRow + c * sp.pixelStride; val di = dRow + c * dp.pixelStride
                    if (si < sb.limit() && di < db.limit()) db.put(di, sb.get(si))
                }
            }
        }
    }

    private fun saveCompressedToGallery(context: Context, tempOut: File): Boolean {
        if (!tempOut.exists() || tempOut.length() <= 0L) return false
        val vals = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Nexus_Compressed_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nexus")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val dest = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vals) ?: return false
        context.contentResolver.openOutputStream(dest)?.use { out -> tempOut.inputStream().use { it.copyTo(out) } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.update(dest, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        }
        return true
    }
}
