package app.mypantry.fridge.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The app's own thin line icons, drawn here as stroke paths on a 24 x 24 grid (no icon library,
 * nothing downloaded). One stroke weight and round caps and joins for all of them; the colour comes
 * from the Icon's tint, so every theme colours them. Festival decorations and room art stay as they are.
 */
object LineIcons {
    /** Stroke width in grid units (about 1.75 dp at 24 dp). */
    const val STROKE = 1.75f

    val Check: ImageVector by lazy {
        icon("Check") { line { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) } }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            line { circle(12f, 12f, 9f) }
            line { moveTo(8f, 12.5f); lineTo(11f, 15.5f); lineTo(16f, 9.5f) }
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            line { moveTo(4f, 7f); lineTo(20f, 7f) }
            line { moveTo(9f, 7f); lineTo(9f, 5f); quadTo(9f, 4f, 10f, 4f); lineTo(14f, 4f); quadTo(15f, 4f, 15f, 5f); lineTo(15f, 7f) }
            line { moveTo(6f, 7f); lineTo(7f, 19f); quadTo(7.1f, 20f, 8.2f, 20f); lineTo(15.8f, 20f); quadTo(16.9f, 20f, 17f, 19f); lineTo(18f, 7f) }
            line { moveTo(10f, 11f); lineTo(10f, 16f); moveTo(14f, 11f); lineTo(14f, 16f) }
        }
    }
}

private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

/** One stroked path: no fill, the shared weight, round ends. */
private fun ImageVector.Builder.line(block: PathBuilder.() -> Unit) = path(
    fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = LineIcons.STROKE,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
)

/** A circle as a closed path (two half arcs). */
private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = 2 * r, dy1 = 0f)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -2 * r, dy1 = 0f)
    close()
}
