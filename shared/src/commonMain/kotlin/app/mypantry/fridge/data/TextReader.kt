package app.mypantry.fridge.data

/**
 * Reads the words in a photo on the device (no upload). Used to suggest form fields from a pack
 * photo now, and for receipts in M7. Returns null when there's no text or it can't read the photo;
 * never throws, except to cancel.
 */
fun interface TextReader {
    suspend fun read(photoPath: String): String?

    companion object {
        /** Platforms without text recognition yet (iOS for now). */
        val None = TextReader { null }
    }
}
