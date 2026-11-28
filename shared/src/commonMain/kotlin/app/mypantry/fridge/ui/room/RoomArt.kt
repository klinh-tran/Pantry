package app.mypantry.fridge.ui.room

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.FoodIcon

/**
 * Food pictures for room tiles, ported from the demo's SVG symbols (docs/demo/room/RoomView.dc.html,
 * original artwork for this project), drawn on a 48 x 48 grid. Built once, on first use.
 */
object RoomArt {
    private val cache = mutableMapOf<FoodIcon, ImageVector>()
    fun icon(food: FoodIcon): ImageVector = cache.getOrPut(food) { build(food) }

    private fun build(food: FoodIcon): ImageVector = Icon(food.name).apply {
        when (food) {
            FoodIcon.Chicken -> {
                line("M21 27L10 38", 0xFFEFE6D6, 5.5f)
                circle(10f, 40f, 3.4f, 0xFFEFE6D6); circle(6.5f, 36f, 3.4f, 0xFFEFE6D6)
                ellipse(29f, 19f, 14f, 11f, 0xFFE4986E, rotate = -35f, sheen = true)
                line("M22 14c3-2 6-2 9 0M26 24c3-1 6-3 8-6", 0xFFC97A52, 1.5f)
            }
            FoodIcon.Milk -> {
                rect(14f, 14f, 20f, 29f, 3f, 0xFFF7FAFC)
                fill("M14 14l5-8h10l5 8z", 0xFFE4685C)
                rect(21f, 3.5f, 6f, 3f, 1f, 0xFFC94F44)
                rect(14f, 24f, 20f, 10f, 0f, 0xFF7FB0DE)
                circle(24f, 29f, 3f, 0xFFFFFFFF, alpha = 0.85f)
                gloss(rectPath(14f, 14f, 20f, 29f, 3f), 14f, 34f)
            }
            FoodIcon.Eggs -> {
                fill("M4 30h40l-3 12H7z", 0xFFC9B79A)
                ellipse(14f, 26f, 6.5f, 8.5f, 0xFFF5E6C8, sheen = true)
                ellipse(24f, 25f, 6.5f, 8.5f, 0xFFEFD9B2, sheen = true)
                ellipse(34f, 26f, 6.5f, 8.5f, 0xFFF5E6C8, sheen = true)
                fill("M4 30h40l-1 4H5z", 0xFFB3A184)
            }
            FoodIcon.Carrots -> {
                fill("M30 20L7 25l16 17z", 0xFFE9812F)
                fill("M40 24L19 20l8 23z", 0xFFF29C4C)
                line("M12 26l5 1M17 32l5 1M26 24l4 4M30 31l3 1", 0xFFC5651E, 1.4f)
                line("M30 20l7-9M30 20l10-2M30 20l5 7M40 24l5-6", 0xFF5E9A4D, 3f)
            }
            FoodIcon.Noodles -> {
                rect(9f, 12f, 30f, 28f, 4f, 0xFFF4C84A)
                rect(9f, 23f, 30f, 9f, 0f, 0xFFD9503F)
                line("M13 17.5c3-3 5 3 8 0s5 3 8 0 4 2 6 0", 0xFFFFFFFF, 2f)
                fill("M9 12l2-3h26l2 3z", 0xFFE5B535)
                gloss(rectPath(9f, 12f, 30f, 28f, 4f), 9f, 39f)
            }
            FoodIcon.Rice -> {
                fill("M12 14h24l2 28H10z", 0xFFEADFC8)
                fill("M12 9h24l-1 7H13z", 0xFFD2C3A4)
                rect(15f, 23f, 18f, 13f, 2f, 0xFF7DA56E)
                circle(24f, 29.5f, 3.5f, 0xFFF6EFE4)
                gloss("M12 14h24l2 28H10z", 10f, 38f)
            }
            FoodIcon.Beans -> {
                rect(12f, 12f, 24f, 29f, 3f, 0xFFD8573F)
                rect(12f, 22f, 24f, 10f, 0f, 0xFFF5E2C0)
                circle(24f, 27f, 3f, 0xFFB7432F)
                ellipse(24f, 12f, 12f, 3.2f, 0xFFC4CBD0)
                ellipse(24f, 41f, 12f, 2.6f, 0xFFAEB6BB)
                gloss(rectPath(12f, 12f, 24f, 29f, 3f), 12f, 36f)
            }
            FoodIcon.Peas -> {
                fill("M11 10h26l2 32H9z", 0xFFCFE3F3)
                line("M11 10l3 3 3-3 3 3 3-3 3 3 3-3 3 3 3-3", 0xFFA9C8E2, 2f, round = false)
                circle(19f, 27f, 4.6f, 0xFF79B35E); circle(29f, 32f, 4.6f, 0xFF8CC46E); circle(30f, 22f, 4.6f, 0xFF79B35E)
                circle(18f, 26f, 1.4f, 0xFFFFFFFF, alpha = 0.7f)
                gloss("M11 10h26l2 32H9z", 9f, 39f)
            }
            FoodIcon.IceCream -> {
                fill("M10 21h28l-3 21H13z", 0xFFF4B6C6)
                rect(9f, 14f, 30f, 8f, 4f, 0xFFFFF4E8)
                circle(24f, 31f, 4.6f, 0xFFFFFFFF, alpha = 0.7f)
                gloss("M10 21h28l-3 21H13z", 10f, 38f)
            }
            FoodIcon.Bread -> {
                val loaf = "M6 30c0-11 8-18 18-18s18 7 18 18v9H6z"
                fill(loaf, 0xFFDE9C4F)
                sheen(loaf, 6f, 12f, 36f, 27f)
                line("M16 21l5 10M25 19l5 11M33 22l4 9", 0xFFF3D19C, 3f)
                fill("M6 36h36v3H6z", 0xFFC98A3F)
            }
            FoodIcon.Bananas -> {
                fill("M9 14c0 16 13 27 32 22-3 6-10 8-17 6C13 40 6 30 9 14z", 0xFFF2CF4A)
                line("M15 13c2 14 12 23 27 21", 0xFFE0B72F, 5f)
                line("M9 14c0 16 13 27 32 22", 0xFFC99A22, 1.5f, round = false)
                circle(9.5f, 13f, 2.6f, 0xFF7A5B2E); circle(14f, 11.5f, 2.4f, 0xFF7A5B2E)
            }
            FoodIcon.Apples -> {
                ellipse(19f, 29f, 10.5f, 10.5f, 0xFFD84C4C, sheen = true)
                ellipse(31f, 30f, 9.5f, 9.5f, 0xFF9CC25A, sheen = true)
                line("M19 18c1-4 4-5 6-5M31 21c0-3 2-5 4-5", 0xFF5E8F3E, 2.5f)
            }
            FoodIcon.Yoghurt -> {
                fill("M13 17h22l-3 24H16z", 0xFFFFFFFF)
                fill("M14.5 26h19l-1 9h-17z", 0xFFF08FA8)
                circle(24f, 30.5f, 2.6f, 0xFFD93A5C)
                rect(12f, 13f, 24f, 5f, 2f, 0xFFC9CED6)
                gloss("M13 17h22l-3 24H16z", 13f, 35f)
            }
            FoodIcon.Pasta -> {
                fill("M13 10h22l2 31H11z", 0xFFF2D77A)
                rect(15f, 20f, 18f, 12f, 2f, 0xFFFBF3DC)
                line("M18 27l3-4M23 28l3-4M28 27l3-4", 0xFFD98B3A, 3f)
                line("M13 10l3 3 3-3 3 3 3-3 3 3 3-3", 0xFFD9BC5A, 2f, round = false)
                gloss("M13 10h22l2 31H11z", 11f, 37f)
            }
            FoodIcon.Sausages -> {
                rect(7f, 12f, 34f, 9f, 4.5f, 0xFFC7684E, rotate = -10f, pivot = Offset(24f, 16f))
                rect(7f, 22f, 34f, 9f, 4.5f, 0xFFB95A41, rotate = 4f, pivot = Offset(24f, 26f))
                rect(7f, 32f, 34f, 9f, 4.5f, 0xFFC7684E, rotate = -6f, pivot = Offset(24f, 36f))
                line("M12 15h22M12 25h22M12 35h22", 0xFFEBA38E, 2f, alpha = 0.7f)
            }
            FoodIcon.Potato -> {
                ellipse(17f, 29f, 10f, 8f, 0xFFC79A63, rotate = -15f, sheen = true)
                ellipse(31f, 28f, 10f, 8f, 0xFFB98750, rotate = 12f, sheen = true)
                circle(14f, 28f, 1.1f, 0xFF8A5E30); circle(33f, 27f, 1.1f, 0xFF8A5E30); circle(26f, 31f, 1.1f, 0xFF8A5E30)
            }
            FoodIcon.Onion -> {
                ellipse(17f, 30f, 9.5f, 9.5f, 0xFFE3B15A, sheen = true)
                ellipse(32f, 31f, 8.5f, 8.5f, 0xFFB7476B, sheen = true)
                line("M17 20c-1-4 0-6 2-8M32 23c0-4 1-6 3-8", 0xFFB9893A, 2.5f)
            }
        }
    }.build()

    /** Small builder for the demo's shapes (paths, rects, circles, ellipses, its two gloss gradients). */
    private class Icon(name: String) {
        private val b = ImageVector.Builder(name, 48.dp, 48.dp, 48f, 48f)

        fun fill(d: String, color: Long, alpha: Float = 1f) {
            b.addPath(addPathNodes(d), fill = SolidColor(Color(color)), fillAlpha = alpha)
        }

        fun line(d: String, color: Long, width: Float, round: Boolean = true, alpha: Float = 1f) {
            b.addPath(
                addPathNodes(d), stroke = SolidColor(Color(color)), strokeAlpha = alpha, strokeLineWidth = width,
                strokeLineCap = if (round) StrokeCap.Round else StrokeCap.Butt,
            )
        }

        fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, color: Long, rotate: Float = 0f, pivot: Offset = Offset.Zero) =
            rotated(rotate, pivot) { fill(rectPath(x, y, w, h, r), color) }

        fun circle(cx: Float, cy: Float, r: Float, color: Long, alpha: Float = 1f) = fill(ellipsePath(cx, cy, r, r), color, alpha)

        /** An ellipse, rotated about its centre; [sheen] adds the demo's soft round highlight ("gm"). */
        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, color: Long, rotate: Float = 0f, sheen: Boolean = false) =
            rotated(rotate, Offset(cx, cy)) {
                val d = ellipsePath(cx, cy, rx, ry)
                fill(d, color)
                if (sheen) sheen(d, cx - rx, cy - ry, 2 * rx, 2 * ry)
            }

        /** "gm": white at 55% fading out, centred a third of the way in from the top left of the shape's box. */
        fun sheen(d: String, x: Float, y: Float, w: Float, h: Float) {
            val brush = Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.55f), 1f to Color.White.copy(alpha = 0f),
                center = Offset(x + 0.35f * w, y + 0.3f * h), radius = 0.8f * maxOf(w, h),
            )
            b.addPath(addPathNodes(d), fill = brush)
        }

        /** "gs": light on the left, clear in the middle, shade on the right, across [x0]..[x1]. */
        fun gloss(d: String, x0: Float, x1: Float) {
            val brush = Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.4f), 0.45f to Color.White.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.22f),
                start = Offset(x0, 0f), end = Offset(x1, 0f),
            )
            b.addPath(addPathNodes(d), fill = brush)
        }

        private fun rotated(degrees: Float, pivot: Offset, draw: () -> Unit) {
            if (degrees == 0f) return draw()
            b.addGroup(rotate = degrees, pivotX = pivot.x, pivotY = pivot.y)
            draw()
            b.clearGroup()
        }

        fun build() = b.build()
    }
}

/** A rounded rectangle as SVG path data. */
internal fun rectPath(x: Float, y: Float, w: Float, h: Float, r: Float): String {
    if (r <= 0f) return "M$x ${y}h${w}v${h}h${-w}z"
    val rr = minOf(r, w / 2, h / 2)
    return "M${x + rr} ${y}h${w - 2 * rr}a$rr $rr 0 0 1 $rr ${rr}v${h - 2 * rr}a$rr $rr 0 0 1 ${-rr} ${rr}" +
        "h${-(w - 2 * rr)}a$rr $rr 0 0 1 ${-rr} ${-rr}v${-(h - 2 * rr)}a$rr $rr 0 0 1 $rr ${-rr}z"
}

/** An ellipse as SVG path data (two arcs). */
internal fun ellipsePath(cx: Float, cy: Float, rx: Float, ry: Float): String =
    "M${cx - rx} ${cy}a$rx $ry 0 1 0 ${2 * rx} 0a$rx $ry 0 1 0 ${-2 * rx} 0z"
