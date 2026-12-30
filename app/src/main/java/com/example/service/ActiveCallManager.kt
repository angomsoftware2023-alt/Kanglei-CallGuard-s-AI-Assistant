package com.example.service

import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.VideoProfile
import com.example.data.CallDebugLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

enum class LiveCallState {
    RINGING,
    DIALING,
    CONNECTING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED,
    UNKNOWN;

    companion object {
        @Suppress("DEPRECATION")
        fun fromTelecomState(state: Int): LiveCallState {
            return when (state) {
                Call.STATE_RINGING -> RINGING
                Call.STATE_DIALING -> DIALING
                Call.STATE_CONNECTING -> CONNECTING
                Call.STATE_ACTIVE -> ACTIVE
                Call.STATE_HOLDING -> HOLDING
                Call.STATE_DISCONNECTING -> DISCONNECTING
                Call.STATE_DISCONNECTED -> DISCONNECTED
                else -> UNKNOWN
            }
        }
    }
}

data class TelecomCallSnapshot(
    val phoneNumber: String,
    val displayName: String,
    val state: LiveCallState,
    val isIncoming: Boolean,
    val isSavedContact: Boolean,
    val isAutoAnswered: Boolean,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val connectedAtMs: Long? = null
)

interface InCallActionDelegate {
    fun setCallMuted(muted: Boolean)
    fun setSpeakerEnabled(enabled: Boolean)
    fun onManualScreenRequested(phoneNumber: String)
}

/**
 * Shared process-level holder for the active Telecom call managed by [CallGuardInCallService].
 */
object ActiveCallManager {
    private const val TAG = "ActiveCallManager"

    @Volatile
    private var currentCall: Call? = null
    private var delegateRef: WeakReference<InCallActionDelegate>? = null

    @Volatile
    var activeGreetingPhone: String? = null
        private set

    @Volatile
    var activeGreetingText: String? = null
        private set

    @Volatile
    var activeGreetingLangTag: String? = null
        private set

    @Volatile
    var greetingFinishedListener: (() -> Unit)? = null

    private val _liveCall = MutableStateFlow<TelecomCallSnapshot?>(null)
    val liveCall: StateFlow<TelecomCallSnapshot?> = _liveCall.asStateFlow()

    fun attachDelegate(delegate: InCallActionDelegate) {
        delegateRef = WeakReference(delegate)
    }

    fun detachDelegate(delegate: InCallActionDelegate) {
        if (delegateRef?.get() === delegate) {
            delegateRef = null
        }
    }

    fun getCurrentCall(): Call? = currentCall

    fun markGreetingStartedByService(phoneNumber: String, text: String, langTag: String) {
        activeGreetingPhone = phoneNumber
        activeGreetingText = text
        activeGreetingLangTag = langTag
    }

    fun hasServiceStartedGreetingFor(phoneNumber: String): Boolean {
        val started = activeGreetingPhone ?: return false
        return CallControlHelper.normalizeLastDigits(started) == CallControlHelper.normalizeLastDigits(phoneNumber) &&
            started.isNotBlank()
    }

    fun clearGreetingState() {
        activeGreetingPhone = null
        activeGreetingText = null
        activeGreetingLangTag = null
        greetingFinishedListener = null
    }

    fun setCall(call: Call?, snapshot: TelecomCallSnapshot?) {
        currentCall = call
        _liveCall.value = snapshot
    }

    fun updateState(newState: LiveCallState, connectedAtMs: Long? = _liveCall.value?.connectedAtMs) {
        _liveCall.update { current ->
            current?.copy(
                state = newState,
                connectedAtMs = connectedAtMs
            )
        }
    }

    fun updateAudio(isMuted: Boolean? = null, isSpeakerOn: Boolean? = null) {
        _liveCall.update { current ->
            current?.copy(
                isMuted = isMuted ?: current.isMuted,
                isSpeakerOn = isSpeakerOn ?: current.isSpeakerOn
            )
        }
    }

    fun markAutoAnswered() {
        _liveCall.update { it?.copy(isAutoAnswered = true) }
    }

    fun clearCall(call: Call? = null) {
        if (call == null || currentCall === call) {
            currentCall = null
            _liveCall.value = null
            clearGreetingState()
        }
    }

    fun answerCurrentCall(context: Context, reason: String = "manual"): Boolean {
        val call = currentCall
        if (call == null) {
            CallDebugLogger.warn(context, TAG, "answerCurrentCall($reason) skipped: no active Call")
            return false
        }
        val state = getSafeCallState(call)
        if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
            CallDebugLogger.warn(context, TAG, "answerCurrentCall($reason) skipped: state=$state")
            return false
        }
        return try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
            CallDebugLogger.info(context, TAG, "call.answer(STATE_AUDIO_ONLY) invoked ($reason)")
            true
        } catch (se: SecurityException) {
            CallDebugLogger.error(context, TAG, "call.answer() SecurityException ($reason)", se)
            false
        } catch (e: Exception) {
            CallDebugLogger.error(context, TAG, "call.answer() failed ($reason)", e)
            false
        }
    }

    fun rejectOrDisconnect(context: Context, reason: String = "user"): Boolean {
        val call = currentCall
        if (call == null) {
            CallDebugLogger.warn(context, TAG, "rejectOrDisconnect($reason) skipped: no active Call")
            return false
        }
        val state = getSafeCallState(call)
        return try {
            if (state == Call.STATE_RINGING) {
                call.reject(false, null)
                CallDebugLogger.info(context, TAG, "call.reject() invoked ($reason)")
            } else {
                call.disconnect()
                CallDebugLogger.info(context, TAG, "call.disconnect() invoked ($reason)")
            }
            true
        } catch (se: SecurityException) {
            CallDebugLogger.error(context, TAG, "rejectOrDisconnect() SecurityException ($reason)", se)
            false
        } catch (e: Exception) {
            CallDebugLogger.error(context, TAG, "rejectOrDisconnect() failed ($reason)", e)
            false
        }
    }

    fun setMuted(context: Context, muted: Boolean) {
        delegateRef?.get()?.setCallMuted(muted)
        updateAudio(isMuted = muted)
        CallDebugLogger.info(context, TAG, "Audio mute set to $muted")
    }

    fun setSpeaker(context: Context, speakerOn: Boolean) {
        val delegate = delegateRef?.get()
        if (delegate != null) {
            delegate.setSpeakerEnabled(speakerOn)
        } else {
            CallControlHelper.setSpeakerphoneEnabled(context, speakerOn)
        }
        updateAudio(isSpeakerOn = speakerOn)
        CallDebugLogger.info(context, TAG, "Audio speakerphone set to $speakerOn")
    }

    @Suppress("DEPRECATION")
    fun getSafeCallState(call: Call): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                call.details.state
            } else {
                call.state
            }
        } catch (_: Exception) {
            Call.STATE_NEW
        }
    }
}
