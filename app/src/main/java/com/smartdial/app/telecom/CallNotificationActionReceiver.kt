package com.smartdial.app.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles action button taps (Speaker, Mute, End, Answer) from the ongoing call notification.
 */
class CallNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallNotificationManager.ACTION_TOGGLE_SPEAKER -> CallManager.toggleSpeaker()
            CallNotificationManager.ACTION_TOGGLE_MUTE -> CallManager.toggleMute()
            CallNotificationManager.ACTION_END_CALL -> CallManager.declineOrEndCall()
            CallNotificationManager.ACTION_ANSWER_CALL -> CallManager.answerCall()
        }
    }
}
