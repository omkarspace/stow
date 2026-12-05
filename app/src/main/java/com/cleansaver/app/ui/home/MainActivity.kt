package com.cleansaver.app.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.cleansaver.app.CleanSaverApplication
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.core.util.StowHaptics
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.ui.components.DisclaimerBottomSheet
import com.cleansaver.app.ui.components.DockedAudioMiniPlayer
import com.cleansaver.app.ui.components.StowActionButton
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowFloatingSnackbarHost
import com.cleansaver.app.ui.library.LibraryScreen
import com.cleansaver.app.ui.library.LibraryViewModel
import com.cleansaver.app.ui.queue.QueueScreen
import com.cleansaver.app.ui.settings.SettingsScreen
import com.cleansaver.app.ui.settings.SettingsViewModel
import com.cleansaver.app.ui.theme.CleanSaverTheme
import com.cleansaver.app.ui.theme.StowCharcoal
import com.cleansaver.app.ui.theme.StowGunmetal
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowVermilion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : FragmentActivity() {

    companion object {
        const val EXTRA_QUICK_PASTE = "extra_quick_paste"
        private const val STATE_LAST_AUTO_PASTED = "state_last_auto_pasted"
    }

    private var lastAutoPastedClip: String? = null
    private var pendingQuickPaste: Boolean = false
    private val clipboardSuggestionFlow = MutableStateFlow<String?>(null)
    private val vaultUnlockedFlow = MutableStateFlow(false)
    private val quickPasteSwitchEvent = MutableStateFlow(0)

    private val homeViewModel: HomeViewModel by viewModels {
        val app = application as CleanSaverApplication
        HomeViewModel.provideFactory(app.container)
    }

    private val libraryViewModel: LibraryViewModel by viewModels {
        val app = application as CleanSaverApplication
        LibraryViewModel.provideFactory(app.container)
    }

    private val settingsViewModel: SettingsViewModel by viewModels {
        val app = application as CleanSaverApplication
        SettingsViewModel.provideFactory(app.container)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lastAutoPastedClip = savedInstanceState?.getString(STATE_LAST_AUTO_PASTED)
        pendingQuickPaste = savedInstanceState == null && intent?.getBooleanExtra(EXTRA_QUICK_PASTE, false) == true

        val audioController = (application as CleanSaverApplication).container.audioPlayerController

        setContent {
            val settingsState by settingsViewModel.uiState.collectAsState()
            val clipboardSuggestion by clipboardSuggestionFlow.collectAsState()
            val audioState by audioController.state.collectAsState()
            val rootView = LocalView.current

            val queueSummary by remember {
                homeViewModel.queueTasks
                    .map { list ->
                        val active = list.filter {
                            it.status == QueueTaskStatus.DOWNLOADING || it.status == QueueTaskStatus.QUEUED
                        }
                        val avgPct = if (active.isEmpty()) 0f else {
                            (active.sumOf { it.percent }.toFloat() / (active.size * 100f)).coerceIn(0f, 1f)
                        }
                        val completedCount = list.count { it.status == QueueTaskStatus.COMPLETED }
                        Triple(active.size, avgPct, completedCount)
                    }
                    .distinctUntilChanged()
            }.collectAsState(initial = Triple(0, 0f, 0))

            val activeQueueCount = queueSummary.first
            val activeQueueProgress = queueSummary.second
            val completedCount = queueSummary.third

            var prevCompleted by remember { mutableIntStateOf(-1) }
            LaunchedEffect(completedCount) {
                if (prevCompleted >= 0 && completedCount > prevCompleted) {
                    StowHaptics.successPulse(rootView)
                }
                prevCompleted = completedCount
            }

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settingsState.themeMode) {
                "LIGHT" -> false
                "DARK" -> true
                else -> systemDark
            }

            LaunchedEffect(settingsState.vaultLockEnabled) {
                if (settingsState.vaultLockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(settingsState.isLoaded, settingsState.fairUseAccepted) {
                if (settingsState.isLoaded && settingsState.fairUseAccepted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            CleanSaverTheme(
                darkTheme = darkTheme,
                amoledDark = settingsState.amoledDark,
                dynamicColor = settingsState.dynamicColor
            ) {
                // Cleaner 3-Tab Architecture: 0 = STOW, 1 = QUEUE, 2 = VAULT; Settings opens via top-right gear!
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                var showSettings by rememberSaveable { mutableStateOf(false) }
                val vaultUnlocked by vaultUnlockedFlow.collectAsState()
                val quickPasteSeq by quickPasteSwitchEvent.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val isVaultLocked = settingsState.vaultLockEnabled && !vaultUnlocked

                LaunchedEffect(quickPasteSeq) {
                    if (quickPasteSeq > 0) {
                        showSettings = false
                        selectedTab = 0
                    }
                }

                // Re-inspect clipboard once DataStore settings finish loading on cold start
                LaunchedEffect(settingsState.isLoaded, settingsState.fairUseAccepted, settingsState.clipboardAutoDetect) {
                    if (settingsState.isLoaded && settingsState.fairUseAccepted && hasWindowFocus()) {
                        inspectClipboard(forceFromTile = pendingQuickPaste)
                        pendingQuickPaste = false
                    }
                }

                BackHandler(enabled = showSettings) {
                    showSettings = false
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                            ) {
                                // Spotify-style Docked Audio Mini-Player floats right above the 3-tab capsule!
                                AnimatedVisibility(
                                    visible = audioState.activeItem != null,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    DockedAudioMiniPlayer(
                                        state = audioState,
                                        onTogglePlayPause = { audioController.togglePlayPause() },
                                        onCycleSpeed = { audioController.cycleSpeed() },
                                        onDismiss = { audioController.stopAndDismiss() },
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }

                                StowFloatingBottomBar(
                                    selectedTab = selectedTab,
                                    activeQueueCount = activeQueueCount,
                                    activeQueueProgress = activeQueueProgress,
                                    onSelectTab = { selectedTab = it }
                                )
                            }
                        }
                    ) { innerPadding ->
                        val bottomInset = innerPadding.calculateBottomPadding()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding())
                        ) {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(140))
                                },
                                label = "tab_transition"
                            ) { tab ->
                                when (tab) {
                                    0 -> HomeScreen(
                                        viewModel = homeViewModel,
                                        libraryViewModel = libraryViewModel,
                                        snackbarHostState = snackbarHostState,
                                        clipboardSuggestion = clipboardSuggestion,
                                        onUseClipboardSuggestion = { url ->
                                            clipboardSuggestionFlow.value = null
                                            lastAutoPastedClip = url
                                            homeViewModel.onPaste(url)
                                        },
                                        onDismissClipboardSuggestion = {
                                            lastAutoPastedClip = clipboardSuggestion
                                            clipboardSuggestionFlow.value = null
                                        },
                                        onOpenQueue = { selectedTab = 1 },
                                        onOpenLibrary = { selectedTab = 2 },
                                        onOpenSettings = { showSettings = true },
                                        onUpdateYtDlp = {
                                            showSettings = true
                                            settingsViewModel.updateYtDlpEngine()
                                        },
                                        onPlayAudio = { item -> audioController.playItem(item) },
                                        hasMiniPlayer = audioState.activeItem != null,
                                        bottomBarPadding = bottomInset,
                                        isVaultLocked = isVaultLocked
                                    )
                                    1 -> QueueScreen(
                                        homeViewModel = homeViewModel,
                                        onOpenSettings = { showSettings = true },
                                        bottomBarPadding = bottomInset
                                    )
                                    2 -> {
                                        if (isVaultLocked) {
                                            VaultLockedView(
                                                onUnlockClick = {
                                                    authenticateVault { vaultUnlockedFlow.value = true }
                                                }
                                            )
                                        } else {
                                            LibraryScreen(
                                                viewModel = libraryViewModel,
                                                snackbarHostState = snackbarHostState,
                                                onRedownloadUrl = { sourceUrl ->
                                                    selectedTab = 0
                                                    homeViewModel.redownloadSourceUrl(sourceUrl)
                                                },
                                                onOpenSettings = { showSettings = true },
                                                onPlayAudio = { item -> audioController.playItem(item) },
                                                bottomBarPadding = bottomInset
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Clean Slide-In Settings Sheet Overlay triggered from top-right gear button
                    AnimatedVisibility(
                        visible = showSettings,
                        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(tween(180)),
                        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(tween(150))
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            SettingsScreen(
                                viewModel = settingsViewModel,
                                libraryViewModel = libraryViewModel,
                                snackbarHostState = snackbarHostState,
                                isVaultLocked = isVaultLocked,
                                onUnlockVault = { onUnlocked ->
                                    authenticateVault {
                                        vaultUnlockedFlow.value = true
                                        onUnlocked()
                                    }
                                },
                                onBack = { showSettings = false }
                            )
                        }
                    }

                    // Top-aligned global Snackbar host renders cleanly ABOVE both Home bottom dock and Settings overlay!
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 8.dp)
                    ) {
                        StowFloatingSnackbarHost(hostState = snackbarHostState)
                    }

                    if (settingsState.isLoaded && !settingsState.fairUseAccepted) {
                        DisclaimerBottomSheet(
                            onAccept = {
                                settingsViewModel.setFairUseAccepted(true)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        lastAutoPastedClip?.let { outState.putString(STATE_LAST_AUTO_PASTED, it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_QUICK_PASTE, false)) {
            pendingQuickPaste = true
            quickPasteSwitchEvent.value += 1
        }
    }

    override fun onStop() {
        super.onStop()
        vaultUnlockedFlow.value = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            inspectClipboard(forceFromTile = pendingQuickPaste)
            pendingQuickPaste = false
        }
    }

    private fun authenticateVault(onSuccess: () -> Unit) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val biometricManager = BiometricManager.from(this)
        when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> { /* proceed to prompt */ }
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                // Device genuinely has no biometric/PIN lock configured
                onSuccess()
                return
            }
            else -> {
                // Do not fail open on transient hardware/security errors
                return
            }
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Stow Vault")
            .setSubtitle("Verify your identity to access saved media")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun inspectClipboard(forceFromTile: Boolean) {
        val settings = settingsViewModel.uiState.value
        if (!forceFromTile && (!settings.isLoaded || !settings.fairUseAccepted || !settings.clipboardAutoDetect)) {
            return
        }
        val raw = AndroidIntentHelper.readClipboardText(this)
        if (raw.isBlank()) return
        val url = FormatUtils.extractUrls(raw).firstOrNull() ?: return

        val isKnownMediaLink = FormatUtils.isKnownMediaDomain(url)
        if (forceFromTile) {
            lastAutoPastedClip = url
            clipboardSuggestionFlow.value = null
            quickPasteSwitchEvent.value += 1
            homeViewModel.onPaste(url)
        } else if (isKnownMediaLink && url != lastAutoPastedClip) {
            clipboardSuggestionFlow.value = url
            if (!settings.incognitoMode) {
                homeViewModel.prefetchUrl(url)
            }
        }
    }
}

/**
 * Razor-clean 3-Tab Floating Pill Bottom Navigation (`STOW`, `QUEUE`, `VAULT`) with a
 * live circular progress ring around the Queue icon whenever downloads are active.
 */
@Composable
private fun StowFloatingBottomBar(
    selectedTab: Int,
    activeQueueCount: Int,
    activeQueueProgress: Float,
    onSelectTab: (Int) -> Unit
) {
    val view = LocalView.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = StowCharcoal,
            border = BorderStroke(1.dp, StowGunmetal),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StowNavItem(
                    label = "STOW",
                    icon = if (selectedTab == 0) Icons.Filled.Download else Icons.Outlined.Download,
                    selected = selectedTab == 0,
                    activeQueueCount = 0,
                    queueProgress = 0f,
                    onClick = {
                        StowHaptics.tick(view)
                        onSelectTab(0)
                    },
                    modifier = Modifier.weight(if (selectedTab == 0) 1.35f else 1f)
                )
                StowNavItem(
                    label = "QUEUE",
                    icon = if (selectedTab == 1) Icons.Filled.Queue else Icons.Outlined.Queue,
                    selected = selectedTab == 1,
                    activeQueueCount = activeQueueCount,
                    queueProgress = activeQueueProgress,
                    onClick = {
                        StowHaptics.tick(view)
                        onSelectTab(1)
                    },
                    modifier = Modifier.weight(if (selectedTab == 1) 1.35f else 1f)
                )
                StowNavItem(
                    label = "VAULT",
                    icon = if (selectedTab == 2) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary,
                    selected = selectedTab == 2,
                    activeQueueCount = 0,
                    queueProgress = 0f,
                    onClick = {
                        StowHaptics.tick(view)
                        onSelectTab(2)
                    },
                    modifier = Modifier.weight(if (selectedTab == 2) 1.35f else 1f)
                )
            }
        }
    }
}

@Composable
private fun StowNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    activeQueueCount: Int,
    queueProgress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) StowVermilion else Color.Transparent,
        animationSpec = tween(180),
        label = "nav_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) StowOnVermilion else StowInkMutedOnDark,
        animationSpec = tween(180),
        label = "nav_fg"
    )

    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (activeQueueCount > 0) {
                Box(
                    modifier = Modifier.size(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (queueProgress > 0.02f) {
                        CircularProgressIndicator(
                            progress = { queueProgress },
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = if (selected) StowOnVermilion else StowVermilion,
                            trackColor = if (selected) StowOnVermilion.copy(alpha = 0.28f) else StowGunmetal
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = if (selected) StowOnVermilion else StowVermilion
                        )
                    }
                    Text(
                        text = if (activeQueueCount > 9) "9+" else activeQueueCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) StowOnVermilion else StowInkOnDark
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun VaultLockedView(onUnlockClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        StowDarkBlock {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = StowVermilion,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = StowOnVermilion,
                        modifier = Modifier.padding(15.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Vault locked",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StowInkOnDark
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Authenticate with biometrics or device PIN to view your saved media.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )
                Spacer(modifier = Modifier.height(20.dp))
                StowActionButton(
                    text = "Unlock Vault",
                    onClick = onUnlockClick,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
