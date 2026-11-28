package app.mypantry.fridge.domain

import app.mypantry.fridge.domain.CategoryNames.BAKERY
import app.mypantry.fridge.domain.CategoryNames.CUPBOARD
import app.mypantry.fridge.domain.CategoryNames.DAIRY
import app.mypantry.fridge.domain.CategoryNames.DRINKS
import app.mypantry.fridge.domain.CategoryNames.FROZEN
import app.mypantry.fridge.domain.CategoryNames.FRUIT_VEG
import app.mypantry.fridge.domain.CategoryNames.MEAT_FISH
import app.mypantry.fridge.domain.CategoryNames.READY
import app.mypantry.fridge.domain.CategoryNames.SNACKS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategoryGuessTest {
    private fun check(expected: String?, vararg names: String) =
        names.forEach { assertEquals(expected, suggestCategory(it), "for \"$it\"") }

    @Test fun basics() {
        check(DAIRY, "Milk", "Semi-skimmed milk 2L", "Eggs", "Cheddar", "Greek yoghurt", "Strawberry yogurt")
        check(FRUIT_VEG, "Apple", "Bananas", "Tomatoes", "Potatoes", "Blueberries", "Courgette", "Aubergines", "Red chillies")
        check(CUPBOARD, "Instant noodles", "Chicken noodles", "Basmati rice", "Penne pasta", "Baked beans")
        check(MEAT_FISH, "Beef mince", "Gammon steak", "Pork sausages", "Salmon fillets")
        check(BAKERY, "Crumpets", "Wholemeal bread", "Hot cross buns")
        check(SNACKS, "Salt & vinegar crisps", "Digestive biscuits", "Graham crackers")
        check(DRINKS, "Orange squash", "Apple juice", "Tea bags")
        check(READY, "Coleslaw", "Houmous", "Chicken tikka ready meal")
    }

    @Test fun phrasesBeatSingleWords() {
        check(FROZEN, "Vanilla ice cream", "Fish fingers")
        check(SNACKS, "Milk chocolate")
        check(CUPBOARD, "Coconut milk", "Peanut butter", "Chicken stock", "Chopped tomatoes")
        check(FRUIT_VEG, "Green beans", "Sweet potato", "Butternut squash", "Spring onions")
    }

    @Test fun headNounWins() {
        check(SNACKS, "Peanut butter cookies")
        check(DRINKS, "Apple juice")
        check(DAIRY, "Strawberry yoghurt")
    }

    @Test fun modifiersWin() {
        check(FROZEN, "Frozen peas", "Frozen chicken breast")
        check(CUPBOARD, "Tinned tomatoes", "Canned sweetcorn")
    }

    @Test fun wholeWordsOnly() {
        check(FRUIT_VEG, "Peaches", "Peas")
        check(MEAT_FISH, "Steak") // not "tea"
        assertNull(suggestCategory("Kitchen foil")) // not "oil"
        assertNull(suggestCategory("Price tag")) // not "rice"
        assertNull(suggestCategory("Washing up liquid"))
        assertNull(suggestCategory(""))
        assertNull(suggestCategory("   "))
    }

    @Test fun pluralsAndAccents() {
        check(DAIRY, "Crème fraîche")
        check(FRUIT_VEG, "Cherries", "Radishes")
        check(SNACKS, "Cookies")
    }

    @Test fun suggestionsAreSeedCategories() {
        val seeds = setOf(FRUIT_VEG, MEAT_FISH, DAIRY, BAKERY, READY, FROZEN, CUPBOARD, SNACKS, DRINKS)
        listOf("milk", "apple", "rice", "crisps", "ice cream", "cola", "bagel", "salad", "ham").forEach {
            assertTrue(suggestCategory(it) in seeds, it)
        }
    }
}
