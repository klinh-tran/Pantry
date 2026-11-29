package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class BinTextTest {
    private val at = 1_800_000_000_000L

    @Test fun daysLeftCountDownFrom14() {
        assertEquals(14, binDaysLeft(at, at))
        assertEquals(14, binDaysLeft(at, at + 1))
        assertEquals(13, binDaysLeft(at, at + DAY_MS))
        assertEquals(1, binDaysLeft(at, at + 14 * DAY_MS - 1))
        assertEquals(0, binDaysLeft(at, at + 14 * DAY_MS))
        assertEquals(0, binDaysLeft(at, at + 40 * DAY_MS))
    }

    @Test fun texts() {
        assertEquals("Removed in 14 days", binLeftText(at, at))
        assertEquals("Removed within a day", binLeftText(at, at + 13 * DAY_MS + 1))
        assertEquals("Removed next time the app opens", binLeftText(at, at + 15 * DAY_MS))
        assertEquals("Items are removed automatically after 14 days.", BIN_NOTE)
    }
}
