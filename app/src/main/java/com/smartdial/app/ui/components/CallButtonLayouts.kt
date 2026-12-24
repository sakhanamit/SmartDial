package com.smartdial.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.CallButtonLayout
import com.smartdial.app.ui.theme.LocalSmartDialColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Renders the 4 incoming call button layouts with stationary gesture containers
 * so every swipe and tap responds accurately on all screen sizes:
 * (a) Side-by-Side Circular with pulsing ring around Accept
 * (b) Horizontal Swipe Slider (swipe right to accept, swipe left to decline, or tap either)
 * (c) Vertical Swipe Up/Down (swipe up to accept, swipe down to decline, or tap either)
 * (d) Floating Pill Buttons (crisp high-contrast Decline & Accept pills)
 */
@Composable
fun IncomingCallButtons(
    layout: CallButtonLayout,
    labelColor: Color,
    isAnswering: Boolean,
    declineAlpha: Float = 1f,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (layout) {
        CallButtonLayout.SIDE_BY_SIDE -> SideBySideCircularButtons(
            labelColor = labelColor,
            isAnswering = isAnswering,
            declineAlpha = declineAlpha,
            onAccept = onAccept,
            onDecline = onDecline,
            modifier = modifier
        )

        CallButtonLayout.HORIZONTAL_SWIPE -> HorizontalSwipeSlider(
            labelColor = labelColor,
            onAccept = onAccept,
            onDecline = onDecline,
            modifier = modifier
        )

        CallButtonLayout.VERTICAL_SWIPE -> VerticalSwipeButtons(
            labelColor = labelColor,
            isAnswering = isAnswering,
            onAccept = onAccept,
            onDecline = onDecline,
            modifier = modifier
        )

        CallButtonLayout.FLOATING_PILLS -> FloatingPillButtons(
            declineAlpha = declineAlpha,
            onAccept = onAccept,
            onDecline = onDecline,
            modifier = modifier
        )
    }
}

@Composable
private fun SideBySideCircularButtons(
    labelColor: Color,
    isAnswering: Boolean,
    declineAlpha: Float,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    val pulse = rememberInfiniteTransition(label = "acceptPulse")
    val ringScale by pulse.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringScale"
    )
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.50f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringAlpha"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Decline circular button
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.alpha(declineAlpha)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(90.dp)) {
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .clip(CircleShape)
                        .background(colors.declineRose.copy(alpha = 0.16f))
                )
                CircleActionButton(
                    icon = Icons.Rounded.Close,
                    containerColor = colors.declineRose,
                    contentDescription = "Decline call",
                    onClick = onDecline
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Decline",
                color = labelColor,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
            )
        }

        // Accept circular button with dynamic soft pulsing ring
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(90.dp)) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(if (isAnswering) 1.55f else ringScale)
                        .clip(CircleShape)
                        .background(colors.acceptGlow.copy(alpha = if (isAnswering) 0.42f else ringAlpha))
                )
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .clip(CircleShape)
                        .background(colors.acceptGreen.copy(alpha = 0.22f))
                )
                CircleActionButton(
                    icon = Icons.Rounded.Call,
                    containerColor = colors.acceptGreen,
                    contentDescription = "Accept call",
                    scale = if (isAnswering) 1.12f else 1f,
                    offsetY = if (isAnswering) (-18).dp else 0.dp,
                    onClick = onAccept
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Accept",
                color = labelColor,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
            )
        }
    }
}

@Composable
private fun CircleActionButton(
    icon: ImageVector,
    containerColor: Color,
    contentDescription: String,
    scale: Float = 1f,
    offsetY: Dp = 0.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .offset(y = offsetY)
            .scale(scale)
            .size(68.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
private fun HorizontalSwipeSlider(
    labelColor: Color,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    val density = LocalDensity.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(if (colors.isDark) Color(0x881C2632) else Color(0xBBFFFFFF))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val trackPx = with(density) { (maxWidth - 68.dp).coerceAtLeast(100.dp).toPx() }
            val triggerPx = trackPx * 0.45f

            var acceptDrag by remember { mutableFloatStateOf(0f) }
            var declineDrag by remember { mutableFloatStateOf(0f) }

            val animAccept by animateFloatAsState(
                targetValue = acceptDrag,
                animationSpec = spring(stiffness = 500f),
                label = "hAccept"
            )
            val animDecline by animateFloatAsState(
                targetValue = declineDrag,
                animationSpec = spring(stiffness = 500f),
                label = "hDecline"
            )

            val centerTextAlpha = (1f - (abs(acceptDrag) + abs(declineDrag)) / triggerPx).coerceIn(0.15f, 1f)
            Text(
                text = "← Decline  •  Accept →",
                color = labelColor.copy(alpha = 0.88f),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .padding(horizontal = 64.dp)
                    .alpha(centerTextAlpha),
                maxLines = 1,
                textAlign = TextAlign.Center
            )

            // Stationary touch zone for green Accept thumb (slide right or tap)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 76.dp, height = 58.dp)
                    .pointerInput(trackPx) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (acceptDrag >= triggerPx) onAccept()
                                acceptDrag = 0f
                            },
                            onDragCancel = { acceptDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                acceptDrag = (acceptDrag + dragAmount).coerceIn(0f, trackPx)
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(animAccept.roundToInt(), 0) }
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.acceptGreen)
                        .clickable(onClick = onAccept),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Accept", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }

            // Stationary touch zone for red Decline thumb (slide left or tap)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 76.dp, height = 58.dp)
                    .pointerInput(trackPx) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (declineDrag <= -triggerPx) onDecline()
                                declineDrag = 0f
                            },
                            onDragCancel = { declineDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                declineDrag = (declineDrag + dragAmount).coerceIn(-trackPx, 0f)
                            }
                        )
                    },
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(animDecline.roundToInt(), 0) }
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.declineRose)
                        .clickable(onClick = onDecline),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Swipe or tap green to accept • red to decline",
            color = labelColor.copy(alpha = 0.78f),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun VerticalSwipeButtons(
    labelColor: Color,
    isAnswering: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    val density = LocalDensity.current
    val triggerPx = with(density) { 42.dp.toPx() }
    val maxTravelPx = with(density) { 74.dp.toPx() }

    var acceptDrag by remember { mutableFloatStateOf(0f) }
    var declineDrag by remember { mutableFloatStateOf(0f) }

    val animAccept by animateFloatAsState(
        targetValue = acceptDrag,
        animationSpec = spring(stiffness = 500f),
        label = "vAccept"
    )
    val animDecline by animateFloatAsState(
        targetValue = declineDrag,
        animationSpec = spring(stiffness = 500f),
        label = "vDecline"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Decline: swipe down OR tap on stationary container
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 88.dp)
                    .pointerInput(triggerPx) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (declineDrag >= triggerPx) onDecline()
                                declineDrag = 0f
                            },
                            onDragCancel = { declineDrag = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                declineDrag = (declineDrag + dragAmount).coerceIn(0f, maxTravelPx)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, animDecline.roundToInt()) }
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.declineRose)
                        .clickable(onClick = onDecline),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colors.declineRose)
            Text(
                text = "Swipe Down\nto Decline",
                color = labelColor,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center
            )
        }

        // Accept: swipe up OR tap on stationary container
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = colors.acceptGreen)
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 88.dp)
                    .pointerInput(triggerPx) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (acceptDrag <= -triggerPx) onAccept()
                                acceptDrag = 0f
                            },
                            onDragCancel = { acceptDrag = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                acceptDrag = (acceptDrag + dragAmount).coerceIn(-maxTravelPx, 0f)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, animAccept.roundToInt()) }
                        .scale(if (isAnswering) 1.12f else 1f)
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(listOf(colors.acceptGlow, colors.acceptGreen))
                        )
                        .clickable(onClick = onAccept),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Accept", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Text(
                text = "Swipe Up\nto Accept",
                color = labelColor,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FloatingPillButtons(
    declineAlpha: Float,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .alpha(declineAlpha)
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(if (colors.isDark) Color(0xCC2C1A20) else Color(0xEEFFFFFF))
                .clickable(onClick = onDecline),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Decline", tint = colors.declineRose, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Decline", color = colors.declineRose, style = MaterialTheme.typography.titleMedium)
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(colors.acceptGreen)
                .clickable(onClick = onAccept),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Call, contentDescription = "Accept", tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Accept", color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}
