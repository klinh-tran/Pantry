package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The one-time shrink of big photos: originals kept until the copy is in place, safe to re-run. */
class PhotoShrinkTest {
    private val today = LocalDate(2026, 11, 27)

    /** In-memory photo files: "big" ones need shrinking; a copy is a new "small" file. */
    private class FakeFiles : PhotoStore, PhotoShrinker {
        val files = mutableMapOf<String, String>() // path -> "big" | "small"
        val unreadable = mutableSetOf<String>()
        var failCopies = false
        private var n = 0
        override fun read(path: String) = files[path]?.encodeToByteArray()
        override fun save(bytes: ByteArray, extension: String) = "/photos/saved${n++}.$extension".also { files[it] = bytes.decodeToString() }
        override fun delete(path: String) { files.remove(path) }
        override fun needsShrink(path: String) = files[path] == "big" && path !in unreadable
        override fun shrunkCopy(path: String): String? {
            if (failCopies || files[path] == null || path in unreadable) return null
            return "/photos/${n++}-small.jpg".also { files[it] = "small" }
        }
    }

    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val settings = SettingsRepo(db)
    private val files = FakeFiles()
    private val pass = PhotoShrinkPass(stock, settings, files, files)
    private val dairy = categories.all().first { it.name == "Dairy & eggs" }.id

    private fun line(photo: String?, kind: String = "big"): Long {
        photo?.let { files.files[it] = kind }
        return stock.add(products.findOrCreate("Milk", dairy), today, userPhotoPath = photo)
    }

    /** Every line's photo file exists. */
    private fun noLineLostItsPhoto() = stock.all().forEach { s ->
        s.userPhotoPath?.let { assertTrue(it in files.files, "line ${s.id} points at missing $it") }
    }

    @Test fun targetSizeKeepsAspectAndNeverEnlarges() {
        assertEquals(1600 to 1200, PhotoShrink.targetSize(4000, 3000))
        assertEquals(1200 to 1600, PhotoShrink.targetSize(3000, 4000))
        assertEquals(1280 to 960, PhotoShrink.targetSize(1280, 960))
        assertEquals(1600 to 1, PhotoShrink.targetSize(10_000, 3))
        assertTrue(PhotoShrink.needsShrink(1601, 10, 10))
        assertTrue(PhotoShrink.needsShrink(1280, 960, PhotoShrink.MAX_BYTES + 1))
        assertFalse(PhotoShrink.needsShrink(1280, 960, 300_000))
        assertFalse(PhotoShrink.needsShrink(0, 0, 5_000_000)) // not a picture: left alone
    }

    @Test fun bigPhotosAreReplacedAndSmallOnesKept() {
        val a = line("/photos/a.jpg")
        val b = line("/photos/b.jpg", kind = "small")
        val r = pass.run()!!
        assertEquals(1, r.shrunk)
        val newA = stock.byId(a)!!.userPhotoPath!!
        assertEquals("small", files.files[newA])
        assertFalse("/photos/a.jpg" in files.files) // original deleted once nothing uses it
        assertEquals("/photos/b.jpg", stock.byId(b)!!.userPhotoPath)
        noLineLostItsPhoto()
        assertTrue(pass.isDone())
        assertNull(pass.run()) // once only, unless asked again
    }

    @Test fun linesSharingAPhotoAllMoveTogether() {
        val a = line("/photos/shared.jpg")
        val b = line("/photos/shared.jpg")
        pass.run()
        assertEquals(stock.byId(a)!!.userPhotoPath, stock.byId(b)!!.userPhotoPath)
        assertFalse("/photos/shared.jpg" in files.files)
        noLineLostItsPhoto()
    }

    @Test fun aFailedCopyKeepsTheOriginal() {
        val a = line("/photos/a.jpg")
        files.failCopies = true
        val r = pass.run()!!
        assertEquals(0 to 1, r.shrunk to r.failed)
        assertEquals("/photos/a.jpg", stock.byId(a)!!.userPhotoPath)
        assertEquals("big", files.files["/photos/a.jpg"])
    }

    @Test fun killedAfterTheCopyBeforeTheSwapIsSafeAndFinishesNextTime() {
        val a = line("/photos/a.jpg")
        line("/photos/b.jpg")
        // First run "killed": a copy was written but never swapped in, and the pass never finished.
        val orphan = files.shrunkCopy("/photos/a.jpg")!!
        assertEquals("/photos/a.jpg", stock.byId(a)!!.userPhotoPath) // still the original
        noLineLostItsPhoto()
        assertFalse(pass.isDone())
        // Next launch: the pass runs again and finishes; the orphan copy is just an unused file (tidied later).
        val r = pass.run()!!
        assertEquals(2, r.shrunk)
        noLineLostItsPhoto()
        assertTrue(stock.all().all { files.files[it.userPhotoPath] == "small" })
        assertTrue(orphan !in stock.photoPaths())
    }

    @Test fun killedAfterTheSwapBeforeDeletingTheOriginalLeavesOnlyAnUnusedFile() {
        val a = line("/photos/a.jpg")
        val copy = files.shrunkCopy("/photos/a.jpg")!!
        assertTrue(stock.replacePhoto("/photos/a.jpg", copy)) // swapped, then "killed" before the delete
        noLineLostItsPhoto()
        assertEquals(copy, stock.byId(a)!!.userPhotoPath)
        assertTrue("/photos/a.jpg" !in stock.photoPaths()) // the original is unused: the launch tidy-up removes it
        assertEquals(0, pass.run()!!.shrunk) // nothing left to do
    }

    @Test fun aPhotoUsedUpMeanwhileDiscardsTheCopyInstead() {
        val a = line("/photos/a.jpg")
        val copy = pass.copy("/photos/a.jpg")!!
        stock.useUp(a)
        assertFalse(pass.swap("/photos/a.jpg", copy))
        assertFalse(copy in files.files)
        assertFalse(stock.replacePhoto("/photos/gone.jpg", "/photos/x.jpg"))
    }

    @Test fun unreadablePhotosAreLeftAlone() {
        val a = line("/photos/a.jpg")
        files.unreadable += "/photos/a.jpg"
        assertEquals(0, pass.run()!!.shrunk)
        assertEquals("/photos/a.jpg", stock.byId(a)!!.userPhotoPath)
    }

    @Test fun askingAgainRunsAgain() {
        pass.run()
        line("/photos/later.jpg")
        assertNull(pass.run())
        pass.markToDo()
        assertEquals(1, pass.run()!!.shrunk)
    }
}
