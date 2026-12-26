package com.smartdial.app.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import com.smartdial.app.data.local.SmartDialDatabase
import com.smartdial.app.data.repository.DialerRepository
import com.smartdial.app.data.spam.SpamBlocklistCache
import com.smartdial.app.domain.model.CallDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Android Telecom CallScreeningService that inspects incoming numbers against
 * the local Room spam database and high-volume spam pool heuristics in real time.
 */
class SmartDialScreeningService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        val repository = DialerRepository(SmartDialDatabase.getInstance(applicationContext)) { num ->
            SpamBlocklistCache.matchPrefix(applicationContext, num)
        }

        scope.launch {
            val spamInfo = repository.lookupSpam(number)
            val response = if (spamInfo != null && spamInfo.isBlocked) {
                repository.logCall(
                    contactName = "Unknown Number",
                    phoneNumber = number,
                    label = "Blocked Spam",
                    direction = CallDirection.BLOCKED,
                    durationSeconds = 0,
                    isSpam = true,
                    spamReason = spamInfo.reason,
                    isBlocked = true
                )
                CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(false)
                    .setSkipNotification(true)
                    .build()
            } else {
                CallResponse.Builder().build()
            }
            respondToCall(callDetails, response)
        }
    }
}
