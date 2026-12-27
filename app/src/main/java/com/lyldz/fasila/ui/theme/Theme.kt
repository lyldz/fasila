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

// Belirteç adları (copper, indigo...) sabit kalır; "indigo" artık sakin yeşil yeme/durum rengidir.
internal val DarkExtra = FasilaExtraColors(
    isDark = true,
    background = Color(0xFF090504),
    card = Color(0xFF150D0A),
    copper = Color(0xFFE8845A),
    copperSoft = Color(0xFF2E1A12),
    indigo = Color(0xFF9DBFA4),
    indigoSoft = Color(0xFF17231A),
    text = Color(0xFFF4E9E1),
    mutedText = Color(0xFFB7A296),
    track = Color(0xFF3A2A22),
    cardBorder = Color(0xFF2E1E17),
    onAccent = Color(0xFF1A0C06)
)

internal val LightExtra = FasilaExtraColors(
    isDark = false,
    background = Color(0xFFFBF4EE),
    card = Color(0xFFFFFFFF),
    copper = Color(0xFFA9441F),
    copperSoft = Color(0xFFF8E7DE),
    indigo = Color(0xFF3F6B4F),
    indigoSoft = Color(0xFFE6EFE8),
    text = Color(0xFF2B1810),
    mutedText = Color(0xFF6B5446),
    track = Color(0xFFE9DBD0),
    cardBorder = Color(0xFFE6D6CA),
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
    eat = Color(0xFF9DBFA4),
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
    eat = Color(0xFF3F6B4F),
    onAccent = Color(0xFFFFFFFF)
)

val LocalCircadian = staticCompositionLocalOf { DarkCircadian }

internal val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFE8845A),
    onPrimary = Color(0xFF1A0C06),
    primaryContainer = Color(0xFF4A2314),
    onPrimaryContainer = Color(0xFFFFDBCB),
    inversePrimary = Color(0xFFA9441F),
    secondary = Color(0xFF9DBFA4),
    onSecondary = Color(0xFF0F2016),
    secondaryContainer = Color(0xFF233729),
    onSecondaryContainer = Color(0xFFD3EBD8),
    tertiary = Color(0xFFF2B56B),
    onTertiary = Color(0xFF2A1700),
    tertiaryContainer = Color(0xFF46300F),
    onTertiaryContainer = Color(0xFFFFDDAE),
    background = Color(0xFF090504),
    onBackground = Color(0xFFF4E9E1),
    surface = Color(0xFF150D0A),
    onSurface = Color(0xFFF4E9E1),
    surfaceVariant = Color(0xFF231813),
    onSurfaceVariant = Color(0xFFB7A296),
    surfaceTint = Color(0xFFE8845A),
    inverseSurface = Color(0xFFF4E9E1),
    inverseOnSurface = Color(0xFF2B1810),
    error = Color(0xFFFFB4A9),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF7A6155),
    outlineVariant = Color(0xFF3A2A22),
    surfaceBright = Color(0xFF2E211B),
    surfaceDim = Color(0xFF090504),
    surfaceContainerLowest = Color(0xFF050302),
    surfaceContainerLow = Color(0xFF120B08),
    surfaceContainer = Color(0xFF150D0A),
    surfaceContainerHigh = Color(0xFF1F1511),
    surfaceContainerHighest = Color(0xFF2A1D17)
)

internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFFA9441F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF8E7DE),
    onPrimaryContainer = Color(0xFF4A1C0A),
    inversePrimary = Color(0xFFFFB59A),
    secondary = Color(0xFF3F6B4F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEBE0),
    onSecondaryContainer = Color(0xFF163322),
    tertiary = Color(0xFF8A5A12),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBE7C6),
    onTertiaryContainer = Color(0xFF3A2500),
    background = Color(0xFFFBF4EE),
    onBackground = Color(0xFF2B1810),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF2B1810),
    surfaceVariant = Color(0xFFF3E8E0),
    onSurfaceVariant = Color(0xFF6B5446),
    surfaceTint = Color(0xFFA9441F),
    inverseSurface = Color(0xFF3A2A22),
    inverseOnSurface = Color(0xFFFBF4EE),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF8C7263),
    outlineVariant = Color(0xFFE6D6CA),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFEADBD0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDF8F4),
    surfaceContainer = Color(0xFFFAF1EA),
    surfaceContainerHigh = Color(0xFFF6ECE4),
    surfaceContainerHighest = Color(0xFFF1E4DA)
)

// Tüm stillerde tabular rakam: sayaç ve saatler değişirken kaymaz.
private fun tnum(style: TextStyle) = style.copy(fontFeatureSettings = "tnum")

private val Base = Typography()

internal val FasilaTypography = Typography(
    displayLarge = tnum(TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)),
    displayMedium = tnum(Base.displayMedium),
    displaySmall = tnum(Base.displaySmall),
    headlineLarge = tnum(Base.headlineLarge),
    headlineMedium = tnum(TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)),
    headlineSmall = tnum(Base.headlineSmall),
    titleLarge = tnum(TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)),
    titleMedium = tnum(TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)),
    titleSmall = tnum(Base.titleSmall),
    bodyLarge = tnum(TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal)),
    bodyMedium = tnum(TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal)),
    bodySmall = tnum(Base.bodySmall),
    labelLarge = tnum(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold)),
    labelMedium = tnum(TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)),
    labelSmall = tnum(TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium))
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
