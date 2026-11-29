package com.nexus.studiorecorder.service

import android.annotation.SuppressLint
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.*
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RequiresApi(Build.VERSION_CODES.Q)
class InternalAudioEngine(
    private val projection: MediaProjection,
    private val width: Int, private val height: Int, private val dpi: Int,
    private val fps: Int, private val bitrate: Int,
    private val includeMic: Boolean, private val outFile: File
) {
    private val sampleRate = 48000
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var internalRec: AudioRecord? = null
    private var micRec: AudioRecord? = null

    private val muxerLock = Any()
    private var videoTrack = -1
    private var audioTrack = -1
    private var muxerStarted = false

    @Volatile private var running = false
    @Volatile var isPaused = false
    private var videoThread: Thread? = null
    private var audioThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start() {
        val vFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
            configure(vFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
        val surface = videoEncoder!!.createInputSurface()
        videoEncoder!!.start()

        val aFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(aFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start()
        }

        val pbCfg = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()
        val recFmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(8192)
        internalRec = AudioRecord.Builder().setAudioFormat(recFmt).setBufferSizeInBytes(minBuf * 2)
            .setAudioPlaybackCaptureConfig(pbCfg).build()
        if (internalRec?.state != AudioRecord.STATE_INITIALIZED) throw IllegalStateException("Internal AudioRecord init failed")
        if (includeMic) {
            try { micRec = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2) }
            catch (_: Exception) { micRec = null }
        }

        muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        virtualDisplay = projection.createVirtualDisplay("NexusInternalRec", width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null)
        running = true
        internalRec?.startRecording(); micRec?.startRecording()
        videoThread = Thread { drainVideo() }.also { it.start() }
        audioThread = Thread { pumpAndDrainAudio() }.also { it.start() }
    }
    private fun startMuxerIfReady() {
        if (!muxerStarted && videoTrack >= 0 && audioTrack >= 0) { muxer?.start(); muxerStarted = true }
    }

    private fun drainVideo() {
        val enc = videoEncoder ?: return
        val info = MediaCodec.BufferInfo()
        val startNs = System.nanoTime()
        var lastPts = 0L
        while (running) {
            val idx = try { enc.dequeueOutputBuffer(info, 10_000L) } catch (_: Exception) { -1 }
            if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                synchronized(muxerLock) { if (videoTrack < 0) { videoTrack = muxer!!.addTrack(enc.outputFormat); startMuxerIfReady() } }
            } else if (idx >= 0) {
                val buf = enc.getOutputBuffer(idx)
                if (buf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && !isPaused) {
                    buf.position(info.offset); buf.limit(info.offset + info.size)
                    synchronized(muxerLock) {
                        if (muxerStarted) {
                            val pts = maxOf(lastPts + 1L, (System.nanoTime() - startNs) / 1000L)
                            lastPts = pts; info.presentationTimeUs = pts
                            try { muxer?.writeSampleData(videoTrack, buf, info) } catch (_: Exception) {}
                        }
                    }
                }
                try { enc.releaseOutputBuffer(idx, false) } catch (_: Exception) {}
            }
        }
    }

    private fun pumpAndDrainAudio() {
        val enc = audioEncoder ?: return
        val intRec = internalRec ?: return
        val pcmInt = ByteArray(2048)
        val pcmMic = ByteArray(2048)
        val info = MediaCodec.BufferInfo()
        var totalFrames = 0L
        var lastAudioPts = 0L
        while (running) {
            val read = intRec.read(pcmInt, 0, pcmInt.size)
            if (read > 0 && !isPaused) {
                if (micRec != null) {
                    val mRead = micRec!!.read(pcmMic, 0, read)
                    if (mRead > 0) {
                        val ib = ByteBuffer.wrap(pcmInt).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val mb = ByteBuffer.wrap(pcmMic).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        for (i in 0 until minOf(read, mRead) / 2) {
                            ib.put(i, (ib.get(i).toInt() + mb.get(i).toInt()).coerceIn(-32768, 32767).toShort())
                        }
                    }
                }
                var offset = 0
                while (offset < read && running) {
                    val inIdx = try { enc.dequeueInputBuffer(10_000L) } catch (_: Exception) { -1 }
                    if (inIdx < 0) break
                    val inBuf = enc.getInputBuffer(inIdx) ?: break
                    inBuf.clear()
                    val chunk = minOf(read - offset, inBuf.remaining())
                    inBuf.put(pcmInt, offset, chunk)
                    val ptsUs = totalFrames * 1_000_000L / sampleRate
                    totalFrames += (chunk / 4)
                    try { enc.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0) } catch (_: Exception) {}
                    offset += chunk
                }
            }
            var outIdx = try { enc.dequeueOutputBuffer(info, 0L) } catch (_: Exception) { -1 }
            while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    synchronized(muxerLock) { if (audioTrack < 0) { audioTrack = muxer!!.addTrack(enc.outputFormat); startMuxerIfReady() } }
                } else {
                    val outBuf = enc.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && !isPaused) {
                        outBuf.position(info.offset); outBuf.limit(info.offset + info.size)
                        val pts = maxOf(lastAudioPts + 1L, info.presentationTimeUs)
                        lastAudioPts = pts; info.presentationTimeUs = pts
                        synchronized(muxerLock) { if (muxerStarted) try { muxer?.writeSampleData(audioTrack, outBuf, info) } catch (_: Exception) {} }
                    }
                    try { enc.releaseOutputBuffer(outIdx, false) } catch (_: Exception) {}
                }
                outIdx = try { enc.dequeueOutputBuffer(info, 0L) } catch (_: Exception) { -1 }
            }
        }
    }

    fun stop() {
        running = false
        try { videoEncoder?.signalEndOfInputStream() } catch (_: Exception) {}
        try { videoThread?.join(1200L) } catch (_: Exception) {}
        try { audioThread?.join(1200L) } catch (_: Exception) {}
        try { internalRec?.stop(); internalRec?.release() } catch (_: Exception) {}
        try { micRec?.stop(); micRec?.release() } catch (_: Exception) {}
        try { virtualDisplay?.release() } catch (_: Exception) {}
        try { videoEncoder?.stop(); videoEncoder?.release() } catch (_: Exception) {}
        try { audioEncoder?.stop(); audioEncoder?.release() } catch (_: Exception) {}
        synchronized(muxerLock) {
            if (muxerStarted) try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }
}
