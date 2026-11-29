package app.mypantry.fridge.domain

/**
 * "Tap to skip" for the room's group animations ("Put away", "Reset room", an Undo of either, or
 * any change that moves several items at once). Kept free of Compose so it can be unit-tested;
 * RoomScreen feeds it the time (ms, any monotonic clock) and asks it two things: does this tap
 * skip ([tap]), and should a move animate or snap ([animates]).
 *
 * Skipping only changes drawing: every item snaps to the place the room already has for it, so the
 * end state is the one the animation would reach. Nothing is written, so Undo is untouched.
 *
 * - An action starts ([actionStarted]): doors that change hinge for [doorMs] (no window when none
 *   do); its new places may arrive from the database within [waitMs].
 * - A layout change ([layoutChanged]) that moves several items, or the action's own change, keeps
 *   the window open while the tiles slide ([slideMs]).
 * - A tap while it runs skips: it is used up (it does nothing else), the window closes, and moves
 *   still arriving for that action snap too. Later taps are ordinary taps, and once the action's
 *   places have arrived, later moves (a door tap, a drag) animate as usual.
 * - With reduced motion nothing animates, so there is nothing to skip and taps stay ordinary.
 */
class RoomSkip(
    private val doorMs: Long = 500,
    private val slideMs: Long = 200,
    private val waitMs: Long = 1000,
) {
    private var end = NEVER
    private var expectUntil = NEVER
    private var snapUntil = NEVER

    /** Goes up on each skip: animations restart on it and snap. */
    var skips = 0
        private set

    /** "Put away" or "Reset room" was tapped; [doorsMove] = some door opens or closes with it. New places follow. */
    fun actionStarted(now: Long, motion: Boolean, doorsMove: Boolean) {
        snapUntil = NEVER
        if (!motion) { end = NEVER; expectUntil = NEVER; return }
        if (doorsMove) end = maxOf(end, now + doorMs)
        expectUntil = now + waitMs
    }

    /** The room's arrangement changed, [moved] items with it (new slot, new zone, or new in the room). */
    fun layoutChanged(now: Long, moved: Int, motion: Boolean) {
        if (!motion || moved == 0 || now < snapUntil) return
        if (moved >= 2 || now < expectUntil) end = maxOf(end, now + slideMs)
        expectUntil = NEVER // the action's places are in: a skip from now on snaps only what is moving
    }

    /** A group animation is on screen. */
    fun running(now: Long): Boolean = now < end

    /** A tap on the room. True = it skipped the animation (use the tap up; do nothing else). */
    fun tap(now: Long): Boolean {
        if (!running(now)) return false
        end = NEVER
        snapUntil = maxOf(now + 1, expectUntil) // the action's own changes still arriving snap too
        expectUntil = NEVER
        skips++
        return true
    }

    /** Whether a move or door change starting [now] animates (false = it snaps). */
    fun animates(now: Long, motion: Boolean): Boolean = motion && now >= snapUntil

    private companion object {
        const val NEVER = Long.MIN_VALUE
    }
}
