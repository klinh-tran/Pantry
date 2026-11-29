package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Something extra on the receipt screens (Review, and "Couldn't find any items") that only some
 * builds supply. The release build supplies none, so nothing is drawn there.
 */
interface ReceiptExtras {
    /** Drawn under the receipt lines. */
    @Composable fun Tool()

    /** A new reading started or the Add flow closed: drop anything held about the last one. */
    fun forget()
}

/** The build's [ReceiptExtras], or null (release). */
val LocalReceiptExtras = staticCompositionLocalOf<ReceiptExtras?> { null }

/** A full-width 48 dp outlined button for a [ReceiptExtras] tool (the app's own button style). */
@Composable
fun ReceiptExtrasButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) }
}
