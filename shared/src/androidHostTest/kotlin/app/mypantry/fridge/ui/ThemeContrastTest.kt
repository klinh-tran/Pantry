package app.mypantry.fridge.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.mypantry.fridge.domain.AppTheme
import kotlin.test.Test
import kotlin.test.assertTrue

/** WCAG contrast of every text/background pair the app uses, in all 7 themes (AA: 4.5:1 for normal text). */
class ThemeContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance().toDouble(), b.luminance().toDouble()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Text colour to background, as used on screen. */
    private fun pairs(cs: ColorScheme) = listOf(
        "text on background" to (cs.onBackground to cs.background),
        "text on surface" to (cs.onSurface to cs.surface),
        "muted text on background" to (cs.onSurfaceVariant to cs.background),
        "muted text on surfaceVariant (photo box, cards)" to (cs.onSurfaceVariant to cs.surfaceVariant),
        "muted text on surfaceContainerLow (cards)" to (cs.onSurfaceVariant to cs.surfaceContainerLow),
        "muted text on surfaceContainerHighest" to (cs.onSurfaceVariant to cs.surfaceContainerHighest),
        "button text on primary" to (cs.onPrimary to cs.primary),
        "text buttons / links on background" to (cs.primary to cs.background),
        "nav and chip text on primaryContainer" to (cs.onPrimaryContainer to cs.primaryContainer),
        "reminder and chip text on secondaryContainer" to (cs.onSecondaryContainer to cs.secondaryContainer),
        "stepper text on secondaryContainer" to (cs.onSecondaryContainer to cs.secondaryContainer),
        "use-by soon on tertiaryContainer" to (cs.onTertiaryContainer to cs.tertiaryContainer),
        "use-by today on errorContainer" to (cs.onErrorContainer to cs.errorContainer),
        "error text on background" to (cs.error to cs.background),
        "celebration streak line on primaryContainer" to (cs.onSurfaceVariant to cs.primaryContainer),
        "swipe Use up" to (cs.onUseUpContainer to cs.useUpContainer),
        "swipe Delete" to (cs.onErrorContainer to cs.errorContainer),
        "snackbar text" to (cs.inverseOnSurface to cs.inverseSurface),
        "snackbar Undo" to (cs.primaryContainer to cs.inverseSurface),
        // Fixed colours used on top of theme surfaces (white cards, review lines).
        "muted text on white cards" to (cs.onSurfaceVariant to Color.White),
        "review 'Check this' on card" to (Color(0xFF8A3B12) to cs.surfaceContainerHighest),
        "review 'Matched' on card" to (Color(0xFF1D4A30) to cs.surfaceContainerHighest),
    )

    @Test fun everyThemeMeetsAA() {
        val failures = AppTheme.entries.flatMap { theme ->
            pairs(themeColorScheme(theme)).mapNotNull { (what, p) ->
                val r = contrast(p.first, p.second)
                if (r < 4.5) "${theme.name}: $what = ${"%.2f".format(r)}" else null
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
