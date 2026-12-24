package com.smartdial.app

import com.smartdial.app.data.device.DeviceTelephonySync
import com.smartdial.app.data.photos.ContactPhotoCacheManager
import com.smartdial.app.data.photos.SmartPhotoMatcher
import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.ContactAccountSource
import com.smartdial.app.domain.model.GooglePhotosMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SmartPhotoMatcherTest {

    private val maya = Contact(id = 1, name = "Maya Patel", phoneNumber = "+1 (415) 890-3321", email = "maya.patel@example.com")
    private val rohan = Contact(id = 2, name = "Rohan Sharma", phoneNumber = "+1 (415) 736-2045")

    @Test
    fun matchForContact_scoresFaceClusterAndHighResPortraitHighest() {
        val now = System.currentTimeMillis()
        val candidates = listOf(
            GooglePhotosMediaItem(
                mediaItemId = "unrelated",
                fileName = "IMG_dog_beach.jpg",
                description = "Golden retriever playing",
                faceClusterLabel = "Other Person",
                widthPx = 1080,
                heightPx = 1440,
                capturedAtMillis = now
            ),
            GooglePhotosMediaItem(
                mediaItemId = "maya_best",
                fileName = "IMG_Maya_Patel_Portrait.jpg",
                description = "Park portrait of Maya Patel",
                faceClusterLabel = "Maya Patel",
                widthPx = 1080,
                heightPx = 1440,
                capturedAtMillis = now
            )
        )

        val matches = SmartPhotoMatcher.matchForContact(maya, candidates)
        assertEquals(1, matches.size)
        assertEquals("maya_best", matches.first().mediaItem.mediaItemId)
        assertTrue(matches.first().confidence >= 0.90f)
        assertTrue(matches.first().reasons.contains("Face group match"))
        assertTrue(matches.first().reasons.contains("High-res portrait"))
    }

    @Test
    fun buildSuggestions_assignsEachContactBestPhoto() {
        val now = System.currentTimeMillis()
        val media = listOf(
            GooglePhotosMediaItem("m1", "Maya_Patel.jpg", bundledKey = "maya", faceClusterLabel = "Maya Patel", capturedAtMillis = now),
            GooglePhotosMediaItem("r1", "Rohan_Sharma.jpg", bundledKey = "rohan", faceClusterLabel = "Rohan Sharma", capturedAtMillis = now)
        )

        val suggestions = SmartPhotoMatcher.buildSuggestions(listOf(maya, rohan), media, nowMillis = now)
        assertEquals(2, suggestions.size)
        assertEquals("m1", suggestions.first { it.contactId == 1L }.mediaItemId)
        assertEquals("r1", suggestions.first { it.contactId == 2L }.mediaItemId)
    }

    @Test
    fun formatBytesHuman_formatsReadableSizes() {
        assertEquals("512 B", ContactPhotoCacheManager.formatBytesHuman(512))
        assertEquals("42 KB", ContactPhotoCacheManager.formatBytesHuman(42 * 1024L))
        assertEquals("2.5 MB", ContactPhotoCacheManager.formatBytesHuman((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun calculateInSampleSize_downsamplesOversizedImages() {
        assertEquals(1, ContactPhotoCacheManager.calculateInSampleSize(1080, 1440, 1440))
        assertEquals(4, ContactPhotoCacheManager.calculateInSampleSize(6000, 4000, 1440))
    }

    @Test
    fun enforceDiskCacheLimit_evictsLeastRecentlyUsedBeyond300() {
        val tempDir = Files.createTempDirectory("smartdial_cache_test").toFile()
        try {
            val baseTime = 1_700_000_000_000L
            for (i in 1..305) {
                val f = File(tempDir, "photo_$i.jpg")
                f.writeText("img$i")
                f.setLastModified(baseTime + i * 1000L)
            }
            val deleted = ContactPhotoCacheManager.enforceDiskCacheLimit(tempDir, maxFiles = 300)
            assertEquals(5, deleted)
            assertEquals(300, tempDir.listFiles()?.size)
            assertFalse(File(tempDir, "photo_1.jpg").exists())
            assertFalse(File(tempDir, "photo_5.jpg").exists())
            assertTrue(File(tempDir, "photo_6.jpg").exists())
            assertTrue(File(tempDir, "photo_305.jpg").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun classifyAccountSource_detectsGoogleSimAndPhone() {
        assertEquals(ContactAccountSource.GOOGLE, DeviceTelephonySync.classifyAccountSource("com.google"))
        assertEquals(ContactAccountSource.SIM, DeviceTelephonySync.classifyAccountSource("com.android.sim"))
        assertEquals(ContactAccountSource.SIM, DeviceTelephonySync.classifyAccountSource("vnd.sec.contact.sim"))
        assertEquals(ContactAccountSource.SIM, DeviceTelephonySync.classifyAccountSource("USIM"))
        assertEquals(ContactAccountSource.PHONE, DeviceTelephonySync.classifyAccountSource("com.android.localphone"))
        assertEquals(ContactAccountSource.PHONE, DeviceTelephonySync.classifyAccountSource(null))
    }
}
