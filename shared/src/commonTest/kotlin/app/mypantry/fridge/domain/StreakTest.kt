package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class StreakTest {
    private val d = LocalDate(2026, 11, 27)
    private val yesterday = LocalDate(2026, 11, 26)

    @Test fun firstUseStartsAtOne() = assertEquals(Streak(1, d), Streak().record(d))
    @Test fun sameDayKeepsCount() = assertEquals(Streak(3, d), Streak(3, d).record(d))
    @Test fun nextDayAddsOne() = assertEquals(Streak(4, d), Streak(3, yesterday).record(d))
    @Test fun gapResetsToOne() = assertEquals(Streak(1, d), Streak(9, LocalDate(2026, 11, 20)).record(d))
    @Test fun acrossMonthEnd() = assertEquals(Streak(2, LocalDate(2026, 12, 1)), Streak(1, LocalDate(2026, 11, 30)).record(LocalDate(2026, 12, 1)))
    @Test fun clockBackwardsDoesNotPunish() = assertEquals(Streak(5, yesterday), Streak(5, d).record(yesterday))

    @Test fun currentIsZeroOnceADayIsMissed() {
        assertEquals(3, Streak(3, d).current(d))
        assertEquals(3, Streak(3, yesterday).current(d)) // still alive until the end of today
        assertEquals(0, Streak(3, LocalDate(2026, 11, 25)).current(d))
        assertEquals(0, Streak().current(d))
    }

    @Test fun roundTrip() = assertEquals(Streak(7, d), Streak.fromStored(Streak(7, d).stored))

    @Test fun corruptValuesReadAsNoStreak() {
        listOf(null, "", "x", "3", "3|", "-2|2026-11-27", "abc|2026-11-27", "3|2026-13-40", "3|2026-11-27|x", "0|2026-11-27")
            .forEach { assertEquals(Streak(), Streak.fromStored(it), "for $it") }
    }
}
