package com.smartdial.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.smartdial.app.data.photos.ImageOptimizationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full-screen contact photo crop & adjustment dialog showing a **9:16 portrait rectangle**
 * matching the exact full-screen incoming call screen. Allows pinch-to-zoom, slider zoom,
 * and dragging to frame a contact cleanly before saving via [ImageOptimizationEngine].
 */
@Composable
fun PhotoCropDialog(
    sourceUri: Uri,
    contactName: String,
    onCancel: () -> Unit,
    onConfirmCrop: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    var decodedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(sourceUri) { mutableStateOf(false) }

    var scale by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offset by remember(sourceUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(sourceUri) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    ?: return@runCatching null
                val opt = ImageOptimizationEngine.optimizeBytes(
                    rawBytes = raw,
                    maxLongEdgePx = 1600,
                    targetMaxBytes = 800 * 1024,
                    maxQuality = 92,
                    minQuality = 78
                ) ?: return@runCatching null
                BitmapFactory.decodeByteArray(opt.bytes, 0, opt.bytes.size)
            }.getOrNull()
        }
        if (loaded != null) {
            decodedBitmap = loaded
        } else {
            loadFailed = true
        }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0B1116),
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Frame Full-Screen Photo (9:16)",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = contactName,
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    IconButton(onClick = {
                        scale = 1f
                        offset = Offset.Zero
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset crop", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Interactive crop canvas with 9:16 portrait rectangle cutout
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .onSizeChanged { containerSize = it }
                        .pointerInput(decodedBitmap) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4.5f)
                                val maxPanX = (containerSize.width * (newScale - 1f)) / 2f + containerSize.width * 0.35f
                                val maxPanY = (containerSize.height * (newScale - 1f)) / 2f + containerSize.height * 0.35f
                                scale = newScale
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                    y = (offset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        loadFailed -> Text(
                            text = "Could not load selected image.",
                            color = Color.White.copy(alpha = 0.8f)
                        )

                        decodedBitmap == null -> CircularProgressIndicator(color = Color(0xFF14B8A6))

                        else -> {
                            val bmp = decodedBitmap!!
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "9:16 crop preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = scale,
                                        scaleY = scale,
                                        translationX = offset.x,
                                        translationY = offset.y
                                    )
                            )
                            // Dimmed mask with crisp 9:16 portrait rectangle guide matching full-screen incoming call UI
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val guide = computePortraitGuideRect(size.width, size.height)
                                val corner = 12.dp.toPx()
                                val rectPath = Path().apply {
                                    addRoundRect(
                                        RoundRect(
                                            rect = Rect(guide.left, guide.top, guide.left + guide.width, guide.top + guide.height),
                                            cornerRadius = CornerRadius(corner, corner)
                                        )
                                    )
                                }
                                clipPath(rectPath, clipOp = ClipOp.Difference) {
                                    drawRect(Color.Black.copy(alpha = 0.60f))
                                }

                                // Subtle rule-of-thirds grid lines inside the 9:16 frame
                                val gridColor = Color.White.copy(alpha = 0.25f)
                                val strokeThin = 1.dp.toPx()
                                for (i in 1..2) {
                                    val x = guide.left + guide.width * (i / 3f)
                                    drawLine(gridColor, Offset(x, guide.top), Offset(x, guide.top + guide.height), strokeThin)
                                    val y = guide.top + guide.height * (i / 3f)
                                    drawLine(gridColor, Offset(guide.left, y), Offset(guide.left + guide.width, y), strokeThin)
                                }

                                // Crisp teal 9:16 border
                                drawRoundRect(
                                    color = Color(0xFF28D6C5),
                                    topLeft = Offset(guide.left, guide.top),
                                    size = Size(guide.width, guide.height),
                                    cornerRadius = CornerRadius(corner, corner),
                                    style = Stroke(width = 2.5.dp.toPx())
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Pinch or drag to frame the full-screen caller ID (9:16)",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = scale,
                    onValueChange = { scale = it },
                    valueRange = 1f..4.5f,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Cancel", color = Color.White)
                    }
                    Button(
                        enabled = decodedBitmap != null && containerSize.width > 0 && containerSize.height > 0,
                        onClick = {
                            val bmp = decodedBitmap ?: return@Button
                            val cropped = cropBitmapToPortraitRect(
                                bitmap = bmp,
                                viewWidth = containerSize.width.toFloat(),
                                viewHeight = containerSize.height.toFloat(),
                                scale = scale,
                                panOffset = offset
                            )
                            onConfirmCrop(cropped)
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Photo")
                    }
                }
            }
        }
    }
}

data class CropBox(val left: Float, val top: Float, val width: Float, val height: Float)

data class IntCropRect(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Computes the largest centered 9:16 portrait rectangle fitting inside the view with padding.
 */
fun computePortraitGuideRect(viewWidth: Float, viewHeight: Float): CropBox {
    val aspectWOverH = 9f / 16f
    val maxW = viewWidth * 0.88f
    val maxH = viewHeight * 0.92f
    val width: Float
    val height: Float
    if (maxW / maxH > aspectWOverH) {
        height = maxH
        width = height * aspectWOverH
    } else {
        width = maxW
        height = width / aspectWOverH
    }
    return CropBox(
        left = (viewWidth - width) / 2f,
        top = (viewHeight - height) / 2f,
        width = width,
        height = height
    )
}

/**
 * Pure-Kotlin mapping from the visible 9:16 portrait guide rectangle back into source bitmap
 * coordinates under `ContentScale.Crop` + `(scale, panOffset)`.
 */
fun computePortraitSourceCrop(
    bmpWidth: Int,
    bmpHeight: Int,
    viewWidth: Float,
    viewHeight: Float,
    scale: Float,
    panX: Float,
    panY: Float
): IntCropRect {
    val bmpW = bmpWidth.toFloat()
    val bmpH = bmpHeight.toFloat()
    val baseScale = max(viewWidth / bmpW, viewHeight / bmpH)
    val totalScale = baseScale * scale
    val guide = computePortraitGuideRect(viewWidth, viewHeight)

    val srcCenterX = (bmpW / 2f) - (panX / totalScale)
    val srcCenterY = (bmpH / 2f) - (panY / totalScale)
    val srcW = guide.width / totalScale
    val srcH = guide.height / totalScale

    val clampedW = srcW.roundToInt().coerceIn(1, bmpWidth.coerceAtLeast(1))
    val clampedH = srcH.roundToInt().coerceIn(1, bmpHeight.coerceAtLeast(1))
    val left = (srcCenterX - clampedW / 2f).roundToInt().coerceIn(0, (bmpWidth - clampedW).coerceAtLeast(0))
    val top = (srcCenterY - clampedH / 2f).roundToInt().coerceIn(0, (bmpHeight - clampedH).coerceAtLeast(0))

    return IntCropRect(left = left, top = top, width = clampedW, height = clampedH)
}

private fun cropBitmapToPortraitRect(
    bitmap: Bitmap,
    viewWidth: Float,
    viewHeight: Float,
    scale: Float,
    panOffset: Offset
): Bitmap {
    val rect = computePortraitSourceCrop(
        bmpWidth = bitmap.width,
        bmpHeight = bitmap.height,
        viewWidth = viewWidth,
        viewHeight = viewHeight,
        scale = scale,
        panX = panOffset.x,
        panY = panOffset.y
    )
    return runCatching {
        Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width, rect.height)
    }.getOrDefault(bitmap)
}
