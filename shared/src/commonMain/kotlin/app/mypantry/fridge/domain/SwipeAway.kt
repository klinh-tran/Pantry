package app.mypantry.fridge.domain

import kotlin.math.abs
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
