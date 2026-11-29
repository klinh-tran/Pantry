package app.mypantry.fridge.domain

/**
 * "Tap to skip" for a one-off animation with a fixed end (the Add flow's hop into the fridge).
 * Kept free of Compose so it can be unit-tested. It makes sure the animation's end ("done") happens
 * exactly once, whether it plays to the end, is skipped by a tap, or never plays:
 *
 * - [start]: plays only with motion and no screen reader; otherwise it is over at once (a screen
 *   reader user gets the end state without having to tap). Returns whether it plays.
 * - [tap]: while it plays, skips it (true: jump to the last frame and finish now); otherwise false
 *   (a tap at any other time does nothing special).
 * - [finished]: it reached its end by itself; true if this is the end that counts.
 *
 * Skipping changes only what is drawn: saving, Undo and the "Added" message are not touched.
 */
class AnimationSkip {
    enum class State { NotStarted, Playing, Over }

    var state: State = State.NotStarted
        private set

    fun start(motion: Boolean, screenReader: Boolean): Boolean {
        state = if (motion && !screenReader) State.Playing else State.Over
        return state == State.Playing
    }

    fun tap(): Boolean = endIfPlaying()

    fun finished(): Boolean = endIfPlaying()

    private fun endIfPlaying(): Boolean {
        if (state != State.Playing) return false
        state = State.Over
        return true
    }
}
