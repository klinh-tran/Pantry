package app.mypantry.fridge.domain

import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class UseByTest {
    private val today = LocalDate(2026, 11, 27)

    private fun item(id: Long, days: Long? = null, date: LocalDate? = null) =
        StockItem(id, 1, 1.0, null, today, days, date, null, "", false, null, null, 0)

    @Test fun daysAreAddedToAddedOn() = assertEquals(LocalDate(2026, 12, 1), item(1, days = 4).effectiveUseBy())

    @Test fun explicitDateWins() =
        assertEquals(LocalDate(2026, 11, 28), item(1, days = 10, date = LocalDate(2026, 11, 28)).effectiveUseBy())

    @Test fun noUseBy() = assertNull(item(1).daysLeft(today))

    @Test fun daysLeftCanBeNegative() = assertEquals(-2, item(1, date = LocalDate(2026, 11, 25)).daysLeft(today))

    @Test fun eatSoonOrderUrgentFirstUnknownLast() {
        val sorted = listOf(item(1), item(2, days = 5), item(3, days = 1)).sortedForEatSoon()
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test fun hugeNegativeAndZeroDaysNeverBreakTheDateSums() {
        assertEquals(today.plus(MAX_USE_BY_DAYS, kotlinx.datetime.DateTimeUnit.DAY), item(1, days = Long.MAX_VALUE).effectiveUseBy())
        assertEquals(36_500, item(1, days = Long.MAX_VALUE).daysLeft(today))
        assertEquals(today, item(1, days = 0).effectiveUseBy())
        assertEquals(today, item(1, days = -5).effectiveUseBy()) // never before the day it was added
        assertEquals(today.plus(MAX_USE_BY_DAYS, kotlinx.datetime.DateTimeUnit.DAY), UseByEdit(Long.MAX_VALUE, null).effective(today))
        assertEquals(UseByEdit(MAX_USE_BY_DAYS, null), UseByEdit(MAX_USE_BY_DAYS, null).later(today)) // the stepper stops at the cap
        assertEquals(UseByEdit(MAX_USE_BY_DAYS, null), UseByEdit.of(today, Long.MAX_VALUE, null))
        assertEquals(UseByEdit(0, null), UseByEdit(null, null).later(today))
    }

    @Test fun anEstimateNeverReadsAsUseBy() {
        // today = Fri 27 Nov 2026. Suggested or typed, before or after saving: days always read as an estimate.
        assertEquals("Estimated, around Tue 1 Dec", UseByEdit(4, null).dateLine(today))
        assertEquals("Estimated, around Tue 1 Dec", UseByEdit.of(today, 4, null).dateLine(today)) // the saved item reopened
        // A typed date is the printed one.
        assertEquals("Use by Tue 1 Dec 2026", UseByEdit.of(today, null, LocalDate(2026, 12, 1)).dateLine(today))
        assertEquals("Use by Wed 25 Nov 2026", UseByEdit.of(today, null, LocalDate(2026, 11, 25)).dateLine(today))
        assertEquals("No use-by date", UseByEdit(null, null).dateLine(today))
        for (d in -3L..40L) assertFalse("Use by" in UseByEdit(d.coerceAtLeast(0), null).dateLine(today))
        assertEquals("Past its date", app.mypantry.fridge.ui.useByLabel(-1))
        assertEquals("Past use-by", app.mypantry.fridge.ui.useByLabel(-1, typed = true))
        assertEquals("Tomorrow", app.mypantry.fridge.ui.useByLabel(1, typed = true))
    }
}
