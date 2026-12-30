package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R

object CallNotificationHelper {
    const val EXTRA_INCOMING_NUMBER = "extra_incoming_number"
    const val EXTRA_AUTO_START_SCREENING = "extra_auto_start_screening"
    const val EXTRA_AUTO_ANSWERED = "extra_auto_answered"
    const val EXTRA_SHOW_INCOMING_UI = "extra_show_incoming_ui"
    const val EXTRA_OPEN_BLOCKED_TAB = "extra_open_blocked_tab"

    const val ACTION_ANSWER_CALL = "com.aistudio.callguard.ACTION_ANSWER_CALL"
    const val ACTION_DECLINE_CALL = "com.aistudio.callguard.ACTION_DECLINE_CALL"
    const val ACTION_HANG_UP_CALL = "com.aistudio.callguard.ACTION_HANG_UP_CALL"

    const val CHANNEL_INCOMING_RING = "callguard_incoming_ring"
    const val CHANNEL_ACTIVE_CALL = "callguard_active_call"
    const val CHANNEL_SCREENING_ALERTS = "callguard_screening"

    const val ACTIVE_CALL_NOTIFICATION_ID = 1001
    private const val BLOCKED_NOTIFICATION_ID = 1002
    private const val SCREENING_ALERT_NOTIFICATION_ID = 1003

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        // 1. Incoming Ringtone Channel (used when METADATA_IN_CALL_SERVICE_RINGING=true for manual/saved calls)
        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val ringChannel = NotificationChannel(
            CHANNEL_INCOMING_RING,
            "Incoming Calls (Ringtone)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming call alerts with ringtone for saved contacts and manual answering"
            enableVibration(true)
            setSound(ringtoneUri, ringAudioAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(ringChannel)

        // 2. Ongoing / Auto-Answered Call Channel (silent so ringtone stops during AI greeting)
        val activeChannel = NotificationChannel(
            CHANNEL_ACTIVE_CALL,
            "Ongoing & Auto-Answered Calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent notification for active and AI-screened phone calls"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(activeChannel)

        // 3. Early screening & blocked alerts
        val alertsChannel = NotificationChannel(
            CHANNEL_SCREENING_ALERTS,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            enableVibration(true)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(alertsChannel)
    }

    fun buildMainCallIntent(
        context: Context,
        phoneNumber: String,
        autoStartScreening: Boolean,
        autoAnswered: Boolean,
        showIncomingUi: Boolean
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(EXTRA_INCOMING_NUMBER, phoneNumber)
            putExtra(EXTRA_AUTO_START_SCREENING, autoStartScreening)
            putExtra(EXTRA_AUTO_ANSWERED, autoAnswered)
            putExtra(EXTRA_SHOW_INCOMING_UI, showIncomingUi)
        }
    }

    fun launchCallUi(
        context: Context,
        phoneNumber: String,
        autoStartScreening: Boolean,
        autoAnswered: Boolean,
        showIncomingUi: Boolean
    ) {
        try {
            context.startActivity(
                buildMainCallIntent(
                    context = context,
                    phoneNumber = phoneNumber,
                    autoStartScreening = autoStartScreening,
                    autoAnswered = autoAnswered,
                    showIncomingUi = showIncomingUi
                )
            )
        } catch (_: Exception) {
            // Background launch restrictions may block startActivity; full-screen intent handles locked/background wake.
        }
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, CallNotificationActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Builds an incoming ringing call notification (with ringtone attached to CHANNEL_INCOMING_RING)
     * plus Answer / Decline actions and full-screen intent.
     */
    fun buildIncomingCallNotification(
        context: Context,
        phoneNumber: String,
        displayName: String,
        isSavedContact: Boolean
    ): Notification {
        ensureChannel(context)
        val openIntent = buildMainCallIntent(
            context = context,
            phoneNumber = phoneNumber,
            autoStartScreening = false,
            autoAnswered = false,
            showIncomingUi = true
        )
        val fullScreenPending = PendingIntent.getActivity(
            context,
            ACTIVE_CALL_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = displayName.ifBlank { phoneNumber }
        val subtitle = if (isSavedContact) {
            "Saved contact · $phoneNumber"
        } else {
            "Incoming call · $phoneNumber"
        }

        return NotificationCompat.Builder(context, CHANNEL_INCOMING_RING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(
                R.mipmap.ic_launcher,
                "Decline",
                actionPendingIntent(context, ACTION_DECLINE_CALL, 201)
            )
            .addAction(
                R.mipmap.ic_launcher,
                "Answer",
                actionPendingIntent(context, ACTION_ANSWER_CALL, 202)
            )
            .build()
    }

    /**
     * Builds the silent ongoing call notification used for active calls and auto-answered
     * unlisted calls so the AI greeting and conversation run cleanly without ringing.
     */
    fun buildOngoingCallNotification(
        context: Context,
        phoneNumber: String,
        displayName: String,
        autoAnswered: Boolean,
        stateLabel: String
    ): Notification {
        ensureChannel(context)
        val openIntent = buildMainCallIntent(
            context = context,
            phoneNumber = phoneNumber,
            autoStartScreening = autoAnswered,
            autoAnswered = autoAnswered,
            showIncomingUi = false
        )
        val openPending = PendingIntent.getActivity(
            context,
            ACTIVE_CALL_NOTIFICATION_ID + 10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (autoAnswered) "CallGuard Screening Active" else displayName.ifBlank { phoneNumber }
        val subtitle = if (autoAnswered) {
            "Auto-answered $phoneNumber · $stateLabel"
        } else {
            "$phoneNumber · $stateLabel"
        }

        return NotificationCompat.Builder(context, CHANNEL_ACTIVE_CALL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, autoAnswered)
            .addAction(
                R.mipmap.ic_launcher,
                "Hang Up",
                actionPendingIntent(context, ACTION_HANG_UP_CALL, 203)
            )
            .build()
    }

    fun postNotification(context: Context, id: Int, notification: Notification) {
        if (!CallControlHelper.hasNotificationPermission(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    fun cancelCallNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(ACTIVE_CALL_NOTIFICATION_ID)
            NotificationManagerCompat.from(context).cancel(SCREENING_ALERT_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    fun showUnlistedScreeningAlert(context: Context, phoneNumber: String) {
        if (!CallControlHelper.hasNotificationPermission(context)) return
        ensureChannel(context)
        val openIntent = buildMainCallIntent(
            context = context,
            phoneNumber = phoneNumber,
            autoStartScreening = true,
            autoAnswered = false,
            showIncomingUi = true
        )
        val pendingOpen = PendingIntent.getActivity(
            context,
            SCREENING_ALERT_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SCREENING_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notification_incoming_title))
            .setContentText("Screening unlisted call from $phoneNumber")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()
        postNotification(context, SCREENING_ALERT_NOTIFICATION_ID, notification)
    }

    fun showBlockedCallSilenced(context: Context, phoneNumber: String, callerName: String) {
        if (!CallControlHelper.hasNotificationPermission(context)) return
        ensureChannel(context)

        val openBlockedIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_BLOCKED_TAB, true)
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            BLOCKED_NOTIFICATION_ID,
            openBlockedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val display = if (callerName.isNotBlank() && callerName != "Unknown Caller") {
            "$callerName ($phoneNumber)"
        } else {
            phoneNumber
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_SCREENING_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notification_blocked_title))
            .setContentText("Blocked repeat call from $display")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()

        postNotification(context, BLOCKED_NOTIFICATION_ID, notification)
    }
}
