package app.mypantry.fridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.CategoryIcon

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

    /** Add button: a plus, two strokes. */
    val Plus: ImageVector by lazy {
        icon("Plus") {
            line { moveTo(12f, 5f); lineTo(12f, 19f) }
            line { moveTo(5f, 12f); lineTo(19f, 12f) }
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            line { circle(12f, 12f, 9f) }
            line { moveTo(8f, 12.5f); lineTo(11f, 15.5f); lineTo(16f, 9.5f) }
        }
    }

    /** Pantry tab: a shopping basket. */
    val Basket: ImageVector by lazy {
        icon("Basket") {
            line { moveTo(8f, 10f); lineTo(10.5f, 4.5f); moveTo(16f, 10f); lineTo(13.5f, 4.5f) }
            line { moveTo(3f, 10f); lineTo(21f, 10f) }
            line { moveTo(4.5f, 10f); lineTo(6f, 18.8f); quadTo(6.2f, 20f, 7.4f, 20f); lineTo(16.6f, 20f); quadTo(17.8f, 20f, 18f, 18.8f); lineTo(19.5f, 10f) }
            line { moveTo(9.5f, 13.5f); lineTo(9.5f, 16.5f); moveTo(14.5f, 13.5f); lineTo(14.5f, 16.5f) }
        }
    }

    /** Eat soon tab: a clock. */
    val Clock: ImageVector by lazy {
        icon("Clock") {
            line { circle(12f, 12f, 9f) }
            line { moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f) }
        }
    }

    /** Ideas tab: a light bulb. */
    val Bulb: ImageVector by lazy {
        icon("Bulb") {
            line {
                moveTo(9f, 17f); quadTo(9f, 15f, 7.6f, 13.6f)
                arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 16.4f, y1 = 13.6f)
                quadTo(15f, 15f, 15f, 17f); close()
            }
            line { moveTo(9.5f, 20f); lineTo(14.5f, 20f) }
        }
    }

    // ---------- The 11 built-in categories ----------

    val Carrot: ImageVector by lazy {
        icon("Carrot") {
            line {
                moveTo(15.5f, 8.5f); curveTo(17f, 10f, 16.5f, 11.5f, 15f, 13f); lineTo(7f, 20.2f)
                curveTo(5.8f, 21.2f, 2.8f, 18.2f, 3.8f, 17f); lineTo(11f, 9f); curveTo(12.5f, 7.5f, 14f, 7f, 15.5f, 8.5f); close()
            }
            line { moveTo(15.5f, 8.5f); lineTo(20f, 4f) }
            line { moveTo(14.8f, 7.6f); curveTo(14.5f, 5.5f, 15.5f, 3.8f, 17f, 3f) }
            line { moveTo(16.4f, 9.2f); curveTo(18.5f, 9.5f, 20.2f, 8.5f, 21f, 7f) }
            line { moveTo(9.5f, 13f); lineTo(11f, 14.5f); moveTo(7f, 16f); lineTo(8.2f, 17.2f) }
        }
    }

    /** A steak with its bone. */
    val Meat: ImageVector by lazy {
        icon("Meat") {
            line {
                moveTo(4.5f, 13f); curveTo(4.5f, 8f, 8.5f, 4.5f, 13.5f, 4.5f); curveTo(17.5f, 4.5f, 20f, 7f, 20f, 10.5f)
                curveTo(20f, 14f, 17f, 15.5f, 14f, 16.5f); curveTo(11.5f, 17.4f, 10.5f, 20f, 7.5f, 20f)
                curveTo(5.5f, 20f, 4.5f, 17f, 4.5f, 13f); close()
            }
            line { circle(14f, 10f, 2.2f) }
        }
    }

    /** A milk carton. */
    val Milk: ImageVector by lazy {
        icon("Milk") {
            line {
                moveTo(7f, 9f); lineTo(9.5f, 5f); lineTo(14.5f, 5f); lineTo(17f, 9f); lineTo(17f, 19f)
                quadTo(17f, 20f, 16f, 20f); lineTo(8f, 20f); quadTo(7f, 20f, 7f, 19f); close()
            }
            line { moveTo(7f, 9f); lineTo(17f, 9f) }
            line { moveTo(10.5f, 5f); lineTo(10.5f, 3f); lineTo(13.5f, 3f); lineTo(13.5f, 5f) }
            line { moveTo(7f, 14f); quadTo(9.5f, 12.5f, 12f, 14f); quadTo(14.5f, 15.5f, 17f, 14f) }
        }
    }

    /** A slice of bread. */
    val Bread: ImageVector by lazy {
        icon("Bread") {
            line {
                moveTo(7f, 10f); curveTo(4f, 10f, 3.8f, 5f, 7.5f, 5f); lineTo(16.5f, 5f); curveTo(20.2f, 5f, 20f, 10f, 17f, 10f)
                lineTo(17f, 19f); quadTo(17f, 20f, 16f, 20f); lineTo(8f, 20f); quadTo(7f, 20f, 7f, 19f); close()
            }
        }
    }

    /** A salad bowl. */
    val Salad: ImageVector by lazy {
        icon("Salad") {
            line { moveTo(3.5f, 12f); lineTo(20.5f, 12f); curveTo(20.5f, 16.5f, 16.8f, 20f, 12f, 20f); curveTo(7.2f, 20f, 3.5f, 16.5f, 3.5f, 12f); close() }
            line { moveTo(7f, 12f); curveTo(6.5f, 9f, 8.5f, 7f, 11f, 7.5f); curveTo(11.5f, 9.5f, 10.5f, 11.5f, 9f, 12f) }
            line { moveTo(12.5f, 12f); curveTo(12.5f, 8.5f, 15f, 6.5f, 17.5f, 7.5f); curveTo(17.5f, 10f, 16f, 11.5f, 14.5f, 12f) }
        }
    }

    /** Frozen: a thin-line snowflake (six arms, a small chevron on each). */
    val Snowflake: ImageVector by lazy {
        icon("Snowflake") {
            line { moveTo(12f, 3f); lineTo(12f, 21f) }
            line { moveTo(4.21f, 7.5f); lineTo(19.79f, 16.5f) }
            line { moveTo(4.21f, 16.5f); lineTo(19.79f, 7.5f) }
            line { moveTo(13.9f, 6.4f); lineTo(12f, 4.6f); lineTo(10.1f, 6.4f) }
            line { moveTo(8.1f, 7.55f); lineTo(5.59f, 8.3f); lineTo(6.2f, 10.85f) }
            line { moveTo(6.2f, 13.15f); lineTo(5.59f, 15.7f); lineTo(8.1f, 16.45f) }
            line { moveTo(10.1f, 17.6f); lineTo(12f, 19.4f); lineTo(13.9f, 17.6f) }
            line { moveTo(15.9f, 16.45f); lineTo(18.41f, 15.7f); lineTo(17.8f, 13.15f) }
            line { moveTo(17.8f, 10.85f); lineTo(18.41f, 8.3f); lineTo(15.9f, 7.55f) }
        }
    }

    /** Cupboard: stacked boxes. */
    val Boxes: ImageVector by lazy {
        icon("Boxes") {
            line { moveTo(3.5f, 13f); lineTo(11.5f, 13f); lineTo(11.5f, 20f); lineTo(3.5f, 20f); close() }
            line { moveTo(12.5f, 13f); lineTo(20.5f, 13f); lineTo(20.5f, 20f); lineTo(12.5f, 20f); close() }
            line { moveTo(8f, 6f); lineTo(16f, 6f); lineTo(16f, 13f); lineTo(8f, 13f); close() }
            line { moveTo(7.5f, 13f); lineTo(7.5f, 15f); moveTo(16.5f, 13f); lineTo(16.5f, 15f); moveTo(12f, 6f); lineTo(12f, 8f) }
        }
    }

    val Cookie: ImageVector by lazy {
        icon("Cookie") {
            line { circle(12f, 12f, 9f) }
            line {
                circle(9f, 9f, 0.4f); circle(14.5f, 8.5f, 0.4f); circle(15.5f, 14f, 0.4f)
                circle(9.5f, 15f, 0.4f); circle(12f, 12f, 0.4f)
            }
        }
    }

    /** Drinks: a cup. */
    val Cup: ImageVector by lazy {
        icon("Cup") {
            line { moveTo(5f, 8f); lineTo(16f, 8f); lineTo(16f, 14.5f); curveTo(16f, 17.5f, 14f, 20f, 11f, 20f); lineTo(10f, 20f); curveTo(7f, 20f, 5f, 17.5f, 5f, 14.5f); close() }
            line { moveTo(16f, 10f); lineTo(17.5f, 10f); curveTo(19.8f, 10f, 19.8f, 14.5f, 17.5f, 14.5f); lineTo(16f, 14.5f) }
            line { moveTo(9f, 3.5f); quadTo(8f, 4.75f, 9f, 6f); moveTo(12.5f, 3.5f); quadTo(11.5f, 4.75f, 12.5f, 6f) }
        }
    }

    /** Sauces: a squeezy bottle (pointed nozzle, cap, rounded shoulders) with a drop on its label. */
    val Sauce: ImageVector by lazy {
        icon("Sauce") {
            line { moveTo(11f, 6f); lineTo(11.5f, 2.9f); quadTo(12f, 2.3f, 12.5f, 2.9f); lineTo(13f, 6f) }
            line { moveTo(9.5f, 6f); lineTo(14.5f, 6f); lineTo(14.5f, 8.5f); lineTo(9.5f, 8.5f); close() }
            line {
                moveTo(9.5f, 8.5f); quadTo(7f, 9.5f, 7f, 12.5f); lineTo(7.5f, 19.5f); quadTo(7.6f, 21f, 9f, 21f); lineTo(15f, 21f)
                quadTo(16.4f, 21f, 16.5f, 19.5f); lineTo(17f, 12.5f); quadTo(17f, 9.5f, 14.5f, 8.5f)
            }
            line { moveTo(12f, 12.5f); quadTo(10f, 15.2f, 10f, 16.3f); quadTo(10f, 18f, 12f, 18f); quadTo(14f, 18f, 14f, 16.3f); quadTo(14f, 15.2f, 12f, 12.5f); close() }
        }
    }

    /** Other: three dots. */
    val Dots: ImageVector by lazy {
        icon("Dots") { line { circle(6f, 12f, 1f); circle(12f, 12f, 1f); circle(18f, 12f, 1f) } }
    }

    /** Meal ideas without a clearer icon: a fork and knife. */
    val Utensils: ImageVector by lazy {
        icon("Utensils") {
            line { moveTo(6f, 3f); lineTo(6f, 8f); moveTo(8.5f, 3f); lineTo(8.5f, 8f); moveTo(11f, 3f); lineTo(11f, 8f) }
            line { moveTo(6f, 8f); quadTo(6f, 11f, 8.5f, 11f); quadTo(11f, 11f, 11f, 8f) }
            line { moveTo(8.5f, 11f); lineTo(8.5f, 21f) }
            line { moveTo(17f, 21f); lineTo(17f, 3f); curveTo(19.5f, 4.5f, 20f, 9f, 19f, 12.5f); lineTo(17f, 12.5f) }
        }
    }

    /** A meal idea's icon ([app.mypantry.fridge.domain.recipeIconFor]), else the fork and knife. */
    fun recipe(name: String): ImageVector = app.mypantry.fridge.domain.recipeIconFor(name)?.let(::of) ?: Utensils

    /** The icon drawn for a built-in category. */
    fun of(icon: CategoryIcon): ImageVector = when (icon) {
        CategoryIcon.Carrot -> Carrot
        CategoryIcon.Meat -> Meat
        CategoryIcon.Milk -> Milk
        CategoryIcon.Bread -> Bread
        CategoryIcon.Salad -> Salad
        CategoryIcon.Snowflake -> Snowflake
        CategoryIcon.Boxes -> Boxes
        CategoryIcon.Sauce -> Sauce
        CategoryIcon.Cookie -> Cookie
        CategoryIcon.Cup -> Cup
        CategoryIcon.Dots -> Dots
    }

    /** Settings: a cog. */
    val Cog: ImageVector by lazy {
        icon("Cog") {
            line {
                moveTo(18.89f, 9.89f); lineTo(21.19f, 10.55f); lineTo(21.19f, 13.45f); lineTo(18.89f, 14.11f); lineTo(18.36f, 15.38f)
                lineTo(19.52f, 17.47f); lineTo(17.47f, 19.52f); lineTo(15.38f, 18.36f); lineTo(14.11f, 18.89f); lineTo(13.45f, 21.19f)
                lineTo(10.55f, 21.19f); lineTo(9.89f, 18.89f); lineTo(8.62f, 18.36f); lineTo(6.53f, 19.52f); lineTo(4.48f, 17.47f)
                lineTo(5.64f, 15.38f); lineTo(5.11f, 14.11f); lineTo(2.81f, 13.45f); lineTo(2.81f, 10.55f); lineTo(5.11f, 9.89f)
                lineTo(5.64f, 8.62f); lineTo(4.48f, 6.53f); lineTo(6.53f, 4.48f); lineTo(8.62f, 5.64f); lineTo(9.89f, 5.11f)
                lineTo(10.55f, 2.81f); lineTo(13.45f, 2.81f); lineTo(14.11f, 5.11f); lineTo(15.38f, 5.64f); lineTo(17.47f, 4.48f)
                lineTo(19.52f, 6.53f); lineTo(18.36f, 8.62f); close()
            }
            line { circle(12f, 12f, 3f) }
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

internal fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

/** One stroked path: no fill, the shared weight, round ends. */
internal fun ImageVector.Builder.line(block: PathBuilder.() -> Unit) = path(
    fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = LineIcons.STROKE,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
)

/** A circle as a closed path (two half arcs). */
internal fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = 2 * r, dy1 = 0f)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -2 * r, dy1 = 0f)
    close()
}

/**
 * A category's mark, the same everywhere (list and page headers, pickers, the category button): a
 * built-in category's line icon ([categoryIconFor], by name) in a small pale circle; a category the
 * user added shows its own emoji in the same circle. Decorative: the category's name is always beside it.
 */
@androidx.compose.runtime.Composable
fun CategoryBadge(name: String, emoji: String, size: androidx.compose.ui.unit.Dp = 28.dp) {
    val icon = app.mypantry.fridge.domain.categoryIconFor(name)
    if (icon != null) IconBadge(LineIcons.of(icon), size)
    else PaleCircle(size) { androidx.compose.material3.Text(emoji, fontSize = iconTextSize(size * 0.5f)) }
}

/** A line icon in the small pale circle (categories, recipes): one look everywhere. Decorative. */
@androidx.compose.runtime.Composable
fun IconBadge(icon: ImageVector, size: androidx.compose.ui.unit.Dp = 28.dp) {
    val cs = androidx.compose.material3.MaterialTheme.colorScheme
    PaleCircle(size) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = cs.onSecondaryContainer, modifier = androidx.compose.ui.Modifier.size(size * 0.62f))
    }
}

@androidx.compose.runtime.Composable
private fun PaleCircle(size: androidx.compose.ui.unit.Dp, content: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.size(size)
            .background(androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { content() }
}
