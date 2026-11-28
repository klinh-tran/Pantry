package app.mypantry.fridge.data

import app.mypantry.fridge.domain.todayTicks
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.TimeSource

/** "today" moves on by itself just after midnight (real wait under a second). */
class TodayTicksTest {
    @Test fun emitsTheNewDayJustAfterMidnight() = runBlocking {
        val start = Instant.parse("2026-11-27T23:59:59.600Z")
        val mark = TimeSource.Monotonic.markNow()
        val clock = object : Clock { override fun now(): Instant = start + mark.elapsedNow() }
        val days = withTimeout(5_000) { todayTicks(clock) { TimeZone.UTC }.take(2).toList() }
        assertEquals(listOf(LocalDate(2026, 11, 27), LocalDate(2026, 11, 28)), days)
    }
}
