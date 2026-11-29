package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UseWithinTest {
    private val veg = CategoryNames.FRUIT_VEG
    private val meat = CategoryNames.MEAT_FISH

    @Test fun theTable() {
        val cases = listOf(
            Triple(meat, "Chicken breasts", 2), Triple(meat, "Beef mince 5%", 2), Triple(meat, "Salmon fillets", 2),
            Triple(meat, "King prawns", 2), Triple(CategoryNames.OTHER, "Pork sausages", 2),
            Triple(CategoryNames.READY, "Leftover curry", 2), Triple(CategoryNames.OTHER, "Cooked rice", 2), // leftovers win over "rice keeps"
            Triple(CategoryNames.READY, "Cooked chicken pieces", 2),
            Triple(veg, "Chestnut mushrooms", 3),
            Triple(veg, "Iceberg lettuce", 4), Triple(veg, "Salad leaves", 4), Triple(veg, "Wild rocket", 4),
            Triple(veg, "Baby spinach", 4), Triple(veg, "Curly kale", 4), Triple(veg, "Spring greens", 4),
            Triple(veg, "Strawberries", 3), Triple(veg, "Raspberries", 3), Triple(veg, "Blueberries", 3), Triple(veg, "Peaches", 3),
            Triple(veg, "Broccoli", 7), Triple(veg, "Red peppers", 7), Triple(veg, "Cucumber", 7), Triple(veg, "Savoy cabbage", 7), Triple(veg, "Celery", 7),
            Triple(veg, "Carrots", 14), Triple(veg, "Parsnips", 14), Triple(veg, "Beetroot", 14),
            Triple(CategoryNames.BAKERY, "Wholemeal bread", 4), Triple(CategoryNames.BAKERY, "Sourdough loaf", 4),
        )
        cases.forEach { (cat, name, days) -> assertEquals(days, useWithinDays(cat, name), "$name ($cat)") }
    }

    @Test fun noSuggestionForFoodThatKeeps() {
        listOf("Potatoes", "Baking potatoes", "Red onions", "Apples", "Pink Lady apples", "Free range eggs", "Garlic").forEach {
            assertNull(useWithinDays(veg, it), it)
        }
        assertNull(useWithinDays(CategoryNames.DAIRY, "Large eggs"))
        assertNull(useWithinDays(CategoryNames.CUPBOARD, "Chopped tomatoes")) // tins
        assertNull(useWithinDays(CategoryNames.CUPBOARD, "Tuna chunks")) // a cupboard item is never fresh fish
        assertNull(useWithinDays(CategoryNames.OTHER, "Tinned carrots"))
        assertNull(useWithinDays(CategoryNames.OTHER, "Dried mushrooms"))
        assertNull(useWithinDays(CategoryNames.OTHER, "Basmati rice"))
        assertNull(useWithinDays(CategoryNames.OTHER, "Spaghetti pasta"))
        assertNull(useWithinDays(CategoryNames.CUPBOARD, "Black pepper"))
        assertNull(useWithinDays(CategoryNames.DRINKS, "Strawberry milkshake"))
        assertNull(useWithinDays(CategoryNames.OTHER, "Kitchen roll")) // not food we know
    }

    @Test fun neverForFrozenItems() {
        assertNull(useWithinDays(CategoryNames.FROZEN, "Chicken breasts"))
        assertNull(useWithinDays(CategoryNames.FROZEN, "Garden peas"))
        assertNull(useWithinDays(veg, "Frozen berries"))
        assertNull(useWithinDays(meat, "Salmon fillets", variant = "Frozen"))
        assertNull(useWithinDays(CategoryNames.OTHER, "Mixed berries", variant = "frozen 500g"))
    }

    @Test fun theFlavourCountsToo() {
        assertEquals(4, useWithinDays(CategoryNames.BAKERY, "Hovis", variant = "Seeded bread"))
        assertNull(useWithinDays(veg, "Sweetcorn", variant = "tinned"))
    }

    @Test fun meatAndFishWithoutAKnownWordStill2DaysCheckTheLabel() {
        assertEquals(UseWithin(2, checkLabel = true), useWithin(meat, "Venison haunch"))
        assertEquals(UseWithin(2, checkLabel = true), useWithin(meat, "Something from the butcher"))
        assertEquals(UseWithin(2, checkLabel = true), useWithin(CategoryNames.READY, "Leftovers"))
        assertFalse(useWithin(veg, "Mushrooms")!!.checkLabel)
    }

    @Test fun wordingNeverClaimsSafety() {
        assertEquals("Usually best within 2 days · check the label", useWithin(meat, "Chicken thighs")!!.text())
        assertEquals("Usually best within 14 days", useWithin(veg, "Carrots")!!.text())
        val texts = listOf("Chicken", "Carrots", "Bread", "Leftover pasta bake", "Mushrooms").mapNotNull { useWithin(CategoryNames.OTHER, it)?.text() }
        assertTrue(texts.isNotEmpty())
        texts.forEach { t -> listOf("safe", "fine", "ok to eat", "good until").forEach { assertFalse(it in t.lowercase(), "$t says $it") } }
    }
}
