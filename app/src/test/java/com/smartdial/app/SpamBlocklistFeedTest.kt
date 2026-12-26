package com.smartdial.app

import com.smartdial.app.data.spam.SpamBlocklistFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamBlocklistFeedTest {

    @Test
    fun parseValidFeedWithEntriesAndPrefixes() {
        val json = """
            {
              "version": 2,
              "updatedAt": "2026-12-26",
              "entries": [
                {
                  "number": "+91 140-999-8888",
                  "reason": "Telemarketing / Spam Pool",
                  "action": "warn"
                },
                {
                  "number": "9876543210",
                  "reason": "Reported Scam Caller",
                  "action": "block"
                },
                {
                  "number": "123",
                  "reason": "Too short, should be skipped",
                  "action": "block"
                }
              ],
              "prefixes": [
                {
                  "prefix": "140",
                  "reason": "Registered telemarketer series (India)",
                  "action": "warn"
                },
                {
                  "prefix": "12",
                  "reason": "Too short, should be skipped",
                  "action": "block"
                }
              ]
            }
        """.trimIndent()

        val feed = SpamBlocklistFeed.parseOrNull(json)
        assertNotNull(feed)
        assertEquals(2, feed!!.version)
        assertEquals("2026-12-26", feed.updatedAt)
        assertEquals(2, feed.entries.size)
        assertEquals("911409998888", feed.entries[0].normalizedNumber)
        assertFalse(feed.entries[0].block)
        assertEquals("9876543210", feed.entries[1].normalizedNumber)
        assertTrue(feed.entries[1].block)

        assertEquals(1, feed.prefixes.size)
        assertEquals("140", feed.prefixes[0].prefix)
        assertFalse(feed.prefixes[0].block)
    }

    @Test
    fun matchPrefixHandlesCountryCodeAndTrunkZero() {
        val feed = SpamBlocklistFeed.parseOrNull(
            """
            {
              "version": 1,
              "updatedAt": "2026-12-26",
              "entries": [],
              "prefixes": [
                { "prefix": "140", "reason": "Telemarketer", "action": "warn" }
              ]
            }
            """.trimIndent()
        )!!

        assertNotNull(feed.matchPrefix("1409998888"))
        assertNotNull(feed.matchPrefix("+91 140 999 8888"))
        assertNotNull(feed.matchPrefix("01409998888"))
        assertNull(feed.matchPrefix("+91 98765 43210"))
    }

    @Test
    fun canOverwriteSourcePreservesUserOverrides() {
        assertTrue(SpamBlocklistFeed.canOverwriteSource(null))
        assertTrue(SpamBlocklistFeed.canOverwriteSource(SpamBlocklistFeed.SOURCE_REMOTE_FEED))
        assertFalse(SpamBlocklistFeed.canOverwriteSource(SpamBlocklistFeed.SOURCE_USER))
        assertFalse(SpamBlocklistFeed.canOverwriteSource(SpamBlocklistFeed.SOURCE_USER_ALLOWED))
    }

    @Test
    fun encodeAndDecodePrefixesRoundTripsCleanly() {
        val original = SpamBlocklistFeed.parseOrNull(
            """
            {
              "version": 1,
              "updatedAt": "2026-12-26",
              "entries": [],
              "prefixes": [
                { "prefix": "140", "reason": "Telemarketer (India)", "action": "warn" },
                { "prefix": "160", "reason": "Service call", "action": "block" }
              ]
            }
            """.trimIndent()
        )!!.prefixes

        val encoded = SpamBlocklistFeed.encodePrefixes(original)
        val decoded = SpamBlocklistFeed.decodePrefixes(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun malformedJsonReturnsNull() {
        assertNull(SpamBlocklistFeed.parseOrNull("not json"))
        assertNull(SpamBlocklistFeed.parseOrNull("{\"version\": }"))
    }
}
