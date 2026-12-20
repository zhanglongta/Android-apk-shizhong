package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.ClockThemeMode

@Immutable
data class ClockPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val onAccent: Color,
    val outline: Color,
    val glow: Color,
)

val LocalClockPalette = staticCompositionLocalOf {
    ClockPalette(
        isDark = true,
        bg = OledBg,
        surface = OledSurface,
        surfaceAlt = OledSurfaceAlt,
        primaryText = OledOnBg,
        secondaryText = OledSecondary,
        accent = OledAccent,
        onAccent = OledOnAccent,
        outline = OledOutline,
        glow = OledGlow,
    )
}

fun paletteFor(mode: ClockThemeMode): ClockPalette = when (mode) {
    ClockThemeMode.OLED_NIGHT -> ClockPalette(
        isDark = true,
        bg = OledBg,
        surface = OledSurface,
        surfaceAlt = OledSurfaceAlt,
        primaryText = OledOnBg,
        secondaryText = OledSecondary,
        accent = OledAccent,
        onAccent = OledOnAccent,
        outline = OledOutline,
        glow = OledGlow,
    )
    ClockThemeMode.WARM_PAPER -> ClockPalette(
        isDark = false,
        bg = PaperBg,
        surface = PaperSurface,
        surfaceAlt = PaperSurfaceAlt,
        primaryText = PaperOnBg,
        secondaryText = PaperSecondary,
        accent = PaperAccent,
        onAccent = PaperOnAccent,
        outline = PaperOutline,
        glow = PaperGlow,
    )
    ClockThemeMode.RETRO_VFD -> ClockPalette(
        isDark = true,
        bg = VfdBg,
        surface = VfdSurface,
        surfaceAlt = VfdSurfaceAlt,
        primaryText = VfdOnBg,
        secondaryText = VfdSecondary,
        accent = VfdAccent,
        onAccent = VfdOnAccent,
        outline = VfdOutline,
        glow = VfdGlow,
    )
}

@Composable
fun LiteClockTheme(
    themeMode: ClockThemeMode = ClockThemeMode.OLED_NIGHT,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(themeMode)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.secondaryText,
            background = palette.bg,
            onBackground = palette.primaryText,
            surface = palette.surface,
            onSurface = palette.primaryText,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.outline,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.secondaryText,
            background = palette.bg,
            onBackground = palette.primaryText,
            surface = palette.surface,
            onSurface = palette.primaryText,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.outline,
        )
    }

    CompositionLocalProvider(LocalClockPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
