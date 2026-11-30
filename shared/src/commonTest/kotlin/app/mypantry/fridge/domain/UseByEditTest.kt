package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class UseByEditTest {
    private val added = LocalDate(2026, 11, 20)

    @Test fun storedDateStaysADate() {
        // A stored date is a typed (printed) use-by: it stays a date, whatever the days said.
        val u = UseByEdit.of(added, useByDays = 3, useByDate = LocalDate(2026, 11, 27))
        assertEquals(UseByEdit(null, LocalDate(2026, 11, 27)), u)
        assertEquals(LocalDate(2026, 11, 27), u.effective(added))
        assertEquals(7L, u.daysShown(added)) // Days shows the same date as days
        // The Days stepper turns it into days from the date shown.
        assertEquals(UseByEdit(8, null), u.later(added))
        assertEquals(UseByEdit(6, null), u.earlier(added))
    }

    @Test fun daysOnlyIsUnchanged() {
        assertEquals(UseByEdit(5, null), UseByEdit.of(added, 5, null))
        assertEquals(UseByEdit(null, null), UseByEdit.of(added, null, null))
        assertEquals(UseByEdit(0, null), UseByEdit(null, null).later(added))
        assertEquals(UseByEdit(null, null), UseByEdit(0, null).earlier(added)) // below 0 clears
        assertEquals(5L, UseByEdit(5, null).daysShown(added))
    }

    @Test fun dateBeforeAddedDayShowsZeroDays() {
        val u = UseByEdit.of(added, useByDays = null, useByDate = LocalDate(2026, 11, 18))
        assertEquals(UseByEdit(null, LocalDate(2026, 11, 18)), u)
        assertEquals(0L, u.daysShown(added))
        assertEquals(UseByEdit(1, null), u.later(added))
        assertEquals(UseByEdit(null, null), u.earlier(added))
    }

    @Test fun shortLabelIsUkStyle() = assertEquals("Fri 27 Nov", LocalDate(2026, 11, 27).shortLabel())
}
