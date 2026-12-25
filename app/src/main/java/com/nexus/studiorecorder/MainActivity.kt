package com.nexus.studiorecorder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.nexus.studiorecorder.ads.AdManager
import com.nexus.studiorecorder.ads.BillingHelper
import com.nexus.studiorecorder.data.*
import com.nexus.studiorecorder.security.AppIntegrityGuard
import com.nexus.studiorecorder.service.*
import com.nexus.studiorecorder.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    companion object {
        private const val WEB_CLIENT_ID = "319315920941-5grrhuite97sclqt0vkm57rm9nrn4p5e.apps.googleusercontent.com"
    }

    private lateinit var prefs: AppPrefs
    private lateinit var billing: BillingHelper
    private var currentTabState = mutableStateOf("home")
    private var userState = mutableStateOf(UserProfile())
    private var isAdFreeState = mutableStateOf(false)
    private var pendingScreenshotOnly = false
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) { try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}; prefs.setTreeUri(uri.toString()); val label = uri.lastPathSegment?.substringAfter(":")?.ifBlank { "Custom Folder" } ?: "Custom Folder"; val c = prefs.loadConfig().copy(outputDir = "Internal Storage / $label"); prefs.saveConfig(c); Toast.makeText(this, "Save folder set: $label", Toast.LENGTH_SHORT).show() } }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        launchScreenCapturePrompt()
    }

    private val projectionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            val action = if (pendingScreenshotOnly) ScreenRecordService.ACTION_SINGLE_SCREENSHOT else ScreenRecordService.ACTION_START
            val svc = Intent(this, ScreenRecordService::class.java).apply {
                this.action = action
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(ScreenRecordService.EXTRA_RESULT_DATA, res.data)
            }
            if (pendingScreenshotOnly) { moveTaskToBack(true); if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc) } else { val cd = prefs.loadConfig().countdownSec; if (cd > 0) { Toast.makeText(this, "Recording starts in ${cd}s...", Toast.LENGTH_SHORT).show(); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc) }, cd * 1000L) } else { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc) } }
            if (!pendingScreenshotOnly && prefs.loadConfig().floatingControls && Settings.canDrawOverlays(this) && !RecordingState.isOverlayRunning.value) {
                startService(Intent(this, FloatingOverlayService::class.java))
            }
        }
        pendingScreenshotOnly = false
    }

    private val overlayLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(this)) startService(Intent(this, FloatingOverlayService::class.java))
    }

    private val googleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        try {
            val acct = GoogleSignIn.getSignedInAccountFromIntent(res.data).getResult(ApiException::class.java)
            val cred = GoogleAuthProvider.getCredential(acct.idToken, null)
            FirebaseAuth.getInstance().signInWithCredential(cred).addOnCompleteListener { t ->
                if (t.isSuccessful) {
                    val u = t.result.user
                    userState.value = prefs.saveUser(u?.displayName ?: "Google User", u?.email ?: "", "Google")
                    Toast.makeText(this, "Signed in with Google!", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "Firebase error: ${t.exception?.message}", Toast.LENGTH_LONG).show()
            }
        } catch (e: ApiException) {
            val hint = if (e.statusCode == 10) "Google Sign-In needs Release SHA-1 APK (use Email login in Debug)" else "Sign-in code: ${e.statusCode}"
            Toast.makeText(this, hint, Toast.LENGTH_LONG).show()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AppIntegrityGuard.isAppGenuine(this)) {
            Toast.makeText(this, "Unauthorized modified app detected!", Toast.LENGTH_LONG).show()
            finish(); return
        }
        prefs = AppPrefs(this)
        userState.value = prefs.loadUser()
        isAdFreeState.value = prefs.isAdFree()
        AdManager.init(this)
        billing = BillingHelper(this) { isAdFreeState.value = it }
        billing.connect()
        handleIntent(intent)
        setContent { NexusAppRoot() }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIntent(intent) }; override fun onResume() { super.onResume(); if (::billing.isInitialized) billing.queryActiveSubs() }; override fun onDestroy() { if (::billing.isInitialized) billing.disconnect(); super.onDestroy() }

    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra("open_tab")?.let { currentTabState.value = it }
        if (intent?.getBooleanExtra("trigger_record", false) == true) requestProjection(false)
        if (intent?.getBooleanExtra("trigger_screenshot", false) == true) requestProjection(true)
    }

    private fun requestProjection(screenshotOnly: Boolean) {
        pendingScreenshotOnly = screenshotOnly
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.READ_MEDIA_VIDEO)
            } else add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) launchScreenCapturePrompt() else permLauncher.launch(needed.toTypedArray())
    }

    private fun launchScreenCapturePrompt() {
        val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(pm.createScreenCaptureIntent())
    }

    private fun toggleOverlay() {
        if (RecordingState.isOverlayRunning.value) stopService(Intent(this, FloatingOverlayService::class.java))
        else if (Settings.canDrawOverlays(this)) startService(Intent(this, FloatingOverlayService::class.java))
        else overlayLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun launchGoogleSignIn() {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestIdToken(WEB_CLIENT_ID).requestEmail().build()
        googleLauncher.launch(GoogleSignIn.getClient(this, gso).signInIntent)
    }

    private fun openBatteryOpt() {
        try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    @Composable
    private fun NexusAppRoot() {
        var config by remember { mutableStateOf(prefs.loadConfig()) }
        var currentTab by currentTabState
        var user by userState
        val isAdFree by isAdFreeState
        var recordings by remember { mutableStateOf<List<RecordingItem>>(emptyList()) }
        var storage by remember { mutableStateOf(StorageInfo(0f, 64f, 0f)) }
        var playingItem by remember { mutableStateOf<RecordingItem?>(null) }

        val isRec by RecordingState.isRecording.collectAsState()
        val isPaused by RecordingState.isPaused.collectAsState()
        val elapsed by RecordingState.elapsedSeconds.collectAsState()
        val isOverlay by RecordingState.isOverlayRunning.collectAsState()
        var prevRec by remember { mutableStateOf(false) }

        BackHandler(enabled = currentTab != "home") { currentTab = "home" }

        val recVer by RecordingState.recordingsVersion.collectAsState(); LaunchedEffect(isRec, currentTab, recVer) {
            if (prevRec && !isRec) AdManager.showInterstitialIfReady(this@MainActivity)
            prevRec = isRec
            recordings = withContext(Dispatchers.IO) { MediaUtils.listRecordings(this@MainActivity) }
            storage = withContext(Dispatchers.IO) { MediaUtils.getStorageInfo() }
        }

        NexusTheme(darkTheme = config.themeMode == "Dark") {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    Column {
                        AdManager.BannerBar(isAdFree = isAdFree || isRec)
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            listOf(
                                Triple("home", "Home", Icons.Default.Home),
                                Triple("recordings", "Videos", Icons.Default.Folder),
                                Triple("tools", "Tools", Icons.Default.Build),
                                Triple("settings", "Settings", Icons.Default.Settings)
                            ).forEach { (id, label, icon) ->
                                NavigationBarItem(
                                    selected = currentTab == id, onClick = { currentTab = id },
                                    icon = { Icon(icon, label) }, label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(selectedIconColor = NexusPurple, selectedTextColor = NexusPurple, indicatorColor = Color(0xFFEDE9FE))
                                )
                            }
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad)) {
                    val order = listOf("home", "recordings", "tools", "settings", "account"); AnimatedContent(targetState = currentTab, transitionSpec = { val d = if (order.indexOf(targetState) >= order.indexOf(initialState)) 1 else -1; (slideInHorizontally(tween(220)) { it * d } + fadeIn(tween(180))) togetherWith (slideOutHorizontally(tween(220)) { -it * d } + fadeOut(tween(140))) }, label = "slideTab") { tab -> when (tab) {
                        "home" -> HomeScreen(
                            isRecording = isRec, isPaused = isPaused, elapsedSeconds = elapsed,
                            isOverlayRunning = isOverlay, lowDeviceMode = config.recordingMode.startsWith("Low"),
                            storage = storage, recentRecordings = recordings,
                            onStartStopRecord = {
                                if (isRec) startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_STOP })
                                else requestProjection(false)
                            },
                            onPauseResume = {
                                val act = if (isPaused) ScreenRecordService.ACTION_RESUME else ScreenRecordService.ACTION_PAUSE
                                startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = act })
                            },
                            onScreenshot = {
                                if (isRec) startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_SCREENSHOT })
                                else requestProjection(true)
                            },
                            onToggleOverlay = { toggleOverlay() },
                            onOpenProfile = { currentTab = "account" },
                            onPlayRecording = { playingItem = it },
                            onSeeAllRecordings = { currentTab = "recordings" }
                        )
                        "recordings" -> RecordingsScreen(recordings = recordings, onRefresh = { recordings = MediaUtils.listRecordings(this@MainActivity) }, onPlay = { playingItem = it })
                        "tools" -> ToolsScreen(isOverlayRunning = isOverlay, config = config, storage = storage, onUpdateConfig = { config = it; prefs.saveConfig(it) }, onToggleOverlay = { toggleOverlay() },
                            onScreenshot = {
                                if (isRec) startService(Intent(this@MainActivity, ScreenRecordService::class.java).apply { action = ScreenRecordService.ACTION_SCREENSHOT })
                                else requestProjection(true)
                            },
                            onOpenRecordings = { currentTab = "recordings" }, onBatteryStability = { openBatteryOpt() })
                        "account" -> AccountTabScreen(prefs = prefs, user = user, isAdFree = isAdFree, onUserChanged = { user = it },
                            onGoogleSignInClick = { launchGoogleSignIn() }, onSubscribe59Click = { billing.launchSubscribe(this@MainActivity) },
                            onRestorePurchaseClick = { if (::billing.isInitialized) billing.queryActiveSubs(); Toast.makeText(this@MainActivity, "Checking purchases...", Toast.LENGTH_SHORT).show() })
                        "settings" -> SettingsScreen(config = config, isAdFree = isAdFree,
                            onUpdateConfig = { newCfg ->
                                val sizeChanged = newCfg.bubbleSize != config.bubbleSize
                                config = newCfg; prefs.saveConfig(newCfg)
                                if (sizeChanged && isOverlay) {
                                    stopService(Intent(this@MainActivity, FloatingOverlayService::class.java))
                                    startService(Intent(this@MainActivity, FloatingOverlayService::class.java))
                                }
                            },
                            onBack = { currentTab = "home" }, onBatteryOptimization = { openBatteryOpt() },
                            onOpenAccount = { currentTab = "account" }, onSubscribe59 = { billing.launchSubscribe(this@MainActivity) }, onPickFolder = { folderPicker.launch(null) }) }
                    }
                }
            }
            playingItem?.let { NexusVideoPlayerDialog(it) { playingItem = null } }
        }
    }
}
