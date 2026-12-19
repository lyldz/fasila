package com.lyldz.fasila.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class FasilaExtraColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val copper: Color,
    val copperSoft: Color,
    val indigo: Color,
    val indigoSoft: Color,
    val text: Color,
    val mutedText: Color,
    val track: Color,
    val cardBorder: Color,
    val onAccent: Color
)

private val DarkExtra = FasilaExtraColors(
    isDark = true,
    background = Color(0xFF0B0E1A),
    card = Color(0xFF151A2E),
    copper = Color(0xFFE07A5F),
    copperSoft = Color(0xFF281A1F),
    indigo = Color(0xFF818CF8),
    indigoSoft = Color(0xFF1C2340),
    text = Color(0xFFF1F5F9),
    mutedText = Color(0xFF94A3B8),
    track = Color(0xFF222945),
    cardBorder = Color(0xFF232B47),
    onAccent = Color(0xFF0B0E1A)
)

private val LightExtra = FasilaExtraColors(
    isDark = false,
    background = Color(0xFFF6F7FB),
    card = Color(0xFFFFFFFF),
    copper = Color(0xFFB4492F),
    copperSoft = Color(0xFFFAEDE9),
    indigo = Color(0xFF4F46E5),
    indigoSoft = Color(0xFFEEF0FA),
    text = Color(0xFF111827),
    mutedText = Color(0xFF5A6A80),
    track = Color(0xFFE2E6F0),
    cardBorder = Color(0xFFDCE1EC),
    onAccent = Color(0xFFFFFFFF)
)

val LocalFasilaColors = staticCompositionLocalOf { DarkExtra }

/** Yeni OLED sirkadiyen ana ekran belirteçleri (tokens). Koyu: gerçek OLED siyahına yakın sıcak ton. */
@Immutable
data class CircadianTokens(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val outline: Color,
    val text: Color,
    val textMuted: Color,
    val track: Color,
    val ember: Color,
    val amber: Color,
    val sun: Color,
    val eat: Color,
    val onAccent: Color
)

val DarkCircadian = CircadianTokens(
    isDark = true,
    bg = Color(0xFF090504),
    surface = Color(0xFF150D0A),
    outline = Color(0xFF2E1E17),
    text = Color(0xFFF4E9E1),
    textMuted = Color(0xFFB7A296),
    track = Color(0xFF3A2A22),
    ember = Color(0xFFE8845A),
    amber = Color(0xFFF2B56B),
    sun = Color(0xFFF7C97F),
    eat = Color(0xFFA9B4F5),
    onAccent = Color(0xFF1A0C06)
)

val LightCircadian = CircadianTokens(
    isDark = false,
    bg = Color(0xFFFBF4EE),
    surface = Color(0xFFFFFFFF),
    outline = Color(0xFFE6D6CA),
    text = Color(0xFF2B1810),
    textMuted = Color(0xFF6B5446),
    track = Color(0xFFD9C7BA),
    ember = Color(0xFFA9441F),
    amber = Color(0xFF8A5A12),
    sun = Color(0xFFD9892B),
    eat = Color(0xFF4B55C9),
    onAccent = Color(0xFFFFFFFF)
)

val LocalCircadian = staticCompositionLocalOf { DarkCircadian }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFE07A5F),
    onPrimary = Color(0xFF0B0E1A),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF0B0E1A),
    background = Color(0xFF0B0E1A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF151A2E),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1D243E),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2D3659)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFC2573C),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF4F46E5),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEDF0F7),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD2E1)
)

private val FasilaTypography = Typography(
    displayLarge = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun FasilaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val extra = if (darkTheme) DarkExtra else LightExtra
    val scheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(
        LocalFasilaColors provides extra,
        LocalCircadian provides (if (darkTheme) DarkCircadian else LightCircadian)
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = FasilaTypography,
            content = content
        )
    }
}
