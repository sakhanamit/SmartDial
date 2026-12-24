package com.smartdial.app.data.photos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class OptimizedImageResult(
    val bytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    val qualityUsed: Int,
    val extension: String,
    val originalBytes: Int
) {
    val savedPercent: Int
        get() = ImageOptimizationEngine.savingsPercent(originalBytes, bytes.size)
}

/**
 * Aspect-ratio-preserving image compression engine designed to shrink synced and saved
 * contact photos for SmartDial app data without distorting faces or degrading clarity.
 *
 * Pipeline:
 * 1. Reads original bounds (`inJustDecodeBounds`) and EXIF orientation.
 * 2. Decodes using power-of-two `inSampleSize` to keep peak RAM low.
 * 3. Applies EXIF rotation/flip so portrait photos stay upright.
 * 4. Scales strictly proportionally to fit within [maxLongEdgePx] (never stretches or upscales).
 * 5. Encodes with adaptive quality stepping (WebP lossy on API 30+ / JPEG fallback) until
 *    the output fits under [targetMaxBytes] while keeping quality >= [minQuality].
 */
object ImageOptimizationEngine {

    const val DEFAULT_MAX_LONG_EDGE_PX = 1080
    const val DEFAULT_TARGET_MAX_BYTES = 180 * 1024 // ~180 KB per full-screen HD contact photo
    const val DEFAULT_MAX_QUALITY = 88
    const val DEFAULT_MIN_QUALITY = 58
    const val QUALITY_STEP = 6

    data class ScaledSize(val width: Int, val height: Int)

    /**
     * Pure-Kotlin proportional dimension calculator.
     * Ensures the longer side is <= [maxLongEdgePx] while preserving exact aspect ratio.
     * Never upscales images that already fit inside [maxLongEdgePx].
     */
    fun computeScaledDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxLongEdgePx: Int = DEFAULT_MAX_LONG_EDGE_PX
    ): ScaledSize {
        if (srcWidth <= 0 || srcHeight <= 0 || maxLongEdgePx <= 0) {
            return ScaledSize(srcWidth.coerceAtLeast(1), srcHeight.coerceAtLeast(1))
        }
        val longEdge = max(srcWidth, srcHeight)
        if (longEdge <= maxLongEdgePx) {
            return ScaledSize(srcWidth, srcHeight)
        }
        val scale = maxLongEdgePx.toDouble() / longEdge.toDouble()
        val newW = (srcWidth * scale).roundToInt().coerceAtLeast(1)
        val newH = (srcHeight * scale).roundToInt().coerceAtLeast(1)
        return ScaledSize(newW, newH)
    }

    /**
     * Pure-Kotlin power-of-two decode sample factor matching [maxLongEdgePx].
     */
    fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxLongEdgePx: Int): Int {
        var sample = 1
        val longEdge = max(srcWidth, srcHeight)
        while ((longEdge / sample) > maxLongEdgePx * 2) {
            sample *= 2
        }
        return sample
    }

    /**
     * Pure-Kotlin percentage saved helper (clamped 0..100).
     */
    fun savingsPercent(originalBytes: Int, optimizedBytes: Int): Int {
        if (originalBytes <= 0 || optimizedBytes >= originalBytes) return 0
        return (((originalBytes - optimizedBytes).toDouble() / originalBytes.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }

    /**
     * Optimizes raw image bytes (from Google Photos, Android Contacts, or Photo Picker).
     */
    fun optimizeBytes(
        rawBytes: ByteArray,
        maxLongEdgePx: Int = DEFAULT_MAX_LONG_EDGE_PX,
        targetMaxBytes: Int = DEFAULT_TARGET_MAX_BYTES,
        maxQuality: Int = DEFAULT_MAX_QUALITY,
        minQuality: Int = DEFAULT_MIN_QUALITY
    ): OptimizedImageResult? {
        if (rawBytes.isEmpty()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxLongEdgePx)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        val orientation = readExifOrientation(rawBytes)
        val oriented = applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) decoded.recycle()

        val result = optimizeBitmap(
            source = oriented,
            maxLongEdgePx = maxLongEdgePx,
            targetMaxBytes = targetMaxBytes,
            maxQuality = maxQuality,
            minQuality = minQuality,
            originalBytes = rawBytes.size
        )
        if (oriented !== result.first) oriented.recycle()
        return result.second
    }

    /**
     * Optimizes an already-decoded [Bitmap] (e.g. from the in-app cropper).
     */
    fun optimizeBitmapOnly(
        source: Bitmap,
        maxLongEdgePx: Int = DEFAULT_MAX_LONG_EDGE_PX,
        targetMaxBytes: Int = DEFAULT_TARGET_MAX_BYTES,
        maxQuality: Int = DEFAULT_MAX_QUALITY,
        minQuality: Int = DEFAULT_MIN_QUALITY
    ): OptimizedImageResult {
        val approxOriginal = source.allocationByteCount
        val (scaled, result) = optimizeBitmap(
            source = source,
            maxLongEdgePx = maxLongEdgePx,
            targetMaxBytes = targetMaxBytes,
            maxQuality = maxQuality,
            minQuality = minQuality,
            originalBytes = approxOriginal
        )
        if (scaled !== source) scaled.recycle()
        return result
    }

    private fun optimizeBitmap(
        source: Bitmap,
        maxLongEdgePx: Int,
        targetMaxBytes: Int,
        maxQuality: Int,
        minQuality: Int,
        originalBytes: Int
    ): Pair<Bitmap, OptimizedImageResult> {
        val target = computeScaledDimensions(source.width, source.height, maxLongEdgePx)
        val scaled = if (target.width != source.width || target.height != source.height) {
            Bitmap.createScaledBitmap(source, target.width, target.height, true)
        } else {
            source
        }

        val (format, ext) = preferredCompressFormat()
        val out = ByteArrayOutputStream()
        var quality = maxQuality
        var bestBytes: ByteArray

        while (true) {
            out.reset()
            scaled.compress(format, quality, out)
            bestBytes = out.toByteArray()
            if (bestBytes.size <= targetMaxBytes || quality <= minQuality) {
                break
            }
            quality = (quality - QUALITY_STEP).coerceAtLeast(minQuality)
        }

        return scaled to OptimizedImageResult(
            bytes = bestBytes,
            widthPx = scaled.width,
            heightPx = scaled.height,
            qualityUsed = quality,
            extension = ext,
            originalBytes = originalBytes
        )
    }

    private fun preferredCompressFormat(): Pair<Bitmap.CompressFormat, String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY to "webp"
        } else {
            Bitmap.CompressFormat.JPEG to "jpg"
        }
    }

    private fun readExifOrientation(rawBytes: ByteArray): Int = runCatching {
        ByteArrayInputStream(rawBytes).use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}
