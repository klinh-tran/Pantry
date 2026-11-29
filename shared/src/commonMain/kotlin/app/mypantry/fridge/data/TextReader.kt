package app.mypantry.fridge.data

import app.mypantry.fridge.domain.TextLayout

/**
 * Reads the words in a photo on the device (no upload). Used to suggest form fields from a pack
 * photo, and for receipts. Returns null when there's no text or it can't read the photo; never
 * throws, except to cancel.
 */
fun interface TextReader {
    suspend fun read(photoPath: String): String?

    /**
     * The words with where they are in the photo (receipts are read row by row from this). A reader
     * without positions gives just the text, and receipts are then read from that.
     */
    suspend fun readLayout(photoPath: String): TextLayout? = read(photoPath)?.let { TextLayout(it) }

    companion object {
        /** Platforms without text recognition yet (iOS for now). */
        val None = TextReader { null }
    }
}
