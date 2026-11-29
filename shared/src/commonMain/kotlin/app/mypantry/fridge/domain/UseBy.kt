package app.mypantry.fridge.domain

import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Use-by days are at most this (about 100 years). More (a damaged or hostile backup) counts as this. */
const val MAX_USE_BY_DAYS = 36_500L

/** Use-by days as every date sum uses them: 0..[MAX_USE_BY_DAYS] (null stays null). */
fun clampUseByDays(days: Long?): Long? = days?.coerceIn(0, MAX_USE_BY_DAYS)

/** [days] days after this date, or null if that is past the calendar's end (never throws). */
private fun LocalDate.plusDaysOrNull(days: Long): LocalDate? = runCatching { plus(days, DateTimeUnit.DAY) }.getOrNull()

/** Explicit date wins; otherwise addedOn + useByDays (capped); null if neither is set. */
fun StockItem.effectiveUseBy(): LocalDate? =
    useByDate ?: useByDays?.let { addedOn.plusDaysOrNull(clampUseByDays(it)!!) }

/** Negative = past use-by. */
fun StockItem.daysLeft(today: LocalDate): Int? = effectiveUseBy()?.let { today.daysUntil(it) }

/** Eat-soon order: soonest first, items without a use-by last. */
fun List<StockItem>.sortedForEatSoon(): List<StockItem> =
    sortedWith(compareBy(nullsLast()) { it.effectiveUseBy() })

/**
 * How the edit sheet holds a use-by: [days] after the item was added, or, only when the stored
 * date is earlier than the day it was added (so days can't express it), the [date] itself.
 * Never both, so no hidden date can override the days the user sets.
 */
data class UseByEdit(val days: Long?, val date: LocalDate?) {
    fun effective(addedOn: LocalDate): LocalDate? = date ?: days?.let { addedOn.plusDaysOrNull(clampUseByDays(it)!!) }

    /** One day later. A date catching up with the added day becomes days again. */
    fun later(addedOn: LocalDate): UseByEdit = when {
        date != null -> date.plus(1, DateTimeUnit.DAY).let { d ->
            if (d >= addedOn) UseByEdit(addedOn.daysUntil(d).toLong(), null) else UseByEdit(null, d)
        }
        else -> UseByEdit(((days ?: -1) + 1).coerceAtMost(MAX_USE_BY_DAYS), null)
    }

    /** One day earlier; below 0 days it clears (as before). */
    fun earlier(): UseByEdit = when {
        date != null -> UseByEdit(null, date.plus(-1, DateTimeUnit.DAY))
        days == null || days <= 0 -> UseByEdit(null, null)
        else -> UseByEdit(days - 1, null)
    }

    companion object {
        /** From the stored fields. An explicit date on/after the added day is turned into days (same date). */
        fun of(addedOn: LocalDate, useByDays: Long?, useByDate: LocalDate?): UseByEdit = when {
            useByDate == null -> UseByEdit(clampUseByDays(useByDays), null)
            addedOn.daysUntil(useByDate) >= 0 -> UseByEdit(addedOn.daysUntil(useByDate).toLong(), null)
            else -> UseByEdit(null, useByDate)
        }
    }
}

/**
 * The edit sheet's date line. The app records a use-by as days after the item was added (typed with
 * the stepper, or the "Usually best within" suggestion), never a printed date, so it always reads as
 * an estimate and never as "Use by <date>", the UK food-safety term. Before and after saving alike.
 * A date kept as a date (only from an older backup, earlier than the day it was added) is shown plainly.
 */
fun UseByEdit.dateLine(addedOn: LocalDate): String {
    val d = effective(addedOn) ?: return "No use-by date"
    return if (date != null) "Dated ${d.shortLabel()} (before it was added)" else "Estimated, around ${d.shortLabel()}"
}

/** "Wed 2 Dec" (UK style). */
fun LocalDate.shortLabel(): String {
    fun cap(s: String) = s.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${cap(dayOfWeek.name)} $day ${cap(month.name)}"
}
