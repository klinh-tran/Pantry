package app.mypantry.fridge.domain

/**
 * The minus button takes an item from above 0 to 0: ask "Used up?". An item already at 0 never
 * asks again (it stays allowed at 0), and plus never asks.
 */
fun reachesZero(qty: Double, delta: Double): Boolean = delta < 0 && qty > 0 && qty + delta <= 0

/**
 * Swipe right to reveal the row's actions ("Use up", "Delete"), then tap one; nothing happens on
 * the swipe itself. Swiping left does nothing. Offsets are in px, 0 = closed, [width] = fully open.
 */
object SwipeReveal {
    /** Where the row is while dragging: never left of closed, never past fully open. */
    fun dragTo(offset: Float, delta: Float, width: Float): Float = (offset + delta).coerceIn(0f, width.coerceAtLeast(0f))

    /** Where the row settles on release: open once dragged at least half way (or flung right), else closed. */
    fun settle(offset: Float, width: Float, velocity: Float = 0f): Float = when {
        width <= 0f -> 0f
        velocity > FLING -> width
        velocity < -FLING -> 0f
        offset >= width / 2 -> width
        else -> 0f
    }

    /** A drag starting this way may take the gesture: right always; left only to close an open row. */
    fun takesDrag(open: Boolean, dx: Float): Boolean = dx > 0 || (open && dx < 0)

    /** px per second that counts as a fling. */
    const val FLING = 1200f
}
