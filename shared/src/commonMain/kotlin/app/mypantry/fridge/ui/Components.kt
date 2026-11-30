package app.mypantry.fridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.daysLeft
import app.mypantry.fridge.domain.formatQty
import kotlinx.datetime.LocalDate

/** Pictures to try in order: the chosen source first, then the other one; the emoji comes after both. */
fun imageOrder(imageUrl: String?, photoPath: String?, showOwnPhoto: Boolean): List<String> =
    (if (showOwnPhoto) listOf(photoPath, imageUrl) else listOf(imageUrl, photoPath)).filterNotNull()

/**
 * An item's picture: official image, else user photo; with neither, a built-in category's line icon
 * in its pale circle filling the slot ([categoryName]), else the category's emoji. Coil is used only here.
 */
@Composable
fun ItemImage(
    imageUrl: String?, photoPath: String?, emoji: String, size: Dp = 56.dp, showOwnPhoto: Boolean = false,
    categoryName: String? = null, itemName: String? = null,
) {
    // Chosen source (official image by default), then the other, then the icon or emoji; a failed load (offline, file gone) falls through.
    var urlFailed by remember(imageUrl) { mutableStateOf(false) }
    var photoFailed by remember(photoPath) { mutableStateOf(false) }
    val model = imageOrder(imageUrl.takeIf { !urlFailed }, photoPath.takeIf { !photoFailed }, showOwnPhoto).firstOrNull()
    // No picture: the food's own line icon (updates as a name is typed), else its category's, else the emoji.
    val fallback = remember(model != null, itemName, categoryName) {
        app.mypantry.fridge.domain.noPhotoPicture(hasPicture = model != null, itemName, categoryName)
    }
    when (fallback) {
        is app.mypantry.fridge.domain.NoPhotoPicture.Food -> { IconBadge(FoodIcons.of(fallback.icon), size); return }
        is app.mypantry.fridge.domain.NoPhotoPicture.Category -> { IconBadge(LineIcons.of(fallback.icon), size); return }
        null -> Unit
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            AsyncImage(
                model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size),
                onError = { if (model == imageUrl) urlFailed = true else photoFailed = true },
            )
        } else {
            Text(emoji, fontSize = (size.value * 0.5f).sp)
        }
    }
}

fun useByLabel(daysLeft: Int?, typed: Boolean = false): String? = when {
    daysLeft == null -> null
    daysLeft < 0 -> if (typed) "Past use-by" else "Past its date" // only a typed (printed) date says "use-by"
    daysLeft == 0 -> "Use today"
    daysLeft == 1 -> "Tomorrow"
    else -> "$daysLeft days"
}

@Composable
fun UseByChip(daysLeft: Int?, typed: Boolean = false) {
    val label = useByLabel(daysLeft, typed) ?: return
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when {
        daysLeft!! <= 1 -> cs.errorContainer to cs.onErrorContainer
        daysLeft <= 3 -> cs.tertiaryContainer to cs.onTertiaryContainer
        else -> cs.secondaryContainer to cs.onSecondaryContainer
    }
    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(50)) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/**
 * Size for a symbol drawn as text that works as an icon (−, +, ‹, ›, ⚙️, tab emoji). Icons don't
 * grow with the system font size (Material icons don't either), so at 200% they still fit their
 * 48 dp buttons; at the default font size this is exactly [size].
 */
@Composable
fun iconTextSize(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }

/** Font size from which item cards put the stepper under the name, so a long name still fits (e.g. 200%). */
const val LARGE_FONT_SCALE = 1.5f

/** Item rows: the picture, the gap after it, the −/+ stepper (two 48 dp buttons and the count) and the least room the text needs beside it. */
object ItemRow {
    const val IMAGE_DP = 56f
    const val GAP_DP = 12f
    const val STEPPER_DP = 48f + 48f + 52f
    const val MIN_TEXT_DP = 64f // about 7–8 letters: every phone ≥ 360 dp keeps the −/+ beside the text in Scroll and Pages
}

/**
 * True when an item row's −/+ goes under the text: at large font ([LARGE_FONT_SCALE] and up), or
 * when the text column beside it would be narrower than [ItemRow.MIN_TEXT_DP] ([widthDp] = the
 * row's inner width, e.g. a cover screen). The stepper itself never shrinks.
 */
fun stepperBelow(widthDp: Float, fontScale: Float): Boolean =
    fontScale >= LARGE_FONT_SCALE || widthDp - ItemRow.IMAGE_DP - ItemRow.GAP_DP - ItemRow.STEPPER_DP < ItemRow.MIN_TEXT_DP

@Composable
fun Stepper(value: String, label: String, onMinus: () -> Unit, onPlus: () -> Unit, minusEnabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = onMinus, enabled = minusEnabled,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Decrease $label" },
        ) { Text("−", fontSize = iconTextSize(20.dp), modifier = Modifier.clearAndSetSemantics {}) }
        Text(
            value, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 44.dp).padding(horizontal = 4.dp),
        )
        FilledTonalIconButton(
            onClick = onPlus, modifier = Modifier.size(48.dp).semantics { contentDescription = "Increase $label" },
        ) { Text("+", fontSize = iconTextSize(20.dp), modifier = Modifier.clearAndSetSemantics {}) }
    }
}

fun PantryEntry.subtitle(): String = listOf(product.brand, product.variant).filter { it.isNotBlank() }.joinToString(" · ")

/** Stock id of the card playing its "Use up" poof (null = none, or motion is off). */
val LocalPoofingId = compositionLocalOf<Long?> { null }

/** Demo keyframes: grow to 1.06 by 35%, then shrink to 0.2 and fade out. */
private fun poofScale(t: Float) = if (t < 0.35f) 1f + 0.06f * (t / 0.35f) else 1.06f - 0.86f * ((t - 0.35f) / 0.65f)
private fun poofAlpha(t: Float) = if (t < 0.35f) 1f else 1f - (t - 0.35f) / 0.65f

@Composable
fun ItemCard(entry: PantryEntry, today: LocalDate, onClick: () -> Unit, onDelta: (Double) -> Unit, modifier: Modifier = Modifier) {
    val poofing = LocalPoofingId.current == entry.stock.id
    val t = remember(entry.stock.id) { Animatable(0f) } // keyed: a reused slot must not inherit a finished poof
    // No reset afterwards: the row is deleted, and snapping back would flash it before the list updates.
    LaunchedEffect(poofing) { if (poofing) t.animateTo(1f, tween(POOF_MS.toInt(), easing = LinearEasing)) }
    val poofMod = Modifier.graphicsLayer {
        val v = t.value
        scaleX = poofScale(v); scaleY = poofScale(v); alpha = poofAlpha(v)
    }
    val fontScale = LocalDensity.current.fontScale
    val qty = entry.stock.qty
    val stepper = @Composable {
        Stepper(formatQty(qty), entry.product.name, onMinus = { onDelta(-1.0) }, onPlus = { onDelta(1.0) }, minusEnabled = qty > 0)
    }
    Card(Modifier.fillMaxWidth().then(poofMod).then(modifier).clickable(onClickLabel = "Edit ${entry.product.name}", onClick = onClick)) {
        // Names, brand and flavour wrap onto as many lines as they need (never "…"); the row grows.
        // The −/+ sits under the text at large font or when the text would be too narrow beside it.
        BoxWithConstraints(Modifier.padding(12.dp)) {
            val below = stepperBelow(maxWidth.value, fontScale)
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemImage(entry.product.officialImageUrl, entry.stock.userPhotoPath, entry.categoryEmoji, showOwnPhoto = entry.stock.showOwnPhoto, categoryName = entry.categoryName, itemName = entry.product.name)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(entry.product.name, fontWeight = FontWeight.SemiBold)
                        val sub = entry.subtitle()
                        if (sub.isNotEmpty()) {
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        UseByChip(entry.stock.daysLeft(today), typed = entry.stock.useByDate != null)
                    }
                    if (!below) stepper()
                }
                if (below) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) { stepper() }
            }
        }
    }
}

