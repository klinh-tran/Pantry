package app.mypantry.fridge

import android.content.Context
import app.mypantry.fridge.data.TextReader
import app.mypantry.fridge.ui.ReceiptExtras

/** Release build: the text reader as it is, and no receipt extras (no debug tools in a release). */
object BuildExtras {
    @Suppress("UNUSED_PARAMETER")
    fun receiptReader(context: Context, reader: TextReader): Pair<TextReader, ReceiptExtras?> = reader to null
}
