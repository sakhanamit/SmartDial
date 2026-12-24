package com.smartdial.app.ui.components

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.smartdial.app.ui.theme.LocalSmartDialColors

/**
 * Glassmorphic bottom control tray with **50% opacity background blur** applied strictly
 * inside the clipped bottom tray bounds (matching `07_dialer_blur_50_tray.png`).
 *
 * Supports both bundled drawable backdrops and offline disk-cached Google Photos bitmaps.
 */
@Composable
fun BlurredBottomTray(
    modifier: Modifier = Modifier,
    @DrawableRes backdropDrawableRes: Int? = null,
    backdropBitmap: ImageBitmap? = null,
    overlayTint: Color? = null,
    applyBlur: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val customColors = LocalSmartDialColors.current
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val glassColor = overlayTint ?: customColors.trayGlassColor
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 28.dp)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        customColors.trayBorderColor,
                        Color.Transparent
                    )
                ),
                shape = shape
            )
    ) {
        // Real localized backdrop blur layer (strictly confined to tray shape!)
        if (applyBlur) {
            when {
                backdropBitmap != null -> {
                    Image(
                        bitmap = backdropBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .matchParentSize()
                            .then(blurModifier)
                    )
                }

                backdropDrawableRes != null -> {
                    Image(
                        painter = painterResource(backdropDrawableRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .matchParentSize()
                            .then(blurModifier)
                    )
                }
            }
        }

        // 50% opacity frosted glass tint layer + subtle top highlight sheen
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(glassColor)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (customColors.isDark) 0.10f else 0.28f),
                            Color.Transparent
                        )
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            content = content
        )
    }
}
