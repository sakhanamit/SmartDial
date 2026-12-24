package com.smartdial.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.smartdial.app.telecom.PermissionGroupSpec
import com.smartdial.app.telecom.PermissionHelper
import com.smartdial.app.ui.theme.LocalSmartDialColors

enum class OnboardingStep {
    WELCOME,
    PERMISSIONS,
    DEFAULT_DIALER
}

/**
 * Mandatory 3-step Welcome & Setup Gate shown before entering SmartDial:
 * 1) Welcome — brand introduction and feature highlights
 * 2) Permissions — requests all required runtime permissions (Phone, Contacts, Call Log, Audio, Notifications)
 * 3) Set as Default Phone App — strictly gates entry into SmartDial until ROLE_DIALER is granted
 *    (re-checking automatically on resume and offering optional Call Screening role setup).
 */
@Composable
fun OnboardingScreen(
    initialStep: OnboardingStep = OnboardingStep.WELCOME,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalSmartDialColors.current

    var currentStep by remember(initialStep) { mutableStateOf(initialStep) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var isDefaultDialer by remember(refreshTick) { mutableStateOf(PermissionHelper.isDefaultDialer(context)) }
    var isScreeningRoleHeld by remember(refreshTick) { mutableStateOf(PermissionHelper.isCallScreeningRoleHeld(context)) }
    val dialerRoleAvailable = remember { PermissionHelper.isDialerRoleAvailable(context) }

    // Re-check permissions and default dialer role whenever the user returns from system settings/dialogs
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                if (PermissionHelper.isDefaultDialer(context) &&
                    PermissionHelper.areMandatoryPermissionsGranted(context)
                ) {
                    onCompleted()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
        if (PermissionHelper.areMandatoryPermissionsGranted(context) &&
            currentStep == OnboardingStep.PERMISSIONS
        ) {
            if (PermissionHelper.isDefaultDialer(context)) {
                onCompleted()
            } else {
                currentStep = OnboardingStep.DEFAULT_DIALER
            }
        }
    }

    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        if (PermissionHelper.isDefaultDialer(context)) {
            onCompleted()
        }
    }

    val screeningRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    if (colors.isDark) {
                        listOf(Color(0xFF030B10), Color(0xFF0A1D24), Color(0xFF04090D))
                    } else {
                        listOf(Color(0xFFEAF7F5), Color(0xFFF6F9FB), Color(0xFFEDF3F8))
                    }
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Subtle step indicator dots at top
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OnboardingStep.entries.forEach { step ->
                    val active = step == currentStep
                    val passed = step.ordinal < currentStep.ordinal
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(6.dp)
                            .width(if (active) 28.dp else 8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                when {
                                    active || passed -> colors.acceptGreen
                                    colors.isDark -> Color.White.copy(alpha = 0.22f)
                                    else -> Color.Black.copy(alpha = 0.14f)
                                }
                            )
                    )
                }
            }

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    (slideInHorizontally(tween(320)) { if (forward) it / 2 else -it / 2 } + fadeIn()) togetherWith
                        (slideOutHorizontally(tween(260)) { if (forward) -it / 2 else it / 2 } + fadeOut())
                },
                label = "onboardingStep",
                modifier = Modifier.weight(1f)
            ) { step ->
                when (step) {
                    OnboardingStep.WELCOME -> WelcomeStepContent(
                        onGetStarted = {
                            currentStep = if (PermissionHelper.areMandatoryPermissionsGranted(context)) {
                                if (PermissionHelper.isDefaultDialer(context)) {
                                    onCompleted()
                                    OnboardingStep.DEFAULT_DIALER
                                } else {
                                    OnboardingStep.DEFAULT_DIALER
                                }
                            } else {
                                OnboardingStep.PERMISSIONS
                            }
                        }
                    )

                    OnboardingStep.PERMISSIONS -> PermissionsStepContent(
                        refreshTick = refreshTick,
                        onGrantAll = {
                            val missing = PermissionHelper.missingPermissions(context)
                            if (missing.isNotEmpty()) {
                                multiPermissionLauncher.launch(missing.toTypedArray())
                            } else {
                                currentStep = OnboardingStep.DEFAULT_DIALER
                            }
                        },
                        onRequestGroup = { group ->
                            multiPermissionLauncher.launch(group.permissions.toTypedArray())
                        },
                        onOpenAppSettings = {
                            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                        },
                        onContinue = {
                            if (PermissionHelper.isDefaultDialer(context)) {
                                onCompleted()
                            } else {
                                currentStep = OnboardingStep.DEFAULT_DIALER
                            }
                        }
                    )

                    OnboardingStep.DEFAULT_DIALER -> DefaultDialerStepContent(
                        isDefaultDialer = isDefaultDialer,
                        dialerRoleAvailable = dialerRoleAvailable,
                        isScreeningRoleHeld = isScreeningRoleHeld,
                        onSetDefaultDialer = {
                            val intent = PermissionHelper.createDefaultDialerIntent(context)
                            if (intent != null) {
                                defaultDialerLauncher.launch(intent)
                            }
                        },
                        onEnableSpamScreening = {
                            val intent = PermissionHelper.createCallScreeningRoleIntent(context)
                            if (intent != null) {
                                screeningRoleLauncher.launch(intent)
                            }
                        },
                        onEnterApp = {
                            if (isDefaultDialer || !dialerRoleAvailable) {
                                onCompleted()
                            }
                        },
                        onBackToPermissions = { currentStep = OnboardingStep.PERMISSIONS }
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeStepContent(onGetStarted: () -> Unit) {
    val colors = LocalSmartDialColors.current
    val pulse = rememberInfiniteTransition(label = "logoPulse")
    val haloScale by pulse.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "haloScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(12.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(136.dp)) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .scale(haloScale)
                        .clip(CircleShape)
                        .background(colors.acceptGreen.copy(alpha = 0.16f))
                )
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0E8E85), Color(0xFF084C59))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "SmartDial",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Welcome to SmartDial",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "A modern, intelligent phone dialer built for clarity, safety, and instant caller recognition.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            FeatureHighlightRow(
                icon = Icons.Rounded.Security,
                title = "Real-Time Spam Shield",
                subtitle = "Warns and blocks suspected spam pools automatically"
            )
            FeatureHighlightRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Indian-Language Caller Alerts",
                subtitle = "Speaks caller names in Hindi, Tamil, Telugu & 8 more"
            )
            FeatureHighlightRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Glassmorphic Call Screen & Photos",
                subtitle = "50% blurred bottom tray with offline-cached portraits"
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onGetStarted,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.acceptGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    text = "Get Started",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "You'll be asked to grant permissions and set SmartDial as your default phone app.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = LocalSmartDialColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.acceptGreen.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.acceptGreen, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionsStepContent(
    refreshTick: Int,
    onGrantAll: () -> Unit,
    onRequestGroup: (PermissionGroupSpec) -> Unit,
    onOpenAppSettings: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalSmartDialColors.current
    val groups = remember { PermissionHelper.requiredPermissionGroups() }
    val allMandatoryGranted = remember(refreshTick) { PermissionHelper.areMandatoryPermissionsGranted(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        Text(
            text = "Allow Permissions",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "SmartDial needs these permissions to handle real calls, display contacts, block spam, and record calls.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            groups.forEach { group ->
                val granted = remember(refreshTick) { PermissionHelper.isGroupGranted(context, group) }
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (granted) colors.acceptGreen.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .clickable { if (!granted) onRequestGroup(group) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (granted) colors.acceptGreen.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (group.id) {
                                    "phone" -> Icons.Rounded.Call
                                    "contacts" -> Icons.Rounded.Contacts
                                    "call_log" -> Icons.Rounded.History
                                    "audio" -> Icons.Rounded.Mic
                                    else -> Icons.Rounded.Notifications
                                },
                                contentDescription = null,
                                tint = if (granted) colors.acceptGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = group.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (granted) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Granted",
                                tint = colors.acceptGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Surface(
                                color = colors.spamBadge.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (group.isMandatory) "Allow" else "Optional",
                                    color = colors.spamBadge,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (allMandatoryGranted) {
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.acceptGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Continue to Default App Setup", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Button(
                onClick = onGrantAll,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.acceptGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Grant All Permissions", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = onOpenAppSettings) {
                    Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open App Settings")
                }
            }
        }
    }
}

@Composable
private fun DefaultDialerStepContent(
    isDefaultDialer: Boolean,
    dialerRoleAvailable: Boolean,
    isScreeningRoleHeld: Boolean,
    onSetDefaultDialer: () -> Unit,
    onEnableSpamScreening: () -> Unit,
    onEnterApp: () -> Unit,
    onBackToPermissions: () -> Unit
) {
    val colors = LocalSmartDialColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(8.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(
                        if (isDefaultDialer) colors.acceptGreen.copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isDefaultDialer) Icons.Rounded.VerifiedUser else Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = if (isDefaultDialer) colors.acceptGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(50.dp)
                )
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = if (isDefaultDialer) "SmartDial is Your Default Phone App"
                else "Set SmartDial as Default Phone App",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = when {
                    isDefaultDialer -> "You're all set! Tap Continue to open SmartDial and start making calls."
                    !dialerRoleAvailable -> "This device doesn't report telephony dialer role support. You can continue in preview mode."
                    else -> "Android requires SmartDial to be your default Phone app before entering — this enables the full-screen incoming call UI, 5-frame answer animations, real call handling, and live spam protection."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(22.dp))

            // Optional Call Screening role card
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    .clickable { if (!isScreeningRoleHeld) onEnableSpamScreening() }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = if (isScreeningRoleHeld) colors.acceptGreen else colors.spamBadge,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isScreeningRoleHeld) "Spam Screening Enabled" else "Enable Real-Time Spam Screening",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Optional caller ID & spam-pool blocking role",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isScreeningRoleHeld) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = colors.acceptGreen)
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            when {
                isDefaultDialer || !dialerRoleAvailable -> {
                    Button(
                        onClick = onEnterApp,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.acceptGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Text(
                            text = if (isDefaultDialer) "Open SmartDial" else "Continue in Preview Mode",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                else -> {
                    Button(
                        onClick = onSetDefaultDialer,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.acceptGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Text(
                            text = "Set as Default Phone App",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Required before entering the app.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onBackToPermissions,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Review Permissions")
            }
        }
    }
}
