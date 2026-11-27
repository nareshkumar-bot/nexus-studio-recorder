package com.nexus.studiorecorder.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.nexus.studiorecorder.data.MediaUtils
import com.nexus.studiorecorder.data.RecordingItem
import com.nexus.studiorecorder.data.StorageInfo
import com.nexus.studiorecorder.service.RecordingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    isRecording: Boolean,
    isPaused: Boolean,
    elapsedSeconds: Long,
    isOverlayRunning: Boolean,
    storage: StorageInfo,
    recentRecordings: List<RecordingItem>,
    onStartStopRecord: () -> Unit,
    onPauseResume: () -> Unit,
    onScreenshot: () -> Unit,
    onToggleOverlay: () -> Unit,
    onOpenProfile: () -> Unit,
    onPlayRecording: (RecordingItem) -> Unit,
    onSeeAllRecordings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Header: Nexus Logo + Profile Icon
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NexusBrandLogo()
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(NexusIconTintBg)
                    .border(1.5.dp, Color(0xFFC4B5FD), CircleShape)
                    .clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Person, "Profile", tint = NexusPurple)
            }
        }

        Spacer(Modifier.height(24.dp))

        // Hero Circular Record Button with soft lavender rings
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(214.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color(0xFFDDD6FE), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(182.dp)
                        .shadow(16.dp, CircleShape, ambientColor = NexusPurple, spotColor = NexusPurple)
                        .clip(CircleShape)
                        .background(NexusPurpleGradient)
                        .clickable { onStartStopRecord() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (isRecording) Color(0xFFEF4444) else NexusRedDot)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (isRecording) "STOP\nRECORDING" else "START\nRECORDING",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center,
                            letterSpacing = 1.sp
                        )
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

        Spacer(Modifier.height(22.dp))

        // Quick Cards: Screenshot + Storage Usage
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                modifier = Modifier.weight(1f).height(96.dp).clickable { onScreenshot() },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("Screenshot", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Box(
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(NexusIconTintBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CameraAlt, null, tint = NexusPurple, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Card(
                modifier = Modifier.weight(1.35f).height(96.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("Storage Usage", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    LinearProgressIndicator(
                        progress = { storage.usedFraction },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)),
                        color = NexusPurple,
                        trackColor = NexusIconTintBg
                    )
                    Text(
                        "${(storage.usedFraction * 100).toInt()}% used (${String.format("%.1f", storage.usedGb)} / ${String.format("%.0f", storage.totalGb)} GB)",
                        fontSize = 11.sp, color = NexusSubtext
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Timer Card + Floating Bubble Quick Toggle
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Schedule, null, tint = NexusPurple) }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        RecordingState.formatFullTimer(elapsedSeconds),
                        fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp
                    )
                }
                AssistChip(
                    onClick = onToggleOverlay,
                    label = { Text(if (isOverlayRunning) "Bubble On" else "Bubble", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Widgets, null, modifier = Modifier.size(16.dp), tint = NexusPurple) }
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Recent Recordings", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (recentRecordings.isNotEmpty()) {
                Text("See all", color = NexusPurple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onSeeAllRecordings() })
            }
        }
        Spacer(Modifier.height(10.dp))

        if (recentRecordings.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text("No recordings yet. Tap START RECORDING above!", modifier = Modifier.padding(20.dp), color = NexusSubtext, fontSize = 13.sp)
            }
        } else {
            recentRecordings.take(3).forEach { item ->
                RecordingRowCard(item = item, onPlay = { onPlayRecording(item) })
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun RecordingRowCard(item: RecordingItem, onPlay: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.uri) {
        thumb = withContext(Dispatchers.IO) { MediaUtils.getVideoThumbnail(context, item.uri) }
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onPlay() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(width = 76.dp, height = 52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E1B4B)),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(thumb!!.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Default.Videocam, null, tint = Color.White)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${RecordingState.formatDuration(item.durationMs / 1000)}  •  ${MediaUtils.formatFileSize(item.sizeBytes)}",
                    fontSize = 12.sp, color = NexusSubtext
                )
            }
            if (trailing != null) trailing() else {
                IconButton(onClick = onPlay) {
                    Icon(Icons.Default.PlayCircleFilled, "Play", tint = NexusPurple, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}
