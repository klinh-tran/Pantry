package app.mypantry.fridge.domain

import app.mypantry.fridge.domain.SwipeSession.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The snackbar swipe from start to end, and how long a message stays. */
class SwipeSessionTest {
    private val w = 300f
    private fun dragged(by: Float, id: Long = 1) = SwipeSession(id).drag(by, w)

    @Test fun aShortSwipeAlwaysGoesBackToTheCentre() {
        val s = dragged(-100f).release(w, velocity = 0f)
        assertEquals(Phase.Settling, s.phase)
        assertEquals(0f, s.target)
        assertEquals(0f, s.settled().offset) // lands exactly in the centre
        assertEquals(Phase.Idle, s.settled().phase)
    }

    @Test fun anInterruptedReturnStillEndsInTheCentre() {
        val s = dragged(80f).release(w, 0f).at(40f) // half-way back, then the animation is cut short
        assertEquals(0f, s.settled().offset)
    }

    @Test fun aCancelledGestureGoesBackEvenWhenFarOut() {
        val s = dragged(-250f).cancel() // past the threshold, but the system cancelled it
        assertEquals(Phase.Settling, s.phase)
        assertEquals(0f, s.settled().offset)
    }

    @Test fun pastTheThresholdOrAFlickLeavesEitherWayAndStaysGone() {
        val left = dragged(-120f).release(w, 0f)
        assertTrue(left.leaving)
        assertEquals(-w, left.target)
        val right = dragged(30f).release(w, velocity = 2000f)
        assertTrue(right.leaving)
        assertEquals(w, right.target)
        // Nothing brings a leaving message back: not a new touch, a drag or a cancel.
        assertEquals(left, left.drag(200f, w))
        assertEquals(left, left.cancel())
        assertEquals(left, left.release(w, -3000f))
        val cut = left.at(-150f).settled() // exit animation interrupted
        assertEquals(-w, cut.offset)
        assertTrue(cut.leaving)
    }

    @Test fun aFlickBackTowardsTheCentreKeepsIt() {
        assertFalse(dragged(200f).release(w, velocity = -2000f).leaving)
    }

    @Test fun neverFurtherThanFullyOffScreen() {
        assertEquals(-w, dragged(-900f).offset)
        assertEquals(w, dragged(900f).offset)
    }

    @Test fun aNewMessageAlwaysStartsCentred() {
        val old = dragged(-140f, id = 7)
        val fresh = old.forMessage(8L)
        assertEquals(0f, fresh.offset)
        assertEquals(Phase.Idle, fresh.phase)
        assertEquals(8L, fresh.messageId)
        assertEquals(old, old.forMessage(7L)) // the same message keeps its state
        assertEquals(0f, dragged(-200f, id = 7).release(w, 0f).forMessage(9L).offset) // even one that was leaving
    }

    @Test fun theTimerClearsItWhetherOrNotItIsOffCentre() {
        // The deadline doesn't depend on where the bar is: a stuck-looking bar still goes at 5 s.
        assertEquals(5_000L, MessageTimer.deadline(shownAt = 0))
    }

    @Test fun holdingPausesUntilTheCapAndLiftingGivesTwoSeconds() {
        assertEquals(10_000L, MessageTimer.deadline(shownAt = 0, heldSince = 1_000)) // held: waits, but not forever
        assertEquals(3_000L, MessageTimer.deadline(shownAt = 0, releasedAt = 1_000))
        assertEquals(6_500L, MessageTimer.deadline(shownAt = 0, releasedAt = 4_500)) // later than 5 s: 2 s after lifting
        assertEquals(10_000L, MessageTimer.deadline(shownAt = 0, releasedAt = 9_500)) // never past 10 s in total
        assertEquals(12_000L, MessageTimer.deadline(shownAt = 2_000, heldSince = 3_000))
    }
}
