package app.mypantry.fridge.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import app.mypantry.fridge.domain.FxKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Tiny SVG-ish vector toolkit for the falling-effect sprites in docs/demo/Mascot.dc.html.
 * Coordinates are copied verbatim and drawn in the SVG viewBox units, scaled once.
 * (The mascots themselves are painted images: see Mascot.kt.)
 */

internal val Outline = Color(0xFF7A4A32)

internal sealed interface Paint
internal class Solid(val color: Color) : Paint
/** SVG currentColor: the tint passed at draw time. */
internal data object Current : Paint

internal class Line(val paint: Paint, val width: Float, val dash: FloatArray? = null, val alpha: Float = 1f)

internal class Op(val path: Path, val fill: Paint? = null, val stroke: Line? = null, val alpha: Float = 1f, val glow: Boolean = false) {
    val bounds: Rect = path.getBounds()
}

/** One drawable picture in its own viewBox. */
internal class Art(val w: Float, val h: Float, val ops: List<Op>)

// --- builders -----------------------------------------------------------------------------

internal fun d(s: String): Path = PathParser().parsePathString(s).toPath()
internal fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
    Path().apply { addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(r))) }
internal fun circ(cx: Float, cy: Float, r: Float) = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
internal fun ell(cx: Float, cy: Float, rx: Float, ry: Float) = Path().apply { addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry)) }

internal fun c(argb: Long) = Color(argb)
internal fun fill(path: Path, paint: Paint, outline: Line? = null, alpha: Float = 1f, glow: Boolean = false) =
    Op(path, paint, outline, alpha, glow)
internal fun fill(path: Path, argb: Long, outline: Line? = null, alpha: Float = 1f, glow: Boolean = false) =
    Op(path, Solid(c(argb)), outline, alpha, glow)
internal fun line(path: Path, argb: Long, width: Float, alpha: Float = 1f, dash: FloatArray? = null) =
    Op(path, stroke = Line(Solid(c(argb)), width, dash, alpha))
internal fun lineCurrent(path: Path, width: Float, alpha: Float = 1f, dash: FloatArray? = null) =
    Op(path, stroke = Line(Current, width, dash, alpha))

// --- drawing ------------------------------------------------------------------------------

private fun Paint.brush(tint: Color, b: Rect): Brush = when (this) {
    is Solid -> androidx.compose.ui.graphics.SolidColor(color)
    Current -> androidx.compose.ui.graphics.SolidColor(tint)
}

internal fun DrawScope.drawOp(op: Op, tint: Color, alpha: Float = 1f) {
    val a = op.alpha * alpha
    if (op.glow) {
        // Cheap stand-in for the demo's feGaussianBlur glow: a soft halo behind the shape.
        val b = op.bounds
        val r = b.maxDimension / 2 + 2.5f
        drawCircle(
            Brush.radialGradient(listOf(Color(0xAAFFE27A), Color(0x00FFE27A)), center = b.center, radius = r),
            radius = r, center = b.center, alpha = a,
        )
    }
    op.fill?.let { drawPath(op.path, it.brush(tint, op.bounds), alpha = a) }
    op.stroke?.let { s ->
        drawPath(
            op.path, s.paint.brush(tint, op.bounds), alpha = a * s.alpha,
            style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = s.dash?.let { PathEffect.dashPathEffect(it) }),
        )
    }
}

/** Draws [art] scaled into the rect at ([left],[top]) of size [w]x[h]. */
internal fun DrawScope.drawArt(art: Art, left: Float, top: Float, w: Float, h: Float, tint: Color = Color.Unspecified, alpha: Float = 1f) {
    withTransform({
        translate(left, top)
        scale(w / art.w, h / art.h, pivot = Offset.Zero)
    }) { art.ops.forEach { drawOp(it, tint, alpha) } }
}

// --- sprites (the demo's <symbol>s) ---------------------------------------------------------

private val flakeArm = "M12 2V22M9 4.8L12 7.5L15 4.8M9 19.2L12 16.5L15 19.2"

private fun rotated(s: String, deg: Float, cx: Float, cy: Float): Path = d(s).apply {
    transform(androidx.compose.ui.graphics.Matrix().apply { translate(cx, cy); rotateZ(deg); translate(-cx, -cy) })
}

private fun burstOps(): List<Op> {
    val ops = mutableListOf(fill(circ(30f, 30f, 14f), Current, alpha = 0.18f))
    for (k in 0 until 16) {
        val a = k * PI / 8
        val (cs, sn) = cos(a).toFloat() to sin(a).toFloat()
        val long = k % 2 == 0
        val r1 = if (long) 25f else 19f
        val path = Path().apply { moveTo(30 + 7 * cs, 30 + 7 * sn); lineTo(30 + r1 * cs, 30 + r1 * sn) }
        ops += lineCurrent(path, if (long) 2.2f else 1.6f, dash = if (long) floatArrayOf(9f, 3f, 3f, 3f) else floatArrayOf(6f, 3f, 2f, 3f))
        val rd = if (long) 29f else 22.9f
        ops += fill(circ(30 + rd * cs, 30 + rd * sn, if (long) 1.9f else 1.3f), Current)
        if (long) {
            val a2 = a + 0.122
            ops += fill(circ(30 + 33f * cos(a2).toFloat(), 30 + 33f * sin(a2).toFloat(), 0.9f), Current, alpha = 0.7f)
        }
    }
    ops += fill(circ(30f, 30f, 4.5f), 0xFFFFF6D6)
    ops += fill(circ(30f, 30f, 2f), 0xFFFFFFFF)
    return ops
}

private val B = Line(Solid(Outline), 1.5f)
private fun br(w: Float) = Line(Solid(Outline), w)

internal val sprites: Map<FxKind, Art> by lazy {
    mapOf(
        FxKind.Flake to Art(24f, 24f, listOf(
            lineCurrent(d(flakeArm), 2f), lineCurrent(rotated(flakeArm, 60f, 12f, 12f), 2f), lineCurrent(rotated(flakeArm, 120f, 12f, 12f), 2f),
        )),
        FxKind.Envelope to Art(20f, 28f, listOf(
            fill(rr(1f, 1f, 18f, 26f, 3f), 0xFFD8262E, Line(Solid(c(0xFFF2B63C)), 1.4f)),
            line(d("M1 9 Q10 16 19 9"), 0xFFF2B63C, 1.4f),
            fill(circ(10f, 17.5f, 3.4f), 0xFFF2B63C),
        )),
        FxKind.Mooncake to Art(24f, 24f, listOf(
            fill(circ(12f, 12f, 10.5f), 0xFFE3A95A, B),
            line(circ(12f, 12f, 8.3f), 0xFFB9782E, 1.3f, dash = floatArrayOf(2.2f, 1.5f)),
            fill(d("M12 6.8 L13.4 10.6 L17.2 12 L13.4 13.4 L12 17.2 L10.6 13.4 L6.8 12 L10.6 10.6 Z"), 0xFFC98A3F, br(1f)),
        )),
        FxKind.Candy to Art(32f, 20f, listOf(
            fill(d("M9.5 10 L1.5 3 Q3.5 10 1.5 17 Z"), 0xFFFFFFFF, br(1.4f)),
            fill(d("M22.5 10 L30.5 3 Q28.5 10 30.5 17 Z"), 0xFFFFFFFF, br(1.4f)),
            fill(ell(16f, 10f, 8.5f, 7f), Current, br(1.4f)),
            line(d("M11.5 6.5 Q16 9 20.5 6.5 M11.5 13.5 Q16 11 20.5 13.5"), 0xFFFFFFFF, 1.4f, alpha = 0.9f),
        )),
        FxKind.Egg to Art(20f, 26f, listOf(
            fill(d("M10 1 Q18 1 19 16 Q19 25 10 25 Q1 25 1 16 Q2 1 10 1 Z"), Current, B),
            line(d("M2.5 17 L6 13.5 L10 17 L14 13.5 L17.5 17"), 0xFFFFFFFF, 1.8f),
            fill(circ(8f, 8f, 1.3f), 0xFFFFFFFF), fill(circ(13f, 9f, 1.1f), 0xFFFFFFFF),
        )),
        FxKind.Carrot to Art(16f, 28f, listOf(
            line(d("M8 6 Q5 2 3 3 M8 6 L8 1 M8 6 Q11 2 13 3"), 0xFF5BAA4D, 2f),
            fill(d("M8 27 Q1.5 14 4 8 Q8 5 12 8 Q14.5 14 8 27 Z"), 0xFFFF9A3C, B),
            line(d("M5.5 12 L8 12.5 M8.5 17 L10.8 16.5 M7 21 L8.6 21.3"), 0xFFC9601C, 1.3f),
        )),
        FxKind.Flower to Art(24f, 24f,
            listOf(12f to 6f, 17.2f to 9f, 17.2f to 15f, 12f to 18f, 6.8f to 15f, 6.8f to 9f)
                .map { (x, y) -> fill(circ(x, y, 3.6f), Current, br(1.2f)) } +
                fill(circ(12f, 12f, 3f), 0xFFFFD84D, br(1.2f)),
        ),
        FxKind.Lantern to Art(30f, 38f, listOf(
            line(d("M15 1 V4"), 0xFF7A4A32, 1.4f),
            fill(d("M15 4 L18.6 11.2 L26.6 12.3 L20.8 17.9 L22.2 25.8 L15 22 L7.8 25.8 L9.2 17.9 L3.4 12.3 L11.4 11.2 Z"), Current, B),
            fill(d("M15 8.6 L16.9 12.6 L21 13.2 L18 16.1 L18.7 20.2 L15 18.3 L11.3 20.2 L12 16.1 L9 13.2 L13.1 12.6 Z"), 0xFFFFE9A6, br(1f)),
            line(d("M15 22 V25.5"), 0xFF7A4A32, 1.3f),
            fill(d("M12.5 25.5 H17.5 L18.2 28 H11.8 Z"), 0xFFF2B705, br(1f)),
            line(d("M13 28 V35 M15 28 V37 M17 28 V35"), 0xFFF2B705, 1.5f),
        )),
        FxKind.Burst to Art(60f, 60f, burstOps()),
    )
}
