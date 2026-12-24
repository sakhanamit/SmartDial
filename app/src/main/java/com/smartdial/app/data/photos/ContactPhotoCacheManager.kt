package com.smartdial.app.data.photos

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.util.LruCache
import com.smartdial.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.max

data class CachedPhotoFile(
    val localPath: String,
    val sizeBytes: Long,
    val contentHash: String
)

/**
 * Silent backend dual-layer (in-memory LRU + 300-photo capped persistent disk) contact photo cache.
 * All synced and saved images pass through [ImageOptimizationEngine] to shrink app data storage
 * while keeping exact aspect ratio, upright orientation, and sharp portrait quality.
 * Automatically evicts least-recently-used files beyond [MAX_DISK_CACHE_FILES] (300 photos)
 * entirely in the backend without exposing cache counters to the UI.
 */
class ContactPhotoCacheManager(private val context: Context) {

    private val cacheDir: File = File(context.cacheDir, "contact_photos").apply { mkdirs() }

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_MEMORY_ENTRIES) {}

    suspend fun cacheFromRemoteUrl(
        mediaItemId: String,
        remoteUrl: String,
        accessToken: String? = null
    ): CachedPhotoFile? = withContext(Dispatchers.IO) {
        val rawBytes = run {
            val sizedUrl = if (remoteUrl.contains("=")) remoteUrl else "$remoteUrl=w1080-h1440-c"
            val conn = runCatching {
                (URL(sizedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    if (!accessToken.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer $accessToken")
                    }
                }
            }.getOrNull() ?: return@withContext null

            try {
                if (conn.responseCode !in 200..299) return@withContext null
                conn.inputStream.use { it.readBytes() }
            } catch (_: Exception) {
                return@withContext null
            } finally {
                conn.disconnect()
            }
        }
        if (rawBytes.isEmpty()) return@withContext null
        val optimized = ImageOptimizationEngine.optimizeBytes(rawBytes)
        if (optimized != null) {
            writeOptimizedToCache(fileForKey(mediaItemId, optimized.extension), optimized)
        } else {
            writeRawBytesToCache(fileForKey(mediaItemId, "jpg"), rawBytes)
        }
    }

    suspend fun cacheFromBundledKey(
        mediaItemId: String,
        bundledKey: String
    ): CachedPhotoFile? = withContext(Dispatchers.IO) {
        val resId = drawableForKey(bundledKey) ?: return@withContext null
        existingFileForKey(mediaItemId)?.let { existing ->
            existing.setLastModified(System.currentTimeMillis())
            return@withContext CachedPhotoFile(
                localPath = existing.absolutePath,
                sizeBytes = existing.length(),
                contentHash = sha256(existing.readBytes())
            )
        }
        val bitmap = BitmapFactory.decodeResource(context.resources, resId) ?: return@withContext null
        val optimized = ImageOptimizationEngine.optimizeBitmapOnly(bitmap)
        writeOptimizedToCache(fileForKey(mediaItemId, optimized.extension), optimized, bitmap)
    }

    /**
     * Caches an optimized contact photo picked directly from Google Photos or the Android Photo Picker.
     */
    suspend fun cacheFromPickedUri(
        contactKey: String,
        uri: Uri
    ): CachedPhotoFile? = withContext(Dispatchers.IO) {
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext null
        if (rawBytes.isEmpty()) return@withContext null

        val optimized = ImageOptimizationEngine.optimizeBytes(rawBytes) ?: return@withContext null
        val stamp = System.currentTimeMillis()
        val targetFile = fileForKey("picked_${contactKey}_$stamp", optimized.extension)
        writeOptimizedToCache(targetFile, optimized)
    }

    /**
     * Caches an already-cropped bitmap from [com.smartdial.app.ui.screens.PhotoCropDialog]
     * using [ImageOptimizationEngine] with a unique timestamped key so Compose recomposes immediately.
     */
    suspend fun cacheFromCroppedBitmap(
        contactKey: String,
        bitmap: Bitmap
    ): CachedPhotoFile? = withContext(Dispatchers.IO) {
        val optimized = ImageOptimizationEngine.optimizeBitmapOnly(bitmap)
        val stamp = System.currentTimeMillis()
        val targetFile = fileForKey("picked_${contactKey}_$stamp", optimized.extension)
        writeOptimizedToCache(targetFile, optimized, bitmap)
    }

    suspend fun cacheFromContactPhoto(
        contactKey: String,
        contactId: Long?,
        photoUriString: String?
    ): CachedPhotoFile? = withContext(Dispatchers.IO) {
        val inputStream = runCatching {
            if (contactId != null && contactId > 0L) {
                val contactUri = ContentUris.withAppendedId(
                    ContactsContract.Contacts.CONTENT_URI,
                    contactId
                )
                ContactsContract.Contacts.openContactPhotoInputStream(
                    context.contentResolver,
                    contactUri,
                    true // prefer high-resolution display photo
                )
            } else null
        }.getOrNull() ?: runCatching {
            if (!photoUriString.isNullOrBlank()) {
                context.contentResolver.openInputStream(Uri.parse(photoUriString))
            } else null
        }.getOrNull() ?: return@withContext null

        val rawBytes = inputStream.use { it.readBytes() }
        if (rawBytes.isEmpty()) return@withContext null

        val optimized = ImageOptimizationEngine.optimizeBytes(rawBytes)
        if (optimized != null) {
            val hash = sha256(optimized.bytes)
            val targetFile = fileForKey("contact_$contactKey", optimized.extension)
            if (targetFile.exists() && targetFile.length() > 0L) {
                val existingHash = runCatching { sha256(targetFile.readBytes()) }.getOrNull()
                if (existingHash == hash) {
                    targetFile.setLastModified(System.currentTimeMillis())
                    return@withContext CachedPhotoFile(
                        localPath = targetFile.absolutePath,
                        sizeBytes = targetFile.length(),
                        contentHash = hash
                    )
                }
            }
            writeOptimizedToCache(targetFile, optimized)
        } else {
            writeRawBytesToCache(fileForKey("contact_$contactKey", "jpg"), rawBytes)
        }
    }

    private fun writeOptimizedToCache(
        targetFile: File,
        optimized: OptimizedImageResult,
        memoryBitmap: Bitmap? = null
    ): CachedPhotoFile? {
        val tmpFile = File(cacheDir, "${targetFile.name}.tmp")
        return try {
            FileOutputStream(tmpFile).use { out ->
                out.write(optimized.bytes)
            }
            moveAtomically(tmpFile, targetFile)
            targetFile.setLastModified(System.currentTimeMillis())
            if (memoryBitmap != null) {
                memoryCache.put(targetFile.absolutePath, memoryBitmap)
            } else {
                memoryCache.remove(targetFile.absolutePath)
            }
            enforceDiskCacheLimit(cacheDir, MAX_DISK_CACHE_FILES)
            CachedPhotoFile(
                localPath = targetFile.absolutePath,
                sizeBytes = optimized.bytes.size.toLong(),
                contentHash = sha256(optimized.bytes)
            )
        } catch (_: Exception) {
            tmpFile.delete()
            null
        }
    }

    private fun writeRawBytesToCache(targetFile: File, bytes: ByteArray): CachedPhotoFile? {
        val tmpFile = File(cacheDir, "${targetFile.name}.tmp")
        return try {
            FileOutputStream(tmpFile).use { it.write(bytes) }
            moveAtomically(tmpFile, targetFile)
            targetFile.setLastModified(System.currentTimeMillis())
            memoryCache.remove(targetFile.absolutePath)
            enforceDiskCacheLimit(cacheDir, MAX_DISK_CACHE_FILES)
            CachedPhotoFile(
                localPath = targetFile.absolutePath,
                sizeBytes = bytes.size.toLong(),
                contentHash = sha256(bytes)
            )
        } catch (_: Exception) {
            tmpFile.delete()
            null
        }
    }

    private fun moveAtomically(tmpFile: File, targetFile: File) {
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    fun loadBitmap(path: String?, maxDimensionPx: Int = HD_MAX_DIMENSION_PX): Bitmap? {
        if (path.isNullOrBlank()) return null
        memoryCache.get(path)?.let { return it }
        val file = File(path)
        if (!file.exists()) return null

        // Touch timestamp for backend LRU eviction ordering
        file.setLastModified(System.currentTimeMillis())

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
        memoryCache.put(path, bmp)
        return bmp
    }

    private fun existingFileForKey(mediaItemId: String): File? {
        val safeName = sha256(mediaItemId.toByteArray()).take(24)
        for (ext in CACHE_EXTENSIONS) {
            val f = File(cacheDir, "$safeName.$ext")
            if (f.exists() && f.length() > 0L) return f
        }
        return null
    }

    fun fileForKey(mediaItemId: String, extension: String = "jpg"): File {
        val safeName = sha256(mediaItemId.toByteArray()).take(24)
        return File(cacheDir, "$safeName.$extension")
    }

    fun totalCacheBytes(): Long = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun cachedFileCount(): Int = cacheDir.listFiles()?.count { isCacheImageFile(it) } ?: 0

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        memoryCache.evictAll()
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        const val MAX_DISK_CACHE_FILES = 300
        private const val MAX_MEMORY_ENTRIES = 32
        private const val HD_MAX_DIMENSION_PX = 1440
        private val CACHE_EXTENSIONS = setOf("webp", "jpg", "jpeg")

        private fun isCacheImageFile(file: File): Boolean =
            file.isFile && CACHE_EXTENSIONS.contains(file.extension.lowercase())

        /**
         * Silently trims the disk cache directory to at most [maxFiles] image entries (.webp/.jpg),
         * removing the least-recently-used files first.
         */
        fun enforceDiskCacheLimit(dir: File, maxFiles: Int = MAX_DISK_CACHE_FILES): Int {
            val files = dir.listFiles { f -> isCacheImageFile(f) } ?: return 0
            if (files.size <= maxFiles) return 0
            val toDelete = files.sortedBy { it.lastModified() }.take(files.size - maxFiles)
            var deleted = 0
            for (file in toDelete) {
                if (file.delete()) deleted++
            }
            return deleted
        }

        fun sha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
            var sample = 1
            val largest = max(width, height)
            while ((largest / sample) > maxDim * 2) {
                sample *= 2
            }
            return sample
        }

        fun drawableForKey(key: String?): Int? = when (key?.lowercase()) {
            "sarah" -> R.drawable.avatar_sarah
            "michael" -> R.drawable.avatar_michael
            "alex" -> R.drawable.avatar_alex
            "david" -> R.drawable.avatar_david
            "elena" -> R.drawable.avatar_elena
            "maya" -> R.drawable.avatar_maya
            "rohan" -> R.drawable.avatar_rohan
            else -> null
        }

        fun formatBytesHuman(bytes: Long): String = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        }
    }
}
