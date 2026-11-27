package com.nexus.studiorecorder.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

object RecordingState {
    val isRecording = MutableStateFlow(false)
    val isPaused = MutableStateFlow(false)
    val elapsedSeconds = MutableStateFlow(0L)
    val isOverlayRunning = MutableStateFlow(false)
    val isBrushActive = MutableStateFlow(false)
    val statusMessage = MutableStateFlow("")
    val uiEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)

    fun formatDuration(seconds: Long): String {
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format("%02d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    fun formatFullTimer(seconds: Long): String {
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return String.format("%02d:%02d:%02d", hrs, mins, secs)
    }
}
