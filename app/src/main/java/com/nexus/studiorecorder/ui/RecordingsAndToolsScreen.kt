package com.nexus.studiorecorder.ui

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

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Recordings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh", tint = NexusPurple) }
        }
        Spacer(Modifier.height(10.dp))

        if (recordings.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.VideoLibrary, null, tint = NexusPurpleLight, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No recordings found in Movies/Nexus", color = NexusSubtext)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(recordings, key = { it.id }) { item ->
                    var menuOpen by remember { mutableStateOf(false) }
                    RecordingRowCard(item = item, onPlay = { onPlay(item) }) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Menu", tint = NexusSubtext) }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Play") }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                                    onClick = { menuOpen = false; onPlay(item) })
                                DropdownMenuItem(text = { Text("Trim Video") }, leadingIcon = { Icon(Icons.Default.ContentCut, null) },
                                    onClick = { menuOpen = false; trimTarget = item })
                                DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                                    onClick = { menuOpen = false; renameTarget = item })
                                DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Default.Share, null) },
                                    onClick = { menuOpen = false; MediaUtils.shareRecording(context, item) })
                                DropdownMenuItem(text = { Text("Delete", color = Color(0xFFDC2626)) }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFDC2626)) },
                                    onClick = {
                                        menuOpen = false
                                        MediaUtils.deleteRecording(context, item)
                                        onRefresh()
                                    })
                            }
                        }
                    }
                }
            }
        }
    }
