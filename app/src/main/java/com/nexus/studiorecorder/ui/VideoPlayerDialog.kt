package com.nexus.studiorecorder.ui

import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexus.studiorecorder.data.MediaUtils
import com.nexus.studiorecorder.data.RecordingItem
import com.nexus.studiorecorder.service.RecordingState
import kotlinx.coroutines.delay

@Composable
fun NexusVideoPlayerDialog(item: RecordingItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var posMs by remember { mutableStateOf(0) }
    var durMs by remember { mutableStateOf(item.durationMs.toInt().coerceAtLeast(1000)) }

    LaunchedEffect(videoViewRef) {
        while (true) {
            videoViewRef?.let { v ->
                if (v.duration > 0) durMs = v.duration
                posMs = v.currentPosition
                isPlaying = v.isPlaying
            }
            delay(300L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(item.uri)
                            setOnPreparedListener { mp -> durMs = mp.duration.coerceAtLeast(1000); start(); isPlaying = true }
                            setOnCompletionListener { isPlaying = false }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)
                )
                Spacer(Modifier.height(10.dp))
                Slider(
                    value = posMs.toFloat().coerceIn(0f, durMs.toFloat()),
                    onValueChange = { videoViewRef?.seekTo(it.toInt()); posMs = it.toInt() },
                    valueRange = 0f..durMs.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = NexusPurple, activeTrackColor = NexusPurple)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(RecordingState.formatDuration(posMs / 1000L), fontSize = 11.sp, color = NexusSubtext)
                    Text(RecordingState.formatDuration(durMs / 1000L), fontSize = 11.sp, color = NexusSubtext)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { videoViewRef?.let { it.seekTo((it.currentPosition - 5000).coerceAtLeast(0)) } }) {
                        Icon(Icons.Default.Replay5, "Back 5s", tint = NexusPurple)
                    }
                    IconButton(
                        onClick = { videoViewRef?.let { if (it.isPlaying) { it.pause(); isPlaying = false } else { it.start(); isPlaying = true } } },
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(NexusPurple)
                    ) { Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", tint = Color.White) }
                    IconButton(onClick = { videoViewRef?.let { it.seekTo((it.currentPosition + 5000).coerceAtMost(durMs)) } }) {
                        Icon(Icons.Default.Forward5, "Forward 5s", tint = NexusPurple)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { MediaUtils.shareRecording(context, item) }) { Text("Share", color = NexusPurple) } }
    )
}
