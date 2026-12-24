package com.smartdial.app

import com.smartdial.app.data.photos.ImageOptimizationEngine
import com.smartdial.app.ui.screens.computePortraitGuideRect
import com.smartdial.app.ui.screens.computePortraitSourceCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageOptimizationEngineTest {

    @Test
    fun computeScaledDimensions_preservesPortraitAspectRatio() {
        val result = ImageOptimizationEngine.computeScaledDimensions(3000, 4000, maxLongEdgePx = 1080)
        assertEquals(810, result.width)
        assertEquals(1080, result.height)
    }

    @Test
    fun computeScaledDimensions_preservesLandscapeAspectRatio() {
        val result = ImageOptimizationEngine.computeScaledDimensions(4000, 2000, maxLongEdgePx = 1000)
        assertEquals(1000, result.width)
        assertEquals(500, result.height)
    }

    @Test
    fun computeScaledDimensions_neverUpscalesSmallerImage() {
        val result = ImageOptimizationEngine.computeScaledDimensions(640, 480, maxLongEdgePx = 1080)
        assertEquals(640, result.width)
        assertEquals(480, result.height)
    }

    @Test
    fun computeInSampleSize_downsamplesLargeBitmapsByPowerOfTwo() {
        val sample = ImageOptimizationEngine.computeInSampleSize(6000, 4000, maxLongEdgePx = 1080)
        assertEquals(4, sample)
    }

    @Test
    fun savingsPercent_computesClampedReduction() {
        assertEquals(85, ImageOptimizationEngine.savingsPercent(1_000_000, 150_000))
        assertEquals(0, ImageOptimizationEngine.savingsPercent(100_000, 120_000))
        assertTrue(ImageOptimizationEngine.savingsPercent(1000, 0) in 0..100)
    }

    @Test
    fun computePortraitGuideRect_keepsExact9x16AspectRatio() {
        val box = computePortraitGuideRect(1080f, 1920f)
        val ratio = box.width / box.height
        assertEquals(9f / 16f, ratio, 0.01f)
        assertTrue(box.left >= 0f && box.top >= 0f)
    }

    @Test
    fun computePortraitSourceCrop_staysWithinSourceBounds() {
        val crop = computePortraitSourceCrop(
            bmpWidth = 1600,
            bmpHeight = 1200,
            viewWidth = 1000f,
            viewHeight = 1800f,
            scale = 1.5f,
            panX = 200f,
            panY = -100f
        )
        assertTrue(crop.left >= 0 && crop.top >= 0)
        assertTrue(crop.left + crop.width <= 1600)
        assertTrue(crop.top + crop.height <= 1200)
        assertEquals(9f / 16f, crop.width.toFloat() / crop.height.toFloat(), 0.02f)
    }
}
