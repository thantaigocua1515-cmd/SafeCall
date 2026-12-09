package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ShieldSemanticColors(
    val safe: Color,
    val safeContainer: Color,
    val onSafeContainer: Color,
    val suspicious: Color,
    val suspiciousContainer: Color,
    val onSuspiciousContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val heroNavy: Color,
    val radarAccent: Color
)

private val DarkShieldSemantics = ShieldSemanticColors(
    safe = ShieldEmerald,
    safeContainer = ShieldEmeraldContainer,
    onSafeContainer = Color(0xFF6EE7B7),
    suspicious = CautionAmber,
    suspiciousContainer = CautionAmberContainer,
    onSuspiciousContainer = Color(0xFFFDE68A),
    danger = AlertCrimson,
    dangerContainer = AlertCrimsonContainer,
    onDangerContainer = Color(0xFFFCA5A5),
    heroNavy = MidnightNavy,
    radarAccent = CyberCyan
)

private val LightShieldSemantics = ShieldSemanticColors(
    safe = ShieldEmeraldDark,
    safeContainer = ShieldEmeraldSoft,
    onSafeContainer = Color(0xFF065F46),
    suspicious = CautionAmberDark,
    suspiciousContainer = CautionAmberSoft,
    onSuspiciousContainer = Color(0xFF92400E),
    danger = AlertCrimsonDark,
    dangerContainer = AlertCrimsonSoft,
    onDangerContainer = Color(0xFF991B1B),
    heroNavy = MidnightNavy,
    radarAccent = CyberCyanDark
)

val LocalShieldColors = staticCompositionLocalOf { DarkShieldSemantics }

private val DarkColorScheme = darkColorScheme(
    primary = ShieldEmerald,
    onPrimary = Color(0xFF022C22),
    primaryContainer = ShieldEmeraldContainer,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = CyberCyan,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = ElevatedSlate,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = CautionAmber,
    onTertiary = Color(0xFF3A2000),
    error = AlertCrimson,
    onError = Color(0xFFFFFFFF),
    errorContainer = AlertCrimsonContainer,
    onErrorContainer = Color(0xFFFECACA),
    background = MidnightNavy,
    onBackground = DarkTextPrimary,
    surface = DeepSlate,
    onSurface = DarkTextPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = DarkTextSecondary,
    outline = SlateBorder,
    outlineVariant = Color(0xFF1B364E)
)

private val LightColorScheme = lightColorScheme(
    primary = ShieldEmeraldDark,
    onPrimary = PureWhite,
    primaryContainer = ShieldEmeraldSoft,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = CyberCyanDark,
    onSecondary = PureWhite,
    secondaryContainer = SoftSteelSurface,
    onSecondaryContainer = InkPrimary,
    tertiary = CautionAmberDark,
    onTertiary = PureWhite,
    error = AlertCrimsonDark,
    onError = PureWhite,
    errorContainer = AlertCrimsonSoft,
    onErrorContainer = Color(0xFF7F1D1D),
    background = AlabasterBg,
    onBackground = InkPrimary,
    surface = PureWhite,
    onSurface = InkPrimary,
    surfaceVariant = SoftSteelSurface,
    onSurfaceVariant = InkSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFDDE6EF)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KhienSoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semantics = if (darkTheme) DarkShieldSemantics else LightShieldSemantics

    CompositionLocalProvider(LocalShieldColors provides semantics) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}

object KhienSoThemeTokens {
    val shieldColors: ShieldSemanticColors
        @Composable get() = LocalShieldColors.current
}
