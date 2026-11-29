package app.mypantry.fridge.domain

import app.mypantry.fridge.data.db.SeedCategories
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class CategoryIconsTest {
    @Test fun everyBuiltInCategoryHasItsOwnIcon() {
        assertEquals(
            listOf(
                CategoryIcon.Carrot, CategoryIcon.Meat, CategoryIcon.Milk, CategoryIcon.Bread, CategoryIcon.Salad,
                CategoryIcon.Snowflake, CategoryIcon.Boxes, CategoryIcon.Cookie, CategoryIcon.Cup, CategoryIcon.Dots,
            ),
            SeedCategories.map { categoryIconFor(it.name) },
        )
        assertEquals(10, SeedCategories.mapNotNull { categoryIconFor(it.name) }.toSet().size) // no two alike
    }

    @Test fun anItemWithoutAPictureShowsItsCategorysIconElseItsEmoji() {
        assertEquals(CategoryIcon.Milk, noPhotoIcon(hasPicture = false, CategoryNames.DAIRY))
        assertEquals(CategoryIcon.Snowflake, noPhotoIcon(hasPicture = false, CategoryNames.FROZEN))
        assertNull(noPhotoIcon(hasPicture = true, CategoryNames.DAIRY)) // the photo or product image wins
        assertNull(noPhotoIcon(hasPicture = false, "Baby food")) // a category the user added: its emoji
        assertNull(noPhotoIcon(hasPicture = false, null))
    }

    @Test fun cupboardAndOtherDiffer() {
        assertNotEquals(categoryIconFor(CategoryNames.CUPBOARD), categoryIconFor(CategoryNames.OTHER))
    }

    @Test fun foundByNameNotByTheStoredEmoji() {
        assertEquals(CategoryIcon.Cup, categoryIconFor("  drinks ")) // spacing and case don't matter
        assertEquals(CategoryIcon.Snowflake, categoryIconFor(CategoryNames.FROZEN)) // a drawn snowflake, not the stored 🧊
        // A category the user added (or a renamed one) has no icon: it keeps showing its stored emoji.
        assertNull(categoryIconFor("Baby food"))
        assertNull(categoryIconFor("🥦"))
        assertNull(categoryIconFor(""))
    }
}
