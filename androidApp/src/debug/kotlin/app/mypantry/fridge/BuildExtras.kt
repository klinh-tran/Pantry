package app.mypantry.fridge

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.mypantry.fridge.data.TextReader
import app.mypantry.fridge.domain.ReceiptRows
import app.mypantry.fridge.domain.TextLayout
import app.mypantry.fridge.ui.ReceiptExtras
import app.mypantry.fridge.ui.ReceiptExtrasButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Debug build only (src/debug): the text reader wrapped so the receipt screens can copy what it saw. */
object BuildExtras {
    fun receiptReader(context: Context, reader: TextReader): Pair<TextReader, ReceiptExtras?> =
        ReceiptDebugCopy(context.applicationContext, reader).let { it to it }
}

/**
 * Keeps the latest receipt reading in memory only (never a file, the database, settings, logs or a
 * backup) and copies it to the clipboard when the button is tapped: every recognised line with its
 * block, line, corners and angle, then the rows rebuilt from them. Cleared when a new reading starts
 * or the Add flow closes. The clipboard copy is marked sensitive, so Android hides its preview.
 */
private class ReceiptDebugCopy(private val context: Context, private val inner: TextReader) : TextReader, ReceiptExtras {
    private val pages = MutableStateFlow<List<TextLayout?>>(emptyList())

    override suspend fun read(photoPath: String): String? = inner.read(photoPath)

    override suspend fun readLayout(photoPath: String): TextLayout? =
        inner.readLayout(photoPath).also { layout -> pages.update { it + layout } }

    override fun forget() { pages.value = emptyList() }

    @Composable override fun Tool() {
        val seen by pages.collectAsState()
        if (seen.isEmpty()) return
        var copied by remember(seen) { mutableStateOf(false) }
        ReceiptExtrasButton(if (copied) "Debug: copied" else "Debug: copy recognised lines") { copy(report(seen)); copied = true }
    }

    private fun copy(text: String) {
        val clip = ClipData.newPlainText("Pantry receipt debug", text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    }

    private fun report(seen: List<TextLayout?>): String = buildString {
        appendLine("Pantry receipt debug, ${seen.size} photo(s). This is the real text read from your receipt.")
        seen.forEachIndexed { i, layout ->
            appendLine()
            appendLine("== Photo ${i + 1} ==")
            if (layout == null) { appendLine("(no words read)"); return@forEachIndexed }
            appendLine("-- pieces: block line angle corners(x,y clockwise from top-left) | text --")
            layout.pieces.forEach { p ->
                val corners = p.corners.joinToString(" ") { "${it.x.toInt()},${it.y.toInt()}" }
                appendLine("b${p.block} l${p.line} a=${p.angle ?: "?"} [$corners] | ${p.text}")
            }
            appendLine("-- rows --")
            ReceiptRows.rows(layout.pieces).forEach { appendLine(it) }
            appendLine("-- plain text --")
            appendLine(layout.text)
        }
    }
}
