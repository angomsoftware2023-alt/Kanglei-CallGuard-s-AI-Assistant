package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.CallDebugLogger

class CallNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        CallDebugLogger.info(context, "NotifAction", "Received action=$action")
        when (action) {
            CallNotificationHelper.ACTION_ANSWER_CALL -> {
                ActiveCallManager.answerCurrentCall(context, reason = "notification_button")
                val live = ActiveCallManager.liveCall.value
                CallNotificationHelper.launchCallUi(
                    context = context,
                    phoneNumber = live?.phoneNumber.orEmpty(),
                    autoStartScreening = false,
                    autoAnswered = false,
                    showIncomingUi = false
                )
            }
            CallNotificationHelper.ACTION_DECLINE_CALL,
            CallNotificationHelper.ACTION_HANG_UP_CALL -> {
                ActiveCallManager.rejectOrDisconnect(context, reason = "notification_button")
            }
        }
    }
}
