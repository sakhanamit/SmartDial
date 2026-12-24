package com.smartdial.app.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.smartdial.app.CallActivity

/**
 * Android Telecom InCallService bound when SmartDial is selected as the default phone app.
 * Routes active/incoming calls into [CallManager] and launches [CallActivity].
 */
class SmartDialInCallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        CallManager.attachInCallService(this)
    }

    override fun onDestroy() {
        CallNotificationManager.cancel(this, this)
        CallManager.attachInCallService(null)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.onTelecomCallAdded(call)
        val intent = Intent(this, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.onTelecomCallRemoved(call)
    }

    @Deprecated("Deprecated in API 34 in favor of CallEndpoint; retained for minSdk 26 compatibility")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.onAudioStateChanged(audioState)
    }
}
