package app.mypantry.fridge.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Festival dates for the Auto theme. All offline. */
object Festivals {
    /** Western (Gregorian) Easter Sunday for any year: the Anonymous Gregorian computus. */
    fun easter(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate(year, month, day)
    }

    /**
     * Tết (lunar new year, 1st day of the 1st lunar month) from the published lunar calendar.
     * Lunar dates can't be worked out by a short formula, so years outside the table return null.
     */
    private val tet: Map<Int, LocalDate> = listOf(
        2025 to (1 to 29), 2026 to (2 to 17), 2027 to (2 to 6), 2028 to (1 to 26), 2029 to (2 to 13), 2030 to (2 to 3),
        2031 to (1 to 23), 2032 to (2 to 11), 2033 to (1 to 31), 2034 to (2 to 19), 2035 to (2 to 8),
    ).associate { (y, md) -> y to LocalDate(y, md.first, md.second) }

    /** Mid-Autumn (Tết Trung Thu, 15th day of the 8th lunar month), same source and years as [tet]. */
    private val midAutumn: Map<Int, LocalDate> = listOf(
        2025 to (10 to 6), 2026 to (9 to 25), 2027 to (9 to 15), 2028 to (10 to 3), 2029 to (9 to 22), 2030 to (9 to 12),
        2031 to (10 to 1), 2032 to (9 to 19), 2033 to (9 to 8), 2034 to (9 to 27), 2035 to (9 to 16),
    ).associate { (y, md) -> y to LocalDate(y, md.first, md.second) }

    fun tet(year: Int): LocalDate? = tet[year]
    fun midAutumn(year: Int): LocalDate? = midAutumn[year]

    /** Years with real lunar dates; outside them Auto uses the old approximate ranges. */
    val lunarYears: IntRange = 2025..2035

    internal fun LocalDate.within(centre: LocalDate, before: Int, after: Int) =
        this >= centre.minus(DatePeriod(days = before)) && this <= centre.plus(DatePeriod(days = after))
}
