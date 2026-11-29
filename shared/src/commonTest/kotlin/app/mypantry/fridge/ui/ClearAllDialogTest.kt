package app.mypantry.fridge.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Export first" in the Clear all dialog: its result is shown, and Delete needs DELETE typed again. */
class ClearAllDialogTest {
    private val busy = BackupUi.Busy("Saving backup…")
    private val saved = BackupUi.Message("Backup saved. Keep it somewhere safe, like Google Drive.", error = false)
    private val failed = BackupUi.Message("Couldn't save the backup. No space left.", error = true)

    @Test fun savedFailedAndCancelledAreTold() {
        assertEquals(ExportFirst.Saving, ExportFirst.Asked.next(busy, cancelled = false))
        assertEquals(ExportFirst.Saved, ExportFirst.Saving.next(saved, cancelled = false))
        assertEquals(ExportFirst.Failed, ExportFirst.Saving.next(failed, cancelled = false))
        assertEquals(ExportFirst.Cancelled, ExportFirst.Asked.next(BackupUi.Idle, cancelled = true))
        assertEquals(ExportFirst.Asked, ExportFirst.Asked.next(saved, cancelled = false)) // an older message doesn't count
        assertEquals(ExportFirst.None, ExportFirst.None.next(failed, cancelled = true))
        assertTrue("No backup was saved" in exportFirstText(ExportFirst.Failed, failed)!! && "No space left" in exportFirstText(ExportFirst.Failed, failed)!!)
        assertTrue("no file was chosen" in exportFirstText(ExportFirst.Cancelled, BackupUi.Idle)!!)
        assertNotNull(exportFirstText(ExportFirst.Saved, saved))
    }

    @Test fun deleteStaysOffWhileSavingAndUntilDeleteIsTypedAgain() {
        for (s in listOf(ExportFirst.Asked, ExportFirst.Saving)) assertFalse(clearAllDeleteEnabled("DELETE", s), "$s")
        // "Export first" empties the field, so after any result Delete is off until it is typed again.
        for (s in listOf(ExportFirst.Saved, ExportFirst.Failed, ExportFirst.Cancelled)) {
            assertFalse(clearAllDeleteEnabled("", s), "$s")
            assertTrue(clearAllDeleteEnabled("DELETE", s), "$s")
        }
        assertTrue(clearAllDeleteEnabled("DELETE", ExportFirst.None))
    }
}
