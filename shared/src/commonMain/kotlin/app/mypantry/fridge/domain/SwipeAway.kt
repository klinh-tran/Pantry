package app.mypantry.fridge.domain

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

/** Swiping a message (snackbar, status card) away to the left or right. Pure, so it can be tested. */
object SwipeAway {
    /** Dragged at least this share of its width: it goes. */
    const val DISTANCE_FRACTION = 0.35f
    /** A flick at least this fast (px/s) in the direction it's already moving: it goes. */
    const val FLING_VELOCITY = 1000f

    /** Where a released message settles: 0 (back in place) or ±[width] (gone that way). */
    fun settle(offset: Float, width: Float, velocity: Float = 0f): Float {
        if (width <= 0f || offset == 0f) return 0f
        val far = abs(offset) >= width * DISTANCE_FRACTION
        val flung = abs(velocity) >= FLING_VELOCITY && sign(velocity) == sign(offset)
        val back = abs(velocity) >= FLING_VELOCITY && sign(velocity) != sign(offset)
        return if (!back && (far || flung)) sign(offset) * width else 0f
    }
}

/**
 * One message's swipe, start to end. Belongs to [messageId]: a different message always starts
 * centred ([forMessage]), whatever the last one was doing.
 */
data class SwipeSession(val messageId: Any, val offset: Float = 0f, val phase: Phase = Phase.Idle, val target: Float = 0f) {
    enum class Phase { Idle, Dragging, Settling, Leaving }

    /** Once leaving, nothing brings it back. */
    val leaving: Boolean get() = phase == Phase.Leaving

    fun forMessage(id: Any): SwipeSession = if (id == messageId) this else SwipeSession(id)

    /** Finger moved by [dx]; never further than fully off-screen ([width]). */
    fun drag(dx: Float, width: Float): SwipeSession =
        if (leaving) this
        else copy(offset = if (width > 0f) (offset + dx).coerceIn(-width, width) else offset + dx, phase = Phase.Dragging)

    /** Finger lifted: back to the centre, or away (then the message is cleared). */
    fun release(width: Float, velocity: Float): SwipeSession {
        if (leaving) return this
        val t = SwipeAway.settle(offset, width, velocity)
        return copy(phase = if (t == 0f) Phase.Settling else Phase.Leaving, target = t)
    }

    /** The gesture was cancelled (system, second finger, leaving the screen): always back to the centre. */
    fun cancel(): SwipeSession = if (leaving) this else copy(phase = Phase.Settling, target = 0f)

    /** An animation step towards [target]. */
    fun at(value: Float): SwipeSession = copy(offset = value)

    /** The settle animation ended (or was interrupted): exactly at its target. */
    fun settled(): SwipeSession = copy(offset = target, phase = if (leaving) Phase.Leaving else Phase.Idle)
}

/** How long a snackbar stays: 5 s; paused while a finger holds it, then 2 s after it lifts; never over 10 s. */
object MessageTimer {
    const val SHOW_MS = 5_000L
    const val AFTER_RELEASE_MS = 2_000L
    /** Safety net: gone after this long on screen, whatever happens. */
    const val MAX_MS = 10_000L

    /** When the message shown at [shownAt] goes (all times in ms on the same clock). */
    fun deadline(shownAt: Long, heldSince: Long? = null, releasedAt: Long? = null): Long {
        val cap = shownAt + MAX_MS
        val normal = when {
            heldSince != null -> cap // paused while held, but never past the cap
            releasedAt != null -> releasedAt + AFTER_RELEASE_MS
            else -> shownAt + SHOW_MS
        }
        return min(normal, cap)
    }
}
