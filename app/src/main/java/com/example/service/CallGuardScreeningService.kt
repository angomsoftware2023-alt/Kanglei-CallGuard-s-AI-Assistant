package com.example.service

import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import com.example.data.CallDebugLogger
import com.example.data.CallGuardDatabase
import com.example.data.CallOutcome
import com.example.data.CallRepository
import com.example.data.CallUrgency
import com.example.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Early caller-ID, logging, and repeat-block rejection service (ROLE_CALL_SCREENING).
 * Never attempts to answer calls here (auto-answer is owned by [CallGuardInCallService])
 * and always calls respondToCall() well within Android's 5-second timeout using valid flags.
 */
class CallGuardScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val startMs = SystemClock.elapsedRealtime()
        val hasResponded = AtomicBoolean(false)
        val context = applicationContext
        val rawNumber = callDetails.handle?.schemeSpecificPart?.trim().orEmpty()
        val phoneNumber = rawNumber.ifEmpty { "Private / Hidden Number" }
        val masked = CallDebugLogger.maskNumberLast4(rawNumber)

        CallDebugLogger.info(context, TAG, "onScreenCall received | num=$masked")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondSafely(callDetails, CallResponse.Builder().build(), startMs, "outgoing_passthrough", hasResponded)
            return
        }

        serviceScope.launch {
            try {
                val settings = withTimeoutOrNull(800L) {
                    SettingsRepository(context).getCurrent()
                }
                if (settings == null) {
                    CallDebugLogger.warn(context, TAG, "Settings read timed out -> allowing call")
                    respondSafely(callDetails, CallResponse.Builder().build(), startMs, "settings_timeout", hasResponded)
                    return@launch
                }

                if (!settings.isActive) {
                    respondSafely(callDetails, CallResponse.Builder().build(), startMs, "inactive", hasResponded)
                    return@launch
                }

                val database = CallGuardDatabase.getInstance(context)
                val repository = CallRepository(database.blockedNumberDao(), database.callLogDao())

                val blockedEntry = withTimeoutOrNull(1_000L) {
                    repository.findBlocked(phoneNumber)
                }

                if (blockedEntry != null) {
                    // Valid flag combination: setDisallowCall(true) allows reject/skipNotification.
                    val rejectResponse = CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSkipCallLog(false)
                        .setSkipNotification(true)
                        .build()
                    respondSafely(callDetails, rejectResponse, startMs, "blocked_number_rejected", hasResponded)

                    repository.recordBlockedAttempt(phoneNumber)
                    repository.logCall(
                        phoneNumber = phoneNumber,
                        callerName = blockedEntry.callerName,
                        organization = blockedEntry.organization,
                        reason = blockedEntry.reason,
                        urgency = CallUrgency.fromString(blockedEntry.urgency),
                        outcome = CallOutcome.BLOCKED,
                        aiSummary = "Blocked before ringing by CallScreeningService."
                    )
                    CallNotificationHelper.showBlockedCallSilenced(
                        context = context,
                        phoneNumber = phoneNumber,
                        callerName = blockedEntry.callerName
                    )
                    return@launch
                }

                // Never set shouldRejectCall, shouldSkipCallLog, or shouldSkipNotification when disallow=false.
                // Leave ringing/answering to CallGuardInCallService when CallGuard is Default Phone App.
                val isDialer = CallControlHelper.isDefaultDialer(context)
                val allowResponse = CallResponse.Builder()
                    .setDisallowCall(false)
                    .setRejectCall(false)
                    .setSilenceCall(false)
                    .setSkipCallLog(false)
                    .setSkipNotification(false)
                    .build()
                respondSafely(
                    callDetails,
                    allowResponse,
                    startMs,
                    if (isDialer) "handed_to_incall_service" else "allowed_not_default_dialer",
                    hasResponded
                )

                // Asynchronous alert/log after respondToCall so timeout is never exceeded
                repository.logCall(
                    phoneNumber = phoneNumber,
                    callerName = "Unknown Caller",
                    reason = "Early screening event",
                    urgency = CallUrgency.NORMAL,
                    outcome = CallOutcome.SCREENED,
                    aiSummary = if (isDialer) {
                        "Screened early and forwarded to CallGuard InCallService."
                    } else {
                        "CallGuard is not Default Phone app yet — set Default Phone app to auto-answer."
                    }
                )
                if (!isDialer) {
                    CallNotificationHelper.showUnlistedScreeningAlert(context, phoneNumber)
                }
            } catch (cancelled: CancellationException) {
                // Expected when Telecom unbinds CallScreeningService right after respondToCall() completes.
                throw cancelled
            } catch (e: Exception) {
                CallDebugLogger.error(context, TAG, "onScreenCall error", e)
                respondSafely(callDetails, CallResponse.Builder().build(), startMs, "error_fallback", hasResponded)
            }
        }
    }

    private fun respondSafely(
        callDetails: Call.Details,
        response: CallResponse,
        startMs: Long,
        reason: String,
        hasResponded: AtomicBoolean
    ) {
        if (!hasResponded.compareAndSet(false, true)) return
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        try {
            respondToCall(callDetails, response)
            CallDebugLogger.info(applicationContext, TAG, "respondToCall($reason) in ${elapsedMs}ms")
        } catch (ise: IllegalStateException) {
            CallDebugLogger.error(applicationContext, TAG, "respondToCall IllegalStateException ($reason) in ${elapsedMs}ms", ise)
        } catch (e: Exception) {
            CallDebugLogger.error(applicationContext, TAG, "respondToCall failed ($reason) in ${elapsedMs}ms", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "CallScreeningService"
    }
}
