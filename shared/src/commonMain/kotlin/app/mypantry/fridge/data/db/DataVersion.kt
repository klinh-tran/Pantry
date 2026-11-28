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
