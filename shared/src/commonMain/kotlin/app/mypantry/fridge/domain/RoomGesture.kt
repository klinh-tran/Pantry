package app.mypantry.fridge.domain

/** How a touch on the kitchen room ends. Only [Drop] moves anything (and only [Drop] writes to the database). */
enum class GestureEnd { Drop, Tap, Nothing }

/** A pinch that crossed a threshold: [Enter] full screen or [Leave] it. */
enum class Pinch { Enter, Leave }

/**
 * The rules of one touch on the room, kept free of Compose so they can be unit-tested. RoomScreen
 * feeds it what the fingers do; it says when a tile lifts, when a pinch fires, and how the touch ends.
 *
 * A cancelled touch never drops: a system cancel (Home, a system gesture, an incoming call, the
 * app going to the background), a second finger, the screen pausing, rotating or folding (the
 * gesture is [cancel]led) all put the item back where it was.
 *
 * [onTile] = the finger went down on a tile (it can lift); [hasTarget] = on a tile, "+N" or a door
 * strip (a tap does something).
 */
class RoomGesture(
    private val onTile: Boolean,
    private val hasTarget: Boolean,
    private val pinchIn: Float = 1.35f,
    private val pinchOut: Float = 0.72f,
) {
    /** A tile is lifted and follows the finger. */
    var lifted = false
        private set
    /** Cancelled: nothing more can happen in this touch. */
    var cancelled = false
        private set
    /** Two fingers are (or were) down: the rest of this touch is a pinch. */
    val pinching: Boolean get() = pinchFrom != 0f
    private var moved = false
    private var pinchFrom = 0f
    private var pinchDone = false

    /** Still waiting to see if the finger is held still long enough to lift the tile. */
    val waitingForHold: Boolean get() = onTile && !lifted && !moved && !pinching && !cancelled

    /** The finger was held still for the hold time. True if the tile lifts now. */
    fun held(): Boolean {
        if (!waitingForHold) return false
        lifted = true
        return true
    }

    /** One finger moved [distance] (px) from where it went down. True if the tile lifts now (past [slop]). */
    fun moved(distance: Float, slop: Float): Boolean {
        if (cancelled || lifted || moved || pinching || distance <= slop) return false
        moved = true
        if (!onTile) return false
        lifted = true
        return true
    }

    /**
     * Two or more fingers, [distance] apart (px). A lifted tile is put back (two fingers never move
     * food); the result is a pinch that crossed a threshold, once per touch.
     */
    fun fingers(distance: Float): Pinch? {
        lifted = false
        moved = true
        if (cancelled) return null
        if (pinchFrom == 0f) {
            pinchFrom = distance.coerceAtLeast(1f)
            return null
        }
        if (pinchDone) return null
        val r = distance / pinchFrom
        return when {
            r > pinchIn -> Pinch.Enter
            r < pinchOut -> Pinch.Leave
            else -> null
        }?.also { pinchDone = true }
    }

    /** The touch was taken away (screen paused, rotated or folded, gesture restarted): the item goes back. */
    fun cancel() {
        cancelled = true
        lifted = false
    }

    /** Every finger is up. [systemCancel] = the "up" was the system cancelling the touch (see [isSystemCancel]). */
    fun release(systemCancel: Boolean): GestureEnd {
        if (systemCancel) cancel()
        return when {
            cancelled -> GestureEnd.Nothing
            lifted -> GestureEnd.Drop
            !moved && !pinching && hasTarget -> GestureEnd.Tap
            else -> GestureEnd.Nothing
        }.also { lifted = false }
    }

    companion object {
        /**
         * Compose turns a system cancel (ACTION_CANCEL) into a made-up event where every pointer is
         * up at its last position and time, already consumed (SuspendingPointerInputModifierNode
         * .onCancelPointerInput). A real lift of the finger is a new event: later, and nothing has
         * consumed it before the room sees it. The screen pausing cancels the drag as well, so a
         * cancel is caught even if a platform reports it differently.
         */
        fun isSystemCancel(consumed: Boolean, uptime: Long, previousUptime: Long, samePosition: Boolean): Boolean =
            consumed && uptime == previousUptime && samePosition
    }
}
