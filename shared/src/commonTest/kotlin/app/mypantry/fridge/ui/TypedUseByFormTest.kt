package app.mypantry.fridge.ui

import app.mypantry.fridge.domain.UseByEdit
import app.mypantry.fridge.domain.dateLine
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Days/Date switch only changes what is shown; what is saved changes when the user edits (made-up items). */
private const val DateEntryDigits = "01122026"

class TypedUseByFormTest {
    private val added = LocalDate(2026, 11, 26)
    private val today = LocalDate(2026, 11, 30)

    /** A saved item with an estimate of [days], as the edit sheet opens it. */
    private fun withDays(days: Long) = ItemForm(stockId = 7, name = "Plain yoghurt", categoryId = 3, qty = 2.0, useByDays = days, addedOn = added)
    private fun withDate(date: LocalDate) = ItemForm(stockId = 8, name = "Oat drink", categoryId = 3, useByDate = date, addedOn = added, useByAsDate = true)

    /** What would be saved: the same fields the view model writes. */
    private fun saved(f: ItemForm) = f.useBy

    @Test fun flipToDateAndSaveWithoutTypingStillSavesDays() {
        val f = withDays(5).showUseByAsDate(true)
        assertTrue(f.useByAsDate)
        assertEquals(UseByEdit(5, null), saved(f)) // the date field only shows 01/12/2026
        assertTrue(f.canSave)
    }

    @Test fun flipToDateAndBackKeepsDays() {
        val f = withDays(5).showUseByAsDate(true).showUseByAsDate(false)
        assertFalse(f.useByAsDate)
        assertEquals(UseByEdit(5, null), saved(f))
        assertEquals(withDays(5), f)
    }

    @Test fun typingADateSavesADate() {
        val f = withDays(5).showUseByAsDate(true).typeUseByDate("01122026", today)
        assertEquals(UseByEdit(null, LocalDate(2026, 12, 1)), saved(f)) // same day as the days, but now typed
        assertEquals("Use by Tue 1 Dec 2026", saved(f).dateLine(added))
        // Flipping back to Days keeps the typed date (Days shows it as 5 days).
        val back = f.showUseByAsDate(false)
        assertEquals(UseByEdit(null, LocalDate(2026, 12, 1)), saved(back))
        assertEquals(5L, saved(back).daysShown(added))
    }

    /** Types [digits] one key at a time, as a keyboard does (every step before the last is unfinished). */
    private fun ItemForm.typeKeys(digits: String): ItemForm =
        (1..digits.length).fold(this) { f, n -> f.typeUseByDate(digits.take(n), today) }

    @Test fun typingKeyByKeyFinishesTheDate() {
        // Pre-filled with 01/12/2026: erase it, then type 05/12/2026 key by key.
        val start = withDays(5).showUseByAsDate(true)
        val erased = (7 downTo 0).fold(start) { f, n -> f.typeUseByDate(DateEntryDigits.take(n), today) }
        val f = erased.typeKeys("05122026")
        assertEquals("05122026", f.useByTyped)
        assertTrue(f.canSave)
        assertEquals(UseByEdit(null, LocalDate(2026, 12, 5)), saved(f))
        // Every step on the way left the estimate alone (or, at the empty step, showed none).
        for (n in 1..7) assertEquals(UseByEdit(5, null), saved(erased.typeKeys("05122026".take(n))))
    }

    @Test fun erasingThenFlippingBackKeepsTheEstimate() {
        val f = withDays(5).showUseByAsDate(true).typeUseByDate("", today).typeUseByDate("01", today).showUseByAsDate(false)
        assertEquals(UseByEdit(5, null), saved(f))
        val g = withDays(5).showUseByAsDate(true).typeUseByDate("", today).showUseByAsDate(false)
        assertEquals(UseByEdit(5, null), saved(g))
    }

    @Test fun usingTheDaysStepperSavesDays() {
        val f = withDate(LocalDate(2026, 12, 3)).showUseByAsDate(false).stepUseByDays(+1, added)
        assertEquals(UseByEdit(8, null), saved(f))
        assertEquals("Estimated, around Fri 4 Dec", saved(f).dateLine(added))
    }

    @Test fun typedDateFlippedToDaysAndBackUntouchedStaysADate() {
        val f = withDate(LocalDate(2026, 12, 3)).showUseByAsDate(false).showUseByAsDate(true)
        assertEquals(UseByEdit(null, LocalDate(2026, 12, 3)), saved(f))
    }

    @Test fun unfinishedDateBlocksSaveAndFlippingAwayDropsIt() {
        val start = withDays(5).showUseByAsDate(true)
        val half = start.typeUseByDate("0112", today)
        assertFalse(half.canSave)
        assertEquals(UseByEdit(5, null), saved(half)) // nothing saved changed yet
        val away = half.showUseByAsDate(false)
        assertTrue(away.canSave)
        assertEquals(UseByEdit(5, null), saved(away))
        assertNull(away.useByTyped)
    }

    @Test fun impossibleAndFarDatesBlockSave() {
        val f = withDays(5).showUseByAsDate(true)
        assertFalse(f.typeUseByDate("31022027", today).canSave)
        assertFalse(f.typeUseByDate("01132027", today).canSave)
        assertFalse(f.typeUseByDate("01122036", today).canSave) // 10 years + 1 day
        assertTrue(f.typeUseByDate("30112036", today).canSave)
    }

    @Test fun pastDateCanBeSaved() {
        val f = withDays(5).showUseByAsDate(true).typeUseByDate("28112026", today)
        assertTrue(f.canSave)
        assertEquals(UseByEdit(null, LocalDate(2026, 11, 28)), saved(f))
    }

    @Test fun emptyDateFieldMeansNoUseBy() {
        val f = withDays(5).showUseByAsDate(true).typeUseByDate("", today)
        assertEquals(UseByEdit(null, null), saved(f))
        assertTrue(f.canSave)
    }

    @Test fun clearResetsEverything() {
        val f = withDays(5).showUseByAsDate(true).typeUseByDate("0112", today).clearUseBy()
        assertEquals(UseByEdit(null, null), saved(f))
        assertTrue(f.canSave)
    }

    @Test fun storedDateOpensInDateMode() {
        val form = ItemForm(stockId = 9, name = "Soft cheese", categoryId = 3, useByDate = LocalDate(2026, 12, 2), addedOn = added)
        assertEquals(UseByEdit(null, LocalDate(2026, 12, 2)), form.useBy)
    }

    @Test fun summedReceiptLineIsCappedAt999() {
        val cats = listOf(app.mypantry.fridge.db.Category(1, "Snacks", "🍿", 0))
        val forms = receiptForms(listOf(app.mypantry.fridge.domain.ReceiptItem("Crisps", qty = 1500.0)), { null }, cats)
        assertEquals(999.0, forms.single().qty)
    }

    @Test fun modeAndTypedTextSurviveRotation() {
        val f = withDays(5).showUseByAsDate(true).typeUseByDate("0112", today)
        val restored = with(ItemFormSaver) { ItemFormSaver.restore(androidx.compose.runtime.saveable.SaverScope { true }.save(f)!!) }
        assertEquals(f, restored)
        // Older saved state (no new fields) still restores, in Days mode.
        val old = with(ItemFormSaver) { androidx.compose.runtime.saveable.SaverScope { true }.save(withDays(5))!! }.take(21)
        assertEquals(withDays(5), ItemFormSaver.restore(old))
    }
}
