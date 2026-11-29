package app.mypantry.fridge.ui

import app.mypantry.fridge.data.backup.ByteOutput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Export first" in the Clear all dialog: its result is shown, and Delete needs DELETE typed again. */
private object FakeSink : ByteSink {
    override fun open(): ByteOutput = error("not used")
}

class ClearAllDialogTest {
    private val busy = BackupUi.Busy("Saving backup…")
    private val saved = BackupUi.Message("Backup saved. Keep it somewhere safe, like Google Drive.", error = false)
    private val failed = BackupUi.Message("Couldn't save the backup. No space left.", error = true)

    @Test fun savedFailedAndCancelledAreTold() {
        assertEquals(ExportFirst.Saving, ExportFirst.Asked.onFileChosen())
        assertEquals(ExportFirst.Saved, ExportFirst.Saving.onFinished(saved))
        assertEquals(ExportFirst.Failed, ExportFirst.Saving.onFinished(failed))
        assertEquals(ExportFirst.Failed, ExportFirst.Saving.onFinished(BackupUi.PhotosTooBig("Too big", sink = FakeSink)))
        assertEquals(ExportFirst.Cancelled, ExportFirst.Asked.onCancelled())
        // A quick save whose "Saving…" was never seen still ends with its result, the same message twice too.
        assertEquals(ExportFirst.Saved, ExportFirst.Asked.onFileChosen().onFinished(saved))
        assertEquals(ExportFirst.Saved, ExportFirst.Asked.onFinished(saved))
        // Nothing moves a dialog that didn't ask, or one that already has its result.
        assertEquals(ExportFirst.None, ExportFirst.None.onFileChosen().onFinished(failed).onCancelled())
        assertEquals(ExportFirst.Saved, ExportFirst.Saved.onCancelled().onFinished(failed))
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
