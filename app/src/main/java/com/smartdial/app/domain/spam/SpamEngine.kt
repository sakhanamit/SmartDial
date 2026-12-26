package com.smartdial.app.domain.spam

import com.smartdial.app.domain.t9.T9Matcher
import kotlin.math.abs

/**
 * TRAI-designated commercial/service number series in India.
 * Per TRAI Regulation 34A (PR 91/2026 & Sept 2026 amendment), dialer apps MUST NOT
 * auto-tag or auto-block 140, 1600, or 1601 calls as "Spam" — SmartDial only shows
 * neutral informational labels so users remain in control via DND / 1909 or personal block.
 */
enum class IndiaSeriesCategory {
    NONE,
    PROMOTIONAL_140,
    SERVICE_BFSI_1600,
    SERVICE_UTILITY_1601;

    val label: String?
        get() = when (this) {
            NONE -> null
            PROMOTIONAL_140 -> "Promo (140)"
            SERVICE_BFSI_1600 -> "Service (1600)"
            SERVICE_UTILITY_1601 -> "Service (1601)"
        }
}

data class SpamEvaluation(
    val seriesCategory: IndiaSeriesCategory = IndiaSeriesCategory.NONE,
    val isSpamFlag: Boolean = false,
    val shouldBlock: Boolean = false,
    val reason: String? = null
)

data class RecentCallSignal(
    val phoneNumber: String,
    val direction: String,
    val durationSeconds: Long,
    val timestampMillis: Long
)

/**
 * 100% on-device, zero-telemetry spam evaluation engine.
 * Never uploads phone numbers, contacts, or call logs anywhere.
 */
object SpamEngine {

    /**
     * Strips formatting, leading `+91`/`91`/`0` country/trunk prefixes so Indian
     * numbering series (`140`, `1600`, `1601`) and local prefixes match reliably.
     */
    fun stripCountryAndTrunkPrefix(rawNumber: String): String {
        var digits = T9Matcher.numericDigitsOnly(rawNumber)
        if (digits.startsWith("0091") && digits.length > 10) {
            digits = digits.removePrefix("0091")
        } else if (digits.startsWith("91") && digits.length >= 12) {
            digits = digits.removePrefix("91")
        } else if (digits.startsWith("0") && digits.length >= 11) {
            digits = digits.removePrefix("0")
        }
        return digits
    }

    fun canonicalKey(rawNumber: String): String {
        val digits = T9Matcher.numericDigitsOnly(rawNumber)
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun classifyIndiaSeries(rawNumber: String): IndiaSeriesCategory {
        val local = stripCountryAndTrunkPrefix(rawNumber)
        return when {
            local.startsWith("1600") && local.length >= 7 -> IndiaSeriesCategory.SERVICE_BFSI_1600
            local.startsWith("1601") && local.length >= 7 -> IndiaSeriesCategory.SERVICE_UTILITY_1601
            local.startsWith("140") && local.length >= 7 -> IndiaSeriesCategory.PROMOTIONAL_140
            else -> IndiaSeriesCategory.NONE
        }
    }

    /**
     * Detects rapid repeat-call bursts from an unknown number (e.g., robocall redialing
     * or ping-call scams) purely from local call history.
     */
    fun isRepeatCallBurst(
        phoneNumber: String,
        recentCalls: List<RecentCallSignal>,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val targetKey = canonicalKey(phoneNumber)
        if (targetKey.length < 6) return false
        val missedWindowMs = 10L * 60L * 1000L // 10 minutes
        val shortWindowMs = 15L * 60L * 1000L  // 15 minutes

        var missedCount = 0
        var shortCount = 0
        for (call in recentCalls) {
            if (canonicalKey(call.phoneNumber) != targetKey) continue
            val age = abs(nowMillis - call.timestampMillis)
            if (call.direction == "MISSED" && age <= missedWindowMs) {
                missedCount++
            }
            if (call.durationSeconds in 0L..5L && call.direction != "OUTGOING" && age <= shortWindowMs) {
                shortCount++
            }
        }
        return missedCount >= 3 || shortCount >= 4
    }

    /**
     * Detects obviously malformed / spoofed numeric caller IDs (e.g. all repeating digits
     * like `0000000000` or `9999999999`, or impossibly long 16+ digit strings).
     */
    fun isSuspiciousCallerIdFormat(rawNumber: String): Boolean {
        val digits = T9Matcher.numericDigitsOnly(rawNumber)
        if (digits.isEmpty()) return false
        if (digits.length >= 16) return true
        if (digits.length >= 7 && digits.all { it == digits[0] }) return true
        return false
    }

    /**
     * Evaluates an incoming number completely on-device in strict compliance order:
     * 1. TRAI designated series (140/1600/1601) -> neutral label only, never auto-flagged
     * 2. Saved contact -> always safe
     * 3. User custom blocked prefixes -> blocked on user's own device
     * 4. Local read-only community blocklist -> flagged (and optionally auto-blocked)
     * 5. STIR/SHAKEN failure -> flagged as suspected spoofed call
     * 6. Local behavioral burst / suspicious format -> flagged as suspected spam
     */
    fun evaluate(
        rawNumber: String,
        isSavedContact: Boolean,
        stirShakenFailed: Boolean,
        autoBlockEnabled: Boolean,
        customBlockedPrefixes: Set<String>,
        communityBlocklist: Map<String, String>,
        recentCalls: List<RecentCallSignal> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): SpamEvaluation {
        val series = classifyIndiaSeries(rawNumber)
        // Neutral informational label only for TRAI-designated series
        if (series != IndiaSeriesCategory.NONE) {
            return SpamEvaluation(seriesCategory = series)
        }

        // Saved contacts are never flagged by heuristic or community rules
        if (isSavedContact) {
            return SpamEvaluation()
        }

        val rawDigits = T9Matcher.numericDigitsOnly(rawNumber)
        val localDigits = stripCountryAndTrunkPrefix(rawNumber)
        val matchedPrefix = customBlockedPrefixes
            .map { T9Matcher.numericDigitsOnly(it) }
            .filter { it.isNotEmpty() }
            .firstOrNull { prefix ->
                rawDigits.startsWith(prefix) || localDigits.startsWith(prefix)
            }
        if (matchedPrefix != null) {
            return SpamEvaluation(
                isSpamFlag = true,
                shouldBlock = true,
                reason = "Matches your custom blocked prefix ($matchedPrefix)"
            )
        }

        val key = canonicalKey(rawNumber)
        val communityReason = if (key.isNotEmpty()) communityBlocklist[key] else null
        if (communityReason != null) {
            return SpamEvaluation(
                isSpamFlag = true,
                shouldBlock = autoBlockEnabled,
                reason = communityReason.ifBlank { "Listed in local community blocklist" }
            )
        }

        if (stirShakenFailed) {
            return SpamEvaluation(
                isSpamFlag = true,
                shouldBlock = false,
                reason = "Failed carrier caller-ID verification (STIR/SHAKEN)"
            )
        }

        if (isRepeatCallBurst(rawNumber, recentCalls, nowMillis)) {
            return SpamEvaluation(
                isSpamFlag = true,
                shouldBlock = false,
                reason = "Rapid repeat-call burst detected on-device"
            )
        }

        if (isSuspiciousCallerIdFormat(rawNumber)) {
            return SpamEvaluation(
                isSpamFlag = true,
                shouldBlock = false,
                reason = "Suspicious caller-ID format"
            )
        }

        return SpamEvaluation()
    }
}
