package app.mypantry.fridge.data

import app.mypantry.fridge.data.backup.FilePhotoStore
import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.backup.StoredPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Receipt and checkout photos are deleted on every way out, and nothing else ever is. Made-up text only. */
class ReceiptImagesTest {
    /** A receipts folder: deletes only inside [root] (like FilePhotoStore). */
    private class Folder(val root: String) : PhotoStore {
        val files = linkedMapOf<String, Long>() // path -> last modified
        override fun read(path: String): ByteArray? = null
        override fun all() = files.map { StoredPhoto(it.key, it.value) }
        override fun save(bytes: ByteArray, extension: String): String = error("not used")
        override fun delete(path: String) { if (path.startsWith("$root/")) files.remove(path) }
        fun put(name: String, modified: Long = 0L) = "$root/$name".also { files[it] = modified }
    }

    private val receipts = Folder("/files/receipts")
    private val itemPhotos = Folder("/files/photos")
    private val images = ReceiptImages(receipts)

    private fun twoPhotos(): List<String> = listOf(receipts.put("top.jpg"), receipts.put("bottom.jpg")).onEach(images::added)

    // ---------- Reading ----------

    @Test fun readingDeletesThePhotosBeforeTheWordsAreHandedOver() = runBlocking {
        val (top, bottom) = twoPhotos()
        val seen = mutableListOf<Boolean>()
        val texts = images.readAndDelete { p -> seen += p in receipts.files; if (p == top) "ZIBBLE CRISPS 1.00" else "PLONK BAR 0.50" }
        assertEquals(listOf(true, true), seen) // each file was there while it was read
        assertEquals(listOf("ZIBBLE CRISPS 1.00", "PLONK BAR 0.50"), texts) // only the words come back
        assertTrue(receipts.files.isEmpty()) // and the files are already gone when they do
        assertTrue(images.waiting.value.isEmpty())
        assertTrue(bottom !in receipts.files)
    }

    @Test fun aPhotoWithNoWordsIsDeletedToo() = runBlocking {
        twoPhotos()
        assertEquals(listOf<String?>(null, null), images.readAndDelete { null })
        assertTrue(receipts.files.isEmpty())
    }

    @Test fun anErrorWhileReadingStillDeletesEveryPhoto() = runBlocking {
        val (top, _) = twoPhotos()
        assertFailsWith<IOException> { images.readAndDelete { p -> if (p == top) throw IOException("decoder broke") else "x" } }
        assertTrue(receipts.files.isEmpty()) // the unread second photo too
        assertTrue(images.waiting.value.isEmpty())
    }

    @Test fun cancellingWhileReadingDeletesEveryPhoto() = runBlocking {
        twoPhotos()
        val started = CompletableDeferred<Unit>()
        val job = async { images.readAndDelete { started.complete(Unit); awaitCancellation() } }
        started.await()
        job.cancel() // "Cancel" on "Reading your list…", or the Add flow closing
        assertFailsWith<CancellationException> { job.await() }
        assertTrue(receipts.files.isEmpty())
    }

    // ---------- Leaving without reading ----------

    @Test fun removeDeletesJustThatPhoto() {
        val (top, bottom) = twoPhotos()
        images.remove(top)
        assertEquals(listOf(bottom), images.waiting.value)
        assertEquals(setOf(bottom), receipts.files.keys)
    }

    @Test fun backCancelOrClosingTheAddFlowDeletesEveryWaitingPhoto() {
        twoPhotos()
        images.discardAll()
        assertTrue(receipts.files.isEmpty())
        assertTrue(images.waiting.value.isEmpty())
        images.discardAll() // twice is harmless (closing after Cancel)
    }

    @Test fun theScreenClosingForGoodDeletesWaitingPhotos() {
        // PantryViewModel.onCleared calls discardAll: same rule, tested here without Android.
        twoPhotos()
        images.discardAll()
        assertTrue(receipts.files.isEmpty())
    }

    @Test fun aKilledAppLeavesNothingAfterTheNextStart() {
        twoPhotos()
        receipts.put("half-cleaned.jpg.tmp") // a metadata clean-up interrupted by the kill
        // New process: nothing waiting in memory, the files still on disk.
        val nextStart = ReceiptImages(receipts)
        assertEquals(3, nextStart.sweep(startedAtMillis = 1_000))
        assertTrue(receipts.files.isEmpty())
    }

    @Test fun theStartSweepLeavesThisRunsOwnPhotosToTheOtherRules() {
        val old = receipts.put("old.jpg", modified = 500)
        val fresh = receipts.put("just-taken.jpg", modified = 2_000).also(images::added)
        assertEquals(1, images.sweep(startedAtMillis = 1_000))
        assertEquals(setOf(fresh), receipts.files.keys)
        assertTrue(old !in receipts.files)
        images.discardAll()
        assertTrue(receipts.files.isEmpty())
    }

    @Test fun aWaitingPhotoIsNeverSweptFromUnderTheScreen() {
        val p = receipts.put("waiting.jpg", modified = 0).also(images::added)
        images.sweep()
        assertEquals(setOf(p), receipts.files.keys)
    }

    // ---------- Never anything else ----------

    @Test fun itemPhotosAreNeverDeleted() = runBlocking {
        val own = itemPhotos.put("bananas.jpg")
        val receipt = receipts.put("r.jpg")
        images.added(receipt)
        images.added(own) // even if a wrong path got in, the receipts folder refuses it
        images.discardAll(); images.sweep()
        twoPhotos(); images.readAndDelete { "x" }
        assertEquals(setOf(own), itemPhotos.files.keys)
        assertTrue(receipts.files.isEmpty())
    }

    @Test fun onDiskOnlyTheReceiptsFolderIsTouchedNeverItemPhotosOrTheGallery() = runBlocking {
        val root = Files.createTempDirectory("pantry-test").toFile()
        try {
            val photosDir = File(root, "photos").apply { mkdirs() }
            val galleryDir = File(root, "DCIM/Camera").apply { mkdirs() }
            val store = FilePhotoStore(File(root, "receipts"))
            val item = File(photosDir, "item.jpg").apply { writeBytes(byteArrayOf(1)) }
            val gallery = File(galleryDir, "IMG_0001.jpg").apply { writeBytes(byteArrayOf(2)) } // the picked original
            val copy = store.newFile().apply { writeBytes(byteArrayOf(3)) } // our copy of it
            val tmp = File(copy.parentFile, copy.name + ".tmp").apply { writeBytes(byteArrayOf(4)) }
            val real = ReceiptImages(store)
            listOf(copy, item, gallery).forEach { real.added(it.absolutePath) }

            real.readAndDelete { "ZIBBLE 1.00" }
            real.sweep()
            assertTrue(!copy.exists() && !tmp.exists())
            assertTrue(item.exists(), "item photo kept")
            assertTrue(gallery.exists(), "gallery picture kept")
        } finally {
            root.deleteRecursively()
        }
    }
}
