package app.mypantry.fridge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.PantryView

/**
 * A tiny drawn phone showing each Pantry view, the same style for all three: a rounded frame,
 * flat shapes on a 40 x 56 grid. Decorative (the option's title says what it is).
 */
@Composable
fun ViewPreviewIcon(view: PantryView, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val frame = cs.outline
    val accent = cs.primary
    val soft = cs.primaryContainer
    val line = cs.outlineVariant
    Canvas(modifier.size(40.dp, 56.dp).clearAndSetSemantics {}) {
        val u = size.width / 40f
        fun box(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = 2f) =
            drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
        drawRoundRect(Color.White, Offset(u, u), Size(38 * u, 54 * u), CornerRadius(7 * u))
        when (view) {
            PantryView.Scroll -> {
                // Stacked cards, the last one cut off: a list to scroll.
                listOf(7f, 19f, 31f, 43f).forEach { y ->
                    box(6f, y, 28f, if (y == 43f) 7f else 9f, soft)
                    box(8f, y + 2f, 5f, 5f, accent, 1.5f)
                    box(15f, y + 3.5f, 14f, 2f, line, 1f)
                }
            }
            PantryView.Pages -> {
                // A page with a turned corner, and the dots under it.
                box(6f, 7f, 28f, 36f, soft, 3f)
                drawPath(
                    androidx.compose.ui.graphics.Path().apply {
                        moveTo(34f * u, 33f * u); lineTo(34f * u, 43f * u); lineTo(24f * u, 43f * u); close()
                    },
                    accent.copy(alpha = 0.55f),
                )
                box(10f, 12f, 8f, 8f, accent, 2f)
                listOf(24f, 28f, 32f).forEach { y -> box(10f, y, 18f, 2f, line, 1f) }
                listOf(14f, 20f, 26f).forEachIndexed { i, x ->
                    drawCircle(if (i == 0) accent else line, 1.8f * u, Offset(x * u, 49f * u))
                }
            }
            PantryView.Room -> {
                // The kitchen: wall cupboard, fridge-freezer, counter with a shelf, floor.
                box(4f, 4f, 32f, 48f, Color(0xFFF3E4CF), 5f)
                box(6f, 7f, 28f, 10f, Color(0xFFC79B66), 2f)
                box(19.5f, 7f, 1f, 10f, Color(0xFFB98F5E), 0f)
                box(6f, 19f, 13f, 28f, Color(0xFF2A2F34), 3f)
                box(7.5f, 20.5f, 10f, 14f, Color(0xFFF4FAFB), 1.5f)
                box(7.5f, 36f, 10f, 9.5f, Color(0xFFDCEBF6), 1.5f)
                box(21f, 26f, 13f, 2f, Color(0xFFC79A63), 1f)
                drawCircle(Color(0xFFF2CF4A), 2.2f * u, Offset(25f * u, 23.6f * u))
                box(21f, 33f, 13f, 2f, Color(0xFFC79A63), 1f)
                box(21.5f, 35f, 12f, 12f, Color(0xFFECE8DF), 1f)
                box(4f, 47f, 32f, 5f, Color(0xFFD2AF80), 0f)
                drawCircle(Color(0xFFD9694F), 1.6f * u, Offset(12.5f * u, 27f * u))
            }
        }
        frame(frame, u)
    }
}

private fun DrawScope.frame(c: Color, u: Float) =
    drawRoundRect(c, Offset(u, u), Size(38 * u, 54 * u), CornerRadius(7 * u), style = Stroke(2 * u))
