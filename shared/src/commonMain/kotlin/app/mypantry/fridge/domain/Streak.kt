package app.mypantry.fridge.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * Days in a row with at least one "Use up". Stored in Setting under [KEY] as "days|yyyy-mm-dd".
 * Parsing never throws: anything odd (old backup, hand edit) reads as no streak.
 */
data class Streak(val days: Int = 0, val last: LocalDate? = null) {

    /** What to show today: 0 once a whole day has been missed. */
    fun current(today: LocalDate): Int =
        if (last != null && (last == today || last == today.minus(DatePeriod(days = 1)))) days else 0

    /** After a use-up today. Same day keeps the count; the day after adds one; a gap starts again at 1. */
    fun record(today: LocalDate): Streak = when {
        last == null -> Streak(1, today)
        last == today -> this
        last > today -> Streak(maxOf(days, 1), today) // clock went backwards: don't punish, re-anchor
        last == today.minus(DatePeriod(days = 1)) -> Streak(days + 1, today)
        else -> Streak(1, today)
    }

    val stored: String get() = "$days|${last ?: ""}"

    companion object {
        const val KEY = "streak"
        /** Total items used up ("saved from the bin"), stored as a plain number. */
        const val SAVED_KEY = "savedCount"

        fun savedFromStored(value: String?): Long = value?.toLongOrNull()?.takeIf { it >= 0 } ?: 0

        fun fromStored(value: String?): Streak {
            val parts = value?.split('|') ?: return Streak()
            if (parts.size != 2) return Streak()
            val days = parts[0].toIntOrNull()?.takeIf { it in 0..100_000 } ?: return Streak()
            val last = runCatching { LocalDate.parse(parts[1]) }.getOrNull() ?: return Streak()
            return if (days == 0) Streak() else Streak(days, last)
        }
    }
}
