package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tap to skip the Add flow's hop into the fridge: its end happens exactly once, however it ends. */
class AnimationSkipTest {
    /** How many times "done" would be called for this sequence of events. */
    private fun dones(vararg events: Boolean) = events.count { it }

    @Test fun aTapMidAnimationSkipsToTheEndOnce() {
        val s = AnimationSkip()
        assertTrue(s.start(motion = true, screenReader = false))
        assertTrue(s.tap()) // jump to the last frame, done now
        assertFalse(s.finished()) // the animation's own end no longer counts
        assertEquals(AnimationSkip.State.Over, s.state)
    }

    @Test fun aTapRightAtTheStartSkipsToo() {
        val s = AnimationSkip()
        s.start(motion = true, screenReader = false)
        assertEquals(1, dones(s.tap(), s.finished()))
    }

    @Test fun aTapAfterItFinishedDoesNothingSpecial() {
        val s = AnimationSkip()
        s.start(motion = true, screenReader = false)
        assertTrue(s.finished())
        assertFalse(s.tap())
        assertFalse(s.tap())
    }

    @Test fun repeatedTapsEndItOnlyOnce() {
        val s = AnimationSkip()
        s.start(motion = true, screenReader = false)
        assertEquals(1, dones(s.tap(), s.tap(), s.tap(), s.finished()))
    }

    @Test fun reducedMotionNeverPlaysAndTapsDoNothing() {
        val s = AnimationSkip()
        assertFalse(s.start(motion = false, screenReader = false)) // the end state at once (the Add flow skips the hop)
        assertEquals(0, dones(s.tap(), s.finished()))
    }

    @Test fun aScreenReaderGetsTheEndStateWithoutATap() {
        val s = AnimationSkip()
        assertFalse(s.start(motion = true, screenReader = true))
        assertEquals(AnimationSkip.State.Over, s.state)
        assertFalse(s.tap())
    }

    @Test fun beforeItStartsATapDoesNothing() {
        assertFalse(AnimationSkip().tap())
    }
}
