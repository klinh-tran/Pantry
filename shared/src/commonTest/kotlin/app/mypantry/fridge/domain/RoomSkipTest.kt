package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tap to skip the room's group animations (Put away, Reset room, their Undo). Times in ms. */
class RoomSkipTest {
    private fun putAway(at: Long = 1_000, motion: Boolean = true) = RoomSkip(doorMs = 500, slideMs = 200, waitMs = 1000).apply {
        actionStarted(at, motion, doorsMove = true)
        layoutChanged(at + 50, moved = 4, motion = motion) // the new places arrive from the database
    }

    @Test fun aTapMidAnimationSkipsAndEverythingSnaps() {
        val s = putAway()
        assertTrue(s.running(1_300))
        assertTrue(s.animates(1_300, motion = true))
        assertTrue(s.tap(1_300)) // used up: no edit, no lift, no door
        assertEquals(1, s.skips) // tiles and doors restart on this and snap
        assertFalse(s.animates(1_300, motion = true))
        assertFalse(s.running(1_300))
    }

    @Test fun aTapAtTheStartSkipsAndThePlacesStillArrivingSnapToo() {
        val s = RoomSkip(doorMs = 500, slideMs = 200, waitMs = 1000)
        s.actionStarted(1_000, motion = true, doorsMove = true)
        assertTrue(s.tap(1_000)) // the doors had only just begun, the database hasn't answered yet
        s.layoutChanged(1_080, moved = 5, motion = true)
        assertFalse(s.animates(1_080, motion = true)) // they land straight in their final slots
        assertFalse(s.running(1_080)) // and that doesn't start a new animation to skip
        assertFalse(s.tap(1_100))
    }

    @Test fun aTapAfterTheAnimationEndedIsAnOrdinaryTap() {
        val s = putAway()
        assertFalse(s.running(1_550 + 200)) // doors 500 ms, slide 200 ms from the change at +50
        assertFalse(s.tap(1_800))
        assertEquals(0, s.skips)
        assertTrue(s.animates(1_800, motion = true)) // later moves animate as before
    }

    @Test fun repeatedTapsSkipOnlyOnce() {
        val s = putAway()
        assertTrue(s.tap(1_200))
        assertFalse(s.tap(1_210))
        assertFalse(s.tap(1_400))
        assertEquals(1, s.skips)
        // A new Put away can be skipped again, and animates again until then.
        s.actionStarted(5_000, motion = true, doorsMove = true)
        assertTrue(s.animates(5_000, motion = true))
        assertTrue(s.tap(5_100))
        assertEquals(2, s.skips)
    }

    @Test fun nothingMovingMeansNothingToSkip() {
        // Put away with every door already open and everything already in its place.
        val s = RoomSkip(doorMs = 500, slideMs = 200, waitMs = 1000)
        s.actionStarted(1_000, motion = true, doorsMove = false)
        assertFalse(s.running(1_100))
        assertFalse(s.tap(1_100)) // an ordinary tap
        assertEquals(0, s.skips)
    }

    @Test fun withTheDoorsAlreadyOpenOnlyTheSlideCanBeSkipped() {
        val s = RoomSkip(doorMs = 500, slideMs = 200, waitMs = 1000)
        s.actionStarted(1_000, motion = true, doorsMove = false)
        s.layoutChanged(1_050, moved = 3, motion = true)
        assertTrue(s.running(1_200))
        assertFalse(s.running(1_300)) // slid by +250
        assertFalse(s.tap(1_300))
    }

    @Test fun afterASkipLaterMovesAnimateAgain() {
        val s = putAway() // its places arrived at +50
        assertTrue(s.tap(1_200))
        assertFalse(s.animates(1_200, motion = true)) // what was moving snaps
        assertTrue(s.animates(1_250, motion = true)) // a door tap or a drop just after animates as usual
    }

    @Test fun reducedMotionHasNothingToSkip() {
        val s = putAway(motion = false)
        assertFalse(s.running(1_100))
        assertFalse(s.tap(1_100)) // the tap does what it always does
        assertFalse(s.animates(1_100, motion = false))
        assertEquals(0, s.skips)
    }

    @Test fun anUndoMovingSeveralItemsCanBeSkippedButOneDroppedItemCant() {
        val s = RoomSkip(doorMs = 500, slideMs = 200, waitMs = 1000)
        s.layoutChanged(10_000, moved = 1, motion = true) // one dragged item settling: not a group move
        assertFalse(s.tap(10_050))
        s.layoutChanged(20_000, moved = 6, motion = true) // "Undo" puts six items back
        assertTrue(s.running(20_100))
        assertTrue(s.tap(20_100))
        s.layoutChanged(20_150, moved = 0, motion = true)
        assertFalse(s.running(20_150))
    }
}
