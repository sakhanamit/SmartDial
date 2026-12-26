package com.smartdial.app

import com.smartdial.app.data.device.DeviceTelephonySync
import com.smartdial.app.domain.model.ContactAccountSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactDeduplicationTest {

    @Test
    fun keepsTwoDistinctGoogleAccountsSeparate() {
        assertFalse(
            DeviceTelephonySync.shouldMergeContactAccounts(
                ContactAccountSource.GOOGLE, "personal@gmail.com",
                ContactAccountSource.GOOGLE, "work@gmail.com"
            )
        )
    }

    @Test
    fun mergesSameGoogleAccountCaseInsensitive() {
        assertTrue(
            DeviceTelephonySync.shouldMergeContactAccounts(
                ContactAccountSource.GOOGLE, "User@Gmail.com",
                ContactAccountSource.GOOGLE, "user@gmail.com"
            )
        )
    }

    @Test
    fun mergesGoogleAndPhoneOrSimSymmetrically() {
        // Google seen first, then Phone/WhatsApp with null accountName
        assertTrue(
            DeviceTelephonySync.shouldMergeContactAccounts(
                ContactAccountSource.GOOGLE, "user@gmail.com",
                ContactAccountSource.PHONE, null
            )
        )
        // Phone seen first, then Google
        assertTrue(
            DeviceTelephonySync.shouldMergeContactAccounts(
                ContactAccountSource.PHONE, null,
                ContactAccountSource.GOOGLE, "user@gmail.com"
            )
        )
        // Google and SIM
        assertTrue(
            DeviceTelephonySync.shouldMergeContactAccounts(
                ContactAccountSource.GOOGLE, "user@gmail.com",
                ContactAccountSource.SIM, "SIM 1"
            )
        )
    }

    @Test
    fun canonicalKeyIgnoresCountryCodeAndHyphens() {
        assertEquals(
            DeviceTelephonySync.canonicalNumberKey("+91 98765-43210"),
            DeviceTelephonySync.canonicalNumberKey("09876543210")
        )
        assertEquals("9876543210", DeviceTelephonySync.canonicalNumberKey("+919876543210"))
    }
}
