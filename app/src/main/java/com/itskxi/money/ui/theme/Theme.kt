package com.itskxi.money.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalMoneyColors = staticCompositionLocalOf { DustyBlueColors }
private val LocalMoneyTypography = staticCompositionLocalOf { MoneyTypography() }

/**
 * App theme. Screens read design tokens through [MoneyTheme.colors] and [MoneyTheme.type];
 * stock Material 3 components get a colour scheme and type scale mapped from the same tokens.
 *
 * @param palette the light or the dark look; light by default.
 */
@Composable
fun MoneyTheme(
    palette: ThemePalette = ThemePalette.Light,
    content: @Composable () -> Unit,
) {
    val colors = palette.colors
    val typography = MoneyTypography()
    val base = if (colors.isDark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        primaryContainer = colors.bgAccentSoft,
        onPrimaryContainer = colors.accentInk,
        secondary = colors.accentBright,
        onSecondary = colors.onAccent,
        secondaryContainer = colors.bgAccentSoft,
        onSecondaryContainer = colors.accentInk,
        tertiary = colors.pendingAccent,
        onTertiary = colors.onAccent,
        tertiaryContainer = colors.pendingBadgeBg,
        onTertiaryContainer = colors.pendingInk,
        background = colors.bgCanvas,
        onBackground = colors.inkPrimary,
        surface = colors.bgSurface,
        onSurface = colors.inkPrimary,
        surfaceVariant = colors.bgSubtle,
        onSurfaceVariant = colors.inkSecondary,
        surfaceContainerLowest = colors.bgSurface,
        surfaceContainerLow = colors.bgCanvas,
        surfaceContainer = colors.bgSurface,
        surfaceContainerHigh = colors.bgSurface,
        surfaceContainerHighest = colors.bgSubtle,
        outline = colors.borderStrong,
        outlineVariant = colors.borderHairline,
        error = colors.danger,
    ).let {
        // The message bar at the bottom: Material's own dark theme would make it nearly white.
        if (!colors.isDark) it else it.copy(inverseSurface = colors.bgAccentTint, inverseOnSurface = colors.inkPrimary, inversePrimary = colors.accentInk)
    }
    CompositionLocalProvider(
        LocalMoneyColors provides colors,
        LocalMoneyTypography provides typography,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography.toMaterialTypography(), content = content)
    }
}

/** Access to the current design tokens from any composable. */
object MoneyTheme {
    val colors: MoneyColors
        @Composable @ReadOnlyComposable get() = LocalMoneyColors.current

    val type: MoneyTypography
        @Composable @ReadOnlyComposable get() = LocalMoneyTypography.current
}
