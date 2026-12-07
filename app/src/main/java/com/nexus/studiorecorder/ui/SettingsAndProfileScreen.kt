package com.nexus.studiorecorder.ui

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.studiorecorder.data.MediaUtils
import com.nexus.studiorecorder.data.RecorderConfig

@Composable
fun SettingsScreen(
    config: RecorderConfig, isAdFree: Boolean,
    onUpdateConfig: (RecorderConfig) -> Unit, onBack: () -> Unit,
    onBatteryOptimization: () -> Unit, onOpenAccount: () -> Unit, onSubscribe59: () -> Unit, onPickFolder: () -> Unit
) {
    val context = LocalContext.current
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    var batteryIgnored by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(context.packageName)) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var pickerTitle by remember { mutableStateOf<String?>(null) }
    var pickerOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var pickerOnSelect by remember { mutableStateOf<(String) -> Unit>({}) }
    fun openPicker(t: String, opts: List<String>, onSel: (String) -> Unit) {
        pickerTitle = t; pickerOptions = opts; pickerOnSelect = onSel
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(Modifier.size(38.dp).clip(CircleShape).background(NexusIconTintBg).border(1.5.dp, Color(0xFFC4B5FD), CircleShape).clickable { onOpenAccount() },
                contentAlignment = Alignment.Center) { Icon(Icons.Default.Person, "Account", tint = NexusPurple) }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) { NexusBrandLogo(compact = true) }

        Spacer(Modifier.height(8.dp))
        Text("VIDEO CONFIGURATION", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = NexusPurple, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Hd, "Resolution", "Up to real 2K & 4K", config.resolution) {
            openPicker("Resolution", listOf("Auto", "720p (HD)", "1080p (FHD)", "2K (1440p)", "4K (2160p)")) { onUpdateConfig(config.copy(resolution = it)) }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.HighQuality, "Video quality", "Auto to 32 Mbps", config.bitrateLabel) {
            openPicker("Video quality", MediaUtils.bitrateOptions) { onUpdateConfig(config.copy(bitrateLabel = it)) }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Speed, "Frame rate", "Auto, 30–185+ FPS", config.fps) {
            openPicker("Frame rate", MediaUtils.getFpsOptions(context)) { onUpdateConfig(config.copy(fps = it)) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingCompactCard(Modifier.weight(1f), Icons.Default.ScreenRotation, "Orientation", config.orientation) {
                openPicker("Orientation", listOf("Auto", "Portrait", "Landscape")) { onUpdateConfig(config.copy(orientation = it)) }
            }
            SettingCompactCard(Modifier.weight(1f), Icons.Default.Mic, "Audio source", config.audioSource) {
                openPicker("Audio source", listOf("Internal audio", "Microphone", "Internal + Mic", "Mute")) { onUpdateConfig(config.copy(audioSource = it)) }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("PRO CONTROLS & STABILITY", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = NexusPurple, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.SportsEsports, "Recording mode", "Gaming (No Lag) or Low Device", config.recordingMode) {
            openPicker("Recording mode", listOf("Default", "Gaming (No Lag)", "Low Device (Ultra Light)")) { val updated = when { it.startsWith("Gaming") -> config.copy(recordingMode = it, resolution = "1080p (FHD)", bitrateLabel = "16 Mbps", fps = "60 FPS", orientation = "Landscape"); it.startsWith("Low") -> config.copy(recordingMode = it, resolution = "720p (HD)", bitrateLabel = "4 Mbps", fps = "30 FPS"); else -> config.copy(recordingMode = it) }; onUpdateConfig(updated) }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Timer, "Countdown before start", "Prepare screen before recording", if (config.countdownSec == 0) "Off" else "${config.countdownSec}s") {
            openPicker("Countdown", listOf("Off", "3s", "5s", "10s")) {
                val sec = it.removeSuffix("s").toIntOrNull() ?: 0; onUpdateConfig(config.copy(countdownSec = sec))
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchCard(Icons.Default.VisibilityOff, "Hide bubble when recording", "Control via Notification bar", config.hideBubbleWhileRecording) {
            onUpdateConfig(config.copy(hideBubbleWhileRecording = it))
        }
        SettingSwitchCard(Icons.Default.Vibration, "Shake phone to stop", "Shake device while recording to save", config.shakeToStop) {
            onUpdateConfig(config.copy(shakeToStop = it))
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Adjust, "Floating bubble size", "Auto-snaps to screen edge", config.bubbleSize) {
            openPicker("Floating bubble size", listOf("Small", "Medium", "Large")) { onUpdateConfig(config.copy(bubbleSize = it)) }
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchCard(Icons.Default.BatteryChargingFull, "Avoid unexpected stop", "Turn off battery limit", batteryIgnored) {
            onBatteryOptimization(); batteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.TouchApp, "Show touches", "Open Developer Options -> Show taps", "System Setting") {
            try { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
            catch (_: Exception) { Toast.makeText(context, "Enable Developer Options in Phone Settings first", Toast.LENGTH_SHORT).show() }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Folder, "Output directory (Tap to pick folder)", null, config.outputDir) { onPickFolder() }

        Spacer(Modifier.height(18.dp))
        Text("APP & LEGAL", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = NexusPurple, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        SettingSwitchCard(Icons.Default.Widgets, "Floating controls", "Show bubble on recording", config.floatingControls) {
            onUpdateConfig(config.copy(floatingControls = it))
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Palette, "Theme", null, config.themeMode) { openPicker("Theme", listOf("Light", "Dark")) { onUpdateConfig(config.copy(themeMode = it)) } }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.Send, "Follow us on Telegram", "Updates, tips and support (@nexusNstudio)", "Join Channel") { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/nexusNstudio"))) }
        SettingRowCard(Icons.Default.Feedback, "Send Tester Feedback", "Report bugs or suggest features (v2.5)", "Send") {
            val mail = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:mukeshkumawat123456789asd1asd@gmail.com")).apply {
                putExtra(Intent.EXTRA_SUBJECT, "Nexus Studio Recorder v2.5 Feedback")
                putExtra(Intent.EXTRA_TEXT, "Device: ${android.os.Build.MODEL} (Android ${android.os.Build.VERSION.RELEASE})\n\nMy Feedback:\n")
            }
            try { context.startActivity(Intent.createChooser(mail, "Send Feedback")) }
            catch (_: Exception) { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/nexusNstudio"))) }
        }
        Spacer(Modifier.height(10.dp))
        SettingRowCard(Icons.Default.WorkspacePremium, "Remove Ads", if (isAdFree) "Ad-Free Pro Active" else "Only ₹59/mo • All tools Free", if (isAdFree) "Active" else "₹59/mo") { if (!isAdFree) onSubscribe59() }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingCompactCard(Modifier.weight(1f), Icons.Default.Info, "About App", "v2.5") { showAboutDialog = true }
            SettingCompactCard(Modifier.weight(1f), Icons.Default.PrivacyTip, "Privacy Policy", "Read") { showPrivacyDialog = true }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showFolderDialog) {
        var folder by remember { mutableStateOf(config.outputDir.substringAfterLast("/").trim()) }
        AlertDialog(onDismissRequest = { showFolderDialog = false }, title = { Text("Edit Output Folder", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder inside Movies/") }, singleLine = true) },
            confirmButton = { Button(onClick = { val c = folder.replace("/", "").trim().ifBlank { "Nexus" }; onUpdateConfig(config.copy(outputDir = "Internal Storage / Movies / $c")); showFolderDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showFolderDialog = false }) { Text("Cancel") } })
    }
    if (showAboutDialog) {
        AlertDialog(onDismissRequest = { showAboutDialog = false }, title = { Text("Nexus Studio Recorder v2.5", fontWeight = FontWeight.Bold) },
            text = { Text("Developed by Nexus Studio.\nHigh-performance Android screen recorder with 2K/4K support, Gaming Mode, Floating Controls & Video Trimmer.") },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("OK") } })
    }
    if (showPrivacyDialog) {
        AlertDialog(onDismissRequest = { showPrivacyDialog = false }, title = { Text("Privacy Policy", fontWeight = FontWeight.Bold) },
            text = { Text("All screen recordings, audio, and screenshots are saved locally on your device. Nexus Studio Recorder never uploads your videos to any server. Firebase Auth is used only for optional account sign-in, and Google AdMob serves ads to keep all tools free.") },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } })
    }
    pickerTitle?.let { title ->
        AlertDialog(onDismissRequest = { pickerTitle = null }, title = { Text(title, fontWeight = FontWeight.Bold) },
            text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                pickerOptions.forEach { opt -> TextButton(onClick = { pickerOnSelect(opt); pickerTitle = null }, modifier = Modifier.fillMaxWidth()) { Text(opt, modifier = Modifier.fillMaxWidth(), color = NexusPurple, fontSize = 15.sp) } }
            } }, confirmButton = { TextButton(onClick = { pickerTitle = null }) { Text("Cancel") } })
    }
}

@Composable
private fun SettingSwitchCard(icon: ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = NexusPurple) }
                Spacer(Modifier.width(12.dp))
                Column { Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text(sub, fontSize = 12.sp, color = NexusSubtext) }
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun SettingRowCard(icon: ImageVector, title: String, desc: String?, value: String?, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = NexusPurple) }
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
    Card(modifier = modifier.clickable { onClick() }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(NexusIconTintBg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = NexusPurple, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(10.dp))
            Column { Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp); Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NexusPurple) }
        }
    }
}
