package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.configureAppCheck
import com.example.service.CallControlHelper
import com.example.service.CallNotificationHelper
import com.example.service.LiveCallState
import com.example.ui.components.BrandSplashOverlay
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AssistantHomeScreen
import com.example.ui.screens.BlockedDetailScreen
import com.example.ui.screens.BlockedNumbersScreen
import com.example.ui.screens.CallDebugLogScreen
import com.example.ui.screens.CallLogDetailSheet
import com.example.ui.screens.CloudRelayScreen
import com.example.ui.screens.ConnectedCallScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.IncomingCallScreen
import com.example.ui.screens.ScreeningConsoleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CallGuardTheme
import com.example.viewmodel.ActiveScreeningSession
import com.example.viewmodel.AppTab
import com.example.viewmodel.CallGuardViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: CallGuardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableLockScreenFlags()
        enableEdgeToEdge()
        CallNotificationHelper.ensureChannel(this)
        handleIncomingIntent(intent)

        setContent {
            CallGuardTheme {
                CallGuardAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions(this)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(CallNotificationHelper.EXTRA_OPEN_BLOCKED_TAB, false)) {
            viewModel.selectTab(AppTab.BLOCKED)
        }
        val incomingNumber = intent.getStringExtra(CallNotificationHelper.EXTRA_INCOMING_NUMBER)
        val autoStart = intent.getBooleanExtra(CallNotificationHelper.EXTRA_AUTO_START_SCREENING, false)
        val autoAnswered = intent.getBooleanExtra(CallNotificationHelper.EXTRA_AUTO_ANSWERED, false)
        if (!incomingNumber.isNullOrBlank() && autoStart) {
            intent.removeExtra(CallNotificationHelper.EXTRA_AUTO_START_SCREENING)
            viewModel.startScreeningSession(
                phoneNumber = incomingNumber,
                speakGreeting = true,
                autoAnsweredLiveCall = autoAnswered
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun enableLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }
}

@Composable
private fun CallGuardAppRoot(viewModel: CallGuardViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val blockedNumbers by viewModel.blockedNumbers.collectAsStateWithLifecycle()
    val recentCalls by viewModel.recentCalls.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedBlockedId by viewModel.selectedBlockedId.collectAsStateWithLifecycle()
    val selectedCallLog by viewModel.selectedCallLog.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val availableTtsLanguages by viewModel.availableTtsLanguages.collectAsStateWithLifecycle()
    val voiceFallbackNotice by viewModel.voiceFallbackNotice.collectAsStateWithLifecycle()
    val liveCall by viewModel.liveCall.collectAsStateWithLifecycle()
    val debugLogs by viewModel.debugLogs.collectAsStateWithLifecycle()
    val showDebugLogs by viewModel.showDebugLogs.collectAsStateWithLifecycle()
    val showCloudRelay by viewModel.showCloudRelay.collectAsStateWithLifecycle()
    val relayStatusMessage by viewModel.relayStatusMessage.collectAsStateWithLifecycle()
    val isTestingRelay by viewModel.isTestingRelay.collectAsStateWithLifecycle()
    val isSyncingRelay by viewModel.isSyncingRelay.collectAsStateWithLifecycle()
    val relayPendingCalls by viewModel.relayPendingCalls.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceErrorMessage.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val dialerRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshPermissions() }

    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by rememberSaveable { mutableStateOf(activeSession == null && liveCall == null) }

    LaunchedEffect(activeSession, liveCall) {
        if ((activeSession != null || liveCall != null) && showSplash) {
            showSplash = false
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Active Connected Call full-screen experience (AI screened)
    val currentSession = activeSession
    if (currentSession != null && currentSession.isConnected) {
        ConnectedCallScreen(
            session = currentSession,
            onToggleMute = viewModel::toggleMute,
            onToggleSpeaker = viewModel::toggleSpeaker,
            onEndCall = viewModel::endConnectedCall,
            onBlockAndHangUp = viewModel::declineAndBlockActiveCall
        )
        return
    }

    // Live Telecom Incoming Call UI (for saved contacts or manual answering)
    val currentLiveCall = liveCall
    if (currentSession == null && currentLiveCall != null) {
        if (currentLiveCall.isIncoming &&
            currentLiveCall.state == LiveCallState.RINGING &&
            !currentLiveCall.isAutoAnswered
        ) {
            IncomingCallScreen(
                call = currentLiveCall,
                onAnswer = viewModel::answerIncomingCall,
                onDecline = viewModel::declineIncomingCall,
                onScreenWithAi = viewModel::screenIncomingCallWithAi
            )
            return
        }
        if (currentLiveCall.isIncoming &&
            (currentLiveCall.state == LiveCallState.ACTIVE ||
                currentLiveCall.state == LiveCallState.HOLDING)
        ) {
            var elapsedSeconds by remember(currentLiveCall.connectedAtMs) { mutableStateOf(0) }
            LaunchedEffect(currentLiveCall.connectedAtMs, currentLiveCall.state) {
                val start = currentLiveCall.connectedAtMs
                if (start != null && currentLiveCall.state == LiveCallState.ACTIVE) {
                    while (true) {
                        elapsedSeconds = ((System.currentTimeMillis() - start) / 1000L).toInt().coerceAtLeast(0)
                        delay(1000L)
                    }
                } else {
                    elapsedSeconds = 0
                }
            }
            ConnectedCallScreen(
                session = ActiveScreeningSession(
                    phoneNumber = currentLiveCall.phoneNumber,
                    callerName = currentLiveCall.displayName,
                    reason = when (currentLiveCall.state) {
                        LiveCallState.HOLDING -> "On Hold"
                        else -> if (currentLiveCall.isSavedContact) "Saved contact call" else "Active phone call"
                    },
                    isConnected = true,
                    connectedSeconds = elapsedSeconds,
                    isMuted = currentLiveCall.isMuted,
                    isSpeakerOn = currentLiveCall.isSpeakerOn,
                    autoAnsweredLiveCall = currentLiveCall.isAutoAnswered
                ),
                onToggleMute = viewModel::toggleLiveCallMute,
                onToggleSpeaker = viewModel::toggleLiveCallSpeaker,
                onEndCall = viewModel::hangUpLiveCall,
                onBlockAndHangUp = {
                    viewModel.addManualBlock(
                        phoneNumber = currentLiveCall.phoneNumber,
                        callerName = currentLiveCall.displayName,
                        reason = "Blocked during live call"
                    )
                    viewModel.hangUpLiveCall()
                }
            )
            return
        }
    }

    // Active AI Screening Console full-screen experience (with Decision Popup Dialog inside)
    if (currentSession != null) {
        ScreeningConsoleScreen(
            session = currentSession,
            isSpeaking = isSpeaking,
            isListening = isListening,
            partialTranscript = partialTranscript,
            voiceError = voiceError,
            voiceFallbackNotice = voiceFallbackNotice,
            availableVoicePacks = availableTtsLanguages,
            presets = viewModel.quickScenarios,
            onSendMessage = viewModel::sendCallerMessage,
            onStartVoiceInput = viewModel::startCallerVoiceInput,
            onStopVoiceInput = viewModel::stopCallerVoiceInput,
            onStopSpeaking = viewModel::stopSpeaking,
            onSelectMicLanguage = viewModel::setSessionMicLanguage,
            onShowDecisionPopup = viewModel::triggerDecisionPopup,
            onConnect = viewModel::connectActiveCall,
            onDeclineAndBlock = viewModel::declineAndBlockActiveCall,
            onDismissPopup = viewModel::dismissPopupOnly,
            onReplayPopupVoice = viewModel::replayPopupVoice,
            onClose = viewModel::closeScreeningSession,
            onClearVoiceError = viewModel::clearVoiceError,
            onClearVoiceFallbackNotice = viewModel::clearVoiceFallbackNotice,
            onPermissionRefresh = { viewModel.refreshPermissions() }
        )
        return
    }

    // Blocked Number Detail View
    val selectedBlocked = remember(blockedNumbers, selectedBlockedId) {
        selectedBlockedId?.let { id -> blockedNumbers.firstOrNull { it.id == id } }
    }
    if (selectedBlocked != null) {
        BlockedDetailScreen(
            entry = selectedBlocked,
            isSpeaking = isSpeaking,
            onBack = viewModel::closeBlockedDetail,
            onSpeakSummary = viewModel::speakSummary,
            onStopSpeaking = viewModel::stopSpeaking,
            onUnblock = viewModel::unblockNumber
        )
        return
    }

    if (showDebugLogs) {
        CallDebugLogScreen(
            events = debugLogs,
            onBack = viewModel::closeDebugLogs,
            onClearLogs = viewModel::clearDebugLogs,
            onShowMessage = viewModel::showMessage
        )
        return
    }

    if (showCloudRelay) {
        CloudRelayScreen(
            settings = settings,
            statusMessage = relayStatusMessage,
            isTestingConnection = isTestingRelay,
            isSyncingCalls = isSyncingRelay,
            pendingCalls = relayPendingCalls,
            onBack = viewModel::closeCloudRelay,
            onSaveConfig = viewModel::saveCloudRelayConfig,
            onTestConnection = viewModel::testCloudRelayConnection,
            onSyncCalls = viewModel::syncCloudRelayCalls,
            onSendDecision = viewModel::sendCloudRelayDecision,
            onDialForwardingCode = viewModel::dialForwardingCode,
            onShowMessage = viewModel::showMessage
        )
        return
    }

    // Call Log Transcript Detail Sheet
    selectedCallLog?.let { log ->
        CallLogDetailSheet(
            log = log,
            onDismiss = viewModel::closeCallLogDetail,
            onSpeakSummary = viewModel::speakSummary,
            onBlockNumber = viewModel::blockFromCallLog,
            onDeleteLog = viewModel::deleteCallLog
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp || maxWidth > maxHeight

            Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        blockedCount = blockedNumbers.size
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        blockedCount = blockedNumbers.size
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier.widthIn(max = 720.dp)
                    when (selectedTab) {
                        AppTab.ASSISTANT -> AssistantHomeScreen(
                            settings = settings,
                            recentCalls = recentCalls,
                            blockedCount = blockedNumbers.size,
                            permissions = permissions,
                            presets = viewModel.quickScenarios,
                            onToggleActive = viewModel::toggleActive,
                            onStartScreening = { number ->
                                viewModel.startScreeningSession(number, speakGreeting = true)
                            },
                            onOpenCallLog = viewModel::openCallLogDetail,
                            onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                            onOpenBlocked = { viewModel.selectTab(AppTab.BLOCKED) },
                            onOpenAbout = { viewModel.selectTab(AppTab.ABOUT) },
                            modifier = contentModifier
                        )

                        AppTab.DIALER -> DialerScreen(
                            isDefaultDialer = permissions.hasDialerRole,
                            onPlaceCall = viewModel::placeOutgoingCall,
                            onRequestDefaultDialer = {
                                val intent = CallControlHelper.createRequestDialerRoleIntent(context)
                                    ?: CallControlHelper.createDefaultAppsSettingsIntent()
                                dialerRoleLauncher.launch(intent)
                            },
                            onOpenDefaultAppsSettings = {
                                dialerRoleLauncher.launch(CallControlHelper.createDefaultAppsSettingsIntent())
                            },
                            modifier = contentModifier
                        )

                        AppTab.BLOCKED -> BlockedNumbersScreen(
                            blockedList = blockedNumbers,
                            onSelectBlocked = viewModel::openBlockedDetail,
                            onAddManualBlock = viewModel::addManualBlock,
                            modifier = contentModifier
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            permissions = permissions,
                            availableVoicePacks = availableTtsLanguages,
                            onToggleActive = viewModel::toggleActive,
                            onUpdateOwnerName = viewModel::updateOwnerName,
                            onUpdateGreeting = viewModel::updateGreetingTemplate,
                            onUpdateCallbackReply = viewModel::updateCallbackReplyTemplate,
                            onUpdateAutoSpeak = viewModel::updateAutoSpeakPopup,
                            onUpdateVoiceSpeed = viewModel::updateVoiceSpeed,
                            onUpdateScreenUnknownOnly = viewModel::updateScreenUnknownOnly,
                            onUpdateAutoAnswerCalls = viewModel::updateAutoAnswerCalls,
                            onUpdateAutoListenAfterGreeting = viewModel::updateAutoListenAfterGreeting,
                            onUpdateOpeningGreetingLanguage = viewModel::updateOpeningGreetingLanguage,
                            onUpdateAssistantLanguage = viewModel::updateAssistantLanguage,
                            onUpdatePopupBriefLanguage = viewModel::updatePopupBriefLanguage,
                            onTestVoice = viewModel::testAssistantVoice,
                            onRefreshPermissions = { viewModel.refreshPermissions() },
                            onOpenAbout = { viewModel.selectTab(AppTab.ABOUT) },
                            debugLogCount = debugLogs.size,
                            onOpenDebugLogs = viewModel::openDebugLogs,
                            cloudRelayEnabled = settings.cloudRelayEnabled,
                            onOpenCloudRelay = viewModel::openCloudRelay,
                            modifier = contentModifier
                        )

                        AppTab.ABOUT -> AboutScreen(modifier = contentModifier)
                    }
                }
            }
        }
    }

        BrandSplashOverlay(
            visible = showSplash,
            onDismiss = { showSplash = false }
        )
    }
}

@Composable
private fun TabIcon(
    tab: AppTab,
    selected: Boolean,
    blockedCount: Int
) {
    val icon = when (tab) {
        AppTab.ASSISTANT -> if (selected) Icons.Rounded.Shield else Icons.Outlined.Shield
        AppTab.DIALER -> if (selected) Icons.Rounded.Dialpad else Icons.Outlined.Dialpad
        AppTab.BLOCKED -> if (selected) Icons.Rounded.Block else Icons.Outlined.Block
        AppTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
        AppTab.ABOUT -> if (selected) Icons.Rounded.Info else Icons.Outlined.Info
    }
    if (tab == AppTab.BLOCKED && blockedCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (blockedCount > 99) "99+" else blockedCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
