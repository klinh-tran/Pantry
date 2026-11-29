package app.mypantry.fridge.ui

import app.mypantry.fridge.db.Category
import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.EAT_SOON_DAYS
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.UseByEdit
import app.mypantry.fridge.domain.eatSoon
import app.mypantry.fridge.domain.eatSoonCount
import app.mypantry.fridge.domain.eatSoonEntries
import app.mypantry.fridge.domain.text
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Usually best within": which use-by wins, and how a saved suggestion feeds the one eat-soon rule. */
class UseWithinFormTest {
    private val cats = listOf(
        Category(1, CategoryNames.FRUIT_VEG, "🥦", 0), Category(2, CategoryNames.MEAT_FISH, "🥩", 1),
        Category(6, CategoryNames.FROZEN, "🧊", 5), Category(10, CategoryNames.OTHER, "🛒", 9),
    )
    private val today = LocalDate(2026, 11, 29)
    private fun new(name: String, cat: Long = 1) = ItemForm(name = name, categoryId = cat)

    @Test fun anEmptyUseByGetsTheSuggestionMarkedSuggested() {
        val f = new("Mushrooms").withSuggestedUseBy(cats)
        assertEquals(3L, f.useByDays)
        assertTrue(SUGGESTED_USE_BY in f.suggested)
    }

    @Test fun anEnteredUseByAlwaysWins() {
        val typed = new("Mushrooms").copy(useByDays = 6).withSuggestedUseBy(cats)
        assertEquals(6L, typed.useByDays)
        assertFalse(SUGGESTED_USE_BY in typed.suggested)
        // Changing the suggested value makes it the user's: never replaced again, even when the name changes.
        val changed = new("Mushrooms").withSuggestedUseBy(cats).let { it.withChosenUseBy(it.useBy.later(today)) }
        assertEquals(4L, changed.useByDays)
        assertEquals(4L, changed.copy(name = "Carrots").withSuggestedUseBy(cats).useByDays)
        // Clearing it is a choice too: it stays empty.
        val cleared = new("Mushrooms").withSuggestedUseBy(cats).withChosenUseBy(UseByEdit(null, null))
        assertNull(cleared.withSuggestedUseBy(cats).useByDays)
    }

    @Test fun theSuggestionFollowsTheNameWhileItIsStillTheSuggestion() {
        val f = new("Mushrooms").withSuggestedUseBy(cats)
        assertEquals(14L, f.copy(name = "Carrots").withSuggestedUseBy(cats).useByDays)
        val none = f.copy(name = "Potatoes").withSuggestedUseBy(cats)
        assertNull(none.useByDays) // no suggestion any more: the suggested days go too
        assertFalse(SUGGESTED_USE_BY in none.suggested)
        assertNull(f.copy(categoryId = 6).withSuggestedUseBy(cats).useByDays) // moved to Frozen
    }

    @Test fun anItemYouAlreadyHaveIsNeverChangedSilently() {
        val existing = ItemForm(stockId = 5, name = "Mushrooms", categoryId = 1, addedOn = today)
        assertEquals(existing, existing.withSuggestedUseBy(cats))
        val used = existing.withUseThis(cats) // only when "Use this" is tapped
        assertEquals(3L, used.useByDays)
        assertTrue(USE_BY_CHOSEN in used.suggested)
    }

    @Test fun frozenAndUnknownItemsGetNothing() {
        assertNull(new("Chicken breasts", cat = 6).withSuggestedUseBy(cats).useByDays)
        assertNull(new("Kitchen roll", cat = 10).withSuggestedUseBy(cats).useByDays)
    }

    @Test fun meatSaysCheckTheLabel() {
        assertEquals("Usually best within 2 days · check the label", new("Pork chops", cat = 2).useWithinSuggestion(cats)!!.text())
    }

    @Test fun theMarksSurviveSavingTheForm() {
        val f = new("Mushrooms").withSuggestedUseBy(cats)
        assertEquals(f, ItemFormSaver.restore(with(ItemFormSaver) { androidx.compose.runtime.saveable.SaverScope { true }.save(f) }!!))
    }

    // ---------- One eat-soon rule ----------

    private var nextId = 1L
    private fun entry(name: String, addedOn: LocalDate, useByDays: Long?, qty: Double = 1.0): PantryEntry {
        val id = nextId++
        return PantryEntry(
            StockItem(id, id, qty, null, addedOn, useByDays, null, null, "", false, null, null, 0),
            Product(id, name, "", "", null, 1, null, null), CategoryNames.FRUIT_VEG, "🥦", 0,
        )
    }

    @Test fun aSavedSuggestionGoesThroughTheSameEatSoonRule() {
        assertEquals(3, EAT_SOON_DAYS)
        val days = { name: String -> new(name).withSuggestedUseBy(cats).useByDays }
        val mushrooms = entry("Mushrooms", today, days("Mushrooms")) // 3 days: eat soon
        val carrots = entry("Carrots", today, days("Carrots")) // 14 days: not yet
        val oldCarrots = entry("Carrots", today.plus(-12, DateTimeUnit.DAY), days("Carrots")) // 2 days left
        val potatoes = entry("Potatoes", today, days("Potatoes")) // no use-by: never
        val gone = entry("Mushrooms", today, days("Mushrooms"), qty = 0.0) // none left
        val pantry = listOf(mushrooms, carrots, oldCarrots, potatoes, gone)
        assertEquals(listOf(true, false, true, false, false), pantry.map { it.eatSoon(today) })
        assertEquals(listOf(oldCarrots, mushrooms), pantry.eatSoonEntries(today)) // the tab: filtered, soonest first
        assertEquals(pantry.eatSoonEntries(today).size, pantry.eatSoonCount(today)) // the mascot's count
    }
}
