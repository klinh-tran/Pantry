package app.mypantry.fridge.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.mypantry.fridge.domain.AppTheme

/**
 * Every festival theme is light (cream backgrounds), so the scheme is light even in system dark mode;
 * MainActivity keeps system-bar icons dark to match.
 */
fun themeColorScheme(theme: AppTheme): ColorScheme {
    val accent = Color(theme.accent)
    val bg = Color(theme.bg)
    val tint = Color(theme.tint)
    val navFg = Color(theme.navFg)
    val ink = Color(0xFF2B2A33)
    val muted = Color(0xFF55555F)
    return lightColorScheme(
        primary = accent, onPrimary = Color.White,
        primaryContainer = tint, onPrimaryContainer = navFg,
        secondary = navFg, onSecondary = Color.White,
        secondaryContainer = tint, onSecondaryContainer = navFg,
        background = bg, onBackground = ink,
        surface = bg, onSurface = ink,
        surfaceVariant = lerp(bg, tint, 0.6f), onSurfaceVariant = muted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = lerp(bg, Color.White, 0.6f),
        surfaceContainer = lerp(bg, tint, 0.3f),
        surfaceContainerHigh = lerp(bg, tint, 0.45f),
        surfaceContainerHighest = lerp(bg, tint, 0.6f),
        outline = Color(0xFF8F8473), outlineVariant = Color(0xFFF0E4D6),
    )
}

/** The "Use up" green (Material has no green role): deep text and icon colour. */
private val USE_UP_INK = Color(0xFF1E5631)

/** "Use up" behind a list row: a pale green blended into the theme's own background, with deep green on it. */
val ColorScheme.useUpContainer: Color get() = lerp(background, Color(0xFF4CAF50), 0.2f)
val ColorScheme.onUseUpContainer: Color get() = USE_UP_INK
