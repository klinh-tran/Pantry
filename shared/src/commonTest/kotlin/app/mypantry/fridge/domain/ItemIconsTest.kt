package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The food line icon for an item without a photo. */
class ItemIconsTest {
    private fun check(icon: ItemIcon?, vararg names: String) = names.forEach { assertEquals(icon, itemIconFor(it), it) }

    @Test fun everyIconHasFoodsThatShowIt() {
        check(ItemIcon.Apple, "Apples", "Conference pears")
        check(ItemIcon.Lemon, "Lemons", "Limes", "Easy peeler satsumas", "Oranges")
        check(ItemIcon.Cherry, "Strawberries", "Blueberries", "Red grapes", "Cherries")
        check(ItemIcon.Carrot, "Carrots", "Parsnips", "Mixed root veg")
        check(ItemIcon.Mushroom, "Chestnut mushrooms")
        check(ItemIcon.Pepper, "Red peppers", "Chillies")
        check(ItemIcon.Leaf, "Baby spinach", "Kale", "Iceberg lettuce", "Fresh herbs", "Green beans")
        check(ItemIcon.Salad, "Salad bag", "Mixed veg", "Cucumber", "Frozen peas")
        check(ItemIcon.Meat, "Chicken breasts", "Beef mince", "Smoked bacon", "Pork sausages", "Lamb chops")
        check(ItemIcon.Fish, "Salmon fillets", "Cod", "Tuna", "King prawns", "Fish fingers", "Tuna in sunflower oil")
        check(ItemIcon.Milk, "Semi-skimmed milk", "Double cream", "Greek yoghurt")
        check(ItemIcon.Egg, "Free range eggs")
        check(ItemIcon.Cheese, "Mature cheddar", "Salted butter", "Cream cheese")
        check(ItemIcon.Bread, "Wholemeal bread", "Bread rolls", "Tortilla wraps", "Bagels")
        check(ItemIcon.Cake, "Chocolate cake", "Blueberry muffins", "Croissants", "Carrot cake")
        check(ItemIcon.Cookie, "Digestive biscuits", "Cookies", "Cream crackers")
        check(ItemIcon.Pizza, "Margherita pizza", "Ready meal", "Lasagne")
        check(ItemIcon.IceCream, "Vanilla ice cream", "Ice lollies")
        check(ItemIcon.Snowflake, "Frozen", "Frozen mixed fruit mix")
        check(ItemIcon.Soup, "Tomato soup", "Baked beans", "Chopped tomatoes", "Tinned mixed")
        check(ItemIcon.Bowl, "Basmati rice", "Penne pasta", "Egg noodles", "Pot Noodle")
        check(ItemIcon.Wheat, "Plain flour", "Porridge oats", "Breakfast cereal")
        check(ItemIcon.Bottle, "Olive oil", "Soy sauce", "Tomato ketchup", "Balsamic vinegar", "Fish sauce")
        check(ItemIcon.Coffee, "Instant coffee", "Tea bags")
        check(ItemIcon.Cup, "Orange juice", "Apple juice", "Blackcurrant squash")
        check(ItemIcon.Glass, "Sparkling water", "Cola", "Lemonade", "Ginger beer", "Dr Pepper")
        check(ItemIcon.Beer, "Lager", "Apple cider", "Beer")
        check(ItemIcon.Candy, "Sweets", "Milk chocolate", "Jelly beans")
        check(ItemIcon.Banana, "Bananas")
        check(ItemIcon.Tomato, "Cherry tomatoes", "Vine tomatoes")
        check(ItemIcon.Onion, "Red onions", "Spring onions", "Garlic")
        check(ItemIcon.Potato, "Baking potatoes", "Sweet potato", "Oven chips")
        check(ItemIcon.Broccoli, "Broccoli", "Cauliflower")
        check(ItemIcon.Avocado, "Ripe avocados")
        assertEquals(ItemIcon.entries.toSet(), ItemIcon.entries.filter { icon ->
            // every icon is reached by at least one name above
            listOf("Apples", "Lemons", "Cherries", "Carrots", "Mushrooms", "Peppers", "Kale", "Cucumber", "Chicken", "Cod", "Milk",
                "Eggs", "Cheddar", "Bread", "Cake", "Cookies", "Pizza", "Ice cream", "Frozen", "Soup", "Rice", "Flour", "Ketchup",
                "Coffee", "Juice", "Water", "Beer", "Sweets", "Bananas", "Tomatoes", "Onions", "Potatoes", "Broccoli", "Avocado",
            ).any { itemIconFor(it) == icon }
        }.toSet())
    }

    @Test fun pluralsAndCapitalsDontMatter() {
        check(ItemIcon.Tomato, "TOMATO", "tomatoes", "Tomatoes")
        check(ItemIcon.Cherry, "BERRIES", "berry")
        check(ItemIcon.Meat, "SAUSAGES", "sausage")
        check(ItemIcon.Pepper, "CHILLIES", "chilli")
    }

    @Test fun receiptShorthandIsRead() {
        check(ItemIcon.Meat, "CHKN BRST", "SAUSG", "BF MNCE")
        check(ItemIcon.Cheese, "TS MAT CHED")
        check(ItemIcon.Tomato, "TOM")
        check(ItemIcon.Potato, "POT", "POTS")
        check(ItemIcon.Banana, "BNNA")
        check(ItemIcon.Milk, "GRK YOG")
        check(ItemIcon.Mushroom, "MSHRM")
    }

    @Test fun lookAlikeWordsAreNotThatFood() {
        assertNull(itemIconFor("Black pepper")) // a spice, not a vegetable
        assertNull(itemIconFor("Ground white pepper"))
        assertNull(itemIconFor("Peanut butter")) // not butter
        assertNull(itemIconFor("Butternut squash")) // not butter, not a drink
        assertNull(itemIconFor("Cheese and onion crisps")) // a snack: its category icon
        check(ItemIcon.IceCream, "Ice cream") // not cream
        check(ItemIcon.Pizza, "Chicken pizza") // the dish wins over its topping
        check(ItemIcon.Soup, "Chicken soup")
        check(ItemIcon.Cup, "Orange juice")
        assertNull(itemIconFor("Pineapple")) // whole words only: "pineapple" is not "apple"
        check(ItemIcon.Apple, "Peaches")
    }

    @Test fun emptyAndUnknownNamesFallBackToTheCategoryIcon() {
        assertNull(itemIconFor(""))
        assertNull(itemIconFor("   "))
        assertNull(itemIconFor("Kimchi"))
        assertNull(itemIconFor("신라면"))
        assertEquals(NoPhotoPicture.Category(CategoryIcon.Carrot), noPhotoPicture(false, "Kimchi", CategoryNames.FRUIT_VEG))
        assertEquals(NoPhotoPicture.Category(CategoryIcon.Boxes), noPhotoPicture(false, "", CategoryNames.CUPBOARD))
        assertEquals(NoPhotoPicture.Food(ItemIcon.Mushroom), noPhotoPicture(false, "Mushrooms", CategoryNames.FRUIT_VEG))
        assertNull(noPhotoPicture(true, "Mushrooms", CategoryNames.FRUIT_VEG)) // a real photo always wins
        assertNull(noPhotoPicture(false, "Kimchi", "Baby food")) // a category the user added keeps its emoji
        assertNull(noPhotoPicture(false, null, null))
    }
}
