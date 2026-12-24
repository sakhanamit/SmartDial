package com.smartdial.app.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.ThemeStyle

data class SmartDialColors(
    val acceptGreen: Color,
    val acceptGlow: Color,
    val declineRose: Color,
    val endCallRed: Color,
    val recRed: Color,
    val spamAmberStart: Color,
    val spamAmberEnd: Color,
    val spamBadge: Color,
    val connectedTeal: Color,
    val trayGlassColor: Color,
    val trayBorderColor: Color,
    val screenGradient: Brush?,
    val isDark: Boolean
)

val LocalSmartDialColors = staticCompositionLocalOf {
    SmartDialColors(
        acceptGreen = Color(0xFF0FB7A4),
        acceptGlow = Color(0xFF2FE0C9),
        declineRose = Color(0xFFAD2E5E),
        endCallRed = Color(0xFFDC3E4B),
        recRed = Color(0xFFE53935),
        spamAmberStart = Color(0xFFC27A2B),
        spamAmberEnd = Color(0xFF9F5B1E),
        spamBadge = Color(0xFFD98A2B),
        connectedTeal = Color(0xFF14B8A6),
        trayGlassColor = Color(0x80FFFFFF), // 50% opacity translucent glass
        trayBorderColor = Color(0x66FFFFFF),
        screenGradient = null,
        isDark = false
    )
}

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0E8E85),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFF4EF),
    onPrimaryContainer = Color(0xFF053330),
    secondary = Color(0xFF5A6572),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAF0F5),
    onSecondaryContainer = Color(0xFF1C242E),
    tertiary = Color(0xFFD98A2B),
    background = Color(0xFFF6F6F8),
    onBackground = Color(0xFF181A1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181A1F),
    surfaceVariant = Color(0xFFEDEFF3),
    onSurfaceVariant = Color(0xFF5E6570),
    error = Color(0xFFC62848),
    outline = Color(0xFFD7DBE2),
    outlineVariant = Color(0xFFE6E9EE)
)

private val DarkOledScheme = darkColorScheme(
    primary = Color(0xFF28D6C5),
    onPrimary = Color(0xFF002D29),
    primaryContainer = Color(0xFF0B3F3B),
    onPrimaryContainer = Color(0xFF9BF6EC),
    secondary = Color(0xFF9BA8B8),
    onSecondary = Color(0xFF131A22),
    secondaryContainer = Color(0xFF1A222C),
    onSecondaryContainer = Color(0xFFE0E6EE),
    tertiary = Color(0xFFFFB254),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F7FA),
    surface = Color(0xFF0D1117),
    onSurface = Color(0xFFF5F7FA),
    surfaceVariant = Color(0xFF171E26),
    onSurfaceVariant = Color(0xFF99A4B3),
    error = Color(0xFFFF5C72),
    outline = Color(0xFF2B3542),
    outlineVariant = Color(0xFF1D242E)
)

private val AuroraScheme = lightColorScheme(
    primary = Color(0xFF2C7DA0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2ECF7),
    onPrimaryContainer = Color(0xFF083245),
    secondary = Color(0xFF7B61B8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E1F8),
    onSecondaryContainer = Color(0xFF2B1C54),
    tertiary = Color(0xFFD98A2B),
    background = Color(0xFFEDF4FA),
    onBackground = Color(0xFF182230),
    surface = Color(0xCCFFFFFF),
    onSurface = Color(0xFF182230),
    surfaceVariant = Color(0xFFE1ECF5),
    onSurfaceVariant = Color(0xFF4D5E70),
    error = Color(0xFFC1355C),
    outline = Color(0xFFC4D6E6),
    outlineVariant = Color(0xFFDCE8F2)
)

private val MaterialYouFallbackScheme = lightColorScheme(
    primary = Color(0xFF3E6F6D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EBE8),
    onPrimaryContainer = Color(0xFF123432),
    secondary = Color(0xFF6B6570),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE8F0),
    onSecondaryContainer = Color(0xFF28222D),
    tertiary = Color(0xFFB57C58),
    background = Color(0xFFF6F2EE),
    onBackground = Color(0xFF221F1C),
    surface = Color(0xFFFFFBF7),
    onSurface = Color(0xFF221F1C),
    surfaceVariant = Color(0xFFECE5DF),
    onSurfaceVariant = Color(0xFF645B53),
    error = Color(0xFFB83A4E),
    outline = Color(0xFFD8CFC7),
    outlineVariant = Color(0xFFE9E2DC)
)

private val SmartDialTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium
    )
)

private val SmartDialShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SmartDialTheme(
    themeStyle: ThemeStyle = ThemeStyle.LIGHT,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme: ColorScheme
    val customColors: SmartDialColors

    when (themeStyle) {
        ThemeStyle.LIGHT -> {
            colorScheme = LightScheme
            customColors = SmartDialColors(
                acceptGreen = Color(0xFF10B9A8),
                acceptGlow = Color(0xFF39E6D4),
                declineRose = Color(0xFFA92D5D),
                endCallRed = Color(0xFFD93E4A),
                recRed = Color(0xFFE53935),
                spamAmberStart = Color(0xFFC37D2E),
                spamAmberEnd = Color(0xFFA35D1C),
                spamBadge = Color(0xFFD98A2B),
                connectedTeal = Color(0xFF18BFA8),
                trayGlassColor = Color(0x80F4F3F1), // 50% opacity frosted light tray
                trayBorderColor = Color(0x99FFFFFF),
                screenGradient = null,
                isDark = false
            )
        }

        ThemeStyle.DARK_OLED -> {
            colorScheme = DarkOledScheme
            customColors = SmartDialColors(
                acceptGreen = Color(0xFF1B84B8),
                acceptGlow = Color(0xFF2FE0C9),
                declineRose = Color(0xFFD9643A),
                endCallRed = Color(0xFFE04856),
                recRed = Color(0xFFFF4B47),
                spamAmberStart = Color(0xFFB56E22),
                spamAmberEnd = Color(0xFF7D4512),
                spamBadge = Color(0xFFFFB254),
                connectedTeal = Color(0xFF28D6C5),
                trayGlassColor = Color(0x80101822), // 50% opacity dark glass tray
                trayBorderColor = Color(0x44FFFFFF),
                screenGradient = Brush.verticalGradient(
                    colors = listOf(Color(0xFF000000), Color(0xFF060B11), Color(0xFF000000))
                ),
                isDark = true
            )
        }

        ThemeStyle.GRADIENT_AURORA -> {
            colorScheme = AuroraScheme
            customColors = SmartDialColors(
                acceptGreen = Color(0xFF12B9B0),
                acceptGlow = Color(0xFF66F2E4),
                declineRose = Color(0xFFB8346F),
                endCallRed = Color(0xFFD93E5A),
                recRed = Color(0xFFE53935),
                spamAmberStart = Color(0xFFC37D2E),
                spamAmberEnd = Color(0xFF9F5B1E),
                spamBadge = Color(0xFFD98A2B),
                connectedTeal = Color(0xFF16C2B5),
                trayGlassColor = Color(0x80DCEBFA), // 50% opacity aurora glass tray
                trayBorderColor = Color(0xAAFFFFFF),
                screenGradient = Brush.linearGradient(
                    colors = listOf(Color(0xFFC7E4F5), Color(0xFFE3DCF8), Color(0xFFD6EEF0))
                ),
                isDark = false
            )
        }

        ThemeStyle.MATERIAL_YOU -> {
            colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicLightColorScheme(context)
            } else {
                MaterialYouFallbackScheme
            }
            customColors = SmartDialColors(
                acceptGreen = Color(0xFF14B59E),
                acceptGlow = Color(0xFF5EEAD4),
                declineRose = Color(0xFFAA3C5E),
                endCallRed = Color(0xFFD14343),
                recRed = Color(0xFFDC3545),
                spamAmberStart = Color(0xFFB8793A),
                spamAmberEnd = Color(0xFF945922),
                spamBadge = Color(0xFFC98332),
                connectedTeal = Color(0xFF1EA896),
                trayGlassColor = Color(0x80F8ECE6), // 50% opacity warm pastel glass tray
                trayBorderColor = Color(0x99FFFFFF),
                screenGradient = Brush.linearGradient(
                    colors = listOf(Color(0xFFFDF3EA), Color(0xFFECF7F4), Color(0xFFEAE8F9))
                ),
                isDark = false
            )
        }
    }

    CompositionLocalProvider(
        LocalSmartDialColors provides customColors,
        androidx.compose.material3.LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SmartDialTypography,
            shapes = SmartDialShapes,
            content = content
        )
    }
}

@Composable
fun smartDialDarkDynamicSchemeFallback(): ColorScheme {
    val context = LocalContext.current
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        DarkOledScheme
    }
}
