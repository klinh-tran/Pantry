package app.mypantry.fridge.ui

import app.mypantry.fridge.domain.SwipeAway
import kotlin.test.Test
import kotlin.test.assertEquals

class StatusDismissTest {
    @Test fun okOrASwipeClearsEveryResultButNotWorkInProgress() {
        assertEquals(BackupUi.Idle, BackupUi.Message("Added 5 items.", error = false).afterDismiss())
        assertEquals(BackupUi.Idle, BackupUi.Message("That file isn't a Pantry backup.", error = true).afterDismiss())
        assertEquals(BackupUi.Idle, BackupUi.Idle.afterDismiss())
        val busy = BackupUi.Busy("Saving backup…")
        assertEquals(busy, busy.afterDismiss())
    }

    @Test fun aMessageGoesWhenSwipedFarEnoughOrFlungEitherWay() {
        val w = 300f
        assertEquals(0f, SwipeAway.settle(0f, w))
        assertEquals(0f, SwipeAway.settle(100f, w)) // not far enough: slides back
        assertEquals(w, SwipeAway.settle(105f, w)) // 35%: gone to the right
        assertEquals(-w, SwipeAway.settle(-200f, w)) // and to the left
        assertEquals(w, SwipeAway.settle(20f, w, velocity = 1500f)) // a quick flick
        assertEquals(-w, SwipeAway.settle(-20f, w, velocity = -1500f))
        assertEquals(0f, SwipeAway.settle(200f, w, velocity = -1500f)) // flicked back: stays
        assertEquals(0f, SwipeAway.settle(50f, 0f)) // not measured yet
    }
}
