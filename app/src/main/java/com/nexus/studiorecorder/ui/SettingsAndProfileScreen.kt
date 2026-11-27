package com.nexus.studiorecorder.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.studiorecorder.data.RecorderConfig
import com.nexus.studiorecorder.data.UserProfile

@Composable
fun SettingsScreen(
    config: RecorderConfig,
    user: UserProfile,
    onUpdateConfig: (RecorderConfig) -> Unit,
    onBack: () -> Unit,
    onBatteryOptimization: () -> Unit,
    onOpenProfile: () -> Unit
) {
    var pickerTitle by remember { mutableStateOf<String?>(null) }
    var pickerOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var pickerOnSelect by remember { mutableStateOf<(String) -> Unit>({}) }

    fun openPicker(title: String, options: List<String>, onSelect: (String) -> Unit) {
        pickerTitle = title; pickerOptions = options; pickerOnSelect = onSelect
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(NexusIconTintBg)
                    .border(1.5.dp, Color(0xFFC4B5FD), CircleShape).clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Person, "Profile", tint = NexusPurple) }
        }

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            NexusBrandLogo(compact = true)
        }

        Spacer(Modifier.height(10.dp))
        Text("VIDEO CONFIGURATION", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = NexusPurple, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))

        SettingRowCard(Icons.Default.Hd, "Resolution", null, config.resolution) {
            openPicker("Resolution", listOf("720p (HD)", "1080p (FHD)", "1440p (QHD)", "Native")) {
                onUpdateConfig(config.copy(resolution = it))
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.HighQuality, "Video quality", "Higher quality means larger video file sizes", "${config.bitrateMbps} Mbps") {
            openPicker("Video quality", listOf("8 Mbps", "16 Mbps", "24 Mbps", "35 Mbps", "50 Mbps")) {
                onUpdateConfig(config.copy(bitrateMbps = it.substringBefore(" ").toIntOrNull() ?: 24))
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Speed, "Frame rate", "Higher frame rate makes videos smoother but uses more CPU", config.fps) {
            openPicker("Frame rate", listOf("30 FPS", "60 FPS", "90 FPS", "120 FPS", "Max Support")) {
                onUpdateConfig(config.copy(fps = it))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingCompactCard(Modifier.weight(1f), Icons.Default.ScreenRotation, "Orientation", config.orientation) {
                openPicker("Orientation", listOf("Auto", "Portrait", "Landscape")) {
                    onUpdateConfig(config.copy(orientation = it))
                }
            }
            SettingCompactCard(Modifier.weight(1f), Icons.Default.Mic, "Audio source", config.audioSource) {
                openPicker("Audio source", listOf("Internal audio", "Microphone", "Internal + Mic", "Mute")) {
                    onUpdateConfig(config.copy(audioSource = it))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("STABILITY OPTIONS", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = NexusPurple, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))

        SettingRowCard(Icons.Default.PauseCircle, "Recording mode", null, config.recordingMode) {
            openPicker("Recording mode", listOf("Default", "Performance")) {
                onUpdateConfig(config.copy(recordingMode = it))
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.BatteryChargingFull, "Avoid unexpected stop", "Strengthen recording stability by turning off system battery optimization for this app", null) {
            onBatteryOptimization()
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Folder, "Output directory", null, config.outputDir) {}

        Spacer(Modifier.height(20.dp))
        Text("APP & ACCOUNT", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = NexusPurple, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Widgets, null, tint = NexusPurple)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Floating controls", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Show bubble during recording", fontSize = 12.sp, color = NexusSubtext)
                    }
                }
                Switch(checked = config.floatingControls, onCheckedChange = { onUpdateConfig(config.copy(floatingControls = it)) })
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Palette, "Theme", null, config.themeMode) {
            openPicker("Theme", listOf("Light", "Dark")) { onUpdateConfig(config.copy(themeMode = it)) }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.AccountCircle, "Account (${user.name})", user.email.ifBlank { "Manage your profile" }, user.provider) {
            onOpenProfile()
        }
        Spacer(Modifier.height(20.dp))
    }

    pickerTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { pickerTitle = null },
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    pickerOptions.forEach { opt ->
                        TextButton(onClick = { pickerOnSelect(opt); pickerTitle = null }, modifier = Modifier.fillMaxWidth()) {
                            Text(opt, modifier = Modifier.fillMaxWidth(), color = NexusPurple, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickerTitle = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingRowCard(icon: ImageVector, title: String, desc: String?, value: String?, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = NexusPurple)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (desc != null) Text(desc, fontSize = 12.sp, color = NexusSubtext, lineHeight = 16.sp)
                if (value != null) Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = NexusPurple)
            }
        }
    }
}

@Composable
private fun SettingCompactCard(modifier: Modifier, icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = NexusPurple, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NexusPurple)
            }
        }
    }
}

@Composable
fun ProfileDialog(user: UserProfile, onSave: (String, String) -> Unit, onLogout: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(user.name) }
    var email by remember { mutableStateOf(user.email) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account & Profile", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                Text("Signed in via: ${user.provider}", fontSize = 12.sp, color = NexusSubtext)
            }
        },
        confirmButton = { Button(onClick = { onSave(name, email); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { onLogout(); onDismiss() }) { Text("Log Out", color = Color(0xFFDC2626)) } }
    )
}
