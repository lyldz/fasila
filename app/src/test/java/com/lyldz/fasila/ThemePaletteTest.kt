package com.lyldz.fasila

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.lyldz.fasila.ui.theme.DarkCircadian
import com.lyldz.fasila.ui.theme.DarkColorScheme
import com.lyldz.fasila.ui.theme.DarkExtra
import com.lyldz.fasila.ui.theme.FasilaTypography
import com.lyldz.fasila.ui.theme.LightCircadian
import com.lyldz.fasila.ui.theme.LightColorScheme
import com.lyldz.fasila.ui.theme.LightExtra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    private fun contrast(a: Color, b: Color): Float {
        val hi = maxOf(a.luminance(), b.luminance())
        val lo = minOf(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun assertAa(name: String, fg: Color, bg: Color) {
        assertTrue("$name: ${contrast(fg, bg)}", contrast(fg, bg) >= 4.5f)
    }

    @Test
    fun ownerPaletteIsUsed() {
        assertEquals(Color(0xFFE8845A), DarkExtra.copper)
        assertEquals(Color(0xFFA9441F), LightExtra.copper)
        assertEquals(Color(0xFF9DBFA4), DarkExtra.indigo)
        assertEquals(Color(0xFF3F6B4F), LightExtra.indigo)
        assertEquals(DarkExtra.indigo, DarkCircadian.eat)
        assertEquals(LightExtra.indigo, LightCircadian.eat)
    }

    @Test
    fun extraColorTextPairsMeetAa() {
        for (c in listOf(DarkExtra, LightExtra)) {
            for (bg in listOf(c.background, c.card)) {
                assertAa("text ${c.isDark}", c.text, bg)
                assertAa("muted ${c.isDark}", c.mutedText, bg)
                assertAa("accent ${c.isDark}", c.copper, bg)
                assertAa("eat ${c.isDark}", c.indigo, bg)
            }
            assertAa("accent/soft ${c.isDark}", c.copper, c.copperSoft)
            assertAa("eat/soft ${c.isDark}", c.indigo, c.indigoSoft)
            assertAa("onAccent ${c.isDark}", c.onAccent, c.copper)
        }
    }

    @Test
    fun materialSchemePairsMeetAa() {
        for (s in listOf(DarkColorScheme, LightColorScheme)) {
            assertAa("primary", s.onPrimary, s.primary)
            assertAa("secondary", s.onSecondary, s.secondary)
            assertAa("secondaryContainer", s.onSecondaryContainer, s.secondaryContainer)
            assertAa("primaryContainer", s.onPrimaryContainer, s.primaryContainer)
            assertAa("error", s.onError, s.error)
            assertAa("snackbar", s.inverseOnSurface, s.inverseSurface)
            assertAa("snackbar action", s.inversePrimary, s.inverseSurface)
            for (bg in listOf(s.background, s.surface, s.surfaceVariant, s.surfaceContainerHigh, s.surfaceContainerHighest)) {
                assertAa("onSurface", s.onSurface, bg)
                assertAa("onSurfaceVariant", s.onSurfaceVariant, bg)
                assertAa("primary text", s.primary, bg)
            }
        }
    }

    /** Material varsayılanı mor tonlar üretir; hiçbir rol mavi-mor aralığında kalmamalı. */
    @Test
    fun noBlueOrPurpleRoleLeft() {
        fun roles(s: ColorScheme) = listOf(
            s.primary, s.primaryContainer, s.inversePrimary, s.secondary, s.secondaryContainer,
            s.tertiary, s.tertiaryContainer, s.background, s.surface, s.surfaceVariant, s.surfaceTint,
            s.inverseSurface, s.outline, s.outlineVariant, s.surfaceBright, s.surfaceDim,
            s.surfaceContainerLowest, s.surfaceContainerLow, s.surfaceContainer,
            s.surfaceContainerHigh, s.surfaceContainerHighest
        )
        for (color in roles(DarkColorScheme) + roles(LightColorScheme)) {
            val argb = color.toArgb()
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue("mavi/mor: ${Integer.toHexString(argb)}", b <= maxOf(r, g))
        }
    }

    @Test
    fun allTypographyStylesUseTabularNumbers() {
        val t = FasilaTypography
        listOf(
            t.displayLarge, t.displayMedium, t.displaySmall, t.headlineLarge, t.headlineMedium,
            t.headlineSmall, t.titleLarge, t.titleMedium, t.titleSmall, t.bodyLarge, t.bodyMedium,
            t.bodySmall, t.labelLarge, t.labelMedium, t.labelSmall
        ).forEach { assertEquals("tnum", it.fontFeatureSettings) }
    }
}
