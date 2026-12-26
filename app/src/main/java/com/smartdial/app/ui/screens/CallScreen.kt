package com.smartdial.app.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.ActiveCallState
import com.smartdial.app.domain.model.CallButtonLayout
import com.smartdial.app.domain.model.CallPhase
import com.smartdial.app.domain.model.TrayBlurMode
import com.smartdial.app.telecom.CallManager
import com.smartdial.app.ui.components.BlurredBottomTray
import com.smartdial.app.ui.components.CallerAvatar
import com.smartdial.app.ui.components.IncomingCallButtons
import com.smartdial.app.ui.components.formatDurationTimer
import com.smartdial.app.ui.components.rememberCachedPhotoBitmap
import com.smartdial.app.ui.components.resolveAvatarDrawable
import com.smartdial.app.ui.theme.LocalSmartDialColors

private val QuickReplies = listOf(
    "I'll call you right back.",
    "In a meeting, text me?",
    "Can't talk right now.",
    "On my way!"
)

/**
 * Full-screen Call UI faithfully implementing:
 * - `02_dialer_ui_showcase.png` (sharp full-screen caller photo + selectable layouts)
 * - `03_dialer_animations.png` & `04_dialer_storyboard.png` (5-frame horizontal transition sequence)
 * - `05_dialer_in_call_tray.png` (Mute, Keypad, Speaker, Hold, Add Call, Record, Video, End Call)
 * - `07_dialer_blur_50_tray.png` (50% opacity blur strictly confined to bottom control tray)
 * - `09_dialer_spam_rec_t9.png` (Active REC indicator pill + Spam Warning Banner)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScreen(
    state: ActiveCallState,
    buttonLayout: CallButtonLayout,
    trayBlurMode: TrayBlurMode,
    modifier: Modifier = Modifier
) {
    val colors = LocalSmartDialColors.current
    val cachedBackdropBitmap = rememberCachedPhotoBitmap(state.photoCachePath, maxDimensionPx = 1440)
    val avatarDrawable = resolveAvatarDrawable(state.avatarKey)
    val hasPhoto = cachedBackdropBitmap != null || avatarDrawable != null
    var showDtmfSheet by remember { mutableStateOf(false) }
    var showConfirmBlock by remember { mutableStateOf(false) }
    var showConfirmSpam by remember { mutableStateOf(false) }

    val isIncoming = state.phase == CallPhase.INCOMING || state.phase == CallPhase.ANSWERING
    val isConnectingOrMorphing = state.phase == CallPhase.MORPHING ||
        state.phase == CallPhase.CONNECTING ||
        state.phase == CallPhase.ANSWERING
    val isMorphingOrLater = state.phase == CallPhase.MORPHING ||
        state.phase == CallPhase.CONNECTING ||
        state.phase == CallPhase.CONNECTED ||
        state.phase == CallPhase.ON_HOLD ||
        state.phase == CallPhase.ENDING

    val isLive = state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD

    val morphBackdropAlpha by animateFloatAsState(
        targetValue = if (isMorphingOrLater) 1f else 0f,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "morphBackdropAlpha"
    )
    val declineAlpha by animateFloatAsState(
        targetValue = when (state.phase) {
            CallPhase.INCOMING -> 1f
            CallPhase.ANSWERING -> 0.55f
            else -> 0f
        },
        animationSpec = tween(260),
        label = "declineAlpha"
    )
    val avatarRingScale by animateFloatAsState(
        targetValue = when (state.phase) {
            CallPhase.MORPHING -> 0.94f
            CallPhase.CONNECTING -> 1.04f
            CallPhase.CONNECTED -> 1.0f
            CallPhase.ENDING -> 0.88f
            else -> 0.84f
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 260f),
        label = "avatarRingScale"
    )
    val topSpacerHeight by animateDpAsState(
        targetValue = if (isMorphingOrLater) 32.dp else 44.dp,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "topSpacer"
    )

    val callMotion = rememberInfiniteTransition(label = "callMotion")
    val recDotAlpha by callMotion.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "recDotAlpha"
    )
    val backdropBreath by callMotion.animateFloat(
        initialValue = 1f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "backdropBreath"
    )
    val ripplePhase by callMotion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
        label = "ripplePhase"
    )
    val connectedPulse by callMotion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "connectedPulse"
    )
    val activeBackdropScale = if (isIncoming) backdropBreath else 1.02f
    val ellipsisCount = ((ripplePhase * 3f).toInt() % 3) + 1
    val animDots = ".".repeat(ellipsisCount)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A171F))
    ) {
        // 1. Background layer: Razor-sharp full-screen photo on incoming (final 07 spec),
        // with subtle Ken Burns breathing motion while receiving a call.
        if (hasPhoto) {
            val shouldBlurBackdrop = trayBlurMode == TrayBlurMode.FULL_SCREEN || isMorphingOrLater
            val backdropBlurMod = if (shouldBlurBackdrop && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(if (isMorphingOrLater) 26.dp else 20.dp)
            } else {
                Modifier
            }
            if (cachedBackdropBitmap != null) {
                Image(
                    bitmap = cachedBackdropBitmap,
                    contentDescription = state.callerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(activeBackdropScale)
                        .then(backdropBlurMod)
                )
            } else if (avatarDrawable != null) {
                Image(
                    painter = painterResource(avatarDrawable),
                    contentDescription = state.callerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(activeBackdropScale)
                        .then(backdropBlurMod)
                )
            }
            // Subtle top scrim for crisp legible white caller name typography
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x990A141C),
                                Color(0x220A141C),
                                Color(0x330A141C)
                            )
                        )
                    )
            )
        } else {
            // Gradient fallback for contacts without photo / spam calls
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (state.isSpamWarning) {
                                listOf(Color(0xFF4A2511), Color(0xFF28150D), Color(0xFF140C08))
                            } else {
                                listOf(Color(0xFF153742), Color(0xFF0E252F), Color(0xFF08141B))
                            }
                        )
                    )
            )
        }

        // 2. Frame 3-5 connected deep teal atmospheric veil
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(morphBackdropAlpha)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xDD114B54),
                            Color(0xF00B222A),
                            Color(0xFA061015)
                        ),
                        radius = 1100f
                    )
                )
        )

        // 3. Top Header: Status, Active REC Indicator, Caller Name & Morphing Circular Avatar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))

            // Active REC pill indicator (from `09_dialer_spam_rec_t9.png`)
            AnimatedVisibility(
                visible = state.isRecording,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it }
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xCC201214))
                        .border(1.dp, colors.recRed.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .alpha(recDotAlpha)
                            .clip(CircleShape)
                            .background(colors.recRed)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "REC ${formatDurationTimer(state.recordingSeconds)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.8.sp)
                    )
                }
            }

            Spacer(Modifier.height(if (state.isRecording) 16.dp else topSpacerHeight))

            // Real-time Spam Warning Banner on Incoming Call Screen
            AnimatedVisibility(visible = state.isSpamWarning && isIncoming) {
                Surface(
                    color = colors.spamAmberStart.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = "Spam warning",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Suspected Spam Call",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.spamReason ?: "Number from a high-volume spam pool.",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                color = Color(0xFF8C4C16),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.clickable { showConfirmBlock = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Block, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Block", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.clickable { showConfirmSpam = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Report, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Report Spam", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            // Caller name & label
            Text(
                text = state.callerName,
                color = Color.White,
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (state.isSpamWarning) "${state.phoneNumber} • ${state.label}" else state.label,
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal)
                )
                if (state.isHdAudio && isLive) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = colors.connectedTeal.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.border(
                            0.8.dp,
                            colors.connectedTeal.copy(alpha = 0.7f),
                            RoundedCornerShape(6.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Hd, null, tint = Color(0xFF8FF7EA), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("VOICE", color = Color(0xFF8FF7EA), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Frame 3-5: Shrinking circular avatar with static emerald connection outline
            AnimatedVisibility(
                visible = isMorphingOrLater || !hasPhoto,
                enter = fadeIn(tween(340)),
                exit = fadeOut(tween(200))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(18.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .scale(avatarRingScale)
                            .size(196.dp)
                    ) {
                        // Animated sonar ripples (receiving/calling), rotating dot orbit (picking up/connecting),
                        // and subtle breathing emerald halo (live connected).
                        val tealColor = colors.connectedTeal
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val baseR = 58.dp.toPx()

                            if (isConnectingOrMorphing || (isIncoming && !hasPhoto)) {
                                // 3 expanding sonar ripple waves while calling / receiving / picking up
                                for (k in 0..2) {
                                    val ph = (ripplePhase + k / 3f) % 1f
                                    val radius = baseR + ph * 38.dp.toPx()
                                    val alpha = (1f - ph) * 0.42f
                                    drawCircle(
                                        color = tealColor.copy(alpha = alpha),
                                        radius = radius,
                                        center = center,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                    )
                                }
                            }

                            if (state.phase == CallPhase.MORPHING || state.phase == CallPhase.CONNECTING) {
                                // Rotating 22-dot orbit halo matching the HD storyboard transition
                                val orbitR = 72.dp.toPx()
                                val nDots = 22
                                for (k in 0 until nDots) {
                                    val ang = (2.0 * PI * k / nDots) - PI / 2.0
                                    val px = center.x + (cos(ang) * orbitR).toFloat()
                                    val py = center.y + (sin(ang) * orbitR).toFloat()
                                    val dist = (((k.toFloat() / nDots) - ripplePhase) % 1f + 1f) % 1f
                                    val strength = exp(-dist * 4.5f)
                                    val dotR = (2.2f + strength * 2.6f).dp.toPx()
                                    drawCircle(
                                        color = Color(
                                            red = 0.65f + (0.37f - 0.65f) * strength,
                                            green = 0.78f + (0.92f - 0.78f) * strength,
                                            blue = 0.80f + (0.83f - 0.80f) * strength,
                                            alpha = 0.25f + 0.75f * strength
                                        ),
                                        radius = dotR,
                                        center = Offset(px, py)
                                    )
                                }
                            }

                            if (isLive && !state.isMuted && state.phase == CallPhase.CONNECTED) {
                                // Gentle breathing emerald halo during active audio
                                val pulseR = 66.dp.toPx() + connectedPulse * 14.dp.toPx()
                                val pulseAlpha = 0.28f * (1f - connectedPulse * 0.55f)
                                drawCircle(
                                    color = tealColor.copy(alpha = pulseAlpha),
                                    radius = pulseR,
                                    center = center,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx())
                                )
                            }
                        }

                        // Inner crisp outline confirming state
                        Box(
                            modifier = Modifier
                                .size(128.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isLive) colors.connectedTeal.copy(alpha = 0.16f)
                                    else Color.White.copy(alpha = 0.08f)
                                )
                                .border(
                                    width = if (isLive) 3.dp else 1.5.dp,
                                    color = if (isLive) colors.connectedTeal else Color.White.copy(alpha = 0.42f),
                                    shape = CircleShape
                                )
                        )
                        CallerAvatar(
                            name = state.callerName,
                            avatarKey = state.avatarKey,
                            cachedPhotoPath = state.photoCachePath,
                            size = 112.dp,
                            isSpam = state.isSpamWarning
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    AnimatedContent(
                        targetState = state.phase,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                        label = "phaseLabel"
                    ) { phase ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = when (phase) {
                                    CallPhase.MORPHING -> "Answering$animDots"
                                    CallPhase.CONNECTING -> if (state.isOutgoing) "Calling$animDots" else "Connecting$animDots"
                                    CallPhase.CONNECTED -> if (state.hasSecondCall) "2 Calls • Connected" else "Call Connected"
                                    CallPhase.ON_HOLD -> "On Hold"
                                    CallPhase.ENDING -> "Call Ended"
                                    else -> "Incoming call$animDots"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (phase == CallPhase.CONNECTED || phase == CallPhase.ON_HOLD) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = formatDurationTimer(state.durationSeconds),
                                    color = Color(0xFFA7F3EB),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 1.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Quick reply sent confirmation toast
            AnimatedVisibility(visible = state.quickReplySent != null) {
                Surface(
                    color = colors.connectedTeal.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.padding(top = 14.dp)
                ) {
                    Text(
                        text = "Reply sent: \"${state.quickReplySent}\"",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 4. Storyboard Frame Switcher pill (lets user inspect all 5 horizontal transition frames on demand!)
        if (state.isSimulated && state.phase != CallPhase.ENDING) {
            StoryboardFrameStrip(
                currentPhase = state.phase,
                onSelectFrame = { CallManager.jumpToStoryboardFrame(it) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isLive || state.phase == CallPhase.CONNECTING) 388.dp else 252.dp)
            )
        }

        // 5. Bottom Control Tray — 50% Opacity Glassmorphic Blur strictly confined to tray!
        BlurredBottomTray(
            backdropDrawableRes = if (!isMorphingOrLater && trayBlurMode == TrayBlurMode.TRAY_ONLY && cachedBackdropBitmap == null) avatarDrawable else null,
            backdropBitmap = if (!isMorphingOrLater && trayBlurMode == TrayBlurMode.TRAY_ONLY) cachedBackdropBitmap else null,
            overlayTint = if (isMorphingOrLater) Color(0x80F2F4F3) else colors.trayGlassColor,
            applyBlur = true,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            AnimatedContent(
                targetState = isMorphingOrLater,
                transitionSpec = {
                    (fadeIn(tween(300)) + slideInVertically(tween(360)) { it / 3 }) togetherWith
                        (fadeOut(tween(220)) + slideOutVertically(tween(260)) { it / 3 })
                },
                label = "trayContent"
            ) { showInCallControls ->
                if (!showInCallControls) {
                    // INCOMING CALL TRAY (Frames 1 & 2)
                    val trayLabelColor = if (colors.isDark) Color.White else Color(0xFF1D2229)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (state.phase == CallPhase.ANSWERING) "Answering…" else "Incoming call",
                            color = trayLabelColor,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Spacer(Modifier.height(18.dp))

                        IncomingCallButtons(
                            layout = buttonLayout,
                            labelColor = trayLabelColor,
                            isAnswering = state.phase == CallPhase.ANSWERING,
                            declineAlpha = declineAlpha,
                            onAccept = { CallManager.answerCall() },
                            onDecline = { CallManager.declineOrEndCall() }
                        )

                        Spacer(Modifier.height(18.dp))

                        // Quick Reply horizontal chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            items(QuickReplies) { reply ->
                                Surface(
                                    color = if (colors.isDark) Color(0x66FFFFFF) else Color(0x88FFFFFF),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.clickable { CallManager.sendQuickReply(reply) }
                                ) {
                                    Text(
                                        text = reply,
                                        color = if (colors.isDark) Color.White else Color(0xFF20252C),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // PERSISTENT IN-CALL CONTROL TRAY (Frames 4 & 5)
                    // Enlarged 64dp circular buttons with 28dp icons and balanced weight(1f) spacing
                    val labelColor = Color(0xFF1D242B)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Row: Mute, Keypad, Speaker, Hold
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InCallControlButton(
                                icon = Icons.Rounded.MicOff,
                                label = "Mute",
                                isActive = state.isMuted,
                                labelColor = labelColor,
                                activeColor = colors.connectedTeal,
                                onClick = { CallManager.toggleMute() },
                                modifier = Modifier.weight(1f)
                            )
                            InCallControlButton(
                                icon = Icons.Rounded.Dialpad,
                                label = "Keypad",
                                isActive = showDtmfSheet,
                                labelColor = labelColor,
                                activeColor = colors.connectedTeal,
                                onClick = { showDtmfSheet = true },
                                modifier = Modifier.weight(1f)
                            )
                            InCallControlButton(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                label = "Speaker",
                                isActive = state.isSpeakerOn,
                                labelColor = labelColor,
                                activeColor = colors.connectedTeal,
                                onClick = { CallManager.toggleSpeaker() },
                                modifier = Modifier.weight(1f)
                            )
                            InCallControlButton(
                                icon = if (state.isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                label = if (state.isOnHold) "Resume" else "Hold",
                                isActive = state.isOnHold,
                                labelColor = labelColor,
                                activeColor = colors.connectedTeal,
                                onClick = { CallManager.toggleHold() },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        // Second Row: Add Call, Record, Video, Block
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InCallControlButton(
                                icon = Icons.Rounded.PersonAdd,
                                label = if (state.hasSecondCall) "Merged" else "Add Call",
                                isActive = state.hasSecondCall,
                                labelColor = labelColor,
                                activeColor = colors.connectedTeal,
                                onClick = { CallManager.addSecondCallDemo() },
                                modifier = Modifier.weight(1f)
                            )
                            InCallControlButton(
                                icon = Icons.Rounded.FiberManualRecord,
                                label = if (state.isRecording) "Stop REC" else "Record",
                                isActive = state.isRecording,
                                labelColor = if (state.isRecording) colors.recRed else labelColor,
                                activeColor = colors.recRed,
                                onClick = { CallManager.toggleRecording() },
                                modifier = Modifier.weight(1f)
                            )
                            InCallControlButton(
                                icon = Icons.Rounded.Videocam,
                                label = "Video",
                                isActive = false,
                                labelColor = labelColor,
                                activeColor = colors.connectedTeal,
                                onClick = { /* Video escalation placeholder */ },
                                modifier = Modifier.weight(1f)
                            )
                            InCallControlButton(
                                icon = Icons.Rounded.Shield,
                                label = "Block",
                                isActive = false,
                                labelColor = labelColor,
                                activeColor = colors.spamBadge,
                                onClick = { showConfirmBlock = true },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(20.dp))

                        // Prominent rounded-pill End Call button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(colors.endCallRed)
                                .clickable { CallManager.declineOrEndCall() },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "End Call",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "End Call",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }
        }

        // In-Call DTMF Keypad Modal Bottom Sheet
        if (showDtmfSheet) {
            ModalBottomSheet(
                onDismissRequest = { showDtmfSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.dtmfDigits.ifEmpty { "In-Call Keypad" },
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    val rows = listOf(
                        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                        listOf("*" to "", "0" to "+", "#" to "")
                    )
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEach { (digit, letters) ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(66.dp)
                                        .clickable { CallManager.sendDtmf(digit[0]) }
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(digit, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                        if (letters.isNotEmpty()) {
                                            Text(letters, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    TextButton(onClick = { showDtmfSheet = false }) {
                        Text("Hide Keypad")
                    }
                }
            }
        }

        if (showConfirmBlock) {
            val cleanNum = com.smartdial.app.ui.components.stripPhoneHyphens(state.phoneNumber)
            val labelName = state.callerName.ifBlank { cleanNum }
            AlertDialog(
                onDismissRequest = { showConfirmBlock = false },
                icon = { Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = colors.spamBadge) },
                title = { Text("Block Number?") },
                text = {
                    Text(
                        "End this call and block $labelName ($cleanNum)? " +
                            "You can unblock anytime from Call History or Settings."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showConfirmBlock = false
                            CallManager.blockCurrentCallerAndEnd()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.spamBadge)
                    ) { Text("Block") }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmBlock = false }) { Text("Cancel") }
                }
            )
        }

        if (showConfirmSpam) {
            val cleanNum = com.smartdial.app.ui.components.stripPhoneHyphens(state.phoneNumber)
            val labelName = state.callerName.ifBlank { cleanNum }
            AlertDialog(
                onDismissRequest = { showConfirmSpam = false },
                icon = { Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = MaterialTheme.colorScheme.error) },
                title = { Text("Mark as Spam?") },
                text = {
                    Text(
                        "End this call and mark $labelName ($cleanNum) as spam? " +
                            "You can reverse this anytime using Not Spam in Call History or Settings."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showConfirmSpam = false
                            CallManager.reportSpamAndEnd()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Mark Spam") }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmSpam = false }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
private fun InCallControlButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    labelColor: Color,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (isActive) activeColor else Color(0xCCFFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) Color.White else Color(0xFF1F2933),
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            color = labelColor,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            ),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun StoryboardFrameStrip(
    currentPhase: CallPhase,
    onSelectFrame: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFrame = when (currentPhase) {
        CallPhase.INCOMING -> 1
        CallPhase.ANSWERING -> 2
        CallPhase.MORPHING -> 3
        CallPhase.CONNECTING -> 4
        CallPhase.CONNECTED, CallPhase.ON_HOLD -> 5
        else -> 1
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x66000000))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        (1..5).forEach { frame ->
            val selected = frame == activeFrame
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) Color(0xFF14B8A6) else Color.Transparent)
                    .clickable { onSelectFrame(frame) }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "F$frame",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
