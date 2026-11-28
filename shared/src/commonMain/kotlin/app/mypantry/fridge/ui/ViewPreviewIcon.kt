package app.mypantry.fridge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.PantryView

/**
 * The small picture beside each Pantry view option, as in the demo (docs/demo/room/Main.dc.html
 * Settings): 64 x 72, flat shapes. Decorative (the option's title says what it is).
 */
@Composable
fun ViewPreviewIcon(view: PantryView, modifier: Modifier = Modifier) {
    Canvas(modifier.size(64.dp, 72.dp).clearAndSetSemantics {}) {
        val u = size.width / 64f
        when (view) {
            PantryView.Scroll -> {
                box(0f, 0f, 64f, 72f, Color(0xFFF4EDE2), 12f, u)
                listOf(8f, 28f, 48f).forEach { y -> box(8f, y, 48f, 14f, Color(0xFFCDBFAE), 5f, u) }
            }
            PantryView.Pages -> {
                page(8f, 6f, Color(0xFFEADCC8), u)
                page(2f, 2f, Color(0xFFFFFDF8), u)
                val front = pagePath(2f, 2f, u)
                clipPath(front) { drawRect(Color(0xFFF0E4D6), Offset(2f * u, 2f * u), Size(7f * u, 62f * u)) } // inset 5 px inside the 2 px border
                drawPath(pagePath(3f, 3f, u, 50f, 60f), Color(0xFFEADCC8), style = Stroke(2f * u))
            }
            PantryView.Room -> {
                box(0f, 0f, 64f, 72f, Color(0xFFF3E4CF), 12f, u)
                box(8f, 8f, 48f, 20f, Color(0xFFC9A77C), 5f, u) // wall cupboard
                box(8f, 34f, 21f, 22f, Color(0xFFC9A77C), 5f, u) // fridge: border…
                box(10f, 36f, 17f, 18f, Color(0xFFE9F2F6), 3f, u) // …and inside
                box(35f, 34f, 21f, 22f, Color(0xFFE4CDA8), 5f, u) // counter
            }
        }
    }
}

private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float, u: Float) =
    drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))

/** A page: 52 x 62, corners 4 / 12 / 12 / 4 (spine on the left). */
private fun pagePath(x: Float, y: Float, u: Float, w: Float = 52f, h: Float = 62f) = Path().apply {
    addRoundRect(
        RoundRect(
            x * u, y * u, (x + w) * u, (y + h) * u,
            topLeftCornerRadius = CornerRadius(4f * u), topRightCornerRadius = CornerRadius(12f * u),
            bottomRightCornerRadius = CornerRadius(12f * u), bottomLeftCornerRadius = CornerRadius(4f * u),
        ),
    )
}

private fun DrawScope.page(x: Float, y: Float, c: Color, u: Float) = drawPath(pagePath(x, y, u), c)
