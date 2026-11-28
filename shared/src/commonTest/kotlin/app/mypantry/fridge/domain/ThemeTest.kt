package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeTest {
    private fun at(m: Int, d: Int) = autoTheme(LocalDate(2026, m, d))

    @Test fun autoPicksByDateOnBothSidesOfEveryRange() {
        assertEquals(AppTheme.Classic, at(11, 19)); assertEquals(AppTheme.Christmas, at(11, 20))
        assertEquals(AppTheme.Christmas, at(11, 27)); assertEquals(AppTheme.Christmas, at(12, 31))
        assertEquals(AppTheme.Christmas, at(1, 5)); assertEquals(AppTheme.Classic, at(1, 6))
        // 2026: Tết 17 Feb, Easter 5 Apr, Mid-Autumn 25 Sep.
        assertEquals(AppTheme.Classic, at(2, 2)); assertEquals(AppTheme.Tet, at(2, 3))
        assertEquals(AppTheme.Tet, at(2, 23)); assertEquals(AppTheme.Classic, at(2, 24))
        assertEquals(AppTheme.Classic, at(3, 21)); assertEquals(AppTheme.Easter, at(3, 22))
        assertEquals(AppTheme.Easter, at(4, 6)); assertEquals(AppTheme.Classic, at(4, 7))
        assertEquals(AppTheme.Classic, at(9, 3)); assertEquals(AppTheme.MidAutumn, at(9, 4))
        assertEquals(AppTheme.MidAutumn, at(9, 26)); assertEquals(AppTheme.Classic, at(9, 27))
        assertEquals(AppTheme.Classic, at(10, 14)); assertEquals(AppTheme.Halloween, at(10, 15))
        assertEquals(AppTheme.Halloween, at(10, 31)); assertEquals(AppTheme.Bonfire, at(11, 1))
        assertEquals(AppTheme.Bonfire, at(11, 8)); assertEquals(AppTheme.Classic, at(11, 9))
    }

    @Test fun easterMatchesKnownDates() {
        val known = mapOf(
            1961 to "1961-04-02", 2000 to "2000-04-23", 2008 to "2008-03-23", 2011 to "2011-04-24", 2019 to "2019-04-21",
            2024 to "2024-03-31", 2025 to "2025-04-20", 2026 to "2026-04-05", 2027 to "2027-03-28", 2028 to "2028-04-16",
            2029 to "2029-04-01", 2030 to "2030-04-21", 2031 to "2031-04-13", 2032 to "2032-03-28", 2033 to "2033-04-17",
            2034 to "2034-04-09", 2035 to "2035-03-25", 2038 to "2038-04-25", 2285 to "2285-03-22",
        )
        known.forEach { (y, d) -> assertEquals(LocalDate.parse(d), Festivals.easter(y), "Easter $y") }
        (1583..3000).forEach { y -> // always a Sunday between 22 Mar and 25 Apr
            val e = Festivals.easter(y)
            assertEquals(kotlinx.datetime.DayOfWeek.SUNDAY, e.dayOfWeek, "$y")
            assertTrue(e >= LocalDate(y, 3, 22) && e <= LocalDate(y, 4, 25), "$y")
        }
    }

    @Test fun lunarFestivalsUseRealDates() {
        val tet = listOf("2026-02-17", "2027-02-06", "2028-01-26", "2029-02-13", "2030-02-03", "2031-01-23", "2032-02-11", "2033-01-31", "2034-02-19", "2035-02-08")
        val midAutumn = listOf("2026-09-25", "2027-09-15", "2028-10-03", "2029-09-22", "2030-09-12", "2031-10-01", "2032-09-19", "2033-09-08", "2034-09-27", "2035-09-16")
        (2026..2035).forEachIndexed { i, y ->
            val t = LocalDate.parse(tet[i]); val m = LocalDate.parse(midAutumn[i])
            assertEquals(t, Festivals.tet(y)); assertEquals(m, Festivals.midAutumn(y))
            assertEquals(AppTheme.Tet, autoTheme(t)); assertEquals(AppTheme.MidAutumn, autoTheme(m))
        }
        // Tết 2028 is on 26 Jan: 12 Jan is in its window, though the old fixed 20 Jan–20 Feb guess missed it.
        assertEquals(AppTheme.Tet, autoTheme(LocalDate(2028, 1, 12)))
        assertEquals(AppTheme.MidAutumn, autoTheme(LocalDate(2028, 10, 4))) // Mid-Autumn 2028 is 3 Oct
        assertEquals(AppTheme.Classic, autoTheme(LocalDate(2028, 10, 5)))
        // Outside the table: the approximate ranges.
        assertEquals(AppTheme.Tet, autoTheme(LocalDate(2040, 2, 1)))
        assertEquals(AppTheme.MidAutumn, autoTheme(LocalDate(2040, 9, 10)))
    }

    @Test fun fixedFestivalsStayFixedEveryYear() {
        listOf(2027, 2031, 2035).forEach { y ->
            assertEquals(AppTheme.Christmas, autoTheme(LocalDate(y, 12, 25)))
            assertEquals(AppTheme.Halloween, autoTheme(LocalDate(y, 10, 31)))
            assertEquals(AppTheme.Bonfire, autoTheme(LocalDate(y, 11, 5)))
        }
    }

    @Test fun storedChoiceRoundTripsAndFallsBackToAuto() {
        assertEquals(ThemeChoice.Auto, ThemeChoice.fromStored(null))
        assertEquals(ThemeChoice.Auto, ThemeChoice.fromStored("disco"))
        assertEquals(ThemeChoice.Auto, ThemeChoice.fromStored("auto"))
        AppTheme.entries.forEach { t ->
            val c = ThemeChoice.Fixed(t)
            assertEquals(c, ThemeChoice.fromStored(c.stored))
        }
        assertEquals(setOf(7), setOf(AppTheme.entries.map { it.stored }.toSet().size))
    }

    @Test fun autoResolvesByDateFixedIgnoresIt() {
        val xmas = LocalDate(2026, 12, 10)
        assertEquals(AppTheme.Christmas, ThemeChoice.Auto.resolve(xmas))
        assertEquals(AppTheme.Easter, ThemeChoice.Fixed(AppTheme.Easter).resolve(xmas))
    }

    @Test fun fallingFxDefaultsOn() {
        assertTrue(FallingFx.fromStored(null))
        assertTrue(FallingFx.fromStored(FallingFx.toStored(true)))
        assertFalse(FallingFx.fromStored(FallingFx.toStored(false)))
    }

    @Test fun everyFestivalHasAnEffectClassicHasNone() {
        assertFalse(AppTheme.Classic.hasFx)
        AppTheme.entries.filter { it != AppTheme.Classic }.forEach { assertTrue(it.hasFx, it.name) }
        assertEquals(FxMode.Burst, AppTheme.Bonfire.mode)
    }

    @Test fun moodIsWorriedFromThreeSoonItems() {
        assertEquals(Mood.Calm, moodFor(2))
        assertEquals(Mood.Worried, moodFor(3))
        assertEquals(Mood.Happy, moodFor(5, cheer = true))
    }
}
