package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SaucesMatcherTest {
    private fun assertCategory(expected: String?, vararg names: String) =
        names.forEach { assertEquals(expected, suggestCategory(it), it) }

    @Test fun sauceWordsSuggestSauces() = assertCategory(
        CategoryNames.SAUCES,
        "Tomato ketchup", "Ketchup", "Mayonnaise", "Light mayo", "Brown sauce", "Soy sauce", "Pasta sauce", "Curry sauce",
        "Hot sauce", "Sriracha", "BBQ sauce", "Barbecue sauce", "Salad dressing", "Salad cream", "Wholegrain mustard",
        "English mustard", "Gravy", "Gravy granules", "Green pesto", "Sweet chilli sauce", "Chilli sauce", "Mint sauce",
        "Tartare sauce", "Worcestershire sauce", "Hoisin sauce", "Garlic aioli", "Onion relish", "SAUCES",
    )

    @Test fun lookalikesDont() {
        assertNull(suggestCategory("Sauce pan"))
        assertNull(suggestCategory("Saucepan"))
        assertNull(suggestCategory("Gravy boat"))
        assertCategory(CategoryNames.FRUIT_VEG, "Mustard cress", "Cress")
        assertCategory(CategoryNames.SNACKS, "Chocolate sauce flavoured crisps", "Ketchup crisps", "BBQ sauce flavour crisps")
        assertCategory(CategoryNames.READY, "Pesto pasta salad")
    }

    @Test fun whatsAfterInOrWithIsWhatItsIn() {
        assertCategory(CategoryNames.CUPBOARD, "Baked beans in tomato sauce", "Spaghetti in tomato sauce")
        assertCategory(CategoryNames.MEAT_FISH, "Cod in parsley sauce", "Meatballs in gravy", "Chicken with BBQ sauce")
        assertCategory(CategoryNames.DAIRY, "Cheddar with caramelised onion")
        // Nothing before "in"/"with": the words after still count.
        assertCategory(CategoryNames.SAUCES, "In a jar: pasta sauce")
    }

    @Test fun otherCupboardThingsStayInCupboard() =
        assertCategory(CategoryNames.CUPBOARD, "Passata", "Tomato puree", "Stock cubes", "Strawberry jam", "Olive oil", "Honey")

    @Test fun offCategoryTagsPointToSauces() {
        assertEquals(CategoryNames.SAUCES, suggestCategory("condiments sauces ketchup"))
        assertEquals(CategoryNames.SAUCES, suggestCategory("groceries condiments"))
    }

    @Test fun noUseWithinForSauces() {
        listOf("Tomato ketchup", "Fresh pesto", "Mayonnaise", "Gravy granules", "Sweet chilli sauce").forEach {
            assertNull(useWithin(CategoryNames.SAUCES, it), it)
        }
        assertNull(useWithin(CategoryNames.SAUCES, "Chillies")) // a fresh word in a sauce's name still gets nothing
    }
}
