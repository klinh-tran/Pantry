package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RoomsTest {
    private fun home(name: String, category: String? = suggestCategory(name)) = suggestedHome(category, name)

    @Test fun requiredCases() {
        assertEquals(Zone.Cupboard, home("tinned tomatoes", CategoryNames.CUPBOARD))
        assertEquals(Zone.Cupboard, home("tinned tomatoes", CategoryNames.FRUIT_VEG)) // packaging beats produce
        assertEquals(Zone.Cupboard, home("canned peas", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Freezer, home("frozen peas", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Fridge, home("fresh orange juice", CategoryNames.DRINKS))
        assertEquals(Zone.Cupboard, home("orange squash", CategoryNames.DRINKS))
        assertEquals(Zone.Fridge, home("eggs", CategoryNames.DAIRY))
        assertEquals(Zone.Counter, home("bananas", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.UnderCounter, home("potato", CategoryNames.FRUIT_VEG))
    }

    @Test fun freezerWordsComeFirst() {
        assertEquals(Zone.Freezer, home("Frozen tinned fruit", CategoryNames.CUPBOARD))
        assertEquals(Zone.Freezer, home("Vanilla ice cream", CategoryNames.DAIRY))
        assertEquals(Zone.Freezer, home("Strawberry ice lollies", CategoryNames.SNACKS))
    }

    @Test fun packagingBeforeProduce() {
        assertEquals(Zone.Cupboard, home("Jar of onions", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Cupboard, home("Dried apple rings", CategoryNames.SNACKS))
        assertEquals(Zone.Cupboard, home("Canned potatoes", CategoryNames.FRUIT_VEG))
    }

    @Test fun packagingInTheVariantCounts() {
        assertEquals(Zone.Cupboard, suggestedHome(CategoryNames.CUPBOARD, "Chopped tomatoes", "Tinned 400g"))
        assertEquals(Zone.Freezer, suggestedHome(CategoryNames.FRUIT_VEG, "Peas", "Frozen 900g"))
        assertEquals(Zone.Counter, suggestedHome(CategoryNames.FRUIT_VEG, "Chopped tomatoes")) // produce category: the word decides
    }

    @Test fun foodWordsOnlyAsTheHeadNoun() {
        assertEquals(Zone.UnderCounter, home("Red onions", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.UnderCounter, home("Sweet potatoes", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Counter, home("Wholemeal bread", CategoryNames.BAKERY))
        assertEquals(Zone.Counter, home("Garlic bread", CategoryNames.BAKERY)) // not under-counter for "garlic"
        assertEquals(Zone.Counter, home("Granny Smith apples", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Cupboard, home("Basmati rice", CategoryNames.CUPBOARD))
        assertEquals(Zone.Cupboard, home("Instant noodles", CategoryNames.CUPBOARD))
        assertEquals(Zone.Cupboard, home("Apple juice", CategoryNames.DRINKS)) // not counter for "apple"
        assertEquals(Zone.Fridge, home("Potato salad", CategoryNames.READY))
        assertEquals(Zone.Fridge, home("Rice pudding", CategoryNames.DAIRY))
    }

    @Test fun anExplicitCategoryDecidesOverFoodWords() {
        assertEquals(Zone.Cupboard, home("Chopped tomatoes", CategoryNames.CUPBOARD))
        assertEquals(Zone.Counter, home("Tomatoes", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Counter, home("Bananas", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Counter, home("Sourdough bread", CategoryNames.BAKERY))
        assertEquals(Zone.Counter, home("Bananas", CategoryNames.OTHER))
        assertEquals(Zone.Counter, home("Bananas", "My shelf")) // unknown category
        assertEquals(Zone.Counter, home("Bananas", null))
        assertEquals(Zone.Freezer, home("Bananas", CategoryNames.FROZEN))
        assertEquals(Zone.Fridge, home("Mashed potato", CategoryNames.READY))
        assertEquals(Zone.Fridge, home("Garlic bread", CategoryNames.DAIRY))
        assertEquals(Zone.Fridge, home("Onion", CategoryNames.MEAT_FISH))
        assertEquals(Zone.Cupboard, home("Banana", CategoryNames.SNACKS))
        assertEquals(Zone.Cupboard, home("Apple", CategoryNames.DRINKS))
        assertEquals(Zone.Freezer, home("Frozen bananas", CategoryNames.CUPBOARD)) // (a) still first
        assertEquals(Zone.Cupboard, home("Tinned potatoes", CategoryNames.FRUIT_VEG)) // (b) still second
    }

    @Test fun drinks() {
        assertEquals(Zone.Cupboard, home("Cola", CategoryNames.DRINKS))
        assertEquals(Zone.Fridge, home("Mango smoothie", CategoryNames.DRINKS))
        assertEquals(Zone.Fridge, home("Chilled lemonade", CategoryNames.DRINKS))
        assertEquals(Zone.Cupboard, home("Sparkling water", CategoryNames.DRINKS))
    }

    @Test fun byCategory() {
        assertEquals(Zone.Fridge, home("Chicken thighs", CategoryNames.MEAT_FISH))
        assertEquals(Zone.Fridge, home("Cheddar", CategoryNames.DAIRY))
        assertEquals(Zone.Fridge, home("Caesar salad", CategoryNames.READY))
        assertEquals(Zone.Fridge, home("Broccoli", CategoryNames.FRUIT_VEG))
        assertEquals(Zone.Freezer, home("Fish fingers", CategoryNames.FROZEN))
        assertEquals(Zone.Counter, home("Crumpets", CategoryNames.BAKERY))
        assertEquals(Zone.Cupboard, home("Crisps", CategoryNames.SNACKS))
        assertEquals(Zone.Cupboard, home("Baked beans", CategoryNames.CUPBOARD))
    }

    @Test fun unknownCategoryOrOtherUsesTheNameElseCupboard() {
        assertEquals(Zone.Fridge, home("Greek yoghurt", CategoryNames.OTHER))
        assertEquals(Zone.Fridge, home("Greek yoghurt", "My shelf"))
        assertEquals(Zone.Fridge, home("Greek yoghurt", null))
        assertEquals(Zone.Cupboard, home("Washing-up liquid", CategoryNames.OTHER))
        assertEquals(Zone.Cupboard, home("Mystery item", null))
    }

    @Test fun hostileNamesNeverCrash() {
        listOf("", "   ", "🍌🍌🍌", "\u0000‮", "x".repeat(10_000), "ice", "cream", "TIN", "Ćàñnèd pëas", "신라면").forEach {
            suggestedHome(null, it)
            suggestedHome("", it)
        }
        assertEquals(Zone.Cupboard, home("TIN of soup", null))
        assertEquals(Zone.Cupboard, home("Cànnèd pëas", null)) // accents folded
    }

    @Test fun storedValues() {
        Zone.entries.forEach { assertEquals(it, Zone.fromStored(it.stored)) }
        assertEquals(setOf("cupboard", "fridge", "freezer", "counter", "under-counter", "bag"), Zone.entries.map { it.stored }.toSet())
        listOf(null, "", "Fridge", "attic", "bag ", "under counter").forEach { assertNull(Zone.fromStored(it)) }
        assertEquals(0, clampShelfOrder(-1))
        assertEquals(MAX_SHELF_ORDER, clampShelfOrder(Long.MAX_VALUE))
    }

    @Test fun homeForPrefersTheRememberedChoice() {
        assertEquals(Zone.Counter, homeFor("counter", CategoryNames.DAIRY, "Butter"))
        assertEquals(Zone.Fridge, homeFor(null, CategoryNames.DAIRY, "Butter"))
        assertEquals(Zone.Fridge, homeFor("bag", CategoryNames.DAIRY, "Butter")) // the bag is never a home
        assertEquals(Zone.Fridge, homeFor("garage", CategoryNames.DAIRY, "Butter"))
    }
}
