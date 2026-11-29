package app.mypantry.fridge.data.db

import app.mypantry.fridge.db.PantryDatabase

/**
 * Downgrade guard. An older app opening data saved by a newer one would crash (SQLite can't go
 * back a schema version). The app checks the stored version first and, when it's newer, shows a
 * friendly screen without opening the database for writing, so nothing is changed.
 */
object DataVersion {
    /** The newest schema this app understands. */
    val supported: Long get() = PantryDatabase.Schema.version

    /** True when data saved at [stored] needs a newer app than one that understands up to [supported]. */
    fun isNewer(stored: Long?, supported: Long): Boolean = stored != null && stored > supported

    /** Room mode (Pantry 2) keeps each item's place in this StockItem column. */
    const val ROOM_COLUMN = "location"
    /** The schema version Room mode data has since the v1.1 merge. */
    const val ROOM_MODE_VERSION = 5L

    /**
     * The version to compare with [supported], given the stored user_version and StockItem's
     * column names. Room-mode data is Pantry 2 data whatever number it carries: Room builds from
     * before the v1.1 merge saved it as "4", the same number as this app's bin-only schema. This
     * counts as [ROOM_MODE_VERSION]: Pantry 1.1 refuses it as newer; this app reads it (a pre-merge
     * "4" is repaired before the database opens).
     */
    fun effective(stored: Long?, stockColumns: Set<String>): Long? =
        if (stored != null && ROOM_COLUMN in stockColumns) maxOf(stored, ROOM_MODE_VERSION) else stored

    /**
     * The schema version in a SQLite file's first 100 bytes (the header's user_version, bytes
     * 60-63, big-endian), or null if it isn't a SQLite file. Used only when the database can't be
     * opened read-only; the header can lag behind a write-ahead log, so opening it is preferred.
     */
    fun fromHeader(header: ByteArray): Long? {
        if (header.size < 100) return null
        if (!header.copyOfRange(0, 16).contentEquals("SQLite format 3\u0000".encodeToByteArray())) return null
        var v = 0L
        for (i in 60..63) v = (v shl 8) or (header[i].toLong() and 0xFF)
        return v
    }
}
