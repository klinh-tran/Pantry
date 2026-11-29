package app.mypantry.fridge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationEventHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.mypantry.fridge.data.backup.ImportMode

/** Settings → Backup: export, import and the latest result. */
@Composable
fun BackupSection(
    state: BackupUi, available: Boolean, onExport: () -> Unit, onImport: () -> Unit, onDismiss: () -> Unit,
    onExportWithoutPhotos: () -> Unit = {}, motion: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val busy = state is BackupUi.Busy
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Save everything (items, categories, settings, streak and photos) to one file, or bring a backup back.",
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onExport, enabled = available && !busy, modifier = Modifier.weight(1f)) { Text("Export backup") }
            OutlinedButton(onClick = onImport, enabled = available && !busy, modifier = Modifier.weight(1f)) { Text("Import backup") }
        }
        if (!available) Text("Backups aren't available on this device yet.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        val (text, error) = when (state) {
            is BackupUi.Busy -> state.text to false
            is BackupUi.Message -> state.text to state.error
            is BackupUi.PhotosTooBig -> state.text to true
            else -> null to false
        }
        // A result ("Added 5 items.", "Backup saved…", an error) goes with OK or a swipe; the photos
        // question needs a choice, so it only goes with its buttons; "Working…" stays.
        if (text != null) androidx.compose.runtime.key(state) { SwipeToDismiss(state, motion, onDismiss, enabled = state is BackupUi.Message) { a11y ->
            Surface(
                color = if (error) cs.errorContainer else cs.secondaryContainer,
                contentColor = if (error) cs.onErrorContainer else cs.onSecondaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.then(a11y),
            ) {
                if (state is BackupUi.PhotosTooBig) {
                    Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)) {
                        Text("⚠️ $text", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onDismiss) { Text("Cancel") }
                            TextButton(onClick = onExportWithoutPhotos) { Text("Export without photos", fontWeight = FontWeight.Bold) }
                        }
                    }
                } else Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text((if (error) "⚠️ " else "") + text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                    if (!busy) TextButton(onClick = onDismiss) { Text("OK") }
                }
            }
        } }
    }
}

/**
 * Full-screen review of a checked backup: what's in it, and Add to existing / Replace all.
 * Nothing changes until Confirm.
 */
@Composable
fun ImportReviewScreen(review: BackupUi.Review, onConfirm: (ImportMode) -> Unit, onCancel: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(ImportMode.Merge) }
    NavigationEventHandler(state = rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onCancel)
    val f = review.contents.file
    val cs = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onCancel) { Text("‹ Cancel") }
                Text("Import backup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text("Made ${f.exportedOn.take(10)}. Nothing changes until you confirm.", color = cs.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(20.dp), border = BorderStroke(2.dp, cs.outlineVariant), color = cs.surface) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("In this backup", fontWeight = FontWeight.Bold)
                        Count("Items", f.stock.size)
                        Count("Products", f.products.size)
                        Count("Categories", f.categories.size)
                        Count("Photos", review.contents.photos.size)
                        if (review.contents.photosLeftOut > 0) {
                            Text(
                                "${review.contents.photosLeftOut} more photos are too many to restore at once and will be left out. " +
                                    "Those items show their product picture or emoji instead.",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                        }
                        Count("Receipt corrections", f.aliases.size)
                        Count("Settings (theme, streak…)", f.settings.size)
                    }
                }
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val m = review.merge
                    ModeOption(
                        "Add to existing", mode == ImportMode.Merge,
                        "Adds ${m.stockAdded} items and ${m.productsAdded} new products." +
                            (if (m.stockSkipped > 0) " ${m.stockSkipped} items are already here and are skipped." else "") +
                            " Products you already have get a missing barcode or image filled in from the backup." +
                            " Your settings stay as they are.",
                    ) { mode = ImportMode.Merge }
                    ModeOption(
                        "Replace all", mode == ImportMode.Replace,
                        "Your ${review.currentItems} current items, ${review.currentProducts} products and settings are replaced by the backup. " +
                            "A safety copy of what you have now is saved to Downloads/Pantry first.",
                        warning = review.currentItems > 0,
                    ) { mode = ImportMode.Replace }
                }
            }
            Surface(tonalElevation = 2.dp) {
                Button(
                    onClick = { onConfirm(mode) },
                    colors = if (mode == ImportMode.Replace) ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                    else ButtonDefaults.buttonColors(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 54.dp), // grows at large font sizes
                ) { Text(if (mode == ImportMode.Replace) "Replace all" else "Add to my pantry", fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

@Composable
private fun Count(label: String, n: Int) {
    Row { Text(label, Modifier.weight(1f)); Text(n.toString(), fontWeight = FontWeight.Bold) }
}

@Composable
private fun ModeOption(title: String, selected: Boolean, detail: String, warning: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp), color = cs.surface,
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant),
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = if (warning && selected) cs.error else cs.onSurfaceVariant)
            }
        }
    }
}

/** Shown over everything while an import runs, so nothing else can be tapped. */
@Composable
fun BackupBusyOverlay(text: String) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
