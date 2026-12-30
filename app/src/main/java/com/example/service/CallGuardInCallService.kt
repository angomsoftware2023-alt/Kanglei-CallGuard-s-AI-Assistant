package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallScreeningService
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.example.data.CallDebugLogger
import com.example.data.CallGuardDatabase
import com.example.data.CallOutcome
import com.example.data.CallRepository
import com.example.data.CallUrgency
import com.example.data.SettingsRepository
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Primary Default Phone App (ROLE_DIALER) InCallService implementation.
 * Tracks every incoming/outgoing Telecom Call, checks Contacts safely, auto-answers
 * unsaved/unlisted calls via call.answer(VideoProfile.STATE_AUDIO_ONLY), promotes a
 * proper phoneCall foreground notification on Android 14+, and routes audio cleanly.
 */
class CallGuardInCallService : InCallService(), InCallActionDelegate {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSpeakerRunnable: Runnable? = null
    private val callCallbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCreate() {
        super.onCreate()
        CallDebugLogger.init(this)
        CallNotificationHelper.ensureChannel(this)
        ActiveCallManager.attachDelegate(this)
        // Pre-warm shared TTS engine immediately so greeting speaks right after pickup.
        VoiceAssistantManager.getInstance(this)
        CallDebugLogger.info(this, TAG, "InCallService.onCreate() (TTS pre-warmed)")
    }

    override fun onBind(intent: Intent?): IBinder? {
        CallDebugLogger.info(this, TAG, "InCallService.onBind() action=${intent?.action}")
        return super.onBind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val context = applicationContext
        val rawNumber = call.details?.handle?.schemeSpecificPart?.trim().orEmpty()
        val displayPhone = rawNumber.ifEmpty { "Private / Hidden Number" }
        val masked = CallDebugLogger.maskNumberLast4(rawNumber)
        val initialState = ActiveCallManager.getSafeCallState(call)
        val isIncoming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            call.details?.callDirection == Call.Details.DIRECTION_INCOMING
        } else {
            initialState == Call.STATE_RINGING
        }

        CallDebugLogger.info(
            context,
            TAG,
            "onCallAdded fired | dir=${if (isIncoming) "INCOMING" else "OUTGOING"} | num=$masked | state=${LiveCallState.fromTelecomState(initialState)}"
        )

        val callback = createCallCallback(call, displayPhone, masked)
        callCallbacks[call] = callback
        call.registerCallback(callback)

        // Immediately publish snapshot so UI always reflects the real Telecom Call
        val initialSnapshot = TelecomCallSnapshot(
            phoneNumber = displayPhone,
            displayName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() } ?: "Caller",
            state = LiveCallState.fromTelecomState(initialState),
            isIncoming = isIncoming,
            isSavedContact = false,
            isAutoAnswered = false,
            isMuted = false,
            isSpeakerOn = false,
            connectedAtMs = if (initialState == Call.STATE_ACTIVE) System.currentTimeMillis() else null
        )
        ActiveCallManager.setCall(call, initialSnapshot)

        serviceScope.launch {
            val database = CallGuardDatabase.getInstance(context)
            val repository = CallRepository(database.blockedNumberDao(), database.callLogDao())
            val settingsRepo = SettingsRepository(context)
            val settings = withTimeoutOrNull(1_500L) { settingsRepo.getCurrent() }
                ?: com.example.data.AssistantSettings()

            // For outgoing calls, do NOT hijack the screen with CallGuard's UI — keep only a silent
            // ongoing notification so the user stays in the built-in Phone app (with Hang Up available).
            if (!isIncoming) {
                CallDebugLogger.info(context, TAG, "Outgoing call detected -> staying out of foreground UI")
                val notif = CallNotificationHelper.buildOngoingCallNotification(
                    context = context,
                    phoneNumber = displayPhone,
                    displayName = initialSnapshot.displayName,
                    autoAnswered = false,
                    stateLabel = "Outgoing call"
                )
                startCallForeground(notif, requireMic = false)
                return@launch
            }

            // Safely look up saved contact (handles missing READ_CONTACTS and empty/private numbers)
            val contactResult = CallControlHelper.lookupContact(context, rawNumber)
            val resolvedName = contactResult.displayName
                ?: call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                ?: if (contactResult.isSavedContact) "Saved Contact" else "Unknown Caller"

            CallDebugLogger.info(
                context,
                TAG,
                "Contact match=${contactResult.isSavedContact} (${contactResult.note}) | screenUnknownOnly=${settings.screenUnknownOnly} | active=${settings.isActive} | autoAnswer=${settings.autoAnswerCalls}"
            )

            // Check blocked DB for repeat offenders
            val blockedEntry = withTimeoutOrNull(1_000L) { repository.findBlocked(displayPhone) }
            if (blockedEntry != null && settings.isActive) {
                CallDebugLogger.info(context, TAG, "Blocked number $masked matched in DB -> rejecting call")
                repository.recordBlockedAttempt(displayPhone)
                repository.logCall(
                    phoneNumber = displayPhone,
                    callerName = blockedEntry.callerName,
                    organization = blockedEntry.organization,
                    reason = blockedEntry.reason,
                    urgency = CallUrgency.fromString(blockedEntry.urgency),
                    outcome = CallOutcome.BLOCKED,
                    aiSummary = "Rejected automatically by InCallService (previously blocked)."
                )
                CallNotificationHelper.showBlockedCallSilenced(context, displayPhone, blockedEntry.callerName)
                try {
                    call.reject(false, null)
                } catch (e: Exception) {
                    CallDebugLogger.error(context, TAG, "Failed rejecting blocked call", e)
                }
                return@launch
            }

            val skipBecauseContact = contactResult.isSavedContact && settings.screenUnknownOnly
            val liveStateNow = ActiveCallManager.getSafeCallState(call)
            val isRinging = liveStateNow == Call.STATE_RINGING || liveStateNow == Call.STATE_NEW

            val shouldAutoAnswer = isIncoming &&
                isRinging &&
                settings.isActive &&
                settings.autoAnswerCalls &&
                !skipBecauseContact

            ActiveCallManager.setCall(
                call,
                TelecomCallSnapshot(
                    phoneNumber = displayPhone,
                    displayName = resolvedName,
                    state = LiveCallState.fromTelecomState(liveStateNow),
                    isIncoming = true,
                    isSavedContact = contactResult.isSavedContact,
                    isAutoAnswered = shouldAutoAnswer,
                    isMuted = false,
                    isSpeakerOn = shouldAutoAnswer
                )
            )

            if (shouldAutoAnswer) {
                CallDebugLogger.info(context, TAG, "Auto-answer decision=YES for $masked")
                val ongoingNotif = CallNotificationHelper.buildOngoingCallNotification(
                    context = context,
                    phoneNumber = displayPhone,
                    displayName = resolvedName,
                    autoAnswered = true,
                    stateLabel = "Answering..."
                )
                startCallForeground(ongoingNotif, requireMic = true)

                val answered = ActiveCallManager.answerCurrentCall(context, reason = "InCallService_auto_answer")
                if (answered) {
                    ActiveCallManager.markAutoAnswered()
                    setSpeakerEnabled(true)
                    repository.logCall(
                        phoneNumber = displayPhone,
                        callerName = resolvedName,
                        reason = "Auto-answered unlisted call",
                        urgency = CallUrgency.NORMAL,
                        outcome = CallOutcome.SCREENED,
                        aiSummary = "Auto-answered via InCallService call.answer(STATE_AUDIO_ONLY)."
                    )
                    CallNotificationHelper.launchCallUi(
                        context = context,
                        phoneNumber = displayPhone,
                        autoStartScreening = true,
                        autoAnswered = true,
                        showIncomingUi = false
                    )
                    // Speak immediately from InCallService (don't wait 10+ seconds for MainActivity launch).
                    scheduleServiceGreeting(
                        phoneNumber = displayPhone,
                        greetingText = settings.formattedGreeting(),
                        languageTag = settings.openingGreetingLanguage.bcp47Tag,
                        voiceSpeed = settings.voiceSpeed
                    )
                } else {
                    CallDebugLogger.warn(context, TAG, "Auto-answer call.answer() returned false -> showing incoming UI")
                    val ringNotif = CallNotificationHelper.buildIncomingCallNotification(
                        context = context,
                        phoneNumber = displayPhone,
                        displayName = resolvedName,
                        isSavedContact = contactResult.isSavedContact
                    )
                    startCallForeground(ringNotif, requireMic = false)
                    CallNotificationHelper.launchCallUi(
                        context = context,
                        phoneNumber = displayPhone,
                        autoStartScreening = false,
                        autoAnswered = false,
                        showIncomingUi = true
                    )
                }
            } else {
                val skipReason = when {
                    !isRinging -> "state=${LiveCallState.fromTelecomState(liveStateNow)}"
                    !settings.isActive -> "CallGuard is Inactive"
                    !settings.autoAnswerCalls -> "Auto-Answer Calls toggle is OFF"
                    skipBecauseContact -> "Saved contact (Contacts skip screening is ON)"
                    else -> "manual answer"
                }
                CallDebugLogger.info(context, TAG, "Auto-answer decision=NO for $masked | reason=$skipReason")
                val ringNotif = CallNotificationHelper.buildIncomingCallNotification(
                    context = context,
                    phoneNumber = displayPhone,
                    displayName = resolvedName,
                    isSavedContact = contactResult.isSavedContact
                )
                startCallForeground(ringNotif, requireMic = false)
                CallNotificationHelper.launchCallUi(
                    context = context,
                    phoneNumber = displayPhone,
                    autoStartScreening = false,
                    autoAnswered = false,
                    showIncomingUi = true
                )
            }
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        callCallbacks.remove(call)?.let { cb ->
            try {
                call.unregisterCallback(cb)
            } catch (_: Exception) {
            }
        }
        CallDebugLogger.info(this, TAG, "onCallRemoved fired")
        cleanupCallResources(call)
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (audioState == null) return
        val speakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER
        ActiveCallManager.updateAudio(
            isMuted = audioState.isMuted,
            isSpeakerOn = speakerOn
        )
        CallDebugLogger.info(
            this,
            TAG,
            "AudioState route=${CallAudioState.audioRouteToString(audioState.route)} muted=${audioState.isMuted}"
        )
    }

    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val isSpeaker = callEndpoint.endpointType == CallEndpoint.TYPE_SPEAKER
            ActiveCallManager.updateAudio(isSpeakerOn = isSpeaker)
            CallDebugLogger.info(this, TAG, "CallEndpoint changed type=${callEndpoint.endpointType} name=${callEndpoint.endpointName}")
        }
    }

    override fun setCallMuted(muted: Boolean) {
        try {
            setMuted(muted)
        } catch (e: Exception) {
            CallDebugLogger.error(this, TAG, "InCallService.setMuted($muted) failed", e)
        }
    }

    @Suppress("DEPRECATION")
    override fun setSpeakerEnabled(enabled: Boolean) {
        try {
            val targetRoute = if (enabled) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
            setAudioRoute(targetRoute)
            CallDebugLogger.info(this, TAG, "InCallService.setAudioRoute(${if (enabled) "SPEAKER" else "EARPIECE"})")
        } catch (e: Exception) {
            CallDebugLogger.error(this, TAG, "InCallService.setAudioRoute failed, falling back to AudioManager", e)
            CallControlHelper.setSpeakerphoneEnabled(this, enabled)
        }
    }

    override fun onManualScreenRequested(phoneNumber: String) {
        val answered = ActiveCallManager.answerCurrentCall(this, reason = "manual_screen_with_ai")
        if (answered) {
            ActiveCallManager.markAutoAnswered()
            setSpeakerEnabled(true)
        }
    }

    private fun createCallCallback(call: Call, displayPhone: String, masked: String): Call.Callback {
        return object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                val mapped = LiveCallState.fromTelecomState(state)
                CallDebugLogger.info(applicationContext, TAG, "Call.Callback state=$mapped for $masked")
                val existing = ActiveCallManager.liveCall.value
                val connectedAt = if (mapped == LiveCallState.ACTIVE) {
                    existing?.connectedAtMs ?: System.currentTimeMillis()
                } else {
                    existing?.connectedAtMs
                }
                ActiveCallManager.updateState(mapped, connectedAtMs = connectedAt)

                when (mapped) {
                    LiveCallState.ACTIVE -> {
                        val isAuto = existing?.isAutoAnswered == true
                        val notif = CallNotificationHelper.buildOngoingCallNotification(
                            context = applicationContext,
                            phoneNumber = displayPhone,
                            displayName = existing?.displayName ?: displayPhone,
                            autoAnswered = isAuto,
                            stateLabel = "Connected"
                        )
                        startCallForeground(notif, requireMic = isAuto)
                        if (isAuto) {
                            setSpeakerEnabled(true)
                            ActiveCallManager.updateAudio(isSpeakerOn = true)
                            pendingSpeakerRunnable?.let { mainHandler.removeCallbacks(it) }
                            val reassert = Runnable {
                                val current = ActiveCallManager.liveCall.value
                                if (current?.isAutoAnswered == true && current.state == LiveCallState.ACTIVE) {
                                    setSpeakerEnabled(true)
                                    ActiveCallManager.updateAudio(isSpeakerOn = true)
                                    CallDebugLogger.info(applicationContext, TAG, "Re-asserted SPEAKER route 350ms after ACTIVE")
                                }
                            }
                            pendingSpeakerRunnable = reassert
                            mainHandler.postDelayed(reassert, 350L)
                        }
                    }
                    LiveCallState.DISCONNECTED -> {
                        cleanupCallResources(call)
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun startCallForeground(notification: Notification, requireMic: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    requireMic &&
                    CallControlHelper.hasMicPermission(this)
                ) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                }
                startForeground(CallNotificationHelper.ACTIVE_CALL_NOTIFICATION_ID, notification, type)
            } else {
                startForeground(CallNotificationHelper.ACTIVE_CALL_NOTIFICATION_ID, notification)
            }
            CallDebugLogger.info(this, TAG, "startForeground succeeded (requireMic=$requireMic)")
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                CallDebugLogger.error(this, TAG, "ForegroundServiceStartNotAllowedException -> falling back to notify()", e)
            } else {
                CallDebugLogger.error(this, TAG, "startForeground failed -> falling back to notify()", e)
            }
            CallNotificationHelper.postNotification(this, CallNotificationHelper.ACTIVE_CALL_NOTIFICATION_ID, notification)
        }
    }

    private fun scheduleServiceGreeting(
        phoneNumber: String,
        greetingText: String,
        languageTag: String,
        voiceSpeed: Float
    ) {
        serviceScope.launch {
            val startWait = System.currentTimeMillis()
            while (System.currentTimeMillis() - startWait < VoiceAssistantManager.TTS_MAX_WAIT_FOR_ACTIVE_CALL_MS) {
                val live = ActiveCallManager.liveCall.value
                if (live == null || live.state == LiveCallState.ACTIVE || live.state == LiveCallState.DISCONNECTED) {
                    break
                }
                delay(100L)
            }
            if (ActiveCallManager.liveCall.value?.state != LiveCallState.ACTIVE) return@launch
            if (ActiveCallManager.hasServiceStartedGreetingFor(phoneNumber)) return@launch

            setSpeakerEnabled(true)
            delay(VoiceAssistantManager.TTS_CALL_CONNECT_SETTLE_DELAY_MS)
            if (ActiveCallManager.liveCall.value?.state != LiveCallState.ACTIVE) return@launch
            if (ActiveCallManager.hasServiceStartedGreetingFor(phoneNumber)) return@launch

            setSpeakerEnabled(true)
            ActiveCallManager.markGreetingStartedByService(phoneNumber, greetingText, languageTag)
            val voice = VoiceAssistantManager.getInstance(applicationContext)
            voice.setSpeechRate(voiceSpeed)
            CallDebugLogger.info(
                applicationContext,
                TAG,
                "InCallService starting immediate greeting (lang=$languageTag, len=${greetingText.length})"
            )
            voice.speak(
                text = greetingText,
                languageTag = languageTag,
                onDone = {
                    ActiveCallManager.greetingFinishedListener?.invoke()
                }
            )
        }
    }

    private fun cleanupCallResources(call: Call) {
        pendingSpeakerRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSpeakerRunnable = null
        VoiceAssistantManager.getInstance(this).stopActiveSession()
        ActiveCallManager.clearCall(call)
        CallControlHelper.setSpeakerphoneEnabled(this, false)
        CallNotificationHelper.cancelCallNotification(this)
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        CallDebugLogger.info(this, TAG, "Cleaned up call notification, foreground state, and audio routing")
    }

    override fun onDestroy() {
        pendingSpeakerRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSpeakerRunnable = null
        ActiveCallManager.detachDelegate(this)
        callCallbacks.forEach { (call, cb) ->
            try {
                call.unregisterCallback(cb)
            } catch (_: Exception) {
            }
        }
        callCallbacks.clear()
        serviceScope.cancel()
        CallDebugLogger.info(this, TAG, "InCallService.onDestroy()")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "InCallService"
    }
}
