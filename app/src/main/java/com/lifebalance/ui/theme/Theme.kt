package com.lifebalance.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.lifebalance.data.prefs.ThemeMode

@Immutable
data class LbColors(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val textSecondary: Color,
    val muted: Color,
    val divider: Color,
    val isDark: Boolean,
)

val DarkLbColors = LbColors(
    background = Color(0xFF111315), surface = Color(0xFF1C2023), elevated = Color(0xFF252B28),
    accent = Color(0xFFB6F36A), onAccent = Color(0xFF111315),
    text = Color(0xFFE9ECE8), textSecondary = Color(0xFFA1A7A4), muted = Color(0xFF59625B),
    divider = Color(0xFF343A36), isDark = true,
)

val LightLbColors = LbColors(
    background = Color(0xFFF4F5F2), surface = Color(0xFFFFFFFF), elevated = Color(0xFFECEEE9),
    accent = Color(0xFFB6F36A), onAccent = Color(0xFF111315),
    text = Color(0xFF15181A), textSecondary = Color(0xFF5C6460), muted = Color(0xFFB4BAB5),
    divider = Color(0xFFE2E5DF), isDark = false,
)

val LocalLbColors = staticCompositionLocalOf { DarkLbColors }

object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val screen = 20.dp
}

object LbShape {
    val small = RoundedCornerShape(16.dp)
    val medium = RoundedCornerShape(20.dp)
    val large = RoundedCornerShape(24.dp)
}

object LbType {
    private const val TNUM = "tnum"
    val display = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp, fontFeatureSettings = TNUM)
    val number = TextStyle(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.5).sp, fontFeatureSettings = TNUM)
    val numberM = TextStyle(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light, fontFeatureSettings = TNUM)
    val headlineL = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)
    val headlineM = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
    val bodyL = TextStyle(fontSize = 16.sp, lineHeight = 22.sp)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val caption = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val label = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
}

object LbTheme {
    val colors: LbColors @androidx.compose.runtime.Composable get() = LocalLbColors.current
}

@Composable
fun LifeBalanceTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val c = if (dark) DarkLbColors else LightLbColors
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent, onPrimary = c.onAccent,
        background = c.background, onBackground = c.text,
        surface = c.surface, onSurface = c.text,
        surfaceVariant = c.elevated, onSurfaceVariant = c.textSecondary,
        outline = c.divider, outlineVariant = c.divider,
        surfaceContainer = c.surface, surfaceContainerHigh = c.elevated,
    )
    val typography = Typography(
        bodyLarge = LbType.bodyL, bodyMedium = LbType.body, bodySmall = LbType.caption,
        titleLarge = LbType.headlineM, titleMedium = LbType.bodyL.copy(fontWeight = FontWeight.Medium),
        labelLarge = LbType.body.copy(fontWeight = FontWeight.Medium), labelMedium = LbType.label, labelSmall = LbType.label,
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalLbColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = Shapes(small = LbShape.small, medium = LbShape.medium, large = LbShape.large),
            content = content,
        )
    }
}
