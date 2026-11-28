package app.mypantry.fridge.domain

/**
 * One set of text limits for the UI, the repositories and backup checks, so anything the app
 * lets you save can always be restored from a backup.
 */
object FieldLimits {
    /** Product name, brand and variant. */
    const val TEXT = 200
    const val BARCODE = 64
    const val NOTE = 1000
    const val UNIT = 32
    const val CATEGORY_NAME = 100
    const val EMOJI = 16
}
