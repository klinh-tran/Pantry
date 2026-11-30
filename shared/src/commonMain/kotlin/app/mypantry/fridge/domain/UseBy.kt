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
 * How the edit sheet holds a use-by: an estimate as [days] after the item was added (the stepper,
 * the "Usually best within" suggestion), or a [date] the user typed (the printed use-by). Never both.
 * Which one is stored only changes when the user edits it: switching Days/Date just shows the other form.
 */
data class UseByEdit(val days: Long?, val date: LocalDate?) {
    fun effective(addedOn: LocalDate): LocalDate? = date ?: days?.let { addedOn.plusDaysOrNull(clampUseByDays(it)!!) }

    /** The days the Days stepper shows: the days, or a typed date as days after the added day (0 if earlier). */
    fun daysShown(addedOn: LocalDate): Long? =
        days ?: date?.let { addedOn.daysUntil(it).toLong().coerceIn(0, MAX_USE_BY_DAYS) }

    /** One day later, as days (a typed date becomes days once the stepper is used). */
    fun later(addedOn: LocalDate): UseByEdit = UseByEdit(((daysShown(addedOn) ?: -1) + 1).coerceAtMost(MAX_USE_BY_DAYS), null)

    /** One day earlier, as days; below 0 days it clears (as before). */
    fun earlier(addedOn: LocalDate): UseByEdit {
        val d = daysShown(addedOn)
        return if (d == null || d <= 0) UseByEdit(null, null) else UseByEdit(d - 1, null)
    }

    companion object {
        /** From the stored fields: a stored date stays a date (shown as "Use by"), else the days. */
        fun of(addedOn: LocalDate, useByDays: Long?, useByDate: LocalDate?): UseByEdit =
            if (useByDate != null) UseByEdit(null, useByDate) else UseByEdit(clampUseByDays(useByDays), null)
    }
}

/**
 * The edit sheet's date line: a typed date is the printed one ("Use by Wed 2 Dec 2026"); days are
 * an estimate ("Estimated, around Wed 2 Dec") and never say "Use by", the UK food-safety term.
 */
fun UseByEdit.dateLine(addedOn: LocalDate): String {
    val d = effective(addedOn) ?: return "No use-by date"
    return if (date != null) "Use by ${d.shortLabel()} ${d.year}" else "Estimated, around ${d.shortLabel()}"
}

/** "Wed 2 Dec" (UK style). */
fun LocalDate.shortLabel(): String {
    fun cap(s: String) = s.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${cap(dayOfWeek.name)} $day ${cap(month.name)}"
}
