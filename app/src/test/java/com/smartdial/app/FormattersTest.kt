package com.smartdial.app

import com.smartdial.app.ui.components.formatCallDurationHuman
import com.smartdial.app.ui.components.formatDialQueryDisplay
import com.smartdial.app.ui.components.formatDurationTimer
import com.smartdial.app.ui.components.stripPhoneHyphens
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun formatDurationTimer_formatsMmSsAndHours() {
        assertEquals("00:01", formatDurationTimer(1))
        assertEquals("00:42", formatDurationTimer(42))
        assertEquals("02:14", formatDurationTimer(134))
        assertEquals("1:01:05", formatDurationTimer(3665))
    }

    @Test
    fun formatCallDurationHuman_formatsCompactText() {
        assertEquals("", formatCallDurationHuman(0))
        assertEquals("42s", formatCallDurationHuman(42))
        assertEquals("2m 14s", formatCallDurationHuman(134))
        assertEquals("1h 1m", formatCallDurationHuman(3665))
    }

    @Test
    fun formatDialQueryDisplay_keepsRawDigitsWithoutHyphens() {
        assertEquals("736", formatDialQueryDisplay("736"))
        assertEquals("9760363", formatDialQueryDisplay("976-036-3"))
        assertEquals("2325567280", formatDialQueryDisplay("232-556-7280"))
        assertEquals("+919760363123", formatDialQueryDisplay("+91 97603-63123"))
        assertEquals("*#06#", formatDialQueryDisplay("*#06#"))
    }

    @Test
    fun stripPhoneHyphens_removesFormattingCharacters() {
        assertEquals("+12325567280", stripPhoneHyphens("+1 (232) 556-7280"))
        assertEquals("+917906961281", stripPhoneHyphens("+91 79069-61281"))
    }
}
