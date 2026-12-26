package com.smartdial.app

import com.smartdial.app.data.photos.ContactPhotoCacheManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ContactPhotoPersistenceTest {

    @Test
    fun pickedFileNameRetainsPickedPrefix() {
        val name = ContactPhotoCacheManager.buildPickedFileName("id_42", "webp", 123456789L)
        assertEquals("picked_id_42_123456789.webp", name)
        assertTrue(ContactPhotoCacheManager.isUserPickedPhoto("/data/user/0/com.smartdial.app/files/contact_photos/$name"))
    }

    @Test
    fun detectsUserPickedPhotosInAppDataAndRejectsAutoCachedPhotos() {
        assertTrue(ContactPhotoCacheManager.isUserPickedPhoto("/data/user/0/com.smartdial.app/files/contact_photos/custom.jpg"))
        assertTrue(ContactPhotoCacheManager.isUserPickedPhoto("/data/user/0/com.smartdial.app/cache/contact_photos/picked_id_7_99.webp"))
        assertFalse(ContactPhotoCacheManager.isUserPickedPhoto("/data/user/0/com.smartdial.app/cache/contact_photos/9a1b2c3d4e5f678901234567.webp"))
        assertFalse(ContactPhotoCacheManager.isUserPickedPhoto(null))
        assertFalse(ContactPhotoCacheManager.isUserPickedPhoto(""))
    }

    @Test
    fun lruCacheEvictionLeavesSeparateAppDataDirectoryUntouched() {
        val tempRoot = Files.createTempDirectory("smartdial_photo_test").toFile()
        try {
            val cacheDir = File(tempRoot, "cache/contact_photos").apply { mkdirs() }
            val appDataDir = File(tempRoot, "files/contact_photos").apply { mkdirs() }

            val picked = File(appDataDir, ContactPhotoCacheManager.buildPickedFileName("id_1", "webp", 10L))
            picked.writeBytes(byteArrayOf(1, 2, 3, 4))

            for (i in 0 until 10) {
                val f = File(cacheDir, "cached_$i.webp")
                f.writeBytes(byteArrayOf(5, 6))
                f.setLastModified(1000L + i * 100L)
            }

            val deleted = ContactPhotoCacheManager.enforceDiskCacheLimit(cacheDir, maxFiles = 5)
            assertEquals(5, deleted)
            assertTrue(picked.exists())
            assertEquals(5, cacheDir.listFiles()?.size)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
