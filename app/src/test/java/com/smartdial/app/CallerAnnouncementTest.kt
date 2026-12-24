package com.smartdial.app

import com.smartdial.app.domain.model.AnnouncementLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallerAnnouncementTest {

    @Test
    fun allLanguages_includeCallerNameAndDistinctSpamPhrase() {
        assertEquals(11, AnnouncementLanguage.entries.size)
        for (lang in AnnouncementLanguage.entries) {
            val normal = lang.formatAnnouncement("Sarah Jenkins", isSpam = false)
            val spam = lang.formatAnnouncement("Sarah Jenkins", isSpam = true)
            assertTrue("${lang.name} normal missing caller name", normal.contains("Sarah Jenkins"))
            assertTrue("${lang.name} spam missing caller name", spam.contains("Sarah Jenkins"))
            assertTrue("${lang.name} spam should differ from normal", normal != spam)
        }
    }

    @Test
    fun hindiAndTamil_produceExpectedLocalizedTemplates() {
        assertEquals(
            "Sarah Jenkins का कॉल आ रहा है",
            AnnouncementLanguage.HINDI.formatAnnouncement("Sarah Jenkins", isSpam = false)
        )
        assertEquals(
            "Sarah Jenkins அழைக்கிறார்",
            AnnouncementLanguage.TAMIL.formatAnnouncement("Sarah Jenkins", isSpam = false)
        )
    }

    @Test
    fun formatSpokenCaller_spacesDigitsForPhoneNumbersAndKeepsNames() {
        assertEquals("Maya Patel", AnnouncementLanguage.formatSpokenCaller("Maya Patel"))
        assertEquals("9 8 7 6 5 4 3 2 1 0", AnnouncementLanguage.formatSpokenCaller("+98765-43210"))
        assertEquals("Unknown Caller", AnnouncementLanguage.formatSpokenCaller("   "))
    }
}
