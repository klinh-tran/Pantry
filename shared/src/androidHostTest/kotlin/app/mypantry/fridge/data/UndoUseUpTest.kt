package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.Streak
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Use up" then "Undo" puts everything back as it was. */
class UndoUseUpTest {
    private val today = LocalDate(2026, 11, 27)
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val settings = SettingsRepo(db)
    private val dairy = categories.all().first { it.name == "Dairy & eggs" }.id

    private fun milk(): Long {
        val pid = products.insert("Milk", dairy, "Cravendale", "Semi-skimmed 2L", barcode = "5000128")
        return stock.add(
            pid, LocalDate(2026, 11, 20), qty = 1.5, unit = "bottles", useByDays = 9, useByDate = null,
            userPhotoPath = "/photos/milk.jpg", note = "Top shelf", showOwnPhoto = true,
        )
    }

    @Test fun undoRestoresTheLineExactlyAndTheStreak() {
        settings.put(Streak.KEY, Streak(3, LocalDate(2026, 11, 26)).stored)
        settings.put(Streak.SAVED_KEY, "7")
        val id = milk()
        val before = stock.byId(id)!!
        val streakBefore = settings.get(Streak.KEY)

        val used = assertNotNull(stock.useUpWithUndo(id, today, settings))
        assertNull(stock.byId(id))
        assertEquals("8", settings.get(Streak.SAVED_KEY))
        assertEquals(4, used.streak.days)

        stock.undoUseUp(used, settings)
        assertEquals(before, stock.byId(id)) // same id, qty, unit, dates, note, photo and photo choice
        val p = products.byId(before.productId)!!
        assertEquals("Cravendale" to "Semi-skimmed 2L", p.brand to p.variant)
        assertEquals(streakBefore, settings.get(Streak.KEY))
        assertEquals("7", settings.get(Streak.SAVED_KEY))
    }

    @Test fun undoOnAFirstEverUseUpClearsTheStreakAgain() {
        val id = milk()
        val used = stock.useUpWithUndo(id, today, settings)!!
        assertNotNull(settings.get(Streak.KEY))
        stock.undoUseUp(used, settings)
        assertNull(settings.get(Streak.KEY))
        assertNull(settings.get(Streak.SAVED_KEY))
    }

    @Test fun undoUsesTheMovedPhotoWhenTheFileWasShrunkMeanwhile() {
        val id = milk()
        val used = stock.useUpWithUndo(id, today, settings)!!
        stock.undoUseUp(used, settings, photoPath = "/photos/milk-small.jpg")
        assertEquals("/photos/milk-small.jpg", stock.byId(id)!!.userPhotoPath)
    }

    @Test fun usingUpTwiceOrSomethingGoneGivesNothingToUndo() {
        val id = milk()
        assertNotNull(stock.useUpWithUndo(id, today, settings))
        assertNull(stock.useUpWithUndo(id, today, settings)) // double tap: no second streak bump
        assertEquals("1", settings.get(Streak.SAVED_KEY))
    }

    @Test fun undoAfterTheProductWasDeletedFailsWithoutChangingAnything() {
        val id = milk()
        val used = stock.useUpWithUndo(id, today, settings)!!
        products.delete(used.line.productId)
        val saved = settings.get(Streak.SAVED_KEY)
        val r = runCatching { stock.undoUseUp(used, settings) }
        assertTrue(r.isFailure)
        assertNull(stock.byId(id))
        assertEquals(saved, settings.get(Streak.SAVED_KEY)) // rolled back with the line
    }
}
