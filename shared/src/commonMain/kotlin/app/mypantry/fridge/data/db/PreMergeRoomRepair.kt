package app.mypantry.fridge.data.db

/**
 * Room builds from before the v1.1 merge (versionCodes 10–28) saved the room columns as schema
 * "4". Since the merge, 4 means the bin and the room is 5, so the normal upgrade (4.sqm adds the
 * room columns) would fail on such a database ("duplicate column name") and the app couldn't start.
 *
 * Before the database is opened, such a file is repaired in one transaction: StockItem is rebuilt
 * in schema 5's exact column order with the missing bin column (NULL = in the pantry), every row
 * and its id kept, the id counter kept, then the file is marked version 5. Anything else is left
 * alone. Rebuilt rather than ALTERed because `SELECT *` reads columns by position.
 */
object PreMergeRoomRepair {
    private const val BIN_COLUMN = "deletedAt"

    /** True only for a pre-merge Room "4": the room columns present, the bin column missing. */
    fun needed(storedVersion: Long?, stockColumns: Set<String>, productColumns: Set<String>): Boolean =
        storedVersion == 4L && BIN_COLUMN !in stockColumns &&
            stockColumns.containsAll(listOf(DataVersion.ROOM_COLUMN, "shelfOrder")) && "home" in productColumns

    /** The repair, to run in order inside one transaction. */
    val statements: List<String> = listOf(
        "CREATE TEMP TABLE repair_seq AS SELECT seq FROM sqlite_sequence WHERE name = 'StockItem'",
        """
        CREATE TABLE StockItem_repair (
            id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            productId INTEGER NOT NULL REFERENCES Product(id) ON DELETE CASCADE,
            qty REAL NOT NULL DEFAULT 1,
            unit TEXT,
            addedOn INTEGER NOT NULL,
            useByDays INTEGER,
            useByDate INTEGER,
            userPhotoPath TEXT,
            note TEXT NOT NULL DEFAULT '',
            showOwnPhoto INTEGER NOT NULL DEFAULT 0,
            deletedAt INTEGER,
            location TEXT,
            shelfOrder INTEGER NOT NULL DEFAULT 0
        )
        """.trimIndent(),
        "INSERT INTO StockItem_repair(id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto, deletedAt, location, shelfOrder) " +
            "SELECT id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto, NULL, location, shelfOrder FROM StockItem",
        "DROP TABLE StockItem",
        "ALTER TABLE StockItem_repair RENAME TO StockItem",
        "CREATE INDEX StockItem_productId ON StockItem(productId)",
        // Ids of deleted lines are never reused (Undo relies on it): keep the old counter.
        "INSERT INTO sqlite_sequence(name, seq) SELECT 'StockItem', 0 " +
            "WHERE NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = 'StockItem') AND (SELECT seq FROM repair_seq) IS NOT NULL",
        "UPDATE sqlite_sequence SET seq = MAX(seq, COALESCE((SELECT seq FROM repair_seq), 0)) WHERE name = 'StockItem'",
        "DROP TABLE repair_seq",
        "PRAGMA user_version = 5",
    )
}
