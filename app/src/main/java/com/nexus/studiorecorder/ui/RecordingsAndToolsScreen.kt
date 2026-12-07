package com.nexus.studiorecorder.ui
import com.nexus.studiorecorder.data.AppPrefs
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.nexus.studiorecorder.service.FacecamOverlayService
import com.nexus.studiorecorder.data.VideoCompressor
import androidx.core.content.ContextCompat
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.provider.Settings
import android.content.pm.PackageManager
import android.content.Intent
import android.Manifest

import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexus.studiorecorder.data.MediaUtils
import com.nexus.studiorecorder.data.RecordingItem
import com.nexus.studiorecorder.data.StorageInfo
import com.nexus.studiorecorder.service.RecordingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RecordingsScreen(
    recordings: List<RecordingItem>,
    onRefresh: () -> Unit,
    onPlay: (RecordingItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var renameTarget by remember { mutableStateOf<RecordingItem?>(null) }
    var trimTarget by remember { mutableStateOf<RecordingItem?>(null) }
    var compressTarget by remember { mutableStateOf<RecordingItem?>(null) }
    var compressing by remember { mutableStateOf(false) }
    val compScope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Recordings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh", tint = NexusPurple) }
        }
        Spacer(Modifier.height(10.dp))
        if (recordings.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No recordings found in Movies/Nexus", color = NexusSubtext)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(recordings, key = { it.id }) { item ->
                    var menuOpen by remember { mutableStateOf(false) }
                    RecordingRowCard(item = item, onPlay = { onPlay(item) }) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Menu", tint = NexusSubtext) }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Play") }, onClick = { menuOpen = false; onPlay(item) })
                                DropdownMenuItem(text = { Text("Trim Video") }, onClick = { menuOpen = false; trimTarget = item })
                                DropdownMenuItem(text = { Text("Compress Video") }, onClick = { menuOpen = false; compressTarget = item })
                                DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; renameTarget = item })
                                DropdownMenuItem(text = { Text("Share") }, onClick = { menuOpen = false; MediaUtils.shareRecording(context, item) })
                                DropdownMenuItem(text = { Text("Delete", color = Color(0xFFDC2626)) }, onClick = {
                                    menuOpen = false; MediaUtils.deleteRecording(context, item); onRefresh()
                                })
                            }
                        }
                    }
                }
            }
        }
    }
    renameTarget?.let { item ->
        var text by remember { mutableStateOf(item.name.removeSuffix(".mp4")) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Recording", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("File name") }) },
            confirmButton = {
                Button(onClick = {
                    if (text.isNotBlank()) { MediaUtils.renameRecording(context, item, text.trim()); onRefresh() }
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }
    compressTarget?.let { item ->
        var mbps by remember { mutableStateOf(3) }
        AlertDialog(
            onDismissRequest = { if (!compressing) compressTarget = null },
            title = { Text("Compress Video", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reduce file size of ${item.name}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2 to "Small", 4 to "Medium", 6 to "High").forEach { (rate, label) ->
                            FilterChip(selected = mbps == rate, onClick = { if (!compressing) mbps = rate }, label = { Text(label) })
                        }
                    }
                    if (compressing) Text("Compressing... please wait", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = !compressing, onClick = {
                    compressing = true
                    compScope.launch {
                        val ok = withContext(Dispatchers.IO) { VideoCompressor.compressVideo(context, item.uri, mbps) }
                        compressing = false; compressTarget = null; onRefresh()
                        Toast.makeText(context, if (ok) "Compressed video saved!" else "Compression failed", Toast.LENGTH_SHORT).show()
                    }
                }) { Text(if (compressing) "Working..." else "Compress") }
            },
            dismissButton = { TextButton(enabled = !compressing, onClick = { compressTarget = null }) { Text("Cancel") } }
        )
    }
    trimTarget?.let { item ->
        val totalSec = (item.durationMs / 1000L).coerceAtLeast(2L).toFloat()
        var startSec by remember { mutableStateOf(0f) }
        var endSec by remember { mutableStateOf(totalSec) }
        var trimming by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!trimming) trimTarget = null },
            title = { Text("Trim Video", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Start: ${RecordingState.formatDuration(startSec.toLong())}")
                    Slider(value = startSec, onValueChange = { startSec = it.coerceAtMost(endSec - 1f) }, valueRange = 0f..totalSec)
                    Text("End: ${RecordingState.formatDuration(endSec.toLong())}")
                    Slider(value = endSec, onValueChange = { endSec = it.coerceAtLeast(startSec + 1f) }, valueRange = 0f..totalSec)
                    if (trimming) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            },
            confirmButton = {
                Button(enabled = !trimming, onClick = {
                    trimming = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { MediaUtils.trimVideo(context, item.uri, (startSec * 1000).toLong(), (endSec * 1000).toLong()) }
                        trimming = false; trimTarget = null; onRefresh()
                        Toast.makeText(context, if (ok) "Trimmed video saved!" else "Trim failed", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save Trim") }
            },
            dismissButton = { TextButton(enabled = !trimming, onClick = { trimTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun VideoPlayerDialog(item: RecordingItem, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
        text = {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(item.uri)
                        val ctrl = MediaController(ctx); ctrl.setAnchorView(this); setMediaController(ctrl)
                        setOnPreparedListener { start() }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(14.dp))
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ToolsScreen(
    isOverlayRunning: Boolean, config: com.nexus.studiorecorder.data.RecorderConfig, storage: StorageInfo,
    onUpdateConfig: (com.nexus.studiorecorder.data.RecorderConfig) -> Unit,
    onToggleOverlay: () -> Unit, onScreenshot: () -> Unit,
    onOpenRecordings: () -> Unit, onBatteryStability: () -> Unit
) {
    val ctx = LocalContext.current
    val pm = ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
    var batOn by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(ctx.packageName)) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Studio Tools", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        ToolSwitchRow(Icons.Default.Widgets, "Floating Panel", "Show movable control bubble", isOverlayRunning) { onToggleOverlay() }
        val fCtx = androidx.compose.ui.platform.LocalContext.current
        val facecamOn by RecordingState.isFacecamRunning.collectAsState()
        val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && Settings.canDrawOverlays(fCtx)) {
                ContextCompat.startForegroundService(fCtx, Intent(fCtx, FacecamOverlayService::class.java).apply { action = FacecamOverlayService.ACTION_START })
            } else {
                Toast.makeText(fCtx, "Camera & Overlay permission required", Toast.LENGTH_SHORT).show()
            }
        }
        ToolSwitchRow(Icons.Default.Face, "Facecam Overlay", "Movable front-camera bubble", facecamOn) {
            if (facecamOn) {
                fCtx.startService(Intent(fCtx, FacecamOverlayService::class.java).apply { action = FacecamOverlayService.ACTION_STOP })
            } else if (!Settings.canDrawOverlays(fCtx)) {
                Toast.makeText(fCtx, "Enable Display over other apps first", Toast.LENGTH_SHORT).show()
                fCtx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${fCtx.packageName}")))
            } else if (ContextCompat.checkSelfPermission(fCtx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                camLauncher.launch(Manifest.permission.CAMERA)
            } else {
                ContextCompat.startForegroundService(fCtx, Intent(fCtx, FacecamOverlayService::class.java).apply { action = FacecamOverlayService.ACTION_START })
            }
        }
        var fcShape by remember { mutableStateOf(AppPrefs(fCtx).loadConfig().facecamShape) }
        var fcSize by remember { mutableStateOf(AppPrefs(fCtx).loadConfig().facecamSize) }
        fun updateFacecam(shape: String = fcShape, size: String = fcSize) {
            fcShape = shape; fcSize = size
            val ap = AppPrefs(fCtx)
            ap.saveConfig(ap.loadConfig().copy(facecamShape = shape, facecamSize = size))
            if (facecamOn) fCtx.startService(Intent(fCtx, FacecamOverlayService::class.java).apply { action = FacecamOverlayService.ACTION_UPDATE })
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Facecam Shape & Size", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Circle", "Rounded", "Square", "Portrait", "Landscape").forEach { sh ->
                        FilterChip(selected = fcShape == sh, onClick = { updateFacecam(shape = sh) }, label = { Text(sh) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Small", "Medium", "Large").forEach { sz ->
                        FilterChip(selected = fcSize == sz, onClick = { updateFacecam(size = sz) }, label = { Text(sz) })
                    }
                }
            }
        }
        ToolSwitchRow(Icons.Default.SportsEsports, "Gaming Mode (No Lag)", "Smooth 60 FPS hardware capture", config.recordingMode.startsWith("Gaming")) { on ->
            onUpdateConfig(if (on) config.copy(recordingMode = "Gaming (No Lag)", resolution = "1080p (FHD)", bitrateLabel = "16 Mbps", fps = "60 FPS", orientation = "Landscape") else config.copy(recordingMode = "Default"))
        }
        ToolSwitchRow(Icons.Default.Speed, "Low Device Mode", "720p 30FPS ultra-light recording", config.recordingMode.startsWith("Low")) { on ->
            onUpdateConfig(if (on) config.copy(recordingMode = "Low Device (Ultra Light)", resolution = "720p (HD)", bitrateLabel = "4 Mbps", fps = "30 FPS") else config.copy(recordingMode = "Default"))
        }
        ToolSwitchRow(Icons.Default.BatteryChargingFull, "Stability Boost", "Disable battery stop limit", batOn) {
            onBatteryStability(); batOn = pm.isIgnoringBatteryOptimizations(ctx.packageName)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolActionCard(Modifier.weight(1f), Icons.Default.CameraAlt, "Screenshot", "Tap to capture", onScreenshot)
            ToolActionCard(Modifier.weight(1f), Icons.Default.ContentCut, "Video Trimmer", "Cut & save MP4", onOpenRecordings)
        }
    }
}

@Composable
private fun ToolSwitchRow(icon: ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = NexusPurple) }
                Spacer(Modifier.width(12.dp))
                Column { Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text(sub, fontSize = 12.sp, color = NexusSubtext) }
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun ToolActionCard(modifier: Modifier, icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Card(modifier = modifier.height(106.dp).clickable { onClick() }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = NexusPurple) }
            Column { Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp); Text(sub, fontSize = 11.sp, color = NexusSubtext) }
        }
    }
}
