package com.smartdial.app

import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.t9.T9Matcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class T9MatcherTest {

    private val sampleContacts = listOf(
        Contact(id = 1, name = "Sarah Jenkins", phoneNumber = "+1 (232) 556-7280", label = "Mobile", avatarKey = "sarah", isFavorite = true),
        Contact(id = 2, name = "Michael Chen", phoneNumber = "+1 (232) 556-7394", label = "Mobile", avatarKey = "michael", isFavorite = true),
        Contact(id = 3, name = "Alex Rodriguez", phoneNumber = "+1 (232) 556-7780", label = "Mobile", avatarKey = "alex", isFavorite = true),
        Contact(id = 4, name = "Senna Brooks", phoneNumber = "+1 (650) 736-8190", label = "Home", avatarKey = null, isFavorite = false),
        Contact(id = 5, name = "David Miller", phoneNumber = "+1 (233) 556-7780", label = "Work", avatarKey = "david", isFavorite = false)
    )

    @Test
    fun charToDigit_mapsStandardKeypadLetters() {
        assertEquals('2', T9Matcher.charToDigit('A'))
        assertEquals('2', T9Matcher.charToDigit('c'))
        assertEquals('7', T9Matcher.charToDigit('S'))
        assertEquals('9', T9Matcher.charToDigit('z'))
        assertEquals('0', T9Matcher.charToDigit('0'))
    }

    @Test
    fun search_matchesFirstNameT9Prefix() {
        val results = T9Matcher.search("727", sampleContacts) // S-A-R
        assertTrue(results.isNotEmpty())
        assertEquals("Sarah Jenkins", results.first().contact.name)
        assertEquals(listOf(0..2), results.first().matchedNameRanges)
    }

    @Test
    fun search_matchesLastNameWordStart() {
        val results = T9Matcher.search("763", sampleContacts) // R-O-D in Rodriguez
        assertTrue(results.any { it.contact.name == "Alex Rodriguez" })
        val alex = results.first { it.contact.name == "Alex Rodriguez" }
        assertEquals(listOf(5..7), alex.matchedNameRanges)
    }

    @Test
    fun search_matchesInitials() {
        val results = T9Matcher.search("75", sampleContacts) // S-J -> Sarah Jenkins
        assertTrue(results.any { it.contact.name == "Sarah Jenkins" })
    }

    @Test
    fun search_matchesPhoneNumberDigits() {
        val results = T9Matcher.search("736", sampleContacts) // appears in Senna Brooks phone number
        assertTrue(results.any { it.contact.name == "Senna Brooks" })
        val senna = results.first { it.contact.name == "Senna Brooks" }
        assertTrue(senna.matchedNumberRanges.isNotEmpty())
    }

    @Test
    fun search_emptyQueryPrioritizesFavorites() {
        val results = T9Matcher.search("", sampleContacts)
        assertEquals(5, results.size)
        assertTrue(results.take(3).all { it.contact.isFavorite })
    }

    @Test
    fun search_matchesHyphenatedAndCountryCodeNumbersWithoutHyphens() {
        val indianContacts = listOf(
            Contact(id = 10, name = "Kanwar Pal Chaudhary", phoneNumber = "+91 97603-63123", label = "Mobile")
        )
        val rawMatch = T9Matcher.search("9760363", indianContacts)
        assertEquals(1, rawMatch.size)
        assertEquals("Kanwar Pal Chaudhary", rawMatch.first().contact.name)

        val zeroPrefixMatch = T9Matcher.search("09760363", indianContacts)
        assertEquals(1, zeroPrefixMatch.size)
        assertEquals("Kanwar Pal Chaudhary", zeroPrefixMatch.first().contact.name)
    }

    @Test
    fun search_matchesMergedAdditionalPhoneNumbers() {
        val merged = listOf(
            Contact(
                id = 20,
                name = "Rohan Sharma",
                phoneNumber = "+919876543210",
                additionalNumbers = listOf("+919988776655", "01123456789"),
                label = "Mobile"
            )
        )
        val matchSecondary = T9Matcher.search("998877", merged)
        assertEquals(1, matchSecondary.size)
        assertEquals("Rohan Sharma", matchSecondary.first().contact.name)

        val matchLandline = T9Matcher.search("234567", merged)
        assertEquals(1, matchLandline.size)
        assertEquals("Rohan Sharma", matchLandline.first().contact.name)
    }
}
