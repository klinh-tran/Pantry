package app.mypantry.fridge.domain

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TodayTest {
    private val london = TimeZone.of("Europe/London")

    @Test fun waitsUntilJustAfterMidnightButNeverMoreThanAMinute() {
        assertEquals(TODAY_CHECK_MAX_MS, msUntilNextCheck(Instant.parse("2026-11-27T12:00:00Z"), london))
        assertEquals(10_500, msUntilNextCheck(Instant.parse("2026-11-27T23:59:50Z"), london))
        // British Summer Time: local midnight is 23:00 UTC.
        assertEquals(30_500, msUntilNextCheck(Instant.parse("2026-07-01T22:59:30Z"), london))
    }
}
