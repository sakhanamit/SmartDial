package com.smartdial.app.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import com.smartdial.app.data.local.SmartDialDatabase
import com.smartdial.app.data.preferences.UserPreferencesRepository
import com.smartdial.app.data.repository.DialerRepository
import com.smartdial.app.data.spam.CommunityBlocklistManager
import com.smartdial.app.domain.model.CallDirection
import com.smartdial.app.domain.spam.RecentCallSignal
import com.smartdial.app.domain.spam.SpamEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 100% on-device, zero-telemetry Android Telecom CallScreeningService.
 * Never uploads phone numbers, contacts, or call logs from the user's phone.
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
        val stirShakenFailed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            callDetails.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED

        val db = SmartDialDatabase.getInstance(applicationContext)
        val repository = DialerRepository(db)
        val prefsRepo = UserPreferencesRepository(applicationContext)
        val blocklistManager = CommunityBlocklistManager(applicationContext)

        scope.launch {
            val userSpam = repository.lookupSpam(number)
            if (userSpam != null && userSpam.isBlocked) {
                repository.logCall(
                    contactName = "Unknown Number",
                    phoneNumber = number,
                    label = "Blocked Spam",
                    direction = CallDirection.BLOCKED,
                    durationSeconds = 0,
                    isSpam = true,
                    spamReason = userSpam.reason,
                    isBlocked = true
                )
                respondToCall(
                    callDetails,
                    CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSkipCallLog(false)
                        .setSkipNotification(true)
                        .build()
                )
                return@launch
            }

            val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
            val isSavedContact = repository.findContactByNumber(number) != null
            val communityMap = if (prefs?.communityBlocklistEnabled != false) {
                blocklistManager.loadCachedMap()
            } else emptyMap()

            val recentSignals = runCatching {
                db.callLogDao().getAll().take(80).map {
                    RecentCallSignal(
                        phoneNumber = it.phoneNumber,
                        direction = it.direction,
                        durationSeconds = it.durationSeconds,
                        timestampMillis = it.timestampMillis
                    )
                }
            }.getOrDefault(emptyList())

            val evaluation = SpamEngine.evaluate(
                rawNumber = number,
                isSavedContact = isSavedContact,
                stirShakenFailed = stirShakenFailed,
                autoBlockEnabled = prefs?.autoBlockSpam ?: true,
                customBlockedPrefixes = prefs?.customBlockedPrefixes ?: emptySet(),
                communityBlocklist = communityMap,
                recentCalls = recentSignals
            )

            val response = when {
                evaluation.shouldBlock -> {
                    val reason = evaluation.reason ?: "Blocked by on-device spam rules"
                    repository.blockNumber(number, reason)
                    CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSkipCallLog(false)
                        .setSkipNotification(true)
                        .build()
                }
                evaluation.isSpamFlag -> {
                    repository.reportSpam(
                        phoneNumber = number,
                        reason = evaluation.reason ?: "Flagged by on-device spam rules"
                    )
                    CallResponse.Builder().build()
                }
                else -> CallResponse.Builder().build()
            }
            respondToCall(callDetails, response)
        }
    }
}
