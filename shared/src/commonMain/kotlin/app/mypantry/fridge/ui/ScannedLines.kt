package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** A scanned line whose details the user replaced ("Not this product?"): the barcode is still theirs to keep. */
const val LOOKUP_FIXED = 3

/** Where the scanned line's details came from, as shown above it. */
fun ItemForm.lookupLabel(): String? = when (lookupSource) {
    LOOKUP_OFF -> "From Open Food Facts"
    LOOKUP_MINE -> "From your pantry"
    LOOKUP_FIXED -> "Scanned barcode, your details"
    else -> null
}

/**
 * "Not this product?": name, brand, flavour and the looked-up photo go; the barcode stays (saved on
 * the product you type, so the next scan finds it). Your own photo, if any, stays and shows.
 */
fun ItemForm.notThisProduct(): ItemForm = copy(
    name = "", brand = "", variant = "", imageUrl = null, showOwnPhoto = photoPath != null,
    suggested = emptySet(), lookupNote = null, categoryGuessed = categoryGuessed || lookupSource == LOOKUP_OFF,
    lookupSource = if (lookupSource == LOOKUP_NONE) LOOKUP_NONE else LOOKUP_FIXED,
)

/** Drops the looked-up (Open Food Facts) photo; your own photo, if any, shows instead. */
fun ItemForm.withoutLookedUpPhoto(): ItemForm = copy(imageUrl = null, showOwnPhoto = photoPath != null)

/** A line Confirm will leave out (no name): shown with a "Needs a name" tag. */
val ItemForm.needsName: Boolean get() = name.isBlank()

/** "1 line without a name will be skipped" / "N lines without a name were skipped" (null for none). */
fun skippedLinesText(n: Int, done: Boolean): String? = when {
    n <= 0 -> null
    n == 1 -> if (done) "1 line without a name was skipped." else "1 line without a name will be skipped."
    else -> if (done) "$n lines without a name were skipped." else "$n lines without a name will be skipped."
}

/**
 * Above a scanned line: where it came from, the Open Food Facts check note (never blocks Confirm),
 * and "Not this product?", "Take photo", "Remove photo" (48 dp, wrapping at large font sizes).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScannedLinePanel(f: ItemForm, onNotThis: () -> Unit, onTakePhoto: () -> Unit, onRemovePhoto: () -> Unit) {
    val label = f.lookupLabel() ?: return
    val cs = MaterialTheme.colorScheme
    val item = f.name.ifBlank { "this line" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant)
        f.lookupNote?.let { note ->
            Surface(
                color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Open Food Facts check for $item: $note" },
            ) { Text(note, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (f.lookupSource != LOOKUP_FIXED) {
                TextButton(onClick = onNotThis, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Not this product? Clear the details of $item and type your own" }) {
                    Text("Not this product?", fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onClick = onTakePhoto, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Take a photo of $item" }) {
                Text("Take photo")
            }
            if (f.imageUrl != null) {
                TextButton(onClick = onRemovePhoto, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Remove the Open Food Facts photo of $item" }) {
                    Text("Remove photo")
                }
            }
        }
    }
}

/** "Needs a name": this line is left out at Confirm until a name is typed. */
@Composable
fun NeedsNameTag() {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.errorContainer, contentColor = cs.onErrorContainer, shape = RoundedCornerShape(50)) {
        Text(
            "Needs a name", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp).semantics { contentDescription = "Needs a name. This line is skipped until you type one." },
        )
    }
}
