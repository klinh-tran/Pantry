package app.mypantry.fridge.ui

import app.mypantry.fridge.db.StockItem
import app.mypantry.fridge.domain.daysLeft
import app.mypantry.fridge.domain.sortedForEatSoon
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Gaps found in the QA review: form validation and use-by boundaries around today. */
class QaGapTest {
    private val today = LocalDate(2026, 11, 27)
    private fun item(id: Long, date: LocalDate?) = StockItem(id, 1, 1.0, null, today, null, date, null, "", false, null, null, 0)

    @Test fun blankNameOrNoCategoryCannotBeSaved() {
        assertFalse(ItemForm(name = "", categoryId = 1).canSave)
        assertFalse(ItemForm(name = "   ", categoryId = 1).canSave)
        assertFalse(ItemForm(name = "Milk", categoryId = null).canSave)
        assertTrue(ItemForm(name = "Milk", categoryId = 1).canSave)
    }

    @Test fun useByLabelBoundaries() {
        assertEquals("Past its date", useByLabel(-1))
        assertEquals("Use today", useByLabel(0))
        assertEquals("Tomorrow", useByLabel(1))
        assertEquals("2 days", useByLabel(2))
        assertNull(useByLabel(null))
    }

    @Test fun eatSoonPastDueThenTodayThenTomorrowThenNone() {
        val past = item(1, LocalDate(2026, 11, 26))
        val todayItem = item(2, today)
        val tomorrow = item(3, LocalDate(2026, 11, 28))
        val none = item(4, null)
        val sorted = listOf(none, tomorrow, todayItem, past).sortedForEatSoon()
        assertEquals(listOf(1L, 2L, 3L, 4L), sorted.map { it.id })
        assertEquals(listOf(-1, 0, 1, null), sorted.map { it.daysLeft(today) })
    }
}

/** The edit form never carries a date and days together, so a hidden date can't override the stepper. */
class UseByFormTest {
    @Test fun formNeverHoldsBothDaysAndDate() {
        val d = LocalDate(2026, 11, 27)
        assertEquals(app.mypantry.fridge.domain.UseByEdit(3, null), ItemForm(useByDays = 3, useByDate = d).useBy)
        assertEquals(app.mypantry.fridge.domain.UseByEdit(null, d), ItemForm(useByDate = d).useBy)
        val f = ItemForm(useByDate = d).withUseBy(app.mypantry.fridge.domain.UseByEdit(2, null))
        assertEquals(2L, f.useByDays); assertEquals(null, f.useByDate)
    }
}
