package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * The gentle "time for a backup?" card on the Pantry screen. Shown when there are items and
 * either [DAYS] days have passed since the last export (or since the first change, if there has
 * never been one) or [CHANGES] changes have been made since. "Not now" hides it until another
 * [DAYS] days or [CHANGES] changes. Everything is in the Setting table; no notifications.
 */
object BackupReminder {
    const val DAYS = 14
    const val CHANGES = 20

    /** Date of the last export. */
    const val LAST_EXPORT_KEY = "backupLastExport"
    /** Date counting started when there has never been an export (the first change). */
    const val SINCE_KEY = "backupSince"
    /** Changes since the last export. */
    const val CHANGES_KEY = "backupChanges"
    /** "date|changes" when "Not now" was tapped. */
    const val DISMISSED_KEY = "backupDismissed"

    /** About this phone's own backups, so never carried in a backup file. */
    val KEYS = setOf(LAST_EXPORT_KEY, SINCE_KEY, CHANGES_KEY, DISMISSED_KEY)

    data class State(
        val lastExport: LocalDate? = null,
        val since: LocalDate? = null,
        val changes: Int = 0,
        val dismissedOn: LocalDate? = null,
        val changesAtDismiss: Int = 0,
    )

    fun read(lastExport: String?, since: String?, changes: String?, dismissed: String?): State {
        val d = dismissed?.split('|')
        return State(
            lastExport = date(lastExport),
            since = date(since),
            changes = count(changes),
            dismissedOn = d?.getOrNull(0)?.let(::date),
            changesAtDismiss = count(d?.getOrNull(1)),
        )
    }

    fun dismissedValue(today: LocalDate, changes: Int) = "$today|$changes"

    /** The count after [n] more changes (stored as a plain number; capped so it can't overflow). */
    fun bumped(stored: String?, n: Int): String = (count(stored).toLong() + n.coerceAtLeast(0)).coerceAtMost(1_000_000).toString()

    fun shouldShow(s: State, today: LocalDate, hasItems: Boolean): Boolean {
        if (!hasItems) return false
        val from = s.lastExport ?: s.since ?: return false
        if (!due(from, s.changes, today)) return false
        val dismissed = s.dismissedOn ?: return true
        if (dismissed > today) return false // clock went backwards: stay quiet
        return due(dismissed, s.changes - s.changesAtDismiss, today)
    }

    private fun due(from: LocalDate, changes: Int, today: LocalDate) =
        changes >= CHANGES || (from <= today && from.daysUntil(today) >= DAYS)

    private fun date(s: String?) = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun count(s: String?) = s?.toIntOrNull()?.coerceAtLeast(0) ?: 0
}
