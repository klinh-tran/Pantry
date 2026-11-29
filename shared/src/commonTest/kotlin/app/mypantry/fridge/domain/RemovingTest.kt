package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RemovingTest {
    @Test fun usedUpIsAskedOnlyWhenTheMinusReachesZero() {
        assertTrue(reachesZero(1.0, -1.0))
        assertTrue(reachesZero(0.5, -1.0)) // a half pack goes to 0 too
        assertFalse(reachesZero(2.0, -1.0))
        assertFalse(reachesZero(0.0, -1.0)) // already at 0: allowed, no question again
        assertFalse(reachesZero(0.0, 1.0))
        assertFalse(reachesZero(1.0, 1.0))
    }

    @Test fun swipeRevealsOnlyToTheRightAndNeverPastItsButtons() {
        val w = 400f
        assertEquals(0f, SwipeReveal.dragTo(0f, -50f, w)) // left does nothing
        assertEquals(120f, SwipeReveal.dragTo(0f, 120f, w))
        assertEquals(w, SwipeReveal.dragTo(300f, 500f, w))
        assertEquals(250f, SwipeReveal.dragTo(300f, -50f, w)) // closing an open row
    }

    @Test fun releaseOpensOrClosesButNeverActs() {
        val w = 400f
        assertEquals(w, SwipeReveal.settle(200f, w))
        assertEquals(0f, SwipeReveal.settle(199f, w))
        assertEquals(w, SwipeReveal.settle(40f, w, velocity = 2000f)) // a quick flick right opens
        assertEquals(0f, SwipeReveal.settle(390f, w, velocity = -2000f)) // a flick left closes
        assertEquals(0f, SwipeReveal.settle(10f, 0f))
    }

    @Test fun aClosedRowLeavesLeftSwipesToItsParent() {
        assertTrue(SwipeReveal.takesDrag(open = false, dx = 5f))
        assertFalse(SwipeReveal.takesDrag(open = false, dx = -5f))
        assertTrue(SwipeReveal.takesDrag(open = true, dx = -5f))
    }
}
