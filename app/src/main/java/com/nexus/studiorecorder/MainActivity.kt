package com.nexus.studiorecorder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nexus.studiorecorder.data.AppPrefs
import com.nexus.studiorecorder.data.MediaUtils
import com.nexus.studiorecorder.data.RecordingItem
import com.nexus.studiorecorder.service.FloatingOverlayService
import com.nexus.studiorecorder.service.RecordingState
import com.nexus.studiorecorder.service.ScreenRecordService
import com.nexus.studiorecorder.ui.*

class MainActivity : ComponentActivity() {

    private lateinit var prefs: AppPrefs
    private var initialTabState = mutableStateOf("home")

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { launchProjectionPrompt() }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(this, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_START
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenRecordService.EXTRA_RESULT_DATA, result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            if (prefs.loadConfig().floatingControls && Settings.canDrawOverlays(this)) {
                startService(Intent(this, FloatingOverlayService::class.java))
            }
            Toast.makeText(this, "Recording started!", Toast.LENGTH_SHORT).show()
        }
    }

    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            startService(Intent(this, FloatingOverlayService::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = AppPrefs(this)
        handleIncomingIntent(intent)
        setContent { NexusAppRoot() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent?.getStringExtra("open_tab")?.let { initialTabState.value = it }
        if (intent?.getBooleanExtra("trigger_record", false) == true) requestAndStartRecording()
    }

    private fun requestAndStartRecording() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
            perms.add(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun launchProjectionPrompt() {
        val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(pm.createScreenCaptureIntent())
    }
    private fun toggleFloatingOverlay() {
        if (RecordingState.isOverlayRunning.value) {
            stopService(Intent(this, FloatingOverlayService::class.java))
        } else if (Settings.canDrawOverlays(this)) {
            startService(Intent(this, FloatingOverlayService::class.java))
        } else {
            val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            overlayPermLauncher.launch(i)
        }
    }

    private fun openBatteryOptimization() {
        try {
            val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            startActivity(i)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    @Composable
    private fun NexusAppRoot() {
        var user by remember { mutableStateOf(prefs.loadUser()) }
        var config by remember { mutableStateOf(prefs.loadConfig()) }
        var currentTab by initialTabState
        var recordings by remember { mutableStateOf(MediaUtils.listRecordings(this)) }
        var storage by remember { mutableStateOf(MediaUtils.getStorageInfo()) }
        var playingItem by remember { mutableStateOf<RecordingItem?>(null) }
        var showProfile by remember { mutableStateOf(false) }

        val isRecording by RecordingState.isRecording.collectAsState()
        val isPaused by RecordingState.isPaused.collectAsState()
        val elapsed by RecordingState.elapsedSeconds.collectAsState()
        val isOverlay by RecordingState.isOverlayRunning.collectAsState()

        LaunchedEffect(isRecording, currentTab) {
            recordings = MediaUtils.listRecordings(this@MainActivity)
            storage = MediaUtils.getStorageInfo()
        }

        NexusTheme(darkTheme = config.themeMode == "Dark") {
            if (!user.isLoggedIn) {
                AuthScreen(prefs = prefs, onAuthSuccess = { user = it })
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            val tabs = listOf(
                                Triple("home", "Home", Icons.Default.Home),
                                Triple("recordings", "Recordings", Icons.Default.Folder),
                                Triple("tools", "Tools", Icons.Default.Build),
                                Triple("settings", "Settings", Icons.Default.Settings)
                            )
                            tabs.forEach { (id, label, icon) ->
                                NavigationBarItem(
                                    selected = currentTab == id,
                                    onClick = { currentTab = id },
                                    icon = { Icon(icon, label) },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NexusPurple,
                                        selectedTextColor = NexusPurple,
                                        indicatorColor = Color(0xFFEDE9FE)
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.padding(padding)) {
                        when (currentTab) {
                            "home" -> HomeScreen(
                                isRecording = isRecording, isPaused = isPaused, elapsedSeconds = elapsed,
                                isOverlayRunning = isOverlay, storage = storage, recentRecordings = recordings,
                                onStartStopRecord = {
                                    if (isRecording) startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_STOP })
                                    else requestAndStartRecording()
                                },
                                onPauseResume = {
                                    val act = if (isPaused) ScreenRecordService.ACTION_RESUME else ScreenRecordService.ACTION_PAUSE
                                    startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = act })
                                },
                                onScreenshot = {
                                    startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_SCREENSHOT })
                                },
                                onToggleOverlay = { toggleFloatingOverlay() },
                                onOpenProfile = { showProfile = true },
                                onPlayRecording = { playingItem = it },
                                onSeeAllRecordings = { currentTab = "recordings" }
                            )
                            "recordings" -> RecordingsScreen(
                                recordings = recordings,
                                onRefresh = { recordings = MediaUtils.listRecordings(this@MainActivity) },
                                onPlay = { playingItem = it }
                            )
                            "tools" -> ToolsScreen(
                                isOverlayRunning = isOverlay, storage = storage,
                                onToggleOverlay = { toggleFloatingOverlay() },
                                onScreenshot = { startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_SCREENSHOT }) },
                                onOpenRecordings = { currentTab = "recordings" },
                                onBatteryStability = { openBatteryOptimization() }
                            )
                            "settings" -> SettingsScreen(
                                config = config, user = user,
                                onUpdateConfig = { config = it; prefs.saveConfig(it) },
                                onBack = { currentTab = "home" },
                                onBatteryOptimization = { openBatteryOptimization() },
                                onOpenProfile = { showProfile = true }
                            )
                        }
                    }
                }
                playingItem?.let { VideoPlayerDialog(it) { playingItem = null } }
                if (showProfile) {
                    ProfileDialog(
                        user = user,
                        onSave = { n, e -> user = prefs.updateProfile(n, e) },
                        onLogout = { prefs.logout(); user = prefs.loadUser() },
                        onDismiss = { showProfile = false }
                    )
                }
            }
        }
    }
}
