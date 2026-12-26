package com.smartdial.app

import com.smartdial.app.data.device.DeviceTelephonySync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogDeduplicationTest {

    @Test
    fun detectsExactDuplicateCallLogsAcrossCountryCodeFormats() {
        val ts = 1_766_581_740_000L
        assertTrue(
            DeviceTelephonySync.areDuplicateCallLogs(
                "+919760363717", "INCOMING", 33L, ts,
                "9760363717", "INCOMING", 33L, ts
            )
        )
        assertTrue(
            DeviceTelephonySync.areDuplicateCallLogs(
                "09760363717", "OUTGOING", 27L, ts,
                "+91 97603-63717", "OUTGOING", 27L, ts + 4_000L
            )
        )
    }

    @Test
    fun detectsStartVsEndTimestampOffsetForSameRealCall() {
        val start = 1_766_581_740_000L
        val end = start + 33_000L // CallManager logs at end-of-call; CallLog stores start-of-call
        assertTrue(
            DeviceTelephonySync.areDuplicateCallLogs(
                "9760363717", "INCOMING", 33L, start,
                "9760363717", "INCOMING", 33L, end
            )
        )
    }

    @Test
    fun keepsDistinctCallsSeparate() {
        val ts = 1_766_581_740_000L
        // Different duration
        assertFalse(
            DeviceTelephonySync.areDuplicateCallLogs(
                "9760363717", "INCOMING", 33L, ts,
                "9760363717", "INCOMING", 48L, ts
            )
        )
        // Different direction
        assertFalse(
            DeviceTelephonySync.areDuplicateCallLogs(
                "9760363717", "INCOMING", 33L, ts,
                "9760363717", "OUTGOING", 33L, ts
            )
        )
        // Same missed call 2 minutes apart
        assertFalse(
            DeviceTelephonySync.areDuplicateCallLogs(
                "9760363717", "MISSED", 0L, ts,
                "9760363717", "MISSED", 0L, ts + 120_000L
            )
        )
    }

    @Test
    fun signatureNormalizesPhoneNumber() {
        val ts = 1_766_581_740_000L
        assertEquals(
            DeviceTelephonySync.callLogDedupeSignature("+919412024000", "OUTGOING", 27L, ts),
            DeviceTelephonySync.callLogDedupeSignature("09412024000", "OUTGOING", 27L, ts)
        )
    }
}
