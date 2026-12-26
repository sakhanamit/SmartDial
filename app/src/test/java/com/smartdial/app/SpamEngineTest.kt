package com.smartdial.app

import com.smartdial.app.domain.spam.IndiaSeriesCategory
import com.smartdial.app.domain.spam.RecentCallSignal
import com.smartdial.app.domain.spam.SpamEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamEngineTest {

    @Test
    fun classifyIndiaSeries_identifiesTraiSeriesWithCountryAndTrunkPrefixes() {
        assertEquals(IndiaSeriesCategory.PROMOTIONAL_140, SpamEngine.classifyIndiaSeries("1408881234"))
        assertEquals(IndiaSeriesCategory.PROMOTIONAL_140, SpamEngine.classifyIndiaSeries("+91 140-888-1234"))
        assertEquals(IndiaSeriesCategory.PROMOTIONAL_140, SpamEngine.classifyIndiaSeries("01408881234"))
        assertEquals(IndiaSeriesCategory.SERVICE_BFSI_1600, SpamEngine.classifyIndiaSeries("+911600123456"))
        assertEquals(IndiaSeriesCategory.SERVICE_BFSI_1600, SpamEngine.classifyIndiaSeries("00911600123456"))
        assertEquals(IndiaSeriesCategory.SERVICE_UTILITY_1601, SpamEngine.classifyIndiaSeries("1601987654"))
        assertEquals(IndiaSeriesCategory.NONE, SpamEngine.classifyIndiaSeries("+919876543210"))
    }

    @Test
    fun evaluate_traiSeriesNeverAutoFlaggedOrBlockedEvenIfInPrefixOrBlocklist() {
        val result = SpamEngine.evaluate(
            rawNumber = "+911409998888",
            isSavedContact = false,
            stirShakenFailed = true,
            autoBlockEnabled = true,
            customBlockedPrefixes = setOf("140"),
            communityBlocklist = mapOf("1409998888" to "Telemarketer")
        )
        assertEquals(IndiaSeriesCategory.PROMOTIONAL_140, result.seriesCategory)
        assertFalse(result.isSpamFlag)
        assertFalse(result.shouldBlock)
        assertNull(result.reason)
    }

    @Test
    fun evaluate_savedContactIsAlwaysSafe() {
        val result = SpamEngine.evaluate(
            rawNumber = "+919876543210",
            isSavedContact = true,
            stirShakenFailed = true,
            autoBlockEnabled = true,
            customBlockedPrefixes = setOf("9876"),
            communityBlocklist = mapOf("9876543210" to "Reported")
        )
        assertEquals(IndiaSeriesCategory.NONE, result.seriesCategory)
        assertFalse(result.isSpamFlag)
        assertFalse(result.shouldBlock)
    }

    @Test
    fun evaluate_customBlockedPrefixBlocksLocally() {
        val result = SpamEngine.evaluate(
            rawNumber = "+919112223333",
            isSavedContact = false,
            stirShakenFailed = false,
            autoBlockEnabled = false,
            customBlockedPrefixes = setOf("9112"),
            communityBlocklist = emptyMap()
        )
        assertTrue(result.isSpamFlag)
        assertTrue(result.shouldBlock)
        assertTrue(result.reason!!.contains("9112"))
    }

    @Test
    fun evaluate_communityBlocklistRespectsAutoBlockToggle() {
        val warnOnly = SpamEngine.evaluate(
            rawNumber = "+919988776655",
            isSavedContact = false,
            stirShakenFailed = false,
            autoBlockEnabled = false,
            customBlockedPrefixes = emptySet(),
            communityBlocklist = mapOf("9988776655" to "Loan scam")
        )
        assertTrue(warnOnly.isSpamFlag)
        assertFalse(warnOnly.shouldBlock)
        assertEquals("Loan scam", warnOnly.reason)

        val blocked = SpamEngine.evaluate(
            rawNumber = "9988776655",
            isSavedContact = false,
            stirShakenFailed = false,
            autoBlockEnabled = true,
            customBlockedPrefixes = emptySet(),
            communityBlocklist = mapOf("9988776655" to "Loan scam")
        )
        assertTrue(blocked.isSpamFlag)
        assertTrue(blocked.shouldBlock)
    }

    @Test
    fun evaluate_stirShakenFailureFlagsWithoutAutoBlocking() {
        val result = SpamEngine.evaluate(
            rawNumber = "+919000012345",
            isSavedContact = false,
            stirShakenFailed = true,
            autoBlockEnabled = true,
            customBlockedPrefixes = emptySet(),
            communityBlocklist = emptyMap()
        )
        assertTrue(result.isSpamFlag)
        assertFalse(result.shouldBlock)
        assertTrue(result.reason!!.contains("STIR/SHAKEN"))
    }

    @Test
    fun isRepeatCallBurst_detectsRapidMissedCallsWithinWindow() {
        val now = 1_700_000_000_000L
        val calls = listOf(
            RecentCallSignal("+919811112222", "MISSED", 0, now - 2 * 60_000L),
            RecentCallSignal("9811112222", "MISSED", 0, now - 5 * 60_000L),
            RecentCallSignal("+91 98111 12222", "MISSED", 0, now - 9 * 60_000L)
        )
        assertTrue(SpamEngine.isRepeatCallBurst("9811112222", calls, now))

        val oldCalls = calls.map { it.copy(timestampMillis = now - 30 * 60_000L) }
        assertFalse(SpamEngine.isRepeatCallBurst("9811112222", oldCalls, now))
    }

    @Test
    fun isSuspiciousCallerIdFormat_detectsRepeatingAndOversizedNumbers() {
        assertTrue(SpamEngine.isSuspiciousCallerIdFormat("0000000000"))
        assertTrue(SpamEngine.isSuspiciousCallerIdFormat("999999999"))
        assertTrue(SpamEngine.isSuspiciousCallerIdFormat("12345678901234567"))
        assertFalse(SpamEngine.isSuspiciousCallerIdFormat("+919876543210"))
        assertFalse(SpamEngine.isSuspiciousCallerIdFormat("1909"))
    }
}
