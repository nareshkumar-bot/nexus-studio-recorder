package com.nexus.studiorecorder.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.studiorecorder.data.*
import com.nexus.studiorecorder.service.RecordingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    isRecording: Boolean, isPaused: Boolean, elapsedSeconds: Long,
    isOverlayRunning: Boolean, lowDeviceMode: Boolean,
    storage: StorageInfo, recentRecordings: List<RecordingItem>,
    onStartStopRecord: () -> Unit, onPauseResume: () -> Unit,
    onScreenshot: () -> Unit, onToggleOverlay: () -> Unit,
    onOpenProfile: () -> Unit, onPlayRecording: (RecordingItem) -> Unit,
    onSeeAllRecordings: () -> Unit
) {
    val pressSource = remember { MutableInteractionSource() }
    val pressed by pressSource.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "btnScale"
    )
    val pulseScale = if (isRecording && !lowDeviceMode) {
        val inf = rememberInfiniteTransition(label = "pulse")
        inf.animateFloat(1f, 1.07f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "p").value
    } else 1f

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            NexusBrandLogo()
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(NexusIconTintBg)
                    .border(1.5.dp, Color(0xFFC4B5FD), CircleShape).clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Person, "Account", tint = NexusPurple) }
        }
        Spacer(Modifier.height(22.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier.size(214.dp).scale(pulseScale).clip(CircleShape)
                    .border(2.dp, if (isRecording) Color(0xFFFCA5A5) else Color(0xFFDDD6FE), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(182.dp).scale(btnScale)
                        .shadow(16.dp, CircleShape, ambientColor = NexusPurple, spotColor = NexusPurple)
                        .clip(CircleShape).background(if (isRecording) NexusStopGradient else NexusPurpleGradient)
                        .clickable(interactionSource = pressSource, indication = null) { onStartStopRecord() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isRecording) {
                            Icon(Icons.Default.Stop, "Stop", tint = Color.White, modifier = Modifier.size(34.dp))
                        } else {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(NexusRedDot))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (isRecording) "STOP\nRECORDING" else "START\nRECORDING",
                            color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                            lineHeight = 21.sp, textAlign = TextAlign.Center, letterSpacing = 1.sp
                        )
                        if (isRecording) {
                            Spacer(Modifier.height(4.dp))
                            Text(RecordingState.formatFullTimer(elapsedSeconds), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
        if (isRecording) {
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilledTonalButton(onClick = onPauseResume, shape = RoundedCornerShape(20.dp)) {
                    Icon(if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPaused) "Resume" else "Pause")
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                modifier = Modifier.weight(1f).height(94.dp).clickable { onScreenshot() },
                shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("Screenshot", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CameraAlt, null, tint = NexusPurple, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Card(
                modifier = Modifier.weight(1.35f).height(94.dp),
                shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("Storage Usage", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    LinearProgressIndicator(progress = { storage.usedFraction }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)), color = NexusPurple, trackColor = NexusIconTintBg)
                    Text("${(storage.usedFraction * 100).toInt()}% used (${String.format("%.1f", storage.usedGb)} / ${String.format("%.0f", storage.totalGb)} GB)", fontSize = 11.sp, color = NexusSubtext)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) { Icon(Icons.Default.Schedule, null, tint = NexusPurple) }
                    Spacer(Modifier.width(10.dp))
                    Text(RecordingState.formatFullTimer(elapsedSeconds), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp,
                        color = if (isRecording) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bubble", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NexusSubtext)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = isOverlayRunning, onCheckedChange = { onToggleOverlay() })
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Recent Recordings", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (recentRecordings.isNotEmpty()) Text("See all", color = NexusPurple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onSeeAllRecordings() })
        }
        Spacer(Modifier.height(10.dp))
        if (recentRecordings.isEmpty()) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text("No recordings yet. Tap START RECORDING above!", modifier = Modifier.padding(18.dp), color = NexusSubtext, fontSize = 13.sp)
            }
        } else {
            recentRecordings.take(3).forEach { item -> RecordingRowCard(item = item, onPlay = { onPlayRecording(item) }); Spacer(Modifier.height(10.dp)) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun RecordingRowCard(item: RecordingItem, onPlay: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.uri) { thumb = withContext(Dispatchers.IO) { MediaUtils.getVideoThumbnail(context, item.uri) } }
    Card(modifier = Modifier.fillMaxWidth().clickable { onPlay() }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp, 52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E1B4B)), contentAlignment = Alignment.Center) {
                if (thumb != null) Image(thumb!!.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Default.Videocam, null, tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text("${RecordingState.formatDuration(item.durationMs / 1000)}  •  ${MediaUtils.formatFileSize(item.sizeBytes)}", fontSize = 12.sp, color = NexusSubtext)
            }
            if (trailing != null) trailing() else IconButton(onClick = onPlay) { Icon(Icons.Default.PlayCircleFilled, "Play", tint = NexusPurple, modifier = Modifier.size(30.dp)) }
        }
    }
}
