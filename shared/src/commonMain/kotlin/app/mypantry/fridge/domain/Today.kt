package app.mypantry.fridge.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Longest wait between checks, so a clock or time-zone change is noticed within a minute. */
const val TODAY_CHECK_MAX_MS = 60_000L

/** Milliseconds until just after the next local midnight, but never more than [TODAY_CHECK_MAX_MS]. */
fun msUntilNextCheck(now: Instant, zone: TimeZone): Long {
    val tomorrow = now.toLocalDateTime(zone).date.plus(DatePeriod(days = 1))
    val untilMidnight = (tomorrow.atStartOfDayIn(zone) - now).inWholeMilliseconds + 500
    return untilMidnight.coerceIn(500, TODAY_CHECK_MAX_MS)
}

/**
 * Today's date, updated just after midnight (and after a clock or time-zone change) while
 * collected. Collect it only while the app is on screen: it emits the current day straight away
 * when collection starts again, so coming back the next morning is up to date too.
 */
fun todayTicks(clock: Clock = Clock.System, zone: () -> TimeZone = TimeZone::currentSystemDefault): Flow<LocalDate> = flow {
    while (true) {
        val now = clock.now()
        val z = zone()
        emit(now.toLocalDateTime(z).date)
        delay(msUntilNextCheck(now, z))
    }
}.distinctUntilChanged()
