package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class UseByEditTest {
    private val added = LocalDate(2026, 11, 20)

    @Test fun storedDateOnOrAfterAddedDayBecomesDays() {
        val u = UseByEdit.of(added, useByDays = 3, useByDate = LocalDate(2026, 11, 27))
        assertEquals(UseByEdit(7, null), u) // the visible date wins over the hidden days, as before…
        assertEquals(LocalDate(2026, 11, 27), u.effective(added))
        // …and now the stepper controls it: no hidden date left to override the user.
        assertEquals(LocalDate(2026, 11, 28), u.later(added).effective(added))
        assertEquals(LocalDate(2026, 11, 26), u.earlier().effective(added))
    }

    @Test fun daysOnlyIsUnchanged() {
        assertEquals(UseByEdit(5, null), UseByEdit.of(added, 5, null))
        assertEquals(UseByEdit(null, null), UseByEdit.of(added, null, null))
        assertEquals(UseByEdit(0, null), UseByEdit(null, null).later(added))
        assertEquals(UseByEdit(null, null), UseByEdit(0, null).earlier()) // below 0 clears
    }

    @Test fun dateBeforeAddedDayStaysADateUntilStepped() {
        val u = UseByEdit.of(added, useByDays = null, useByDate = LocalDate(2026, 11, 18))
        assertEquals(UseByEdit(null, LocalDate(2026, 11, 18)), u)
        assertEquals(UseByEdit(null, LocalDate(2026, 11, 19)), u.later(added))
        assertEquals(UseByEdit(0, null), u.later(added).later(added)) // reaches the added day: days again
        assertEquals(UseByEdit(null, LocalDate(2026, 11, 17)), u.earlier())
    }

    @Test fun shortLabelIsUkStyle() = assertEquals("Fri 27 Nov", LocalDate(2026, 11, 27).shortLabel())
}
