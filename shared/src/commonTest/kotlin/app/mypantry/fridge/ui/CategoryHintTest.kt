package app.mypantry.fridge.ui

import androidx.compose.runtime.saveable.SaverScope
import app.mypantry.fridge.db.Category
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.PhotoSuggestion
import kotlin.test.Test
import kotlin.test.assertEquals

/** When the name alone suggests no category, the label's other words decide it, not Other. */
class CategoryHintTest {
    private val categories = listOf(
        Category(1, CategoryNames.DAIRY, "🥛", 3), Category(7, CategoryNames.CUPBOARD, "🥫", 7),
        Category(8, CategoryNames.SNACKS, "🍪", 8), Category(10, CategoryNames.OTHER, "🛒", 10),
    )

    @Test fun photoLabelWordsBeatOther() {
        // e.g. the label said "instant noodles" but the suggested name is just the product line.
        val f = ItemForm().withPhotoSuggestion(PhotoSuggestion(name = "Shin Ramyun", categoryName = CategoryNames.CUPBOARD))
            .withSuggestedCategory(categories)
        assertEquals(7L, f.categoryId)
        assertEquals(CategoryNames.CUPBOARD, f.suggestedCategoryName())
    }

    @Test fun theNameStillWinsWhenItSaysSomething() {
        val f = ItemForm(name = "Butter", categoryHint = CategoryNames.CUPBOARD).withSuggestedCategory(categories)
        assertEquals(1L, f.categoryId)
    }

    @Test fun renamingKeepsTheHintAsFallback() {
        val f = ItemForm(name = "Mi goreng", categoryHint = CategoryNames.CUPBOARD).withSuggestedCategory(categories)
        assertEquals(7L, f.categoryId)
        assertEquals(1L, f.copy(name = "Greek yoghurt").withSuggestedCategory(categories).categoryId)
        assertEquals(7L, f.copy(name = "Goreng").withSuggestedCategory(categories).categoryId)
    }

    @Test fun nothingAnywhereIsOther() =
        assertEquals(10L, ItemForm(name = "Thing").withSuggestedCategory(categories).categoryId)

    @Test fun aManualPickIsNeverChanged() {
        val f = ItemForm(name = "Mi goreng", categoryId = 8, categoryHint = CategoryNames.CUPBOARD)
        assertEquals(8L, f.withSuggestedCategory(categories).categoryId)
    }

    @Test fun hintSurvivesRotation() {
        val f = ItemForm(name = "x", categoryHint = CategoryNames.SNACKS)
        assertEquals(f, ItemFormSaver.restore(with(ItemFormSaver) { SaverScope { true }.save(f) }!!))
    }
}
