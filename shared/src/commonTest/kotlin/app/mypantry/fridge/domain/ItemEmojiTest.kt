package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Room mode's colour emoji for recognised foods (the same matching rules as the line icons). */
class ItemEmojiTest {
    private fun check(emoji: String?, vararg names: String) = names.forEach { assertEquals(emoji, itemEmojiFor(it), it) }

    @Test fun differentFoodsLookDifferent() {
        val seen = listOf("Mushrooms", "Cucumber", "Tomatoes", "Steak", "Salmon", "Bananas").map { itemEmojiFor(it) }
        assertEquals(listOf("🍄", "🥒", "🍅", "🥩", "🐟", "🍌"), seen)
        assertEquals(seen.size, seen.toSet().size)
    }

    @Test fun meatsAndFishAreTellable() {
        check("🥩", "Sirloin steak", "Beef mince 5% fat", "BF MNCE", "Steak pie", "Meatballs")
        check("🍗", "Chicken thighs", "CHKN BRST", "Chicken pie", "Turkey crown")
        check("🥓", "Smoked back bacon")
        check("🌭", "Pork sausages", "Cumberland sausg") // a sausage, not pork
        check("🍖", "Pork chops", "Lamb shanks", "Wafer thin ham")
        check("🍔", "Beef burgers")
        check("🐟", "Salmon fillets", "Cod", "Fish fingers", "Tuna chunks in spring water", "Fish pie")
        check("🦐", "King prawns")
    }

    @Test fun theItemMatchersFixesApplyHereToo() {
        check("🥗", "Salad pots")
        check("🍎", "Fruit pots")
        assertNull(itemEmojiFor("Hummus pot"))
        check("🥔", "Baby pots", "POT")
        check("🥛", "Oat milk", "Rice milk", "Coconut milk", "Chocolate milk")
        check("🍫", "Milk chocolate")
        check("🥣", "Corn flakes", "Porridge oats")
        check("🥧", "Mince pies", "Apple pie")
        assertNull(itemEmojiFor("Black pepper"))
        assertNull(itemEmojiFor("Peanut butter"))
        check("🍨", "Vanilla ice cream")
        check("🍦", "Ice cream cones")
        check("🧀", "Cream cheese", "TS MAT CHED")
        check("🧈", "Salted butter")
    }

    @Test fun aSampleAcrossEveryAisle() {
        check("🍐", "Conference pears")
        check("🍊", "Easy peeler clementines")
        check("🍋", "Lemons")
        check("🍓", "Strawberries 400g")
        check("🍇", "Red grapes")
        check("🫐", "Blueberries")
        check("🥕", "Carrots 1kg")
        check("🫑", "Mixed peppers")
        check("🌶️", "Red chillies")
        check("🥬", "Baby spinach")
        check("🌿", "Fresh basil")
        check("🌽", "Sweetcorn")
        check("🥚", "Free range eggs")
        check("🥯", "Bagels")
        check("🧁", "Blueberry muffins")
        check("🍩", "Jam doughnuts")
        check("🍪", "Chocolate digestives")
        check("🍕", "Margherita pizza")
        check("🍲", "Cottage pie", "Tomato soup")
        check("🫘", "Baked beans")
        check("🥫", "Chopped tomatoes")
        check("🍝", "Penne pasta")
        check("🍜", "Egg noodles")
        check("🍚", "Basmati rice")
        check("🌾", "Plain flour")
        check("🫒", "Olive oil")
        check("🍅", "Tomato ketchup") // sauces have their own emoji
        check("🍯", "Strawberry jam")
        check("☕", "Instant coffee")
        check("🍵", "Teabags")
        check("🧃", "Orange juice")
        check("🥤", "Diet cola")
        check("💧", "Sparkling water")
        check("🥥", "Coconut water")
        check("🍺", "Lager")
        check("🍬", "Jelly babies")
        check("🧅", "Red onions")
        check("🧄", "Garlic")
        check("🍟", "Oven chips")
        check("🍠", "Sweet potatoes")
        check("🥦", "Broccoli")
        check("🥑", "Avocados")
        check("🧊", "Frozen")
        assertTrue(itemEmojiPhraseCount in 60..130, "$itemEmojiPhraseCount")
    }

    @Test fun unknownAndEmptyNamesHaveNoFoodEmoji() {
        assertNull(itemEmojiFor(""))
        assertNull(itemEmojiFor("Kimchi"))
        assertNull(itemEmojiFor("Salted crisps"))
    }
}
