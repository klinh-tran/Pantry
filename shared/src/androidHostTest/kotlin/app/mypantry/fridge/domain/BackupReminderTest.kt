package app.mypantry.fridge.domain

import app.mypantry.fridge.domain.BackupReminder.State
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupReminderTest {
    private val today = LocalDate(2026, 11, 28)
    private fun daysAgo(n: Int) = LocalDate.fromEpochDays(today.toEpochDays() - n)
    private fun show(s: State, hasItems: Boolean = true) = BackupReminder.shouldShow(s, today, hasItems)

    @Test fun quietUntilFourteenDaysOrTwentyChanges() {
        assertFalse(show(State(lastExport = daysAgo(13), changes = 19)))
        assertTrue(show(State(lastExport = daysAgo(14))))
        assertTrue(show(State(lastExport = today, changes = 20)))
    }

    @Test fun neverExportedCountsFromTheFirstChange() {
        assertFalse(show(State())) // fresh install, nothing changed
        assertFalse(show(State(since = daysAgo(3), changes = 5)))
        assertTrue(show(State(since = daysAgo(14), changes = 1)))
        assertTrue(show(State(since = today, changes = 20)))
    }

    @Test fun anEmptyPantryIsNeverNagged() {
        assertFalse(show(State(lastExport = daysAgo(100), changes = 99), hasItems = false))
    }

    @Test fun notNowWaitsForAnotherRound() {
        val dismissed = State(lastExport = daysAgo(30), changes = 25, dismissedOn = today, changesAtDismiss = 25)
        assertFalse(show(dismissed))
        assertFalse(show(dismissed.copy(changes = 44, dismissedOn = daysAgo(13))))
        assertTrue(show(dismissed.copy(changes = 45))) // 20 more changes
        assertTrue(show(dismissed.copy(dismissedOn = daysAgo(14)))) // 14 more days
    }

    @Test fun clockGoingBackwardsStaysQuiet() {
        assertFalse(show(State(lastExport = LocalDate(2027, 1, 1))))
        assertFalse(show(State(lastExport = daysAgo(30), dismissedOn = LocalDate(2027, 1, 1))))
    }

    @Test fun storedValuesRoundTripAndBadOnesAreIgnored() {
        val s = BackupReminder.read("2026-11-01", null, "7", BackupReminder.dismissedValue(today, 7))
        assertEquals(State(lastExport = LocalDate(2026, 11, 1), changes = 7, dismissedOn = today, changesAtDismiss = 7), s)
        assertEquals(State(), BackupReminder.read("soon", "?", "-4", "x|y"))
        assertEquals("3", BackupReminder.bumped(null, 3))
        assertEquals("1000000", BackupReminder.bumped("999999", 50))
        assertEquals("5", BackupReminder.bumped("junk", 5))
    }
}
