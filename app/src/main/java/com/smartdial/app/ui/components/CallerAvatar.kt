package com.smartdial.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.SmartDialApp
import com.smartdial.app.data.photos.ContactPhotoCacheManager
import com.smartdial.app.ui.theme.LocalSmartDialColors

@DrawableRes
fun resolveAvatarDrawable(avatarKey: String?): Int? = ContactPhotoCacheManager.drawableForKey(avatarKey)

@Composable
fun rememberCachedPhotoBitmap(cachePath: String?, maxDimensionPx: Int = 1080): ImageBitmap? {
    val context = LocalContext.current
    return remember(cachePath, maxDimensionPx) {
        if (cachePath.isNullOrBlank()) null
        else {
            val app = context.applicationContext as? SmartDialApp
            app?.photoCacheManager?.loadBitmap(cachePath, maxDimensionPx)?.asImageBitmap()
        }
    }
}

@Composable
fun CallerAvatar(
    name: String?,
    avatarKey: String?,
    size: Dp = 46.dp,
    shape: Shape = CircleShape,
    isSpam: Boolean = false,
    isWork: Boolean = false,
    cachedPhotoPath: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val customColors = LocalSmartDialColors.current
    val cachedBitmap = rememberCachedPhotoBitmap(cachedPhotoPath, maxDimensionPx = 512)
    val drawableRes = resolveAvatarDrawable(avatarKey)
    val clickModifier = if (onClick != null) {
        Modifier.clip(shape).clickable(onClick = onClick)
    } else {
        Modifier.clip(shape)
    }
    val baseModifier = modifier.size(size).then(clickModifier)

    when {
        isSpam -> {
            Box(
                modifier = baseModifier
                    .background(customColors.spamBadge.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PriorityHigh,
                    contentDescription = "Spam warning",
                    tint = customColors.spamBadge,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }

        cachedBitmap != null -> {
            Image(
                bitmap = cachedBitmap,
                contentDescription = name ?: "Cached contact photo",
                contentScale = ContentScale.Crop,
                modifier = baseModifier
            )
        }

        drawableRes != null -> {
            Image(
                painter = painterResource(drawableRes),
                contentDescription = name ?: "Contact photo",
                contentScale = ContentScale.Crop,
                modifier = baseModifier
            )
        }

        isWork -> {
            Box(
                modifier = baseModifier
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Business,
                    contentDescription = name ?: "Work",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }

        !name.isNullOrBlank() && name != "Unknown Number" -> {
            val initials = name.trim().split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
            val palette = listOf(
                Color(0xFFE3F2F1) to Color(0xFF0E6B64),
                Color(0xFFEDE7F6) to Color(0xFF543C8A),
                Color(0xFFFDF0E2) to Color(0xFF8C5318),
                Color(0xFFE6EEF8) to Color(0xFF285386),
                Color(0xFFFBE9EE) to Color(0xFF8E2B48)
            )
            val (bg, fg) = palette[kotlin.math.abs(name.hashCode()) % palette.size]
            Box(
                modifier = baseModifier
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = fg,
                    fontSize = (size.value * 0.36f).sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        else -> {
            Box(
                modifier = baseModifier
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "Unknown caller",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(size * 0.52f)
                )
            }
        }
    }
}
