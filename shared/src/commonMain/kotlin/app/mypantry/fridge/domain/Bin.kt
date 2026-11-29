package app.mypantry.fridge.domain

/** How long a deleted line stays in "Recently deleted" before it is removed (on the next app start). */
const val BIN_DAYS = 14L

const val DAY_MS = 24L * 60 * 60 * 1000

/** The note at the top of the bin. */
const val BIN_NOTE = "Items are removed automatically after $BIN_DAYS days."

/**
 * Whole days left before a line deleted at [deletedAt] is removed, counted from [now] (both epoch
 * ms): 14 just after deleting, 1 on its last day, 0 once due (removed on the next app start).
 */
fun binDaysLeft(deletedAt: Long, now: Long): Long {
    val left = deletedAt + BIN_DAYS * DAY_MS - now
    return if (left <= 0) 0 else (left + DAY_MS - 1) / DAY_MS
}

/** "Removed in 14 days", "Removed tomorrow", "Removed next time the app opens". */
fun binLeftText(deletedAt: Long, now: Long): String = when (val d = binDaysLeft(deletedAt, now)) {
    0L -> "Removed next time the app opens"
    1L -> "Removed within a day"
    else -> "Removed in $d days"
}
