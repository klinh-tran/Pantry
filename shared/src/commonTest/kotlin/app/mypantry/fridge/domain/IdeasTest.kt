package app.mypantry.fridge.domain

import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IdeasTest {
    private val today = LocalDate(2026, 11, 27)
    private var nextId = 1L
    private fun e(name: String, qty: Double = 1.0, useBy: LocalDate? = null, variant: String = ""): PantryEntry {
        val id = nextId++
        return PantryEntry(
            StockItem(id, id, qty, null, today, null, useBy, null, "", false, null, null, 0),
            Product(id, name, "", variant, null, 1, null, null), "Cat", "🥫", 0,
        )
    }

    /** Names of what filled each need of the built-in [recipe] from [stock] (empty if no idea). */
    private fun filled(recipe: String, vararg stock: PantryEntry): List<String> =
        mealIdeas(stock.toList(), today, BuiltInRecipes, limit = 100).firstOrNull { it.recipe.name == recipe }?.have?.map { it.itemName } ?: emptyList()

    @Test fun onlySameKindOfFoodFillsAnIngredient() {
        val mince = e("Beef mince"); val pasta = e("Spaghetti")
        assertTrue("Tomato ketchup" !in filled("Spaghetti bolognese", mince, pasta, e("Tomato ketchup")))
        assertTrue("Chopped tomatoes" in filled("Spaghetti bolognese", mince, pasta, e("Chopped tomatoes")))
        assertTrue("Tinned tomatoes" in filled("Spaghetti bolognese", mince, pasta, e("Tinned tomatoes")))
        val noodles = e("Egg noodles")
        assertTrue("Chicken breast" in filled("Chicken stir-fry", noodles, e("Chicken breast")))
        assertTrue("Chicken stock" !in filled("Chicken stir-fry", noodles, e("Chicken stock"), e("Peppers")))
        assertTrue("Salmon fillets" in filled("Fish, rice and greens", e("Salmon fillets"), e("Rice")))
        assertTrue("Coconut milk" !in filled("Porridge with fruit", e("Oats"), e("Coconut milk")))
        assertTrue("Strawberry yoghurt" !in filled("Porridge with fruit", e("Oats"), e("Milk"), e("Strawberry yoghurt")))
        assertTrue("Rice cakes" !in filled("Egg fried rice", e("Eggs"), e("Rice cakes")))
        assertTrue("Frozen peas" in filled("Egg fried rice", e("Eggs"), e("Rice"), e("Frozen peas")))
    }

    @Test fun variantDoesNotChangeWhatTheFoodIs() {
        val n = e("Noodles", variant = "Chicken")
        val stirFry = filled("Chicken stir-fry", n, e("Peppers"))
        assertEquals(listOf("Noodles", "Peppers"), stirFry) // noodles, not chicken
        assertTrue("Crisps" !in filled("Cheese toastie", e("Bread"), e("Crisps", variant = "Cheese & onion")))
    }

    private val recipes = listOf(
        Recipe("Omelette", "🍳", listOf(Ingredient("eggs", listOf("egg")), Ingredient("cheese", listOf("cheese", "cheddar")))),
        Recipe("Beans on toast", "🍞", listOf(Ingredient("baked beans", listOf("baked bean")), Ingredient("bread", listOf("bread")))),
        Recipe("Peach melba", "🍑", listOf(Ingredient("peaches", listOf("peach")), Ingredient("ice cream", listOf("ice cream")))),
    )

    @Test fun noStockNoIdeas() {
        assertTrue(mealIdeas(emptyList(), today, recipes).isEmpty())
        assertTrue(mealIdeas(listOf(e("Washing up liquid")), today, recipes).isEmpty())
    }

    @Test fun haveAndMissingAreListed() {
        val idea = mealIdeas(listOf(e("Free range eggs")), today, recipes).single()
        assertEquals("Omelette", idea.recipe.name)
        assertEquals(listOf("Free range eggs"), idea.have.map { it.itemName })
        assertEquals(listOf("cheese"), idea.missing)
    }

    @Test fun dueSoonRanksFirst() {
        val stock = listOf(
            e("Eggs"), e("Cheddar"), // complete omelette, nothing due
            e("Baked beans"), e("Bread", useBy = LocalDate(2026, 11, 28)), // bread due tomorrow
        )
        val ideas = mealIdeas(stock, today, recipes)
        assertEquals(listOf("Beans on toast", "Omelette"), ideas.map { it.recipe.name })
        assertEquals(1, ideas.first().soonCount)
    }

    @Test fun pastDueCountsAsSoon() {
        val idea = mealIdeas(listOf(e("Eggs", useBy = LocalDate(2026, 11, 20))), today, recipes).single()
        assertTrue(idea.have.single().dueSoon)
    }

    @Test fun fewerMissingRanksHigher() {
        val ideas = mealIdeas(listOf(e("Eggs"), e("Cheese"), e("Bread")), today, recipes)
        assertEquals(listOf("Omelette", "Beans on toast"), ideas.map { it.recipe.name })
    }

    @Test fun wholeWordsAndUsedUpItemsIgnored() {
        assertTrue(mealIdeas(listOf(e("Peas")), today, recipes).isEmpty()) // pea is not peach
        assertTrue(mealIdeas(listOf(e("Eggs", qty = 0.0)), today, recipes).isEmpty())
    }

    @Test fun oneStockLineFillsOneNeedOnly() {
        val r = listOf(Recipe("Egg and egg", "🥚", listOf(Ingredient("egg", listOf("egg")), Ingredient("more egg", listOf("egg")))))
        val idea = mealIdeas(listOf(e("Eggs")), today, r).single()
        assertEquals(1, idea.have.size)
        assertEquals(listOf("more egg"), idea.missing)
    }

    @Test fun builtInListGivesIdeasForCommonStock() {
        val ideas = mealIdeas(listOf(e("Spaghetti"), e("Beef mince"), e("Chopped tomatoes"), e("Onions")), today)
        assertEquals("Spaghetti bolognese", ideas.first().recipe.name)
        assertTrue(ideas.first().missing.isEmpty())
        assertTrue(ideas.size <= 5)
    }
}
