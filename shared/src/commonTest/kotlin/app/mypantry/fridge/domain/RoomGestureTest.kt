package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The touch rules of the kitchen room: only a real lift of the finger drops; every cancel puts the item back. */
class RoomGestureTest {
    private val slop = 8f
    private fun onTile() = RoomGesture(onTile = true, hasTarget = true)

    @Test fun holdingThenLettingGoDrops() {
        val g = onTile()
        assertTrue(g.waitingForHold)
        assertTrue(g.held())
        assertTrue(g.lifted)
        assertEquals(GestureEnd.Drop, g.release(systemCancel = false))
    }

    @Test fun movingPastTheSlopLiftsAndDrops() {
        val g = onTile()
        assertFalse(g.moved(slop, slop)) // not past it yet
        assertTrue(g.moved(slop + 1, slop))
        assertEquals(GestureEnd.Drop, g.release(systemCancel = false))
    }

    @Test fun aTapIsATapAndMovingOnNothingDoesNothing() {
        assertEquals(GestureEnd.Tap, onTile().release(systemCancel = false))
        val empty = RoomGesture(onTile = false, hasTarget = false)
        assertFalse(empty.moved(100f, slop))
        assertFalse(empty.lifted)
        assertEquals(GestureEnd.Nothing, empty.release(systemCancel = false))
        val strip = RoomGesture(onTile = false, hasTarget = true)
        strip.moved(100f, slop) // a swipe across a door strip isn't a tap
        assertEquals(GestureEnd.Nothing, strip.release(systemCancel = false))
    }

    @Test fun aSystemCancelMidDragPutsTheItemBack() {
        val g = onTile()
        g.held()
        assertEquals(GestureEnd.Nothing, g.release(systemCancel = true)) // Home, a system gesture, a call…
        assertFalse(g.lifted)
        // Also before anything lifted: a cancelled touch is never a tap either.
        assertEquals(GestureEnd.Nothing, onTile().release(systemCancel = true))
    }

    @Test fun composesMadeUpCancelEventIsRecognisedAndARealLiftIsNot() {
        // Compose's cancel: consumed, same time and same position as the event before.
        assertTrue(RoomGesture.isSystemCancel(consumed = true, uptime = 500, previousUptime = 500, samePosition = true))
        // A real lift: a new event nobody has consumed, even if the finger didn't move.
        assertFalse(RoomGesture.isSystemCancel(consumed = false, uptime = 516, previousUptime = 500, samePosition = true))
        assertFalse(RoomGesture.isSystemCancel(consumed = false, uptime = 500, previousUptime = 500, samePosition = true))
        assertFalse(RoomGesture.isSystemCancel(consumed = true, uptime = 516, previousUptime = 500, samePosition = false))
    }

    @Test fun aSecondFingerPutsTheItemBackAndPinches() {
        val g = onTile()
        g.held()
        assertNull(g.fingers(100f)) // the item goes back; the pinch starts
        assertFalse(g.lifted)
        assertTrue(g.pinching)
        assertFalse(g.held()) // it can't lift again in this touch
        assertFalse(g.moved(50f, slop))
        assertEquals(Pinch.Enter, g.fingers(140f))
        assertNull(g.fingers(300f)) // once per touch
        assertEquals(GestureEnd.Nothing, g.release(systemCancel = false))

        val out = RoomGesture(onTile = false, hasTarget = false)
        out.fingers(100f)
        assertNull(out.fingers(80f))
        assertEquals(Pinch.Leave, out.fingers(70f))
    }

    @Test fun pausingMidDragPutsTheItemBackAndNothingLiftsAgain() {
        val g = onTile()
        g.held()
        g.cancel() // the screen paused (app to the background), rotated or folded
        assertFalse(g.lifted)
        assertFalse(g.waitingForHold)
        assertFalse(g.held())
        assertFalse(g.moved(100f, slop))
        assertNull(g.fingers(100f))
        assertEquals(GestureEnd.Nothing, g.release(systemCancel = false)) // the finger lifting later doesn't drop
    }

    @Test fun pausingBeforeTheHoldMeansNoLiftAndNoTap() {
        val g = onTile()
        g.cancel()
        assertFalse(g.held())
        assertEquals(GestureEnd.Nothing, g.release(systemCancel = false))
    }
}
