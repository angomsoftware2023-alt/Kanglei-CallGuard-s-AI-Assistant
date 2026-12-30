package com.example.viewmodel

import android.app.Application
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiCallAssistantRepository
import com.example.data.AppLanguage
import com.example.data.AssistantSettings
import com.example.data.BlockedNumberEntity
import com.example.data.CallDebugEvent
import com.example.data.CallDebugLogger
import com.example.data.CallGuardDatabase
import com.example.data.CallLogEntity
import com.example.data.CallOutcome
import com.example.data.CallRepository
import com.example.data.CallUrgency
import com.example.data.CloudCallRecord
import com.example.data.CloudRelayClient
import com.example.data.ForwardingCodeMode
import com.example.data.SettingsRepository
import com.example.data.TranscriptMessage
import com.example.data.normalizePhoneNumber
import com.example.service.ActiveCallManager
import com.example.service.CallControlHelper
import com.example.service.LiveCallState
import com.example.service.TelecomCallSnapshot
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    ASSISTANT("Assistant"),
    DIALER("Dialer"),
    BLOCKED("Blocked"),
    SETTINGS("Settings"),
    ABOUT("About")
}

data class ActiveScreeningSession(
    val phoneNumber: String,
    val transcript: List<TranscriptMessage> = emptyList(),
    val callerName: String = "Unknown Caller",
    val organization: String = "",
    val reason: String = "Gathering reason for calling...",
    val urgency: CallUrgency = CallUrgency.NORMAL,
    val spokenBrief: String = "",
    val summaryForLog: String = "",
    val recommendation: String = "ASK_USER",
    val detectedLanguageName: String = "Detecting...",
    val detectedLanguageCode: String = "",
    val micLanguage: AppLanguage = AppLanguage.AUTO,
    val briefLanguage: AppLanguage = AppLanguage.ENGLISH,
    val isThinking: Boolean = false,
    val errorMessage: String? = null,
    val showDecisionPopup: Boolean = false,
    val isConnected: Boolean = false,
    val connectedSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isClosingWithCallback: Boolean = false,
    val autoAnsweredLiveCall: Boolean = false,
    val callLogId: Long? = null
)

data class PermissionsSnapshot(
    val hasDialerRole: Boolean = false,
    val hasScreeningRole: Boolean = false,
    val hasReadPhoneStatePermission: Boolean = false,
    val hasAnswerCallsPermission: Boolean = false,
    val hasReadCallLogPermission: Boolean = false,
    val hasMicPermission: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasFullScreenIntentPermission: Boolean = true,
    val hasOverlayPermission: Boolean = false,
    val hasBatteryOptimizationExemption: Boolean = false
)

data class CallerScenarioPreset(
    val label: String,
    val phoneNumber: String,
    val sampleUtterance: String
)

class CallGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val database = CallGuardDatabase.getInstance(application)
    private val callRepository = CallRepository(database.blockedNumberDao(), database.callLogDao())
    private val settingsRepository = SettingsRepository(application)
    private val aiRepository = AiCallAssistantRepository()
    private val cloudRelayClient = CloudRelayClient()
    val voiceManager = VoiceAssistantManager.getInstance(application)

    val settings: StateFlow<AssistantSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AssistantSettings()
        )

    val blockedNumbers: StateFlow<List<BlockedNumberEntity>> = callRepository.blockedNumbers
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val recentCalls: StateFlow<List<CallLogEntity>> = callRepository.recentCalls
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val partialTranscript: StateFlow<String> = voiceManager.partialTranscript
    val availableTtsLanguages: StateFlow<Map<String, Boolean>> = voiceManager.availableTtsLanguages
    val voiceFallbackNotice: StateFlow<String?> = voiceManager.voiceFallbackNotice
    val liveCall: StateFlow<TelecomCallSnapshot?> = ActiveCallManager.liveCall
    val debugLogs: StateFlow<List<CallDebugEvent>> = CallDebugLogger.events

    private val _selectedTab = MutableStateFlow(AppTab.ASSISTANT)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _showDebugLogs = MutableStateFlow(false)
    val showDebugLogs: StateFlow<Boolean> = _showDebugLogs.asStateFlow()

    private val _showCloudRelay = MutableStateFlow(false)
    val showCloudRelay: StateFlow<Boolean> = _showCloudRelay.asStateFlow()

    private val _relayStatusMessage = MutableStateFlow<String?>(null)
    val relayStatusMessage: StateFlow<String?> = _relayStatusMessage.asStateFlow()

    private val _isTestingRelay = MutableStateFlow(false)
    val isTestingRelay: StateFlow<Boolean> = _isTestingRelay.asStateFlow()

    private val _isSyncingRelay = MutableStateFlow(false)
    val isSyncingRelay: StateFlow<Boolean> = _isSyncingRelay.asStateFlow()

    private val _relayPendingCalls = MutableStateFlow<List<CloudCallRecord>>(emptyList())
    val relayPendingCalls: StateFlow<List<CloudCallRecord>> = _relayPendingCalls.asStateFlow()

    private val _selectedBlockedId = MutableStateFlow<Long?>(null)
    val selectedBlockedId: StateFlow<Long?> = _selectedBlockedId.asStateFlow()

    private val _selectedCallLog = MutableStateFlow<CallLogEntity?>(null)
    val selectedCallLog: StateFlow<CallLogEntity?> = _selectedCallLog.asStateFlow()

    private val _activeSession = MutableStateFlow<ActiveScreeningSession?>(null)
    val activeSession: StateFlow<ActiveScreeningSession?> = _activeSession.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionsSnapshot())
    val permissions: StateFlow<PermissionsSnapshot> = _permissions.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _voiceErrorMessage = MutableStateFlow<String?>(null)
    val voiceErrorMessage: StateFlow<String?> = _voiceErrorMessage.asStateFlow()

    private var timerJob: Job? = null
    private var greetingLaunchJob: Job? = null

    val quickScenarios = listOf(
        CallerScenarioPreset(
            label = "Manipuri Call",
            phoneNumber = "+91 98620 44120",
            sampleUtterance = "Khurumjari, ei Dr. Tomba ni, RIMS hospital dagi kouri. Report ki matangda urgent wari saba pammi."
        ),
        CallerScenarioPreset(
            label = "Hindi Urgent",
            phoneNumber = "+91 98110 55231",
            sampleUtterance = "नमस्ते, मैं सिटी क्लिनिक से डॉ. शर्मा बोल रहा हूँ। आज की लैब रिपोर्ट के बारे में बहुत ज़रूरी बात करनी है।"
        ),
        CallerScenarioPreset(
            label = "Urgent Doctor",
            phoneNumber = "+1 (555) 239-8841",
            sampleUtterance = "Hi, this is Dr. Maya Patel calling from City Health Clinic. It is urgent—I need to speak with them about today's lab test results."
        ),
        CallerScenarioPreset(
            label = "Delivery Driver",
            phoneNumber = "+1 (555) 402-1190",
            sampleUtterance = "Hey, I'm Carlos the courier outside with a package that needs a signature right now."
        ),
        CallerScenarioPreset(
            label = "Spam Sales",
            phoneNumber = "+1 (800) 555-0194",
            sampleUtterance = "Congratulations! Your home qualifies for zero-down solar panels and a free warranty extension if you confirm today."
        )
    )

    init {
        CallDebugLogger.init(application)
        refreshPermissions(application)
        viewModelScope.launch {
            settings.collect { current ->
                voiceManager.setSpeechRate(current.voiceSpeed)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        _showDebugLogs.value = false
        _showCloudRelay.value = false
        if (tab != AppTab.BLOCKED) {
            _selectedBlockedId.value = null
        }
    }

    fun openDebugLogs() {
        _showCloudRelay.value = false
        _showDebugLogs.value = true
    }

    fun closeDebugLogs() {
        _showDebugLogs.value = false
    }

    fun openCloudRelay() {
        _showDebugLogs.value = false
        _showCloudRelay.value = true
    }

    fun closeCloudRelay() {
        _showCloudRelay.value = false
    }

    fun saveCloudRelayConfig(
        enabled: Boolean,
        baseUrl: String,
        forwardingNumber: String,
        authToken: String
    ) {
        val trimmedUrl = baseUrl.trim()
        if (trimmedUrl.isNotEmpty()) {
            val validation = CloudRelayClient.normalizeAndValidateBaseUrl(trimmedUrl)
            if (validation.isFailure) {
                val msg = validation.exceptionOrNull()?.message ?: "Invalid relay URL."
                _relayStatusMessage.value = msg
                _snackbarMessage.value = msg
                return
            }
        }
        viewModelScope.launch {
            settingsRepository.setCloudRelayConfig(
                enabled = enabled,
                baseUrl = trimmedUrl,
                forwardingNumber = forwardingNumber,
                authToken = authToken
            )
            _relayStatusMessage.value = "Relay settings saved."
            _snackbarMessage.value = "Cloud Voice Relay settings saved."
        }
    }

    fun testCloudRelayConnection(baseUrl: String, authToken: String) {
        if (_isTestingRelay.value) return
        _isTestingRelay.value = true
        _relayStatusMessage.value = "Checking relay /health..."
        viewModelScope.launch {
            try {
                val result = cloudRelayClient.testHealth(baseUrl, authToken)
                _relayStatusMessage.value = result.message
                if (result.ok) {
                    CallDebugLogger.info(getApplication(), TAG, "CloudRelay /health OK (${result.latencyMs}ms)")
                } else {
                    CallDebugLogger.warn(getApplication(), TAG, "CloudRelay /health failed: ${result.message}")
                }
            } finally {
                _isTestingRelay.value = false
            }
        }
    }

    fun syncCloudRelayCalls() {
        if (_isSyncingRelay.value) return
        _isSyncingRelay.value = true
        _relayStatusMessage.value = "Syncing calls from relay..."
        viewModelScope.launch {
            try {
                val current = settingsRepository.getCurrent()
                val fetched = cloudRelayClient.fetchCalls(
                    baseUrl = current.cloudRelayBaseUrl,
                    authToken = current.cloudRelayAuthToken
                )
                val records = fetched.getOrElse { err ->
                    val msg = "Sync failed: ${err.message ?: err.javaClass.simpleName}"
                    _relayStatusMessage.value = msg
                    CallDebugLogger.warn(getApplication(), TAG, "CloudRelay $msg")
                    return@launch
                }

                val alreadySynced = current.cloudRelaySyncedIdsCsv
                    .split(',')
                    .filter { it.isNotBlank() }
                    .toSet()

                val newRecords = records.filter { it.callSid !in alreadySynced && !it.awaitingDecision }
                val newIds = mutableSetOf<String>()

                newRecords.forEach { record ->
                    callRepository.logCall(
                        phoneNumber = record.phoneNumber,
                        callerName = record.callerName,
                        organization = record.organization,
                        reason = record.reason,
                        urgency = record.urgency,
                        outcome = record.outcome,
                        aiSummary = record.aiSummary,
                        transcript = record.transcript,
                        durationSeconds = record.durationSeconds
                    )
                    if (record.outcome == CallOutcome.BLOCKED) {
                        callRepository.blockNumber(
                            phoneNumber = record.phoneNumber,
                            callerName = record.callerName,
                            organization = record.organization,
                            reason = record.reason,
                            urgency = record.urgency,
                            aiSummary = record.aiSummary.ifBlank { "Blocked via Cloud Voice Relay." },
                            transcript = record.transcript,
                            source = "CLOUD_RELAY"
                        )
                    }
                    newIds += record.callSid
                }

                _relayPendingCalls.value = records.filter { it.awaitingDecision }
                settingsRepository.recordCloudRelaySync(
                    syncedAtMs = System.currentTimeMillis(),
                    newlySyncedIds = newIds
                )
                val pendingCount = _relayPendingCalls.value.size
                val msg = "Synced ${newRecords.size} new call(s). $pendingCount awaiting decision."
                _relayStatusMessage.value = msg
                _snackbarMessage.value = msg
                CallDebugLogger.info(getApplication(), TAG, "CloudRelay $msg (total fetched=${records.size})")
            } finally {
                _isSyncingRelay.value = false
            }
        }
    }

    fun sendCloudRelayDecision(callSid: String, decision: String) {
        viewModelScope.launch {
            val current = settingsRepository.getCurrent()
            val result = cloudRelayClient.sendDecision(
                baseUrl = current.cloudRelayBaseUrl,
                authToken = current.cloudRelayAuthToken,
                callSid = callSid,
                decision = decision
            )
            result.onSuccess { msg ->
                val decided = _relayPendingCalls.value.firstOrNull { it.callSid == callSid }
                _relayPendingCalls.update { list -> list.filterNot { it.callSid == callSid } }
                if (decided != null) {
                    val outcome = if (decision.equals("BLOCK", ignoreCase = true)) {
                        CallOutcome.BLOCKED
                    } else {
                        CallOutcome.CONNECTED
                    }
                    callRepository.logCall(
                        phoneNumber = decided.phoneNumber,
                        callerName = decided.callerName,
                        organization = decided.organization,
                        reason = decided.reason,
                        urgency = decided.urgency,
                        outcome = outcome,
                        aiSummary = decided.aiSummary,
                        transcript = decided.transcript,
                        durationSeconds = decided.durationSeconds
                    )
                    if (outcome == CallOutcome.BLOCKED) {
                        callRepository.blockNumber(
                            phoneNumber = decided.phoneNumber,
                            callerName = decided.callerName,
                            organization = decided.organization,
                            reason = decided.reason,
                            urgency = decided.urgency,
                            aiSummary = decided.aiSummary.ifBlank { "Declined via Cloud Voice Relay." },
                            transcript = decided.transcript,
                            source = "CLOUD_RELAY"
                        )
                    }
                    settingsRepository.recordCloudRelaySync(System.currentTimeMillis(), setOf(callSid))
                }
                _relayStatusMessage.value = msg
                _snackbarMessage.value = msg
                CallDebugLogger.info(getApplication(), TAG, "CloudRelay decision $decision sent for $callSid")
            }.onFailure { err ->
                val msg = "Decision failed: ${err.message ?: err.javaClass.simpleName}"
                _relayStatusMessage.value = msg
                _snackbarMessage.value = msg
                CallDebugLogger.warn(getApplication(), TAG, "CloudRelay $msg")
            }
        }
    }

    fun dialForwardingCode(forwardingNumber: String, mode: ForwardingCodeMode) {
        val launched = CloudRelayClient.openCarrierForwardingDialer(
            context = getApplication(),
            forwardingNumber = forwardingNumber,
            mode = mode
        )
        if (!launched) {
            val msg = if (mode != ForwardingCodeMode.DISABLE_ALL && forwardingNumber.none { it.isDigit() }) {
                "Enter your Twilio or SIP forwarding number first."
            } else {
                "Unable to open Android's built-in Phone app for forwarding code."
            }
            _relayStatusMessage.value = msg
            _snackbarMessage.value = msg
        }
    }

    fun clearDebugLogs() {
        CallDebugLogger.clear(getApplication())
        _snackbarMessage.value = "Call debug logs cleared."
    }

    fun placeOutgoingCall(number: String) {
        val ok = CallControlHelper.placeOutgoingCall(getApplication(), number)
        if (!ok) {
            _snackbarMessage.value = "Unable to open Android's built-in Phone app."
        }
    }

    fun answerIncomingCall() {
        ActiveCallManager.answerCurrentCall(getApplication(), reason = "incoming_ui")
    }

    fun declineIncomingCall() {
        ActiveCallManager.rejectOrDisconnect(getApplication(), reason = "incoming_ui")
    }

    fun screenIncomingCallWithAi() {
        val call = ActiveCallManager.liveCall.value ?: return
        val answered = ActiveCallManager.answerCurrentCall(getApplication(), reason = "manual_screen_with_ai")
        if (answered) {
            ActiveCallManager.markAutoAnswered()
            ActiveCallManager.setSpeaker(getApplication(), true)
            startScreeningSession(
                phoneNumber = call.phoneNumber,
                speakGreeting = true,
                autoAnsweredLiveCall = true
            )
        }
    }

    fun toggleLiveCallMute() {
        val current = ActiveCallManager.liveCall.value ?: return
        ActiveCallManager.setMuted(getApplication(), !current.isMuted)
    }

    fun toggleLiveCallSpeaker() {
        val current = ActiveCallManager.liveCall.value ?: return
        ActiveCallManager.setSpeaker(getApplication(), !current.isSpeakerOn)
    }

    fun hangUpLiveCall() {
        ActiveCallManager.rejectOrDisconnect(getApplication(), reason = "ongoing_ui")
    }

    fun openBlockedDetail(id: Long) {
        _selectedBlockedId.value = id
    }

    fun closeBlockedDetail() {
        _selectedBlockedId.value = null
    }

    fun openCallLogDetail(log: CallLogEntity) {
        _selectedCallLog.value = log
    }

    fun closeCallLogDetail() {
        _selectedCallLog.value = null
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearVoiceError() {
        _voiceErrorMessage.value = null
    }

    fun clearVoiceFallbackNotice() {
        voiceManager.clearVoiceFallbackNotice()
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun refreshPermissions(context: Context = getApplication()) {
        _permissions.value = PermissionsSnapshot(
            hasDialerRole = CallControlHelper.isDefaultDialer(context),
            hasScreeningRole = CallControlHelper.isCallScreeningRoleHeld(context),
            hasReadPhoneStatePermission = CallControlHelper.hasReadPhoneStatePermission(context),
            hasAnswerCallsPermission = CallControlHelper.hasAnswerCallsPermission(context),
            hasReadCallLogPermission = CallControlHelper.hasReadCallLogPermission(context),
            hasMicPermission = CallControlHelper.hasMicPermission(context),
            hasNotificationPermission = CallControlHelper.hasNotificationPermission(context),
            hasContactsPermission = CallControlHelper.hasContactsPermission(context),
            hasFullScreenIntentPermission = CallControlHelper.canUseFullScreenIntent(context),
            hasOverlayPermission = CallControlHelper.canDrawOverlays(context),
            hasBatteryOptimizationExemption = CallControlHelper.isIgnoringBatteryOptimizations(context)
        )
        voiceManager.refreshVoicePackAvailability()
    }

    fun toggleActive(active: Boolean) {
        viewModelScope.launch {
            settingsRepository.setActive(active)
            _snackbarMessage.value = if (active) {
                "Kanglei CallGuard is now Active and screening unlisted calls."
            } else {
                "Kanglei CallGuard is now Inactive. Incoming calls pass through normally."
            }
        }
    }

    fun updateOwnerName(name: String) {
        viewModelScope.launch { settingsRepository.setOwnerName(name) }
    }

    fun updateGreetingTemplate(template: String) {
        viewModelScope.launch { settingsRepository.setGreetingTemplate(template) }
    }

    fun updateCallbackReplyTemplate(template: String) {
        viewModelScope.launch { settingsRepository.setCallbackReplyTemplate(template) }
    }

    fun updateAutoSpeakPopup(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSpeakPopup(enabled) }
    }

    fun updateVoiceSpeed(speed: Float) {
        voiceManager.setSpeechRate(speed)
        viewModelScope.launch { settingsRepository.setVoiceSpeed(speed) }
    }

    fun updateScreenUnknownOnly(unknownOnly: Boolean) {
        viewModelScope.launch { settingsRepository.setScreenUnknownOnly(unknownOnly) }
    }

    fun updateAutoAnswerCalls(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoAnswerCalls(enabled)
            _snackbarMessage.value = if (enabled) {
                "Auto-answer enabled. Unlisted calls will be picked up automatically when permitted."
            } else {
                "Auto-answer turned off. Incoming calls will show a screening alert instead."
            }
        }
    }

    fun updateAutoListenAfterGreeting(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoListenAfterGreeting(enabled) }
    }

    fun updateOpeningGreetingLanguage(language: AppLanguage) {
        val valid = if (language == AppLanguage.AUTO) AppLanguage.MANIPURI else language
        viewModelScope.launch {
            settingsRepository.setOpeningGreetingLanguage(valid)
            voiceManager.applyLanguageLocale(valid.bcp47Tag)
            _snackbarMessage.value = "Opening greeting language set to ${valid.displayName}."
        }
    }

    fun updateAssistantLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setAssistantLanguage(language)
            if (language != AppLanguage.AUTO) {
                voiceManager.applyLanguageLocale(language.bcp47Tag)
            } else {
                voiceManager.clearVoiceFallbackNotice()
            }
            _snackbarMessage.value = if (language == AppLanguage.AUTO) {
                "Caller language set to Auto-Detect."
            } else {
                "Assistant language set to ${language.displayName}."
            }
        }
    }

    fun updatePopupBriefLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setPopupBriefLanguage(language)
            voiceManager.applyLanguageLocale(language.bcp47Tag)
            _snackbarMessage.value = "Voice brief popup set to ${language.displayName}."
        }
    }

    fun setSessionMicLanguage(language: AppLanguage) {
        _activeSession.update { it?.copy(micLanguage = language) }
    }

    fun testAssistantVoice() {
        val current = settings.value
        voiceManager.speak(
            text = current.formattedGreeting(),
            languageTag = current.openingGreetingLanguage.bcp47Tag
        )
    }

    fun speakSummary(text: String) {
        val briefTag = settings.value.popupBriefLanguage.bcp47Tag
        voiceManager.speak(text = text, languageTag = briefTag)
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun startScreeningSession(
        phoneNumber: String,
        speakGreeting: Boolean = true,
        autoAnsweredLiveCall: Boolean = false
    ) {
        val cleaned = phoneNumber.trim().ifEmpty { "+1 (555) 018-4920" }
        val existing = _activeSession.value
        if (autoAnsweredLiveCall &&
            existing != null &&
            existing.autoAnsweredLiveCall &&
            !existing.isConnected &&
            !existing.isClosingWithCallback &&
            normalizePhoneNumber(existing.phoneNumber) == normalizePhoneNumber(cleaned)
        ) {
            CallDebugLogger.info(
                getApplication(),
                TAG,
                "Ignoring duplicate auto-answer startScreeningSession for ${CallDebugLogger.maskNumberLast4(cleaned)}"
            )
            return
        }

        timerJob?.cancel()
        greetingLaunchJob?.cancel()
        voiceManager.clearVoiceFallbackNotice()
        _voiceErrorMessage.value = null

        val serviceAlreadyGreeted = autoAnsweredLiveCall &&
            ActiveCallManager.hasServiceStartedGreetingFor(cleaned)

        val cachedSettings = settings.value
        val openingLang = if (serviceAlreadyGreeted) {
            AppLanguage.fromBcp47(ActiveCallManager.activeGreetingLangTag).let {
                if (it == AppLanguage.AUTO) cachedSettings.openingGreetingLanguage else it
            }
        } else {
            cachedSettings.openingGreetingLanguage
        }
        val greeting = if (serviceAlreadyGreeted) {
            ActiveCallManager.activeGreetingText ?: cachedSettings.formattedGreeting()
        } else {
            cachedSettings.formattedGreeting()
        }

        _activeSession.value = ActiveScreeningSession(
            phoneNumber = cleaned,
            transcript = listOf(TranscriptMessage(role = "assistant", text = greeting)),
            reason = "Waiting for caller to explain...",
            detectedLanguageName = openingLang.displayName,
            detectedLanguageCode = openingLang.bcp47Tag,
            micLanguage = openingLang,
            briefLanguage = cachedSettings.popupBriefLanguage,
            isThinking = false,
            errorMessage = null,
            showDecisionPopup = false,
            isConnected = false,
            autoAnsweredLiveCall = autoAnsweredLiveCall
        )

        if (serviceAlreadyGreeted) {
            CallDebugLogger.info(
                getApplication(),
                TAG,
                "Attached UI cleanly to greeting already started by InCallService"
            )
            ActiveCallManager.greetingFinishedListener = {
                maybeAutoListenAfterAssistant()
            }
            if (!voiceManager.isBusySpeaking() && !voiceManager.isListening.value) {
                maybeAutoListenAfterAssistant()
            }
            return
        }

        greetingLaunchJob = viewModelScope.launch {
            // Read persisted DataStore settings directly so cold-start auto-answers never fall back to defaults.
            val currentSettings = withTimeoutOrNull(700L) {
                settingsRepository.getCurrent()
            } ?: cachedSettings
            voiceManager.setSpeechRate(currentSettings.voiceSpeed)

            val resolvedLang = currentSettings.openingGreetingLanguage
            val resolvedGreeting = currentSettings.formattedGreeting()
            _activeSession.update { current ->
                if (current == null || current.phoneNumber != cleaned || current.isConnected || current.isClosingWithCallback) {
                    current
                } else {
                    val updatedTranscript = if (current.transcript.size == 1 && current.transcript.first().role == "assistant") {
                        listOf(TranscriptMessage(role = "assistant", text = resolvedGreeting))
                    } else {
                        current.transcript
                    }
                    current.copy(
                        transcript = updatedTranscript,
                        detectedLanguageName = resolvedLang.displayName,
                        detectedLanguageCode = resolvedLang.bcp47Tag,
                        micLanguage = resolvedLang,
                        briefLanguage = currentSettings.popupBriefLanguage
                    )
                }
            }

            if (autoAnsweredLiveCall) {
                // Wait for Telecom call to enter ACTIVE state before speaking so greeting isn't swallowed.
                val startWait = System.currentTimeMillis()
                while (System.currentTimeMillis() - startWait < VoiceAssistantManager.TTS_MAX_WAIT_FOR_ACTIVE_CALL_MS) {
                    val live = ActiveCallManager.liveCall.value
                    if (live == null || live.state == LiveCallState.ACTIVE || live.state == LiveCallState.DISCONNECTED) {
                        break
                    }
                    delay(100L)
                }
                if (ActiveCallManager.liveCall.value?.state == LiveCallState.DISCONNECTED) {
                    CallDebugLogger.info(getApplication(), TAG, "Call disconnected before greeting started")
                    return@launch
                }
                if (ActiveCallManager.hasServiceStartedGreetingFor(cleaned)) {
                    ActiveCallManager.greetingFinishedListener = { maybeAutoListenAfterAssistant() }
                    return@launch
                }
                if (ActiveCallManager.getCurrentCall() != null) {
                    ActiveCallManager.setSpeaker(getApplication(), true)
                } else {
                    CallControlHelper.setSpeakerphoneEnabled(getApplication(), true)
                }
                delay(VoiceAssistantManager.TTS_CALL_CONNECT_SETTLE_DELAY_MS)
                if (ActiveCallManager.hasServiceStartedGreetingFor(cleaned)) {
                    ActiveCallManager.greetingFinishedListener = { maybeAutoListenAfterAssistant() }
                    return@launch
                }
                // Re-assert speaker right before TTS starts
                if (ActiveCallManager.getCurrentCall() != null) {
                    ActiveCallManager.setSpeaker(getApplication(), true)
                } else {
                    CallControlHelper.setSpeakerphoneEnabled(getApplication(), true)
                }
                ActiveCallManager.markGreetingStartedByService(cleaned, resolvedGreeting, resolvedLang.bcp47Tag)
                CallDebugLogger.info(
                    getApplication(),
                    TAG,
                    "Starting live-call AI greeting (lang=${resolvedLang.bcp47Tag}, autoListen=${currentSettings.autoListenAfterGreeting})"
                )
            }

            val latest = _activeSession.value ?: return@launch
            if (latest.isConnected || latest.isClosingWithCallback || latest.transcript.count { it.role == "caller" } > 0) {
                return@launch
            }

            if (speakGreeting) {
                voiceManager.speak(
                    text = resolvedGreeting,
                    languageTag = resolvedLang.bcp47Tag,
                    onDone = {
                        maybeAutoListenAfterAssistant()
                    }
                )
            } else if (autoAnsweredLiveCall) {
                maybeAutoListenAfterAssistant()
            }
        }
    }

    private fun resolveMicLanguageTag(session: ActiveScreeningSession?): String? {
        return when {
            session != null && session.micLanguage != AppLanguage.AUTO -> session.micLanguage.bcp47Tag
            session != null && session.detectedLanguageCode.isNotBlank() -> session.detectedLanguageCode
            settings.value.assistantLanguage != AppLanguage.AUTO -> settings.value.assistantLanguage.bcp47Tag
            else -> null
        }
    }

    private fun maybeAutoListenAfterAssistant() {
        val session = _activeSession.value ?: return
        if (session.isConnected || session.isClosingWithCallback || session.showDecisionPopup || session.isThinking) {
            return
        }
        if (!settings.value.autoListenAfterGreeting) return
        val hasMic = ContextCompat.checkSelfPermission(
            getApplication(),
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return
        voiceManager.scheduleStartListening(
            delayMs = VoiceAssistantManager.TTS_TO_MIC_SETTLE_DELAY_MS,
            languageTag = resolveMicLanguageTag(session),
            keepSpeakerphoneOn = session.autoAnsweredLiveCall,
            maxNoMatchRetries = if (session.autoAnsweredLiveCall) VoiceAssistantManager.LIVE_CALL_NO_MATCH_RETRIES else 0,
            onResult = { spoken ->
                sendCallerMessage(spoken)
            },
            onError = { err ->
                _voiceErrorMessage.value = err
            },
            onClearError = {
                _voiceErrorMessage.value = null
            }
        )
    }

    fun sendCallerMessage(message: String) {
        val trimmed = message.trim()
        val session = _activeSession.value ?: return
        if (trimmed.isEmpty() || session.isThinking) return

        greetingLaunchJob?.cancel()
        voiceManager.stopSpeaking()
        _voiceErrorMessage.value = null

        val callerMsg = TranscriptMessage(role = "caller", text = trimmed)
        val updatedHistory = session.transcript + callerMsg
        _activeSession.update {
            it?.copy(
                transcript = updatedHistory,
                isThinking = true,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            val currentSettings = settings.value
            val briefLang = currentSettings.popupBriefLanguage
            try {
                val result = aiRepository.processCallerTurn(
                    ownerName = currentSettings.ownerName,
                    callbackReply = currentSettings.effectiveCallbackReply(),
                    callerLanguageMode = currentSettings.assistantLanguage,
                    popupBriefLanguage = briefLang,
                    phoneNumber = session.phoneNumber,
                    history = session.transcript,
                    callerMessage = trimmed
                )

                val assistantMsg = TranscriptMessage(
                    role = "assistant",
                    text = result.assistantReply
                )

                val detectedEnum = AppLanguage.fromBcp47(result.detectedLanguageCode)
                val updatedMicLang = if (currentSettings.assistantLanguage == AppLanguage.AUTO &&
                    detectedEnum != AppLanguage.AUTO
                ) {
                    detectedEnum
                } else {
                    session.micLanguage
                }

                val shouldShowPopup = result.readyToNotifyUser
                _activeSession.update { current ->
                    current?.copy(
                        transcript = current.transcript + assistantMsg,
                        callerName = result.callerName,
                        organization = result.organization,
                        reason = result.reason,
                        urgency = result.urgency,
                        spokenBrief = result.spokenBrief,
                        summaryForLog = result.summaryForLog,
                        recommendation = result.recommendation,
                        detectedLanguageName = result.detectedLanguageName,
                        detectedLanguageCode = result.detectedLanguageCode,
                        micLanguage = updatedMicLang,
                        briefLanguage = briefLang,
                        isThinking = false,
                        showDecisionPopup = shouldShowPopup || current.showDecisionPopup
                    )
                }

                if (shouldShowPopup && currentSettings.autoSpeakPopup) {
                    // Always speak the owner's popup brief in the owner's chosen popup brief language
                    voiceManager.speak(text = result.spokenBrief, languageTag = briefLang.bcp47Tag)
                } else {
                    // Speak reply to the caller in the detected/selected caller language, then listen again
                    voiceManager.speak(
                        text = result.assistantReply,
                        languageTag = result.detectedLanguageCode.ifBlank { briefLang.bcp47Tag },
                        onDone = {
                            maybeAutoListenAfterAssistant()
                        }
                    )
                }
            } catch (timeout: TimeoutCancellationException) {
                Log.e(TAG, "AI screening request timed out", timeout)
                _activeSession.update {
                    it?.copy(
                        isThinking = false,
                        errorMessage = "Assistant timed out. Please try sending that reply again."
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "AI screening call failed", error)
                _activeSession.update {
                    it?.copy(
                        isThinking = false,
                        errorMessage = error.localizedMessage ?: "Assistant failed to respond."
                    )
                }
            }
        }
    }

    fun startCallerVoiceInput() {
        val session = _activeSession.value
        _voiceErrorMessage.value = null
        voiceManager.startListening(
            languageTag = resolveMicLanguageTag(session),
            keepSpeakerphoneOn = session?.autoAnsweredLiveCall == true,
            onResult = { spoken ->
                sendCallerMessage(spoken)
            },
            onError = { err ->
                _voiceErrorMessage.value = err
            },
            onClearError = {
                _voiceErrorMessage.value = null
            }
        )
    }

    fun stopCallerVoiceInput() {
        voiceManager.stopListening()
    }

    fun triggerDecisionPopup() {
        val session = _activeSession.value ?: return
        val briefLang = settings.value.popupBriefLanguage
        val brief = session.spokenBrief.ifBlank {
            val who = if (session.organization.isNotBlank()) {
                "${session.callerName} from ${session.organization}"
            } else {
                session.callerName
            }
            "$who is calling regarding ${session.reason}. Should I connect the call or decline and block?"
        }
        _activeSession.update {
            it?.copy(
                spokenBrief = brief,
                briefLanguage = briefLang,
                showDecisionPopup = true
            )
        }
        if (settings.value.autoSpeakPopup) {
            voiceManager.speak(text = brief, languageTag = briefLang.bcp47Tag)
        }
    }

    fun replayPopupVoice() {
        val session = _activeSession.value ?: return
        val briefLang = settings.value.popupBriefLanguage
        val text = session.spokenBrief.ifBlank {
            "${session.callerName} is calling about ${session.reason}."
        }
        voiceManager.speak(text = text, languageTag = briefLang.bcp47Tag)
    }

    fun dismissPopupOnly() {
        voiceManager.stopSpeaking()
        _activeSession.update { it?.copy(showDecisionPopup = false) }
    }

    fun connectActiveCall() {
        val session = _activeSession.value ?: return
        greetingLaunchJob?.cancel()
        voiceManager.stopSpeaking()
        val briefLang = settings.value.popupBriefLanguage

        viewModelScope.launch {
            val logId = callRepository.logCall(
                phoneNumber = session.phoneNumber,
                callerName = session.callerName,
                organization = session.organization,
                reason = session.reason,
                urgency = session.urgency,
                outcome = CallOutcome.CONNECTED,
                aiSummary = session.summaryForLog.ifBlank { session.spokenBrief },
                transcript = session.transcript
            )

            _activeSession.update {
                it?.copy(
                    showDecisionPopup = false,
                    isConnected = true,
                    connectedSeconds = 0,
                    callLogId = logId
                )
            }
            startConnectedTimer()
            voiceManager.speak(text = "Connecting you now.", languageTag = briefLang.bcp47Tag)
        }
    }

    private fun startConnectedTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_activeSession.value?.isConnected == true) {
                delay(1_000L)
                _activeSession.update { current ->
                    if (current?.isConnected == true) {
                        current.copy(connectedSeconds = current.connectedSeconds + 1)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun toggleMute() {
        val next = !(_activeSession.value?.isMuted ?: false)
        _activeSession.update { it?.copy(isMuted = next) }
        if (ActiveCallManager.getCurrentCall() != null) {
            ActiveCallManager.setMuted(getApplication(), next)
        }
    }

    fun toggleSpeaker() {
        val next = !(_activeSession.value?.isSpeakerOn ?: true)
        _activeSession.update { it?.copy(isSpeakerOn = next) }
        if (ActiveCallManager.getCurrentCall() != null) {
            ActiveCallManager.setSpeaker(getApplication(), next)
        }
    }

    fun endConnectedCall() {
        val session = _activeSession.value ?: return
        timerJob?.cancel()
        voiceManager.stopSpeaking()
        if (session.autoAnsweredLiveCall) {
            CallControlHelper.endActiveCall(getApplication())
            CallControlHelper.setSpeakerphoneEnabled(getApplication(), false)
        }

        viewModelScope.launch {
            session.callLogId?.let { id ->
                callRepository.updateCallOutcome(id, CallOutcome.CONNECTED, session.connectedSeconds)
            }
            _activeSession.value = null
            _snackbarMessage.value = "Call with ${session.callerName} ended."
        }
    }

    fun declineAndBlockActiveCall() {
        val session = _activeSession.value ?: return
        timerJob?.cancel()
        greetingLaunchJob?.cancel()
        val detectedLang = AppLanguage.fromBcp47(session.detectedLanguageCode)
        val callbackReply = settings.value.effectiveCallbackReply(detectedLang)
        val callbackTag = session.detectedLanguageCode.ifBlank {
            settings.value.assistantLanguage.bcp47Tag.ifBlank { "en-US" }
        }
        val assistantGoodbye = TranscriptMessage(role = "assistant", text = callbackReply)
        val fullTranscript = session.transcript + assistantGoodbye

        _activeSession.update {
            it?.copy(
                transcript = fullTranscript,
                showDecisionPopup = false,
                isClosingWithCallback = true
            )
        }

        // Speak polite callback reply in caller's language, hang up if live call, and auto-block in Room
        voiceManager.speak(
            text = callbackReply,
            languageTag = callbackTag,
            onDone = {
                if (session.autoAnsweredLiveCall) {
                    CallControlHelper.endActiveCall(getApplication())
                    CallControlHelper.setSpeakerphoneEnabled(getApplication(), false)
                }
            }
        )

        viewModelScope.launch {
            callRepository.blockNumber(
                phoneNumber = session.phoneNumber,
                callerName = session.callerName,
                organization = session.organization,
                reason = session.reason,
                urgency = session.urgency,
                aiSummary = session.summaryForLog.ifBlank { session.spokenBrief },
                transcript = fullTranscript,
                source = "AI_SCREENED"
            )
            callRepository.logCall(
                phoneNumber = session.phoneNumber,
                callerName = session.callerName,
                organization = session.organization,
                reason = session.reason,
                urgency = session.urgency,
                outcome = CallOutcome.BLOCKED,
                aiSummary = session.summaryForLog.ifBlank { "Declined with callback reply & auto-blocked." },
                transcript = fullTranscript
            )
            delay(2_200L)
            if (session.autoAnsweredLiveCall) {
                CallControlHelper.endActiveCall(getApplication())
                CallControlHelper.setSpeakerphoneEnabled(getApplication(), false)
            }
            _activeSession.value = null
            _snackbarMessage.value = "Replied to call back later & blocked ${session.phoneNumber}."
        }
    }

    fun closeScreeningSession() {
        val wasLiveCall = _activeSession.value?.autoAnsweredLiveCall == true
        timerJob?.cancel()
        greetingLaunchJob?.cancel()
        voiceManager.stopSpeaking()
        voiceManager.stopListening()
        voiceManager.clearVoiceFallbackNotice()
        _voiceErrorMessage.value = null
        if (wasLiveCall) {
            CallControlHelper.setSpeakerphoneEnabled(getApplication(), false)
        }
        _activeSession.value = null
    }

    fun addManualBlock(
        phoneNumber: String,
        callerName: String,
        reason: String
    ) {
        val cleanedPhone = phoneNumber.trim()
        if (cleanedPhone.isEmpty()) return
        viewModelScope.launch {
            callRepository.blockNumber(
                phoneNumber = cleanedPhone,
                callerName = callerName.trim().ifEmpty { "Blocked Number" },
                reason = reason.trim().ifEmpty { "Manually blocked by user" },
                urgency = CallUrgency.SPAM,
                aiSummary = "Manually added to blocked list.",
                source = "MANUAL"
            )
            _snackbarMessage.value = "Blocked $cleanedPhone"
        }
    }

    fun blockFromCallLog(log: CallLogEntity) {
        viewModelScope.launch {
            callRepository.blockNumber(
                phoneNumber = log.phoneNumber,
                callerName = log.callerName,
                organization = log.organization,
                reason = log.reason,
                urgency = CallUrgency.fromString(log.urgency),
                aiSummary = log.aiSummary,
                transcript = com.example.data.decodeTranscript(log.transcriptJson),
                source = "AI_SCREENED"
            )
            callRepository.updateCallOutcome(log.id, CallOutcome.BLOCKED, log.durationSeconds)
            _selectedCallLog.value = null
            _snackbarMessage.value = "${log.phoneNumber} moved to Blocked list."
        }
    }

    fun unblockNumber(entry: BlockedNumberEntity) {
        viewModelScope.launch {
            callRepository.unblockNumber(entry.id)
            _selectedBlockedId.value = null
            _snackbarMessage.value = "Unblocked ${entry.phoneNumber}."
        }
    }

    fun deleteCallLog(id: Long) {
        viewModelScope.launch {
            callRepository.deleteCallLog(id)
            _selectedCallLog.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        greetingLaunchJob?.cancel()
        ActiveCallManager.greetingFinishedListener = null
        voiceManager.stopActiveSession()
    }

    companion object {
        private const val TAG = "CallGuardViewModel"
    }
}
