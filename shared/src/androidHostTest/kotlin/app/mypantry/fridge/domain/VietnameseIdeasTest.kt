package app.mypantry.fridge.domain

import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val lenientJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

/** The Vietnamese dish list, the staples matcher and the ideas built from them. Made-up pantries only. */
class VietnameseIdeasTest {
    private val book: DishBook = DishBooks.parse(File("src/commonMain/composeResources/files/dishes.json").readText())
    private val raw: DishBook = lenientJson
        .decodeFromString(DishBook.serializer(), File("src/commonMain/composeResources/files/dishes.json").readText())
    private val m = StapleMatcher(book.staples)
    private val today = LocalDate(2026, 11, 30)
    private var nextId = 1L

    private fun e(name: String, useBy: LocalDate? = null, brand: String = "", qty: Double = 1.0): PantryEntry {
        val id = nextId++
        return PantryEntry(
            StockItem(id, id, qty, null, today, null, useBy, null, "", false, null, null, 0),
            Product(id, name, brand, "", null, 1, null, null), "Cat", "🥫", 0,
        )
    }

    private fun classic(vararg stock: PantryEntry) = book.classicIdeas(stock.toList(), today)
    private fun ids(list: List<Idea>) = list.map { it.id }

    // --- The data file ---

    @Test fun fileIsValidAndEveryDishHasACheckedSource() {
        assertEquals(emptyList(), DishBooks.problems(raw))
        assertEquals(raw.dishes.size, book.dishes.size) // nothing dropped as invalid
        assertTrue(book.dishes.size in 40..60, "${book.dishes.size} dishes")
        assertEquals(book.dishes.size, book.dishes.map { it.id }.toSet().size)
        for (d in book.dishes) {
            assertTrue(d.source.url.startsWith("https://"), d.id)
            assertTrue(d.source.url.removePrefix("https://").substringBefore('/') in DishBooks.ALLOWED_HOSTS, d.id)
            assertTrue(d.note.length <= DishBooks.MAX_NOTE, d.id)
            assertFalse(d.vi.isNullOrBlank(), d.id)
            // No emoji anywhere in a dish (names, notes).
            for (text in listOfNotNull(d.en, d.vi, d.note)) assertTrue(text.codePoints().noneMatch { it >= 0x2190 && it !in 0x2190..0x21FF || it in 0x1F000..0x1FAFF }, "${d.id}: $text")
        }
        assertEquals(4, book.templates.size)
    }

    @Test fun badEntriesAreLeftOutNotFatal() {
        val bad = raw.copy(dishes = raw.dishes + raw.dishes[0].copy(id = "made-up", required = listOf("unicorn")))
        assertTrue(DishBooks.problems(bad).any { it.startsWith("made-up:") })
        val noSource = raw.dishes[0].copy(id = "made-up-2", source = DishSource("Somewhere", "http://example.com/x"))
        assertTrue(DishBooks.problems(raw.copy(dishes = listOf(noSource))).any { "source" in it })
    }

    // --- Matching typed names ---

    @Test fun fishSauceInAnySpelling() {
        for (name in listOf("Nước mắm", "nuoc mam", "NUOC MAM", "nuocmam", "Fish sauce", "Nước mắm Phú Quốc", "nuoc maam", "Nuoc mắm")) {
            assertEquals(setOf("fish_sauce"), m.match(name), name)
        }
        assertEquals(setOf("fish_sauce"), m.match("Premium", brand = "Red Boat"))
    }

    @Test fun commonSaucesAndStaplesAreToldApart() {
        assertEquals(setOf("chilli_sauce"), m.match("Tương ớt"))
        assertEquals(setOf("chilli_sauce"), m.match("Tuong ot"))
        assertEquals(setOf("hoisin"), m.match("Tương đen"))
        assertEquals(setOf("oyster_sauce"), m.match("Dầu hào"))
        assertEquals(setOf("oyster_sauce"), m.match("Oyster sauce"))
        assertEquals(setOf("shrimp_paste"), m.match("Mắm tôm"))
        assertEquals(setOf("shrimp_paste"), m.match("Mắm ruốc")) // a variant of mắm tôm
        assertEquals(setOf("shrimp_paste_tep"), m.match("Mắm tép"))
        assertEquals(setOf("vinegar"), m.match("Giấm gạo"))
        assertEquals(setOf("stock_powder"), m.match("Bột canh"))
        assertEquals(setOf("stock_powder"), m.match("Hạt nêm"))
        assertEquals(setOf("stock_powder"), m.match("hatnem"))
        assertEquals(setOf("soy_sauce"), m.match("Nước tương"))
        assertEquals(setOf("sa_te"), m.match("Sa tế"))
        assertEquals(setOf("maggi"), m.match("Maggi"))
        assertEquals(setOf("maggi"), m.match("Seasoning", brand = "Maggi"))
        assertEquals(setOf("chilli_sauce"), m.match("Hot sauce", brand = "Chinsu").ifEmpty { m.match("Sauce", brand = "Chinsu") })
    }

    @Test fun brandsNeverMakeAFood() {
        assertEquals(setOf("noodles"), m.match("Maggi noodles"))
        assertEquals(setOf("chicken"), m.match("Chicken thighs", brand = "Maggi"))
    }

    @Test fun lookAlikeWordsNeedTheRightAccent() {
        assertEquals(setOf("beef"), m.match("Thịt bò"))
        assertEquals(setOf("beef"), m.match("thit bo"))
        assertEquals(emptySet(), m.match("Bơ")) // butter or avocado, not beef
        assertEquals(emptySet(), m.match("bo")) // too short to tell without accents
        assertEquals(setOf("tomato"), m.match("Cà chua"))
        assertEquals(setOf("tomato"), m.match("ca chua"))
        assertEquals(setOf("fish"), m.match("Cá basa"))
        assertEquals(setOf("fish"), m.match("ca basa"))
        assertEquals(setOf("fish"), m.match("Cá"))
        assertEquals(setOf("chicken"), m.match("Gà"))
        assertEquals(setOf("carrot"), m.match("Cà rốt"))
    }

    @Test fun aLongerMatchHidesTheShorterOneInsideIt() {
        assertEquals(setOf("fish_sauce"), m.match("Fish sauce")) // not fish
        assertEquals(setOf("shrimp_paste"), m.match("Mắm tôm")) // not prawns
        assertEquals(setOf("instant_noodles"), m.match("Mì tôm")) // not prawns
        assertEquals(setOf("rice_noodles"), m.match("Rice noodles")) // not rice
        assertEquals(setOf("stock_powder"), m.match("Chicken stock cubes")) // not chicken
        assertEquals(setOf("baguette"), m.match("Bánh mì")) // not egg noodles
        assertEquals(setOf("dried_shrimp"), m.match("Tôm khô"))
        assertEquals(setOf("spring_onion"), m.match("Spring onions"))
    }

    @Test fun instantNoodlesAreNoodles() {
        for (name in listOf("Hảo Hảo", "Hao Hao", "Shin Ramyun", "Mi Goreng", "Indomie mi goreng", "Instant noodles", "Pot Noodle", "Mì gói")) {
            assertEquals(setOf("instant_noodles"), m.match(name), name)
        }
        // They make a noodle bowl…
        val bowl = book.improvisedIdeas(listOf(e("Shin Ramyun"), e("Eggs"), e("Soy sauce")), today).single { it.id == "imp:noodle-bowl" }
        assertEquals(listOf("Shin Ramyun", "Eggs"), bowl.have.map { it.itemName })
        // …and the Everyday noodle soup.
        val soup = mealIdeas(listOf(e("Hảo Hảo"), e("Eggs"), e("Pak choi")), today, limit = 100).single { it.recipe.name == "Noodle soup" }
        assertEquals("Hảo Hảo", soup.have.first().itemName)
        assertEquals("Mì tôm", mealIdeas(listOf(e("Mì tôm"), e("Eggs"), e("Pak choi")), today, limit = 100).single { it.recipe.name == "Noodle soup" }.have.first().itemName)
        // Not a pho or a bún dish: those need rice noodles.
        val pho = classic(e("Shin Ramyun"), e("Beef mince")).single { it.id == "vi:pho-bo" } // shows on the beef alone…
        assertEquals(listOf("Beef mince"), pho.have.map { it.itemName })
        assertEquals(listOf("rice noodles"), pho.missing) // …but instant noodles don't count as rice noodles
    }

    @Test fun flavoursOnSnacksAndPotsAreNotIngredients() {
        // Made-up snacks and pots: the flavour words must not fill a dish.
        val stock = listOf(e("Prawn cocktail crisps"), e("Cheese and onion crisps"), e("Beef flavour crisps"), e("Tomato juice"), e("Pot Noodle Chicken & Mushroom"))
        val all = book.classicIdeas(stock, today) + book.improvisedIdeas(stock, today)
        val used = all.flatMap { it.have }.map { it.itemName }.toSet()
        assertEquals(emptySet(), used) // no meat, egg or veg here: nothing to cook
        // With eggs, the pot counts as noodles only.
        val bowl = book.improvisedIdeas(stock + e("Eggs") + e("Soy sauce"), today).single { it.id == "imp:noodle-bowl" }
        assertEquals(listOf("Pot Noodle Chicken & Mushroom", "Eggs"), bowl.have.map { it.itemName })
        assertTrue(book.classicIdeas(listOf(e("Prawn cocktail crisps"), e("Tomatoes")), today).none { it.id == "vi:canh-chua-tom" && it.have.size == 2 })
    }

    // --- Classic dishes ---

    @Test fun dishesFromTypedNames() {
        val ideas = classic(e("Thịt ba chỉ"), e("Trứng gà"), e("Nước mắm"))
        val thitKho = ideas.single { it.id == "vi:thit-kho-trung" }
        assertEquals(listOf("Thịt ba chỉ", "Trứng gà"), thitKho.have.map { it.itemName })
        assertEquals(emptyList(), thitKho.missing)
        assertEquals(listOf("Nước mắm"), thitKho.saucesHave.map { it.itemName })
        assertEquals(IdeaKind.Classic, thitKho.kind)
        assertNotNull(thitKho.source)
        assertEquals("Thịt kho trứng", thitKho.viName)
    }

    @Test fun saucesAloneNeverBringUpADish() {
        assertEquals(emptyList(), classic(e("Nước mắm"), e("Dầu hào"), e("Tương ớt"), e("Maggi")))
        assertEquals(emptyList(), book.improvisedIdeas(listOf(e("Nước mắm"), e("Dầu hào")), today))
    }

    @Test fun missingSaucesDoNotHideADishButAreListed() {
        val d = classic(e("Chicken thighs"), e("Ginger")).single { it.id == "vi:ga-kho-gung" }
        assertEquals(emptyList(), d.missing)
        assertEquals(listOf("fish sauce (nước mắm)"), d.saucesMissing)
    }

    @Test fun atLeastHalfTheMainIngredients() {
        // Bánh xèo needs rice flour, pork or prawns, and bean sprouts: one of three isn't enough.
        assertTrue(classic(e("Bean sprouts")).none { it.id == "vi:banh-xeo" })
        assertTrue(classic(e("Bean sprouts"), e("King prawns")).any { it.id == "vi:banh-xeo" })
    }

    @Test fun fishSauceIsNotFishAndChilliSauceIsNotChilli() {
        assertTrue(classic(e("Fish sauce")).none { it.id == "vi:ca-kho-to" })
        val d = classic(e("Chicken thighs"), e("Lemongrass"), e("Sweet chilli sauce")).single { it.id == "vi:ga-chien-sa-ot" }
        assertTrue(d.have.none { it.itemName == "Sweet chilli sauce" })
    }

    @Test fun oneItemFillsOneNeedPerDishButCanServeSeveralDishes() {
        val stock = arrayOf(e("Eggs"), e("Tomatoes"))
        val ideas = classic(*stock)
        val soup = ideas.single { it.id == "vi:canh-trung-ca-chua" }
        assertEquals(listOf("Tomatoes", "Eggs"), soup.have.map { it.itemName })
        // The same eggs also count towards other dishes.
        assertTrue(ideas.any { it.id == "vi:thit-kho-trung" && it.have.any { h -> h.itemName == "Eggs" } })
        // Two quail-egg needs can't both use one line.
        val ribs = classic(e("Pork ribs"), e("Quail eggs")).single { it.id == "vi:suon-rim-trung-cut" }
        assertEquals(2, ribs.have.size)
    }

    @Test fun usedUpItemsDoNotCount() {
        assertEquals(emptyList(), classic(e("Thịt ba chỉ", qty = 0.0), e("Trứng gà", qty = 0.0)))
        assertEquals(emptyList(), classic())
    }

    // --- Improvised ---

    @Test fun improvisedIdeasAreLabelledAndHaveNoSource() {
        val ideas = book.improvisedIdeas(listOf(e("Chicken breast"), e("Onions"), e("Oyster sauce"), e("Jasmine rice"), e("Eggs")), today)
        assertTrue(ideas.isNotEmpty())
        for (i in ideas) {
            assertEquals(IdeaKind.Improvised, i.kind)
            assertNull(i.source)
            assertNull(i.viName)
            assertTrue(i.title.startsWith("Improvised "), i.title)
            assertFalse("traditional" in i.title.lowercase())
        }
        val stirFry = ideas.single { it.id == "imp:stir-fry" }
        assertEquals(listOf("Chicken breast", "Onions"), stirFry.have.map { it.itemName })
        assertEquals(listOf("Oyster sauce"), stirFry.saucesHave.map { it.itemName })
    }

    @Test fun improvisedNeedsARealSauceNotJustStockPowder() {
        assertTrue(book.improvisedIdeas(listOf(e("Eggs"), e("Rice"), e("Hạt nêm")), today).none { it.id == "imp:egg-rice" })
        assertTrue(book.improvisedIdeas(listOf(e("Eggs"), e("Rice"), e("Mắm tép")), today).any { it.id == "imp:egg-rice" })
    }

    // --- The filter ---

    @Test fun filterChoosesWhatShows() {
        val stock = listOf(e("Thịt ba chỉ"), e("Trứng gà"), e("Nước mắm"), e("Spaghetti"), e("Beef mince"), e("Chopped tomatoes"), e("Onions"), e("Jasmine rice"))
        val all = ideasFor(stock, today, book, IdeaCuisine.All)
        val viet = ideasFor(stock, today, book, IdeaCuisine.Vietnamese)
        val uk = ideasFor(stock, today, book, IdeaCuisine.EverydayUk)
        assertTrue(all.size <= IDEAS_ALL && viet.size <= IDEAS_ONE_CUISINE && uk.size <= IDEAS_ONE_CUISINE)
        assertTrue(uk.all { it.kind == IdeaKind.Everyday })
        assertTrue(viet.none { it.kind == IdeaKind.Everyday })
        assertTrue(viet.any { it.kind == IdeaKind.Classic })
        assertTrue(all.any { it.kind == IdeaKind.Everyday } && all.any { it.kind == IdeaKind.Classic })
        assertTrue(uk.none { it.kind == IdeaKind.Improvised }) // improvised: All and Vietnamese only
        assertTrue(viet.count { it.kind == IdeaKind.Improvised } <= 2)
        // No dish list (couldn't be read): Everyday UK still works, Vietnamese is empty.
        assertEquals(uk.map { it.id }, ideasFor(stock, today, null, IdeaCuisine.EverydayUk).map { it.id })
        assertEquals(emptyList(), ideasFor(stock, today, null, IdeaCuisine.Vietnamese))
    }

    @Test fun dueSoonFirst() {
        val soon = LocalDate(2026, 12, 1)
        val ideas = ideasFor(listOf(e("Thịt ba chỉ"), e("Trứng gà"), e("Cá basa", useBy = soon)), today, book, IdeaCuisine.Vietnamese)
        assertTrue(ideas.first().have.any { it.itemName == "Cá basa" && it.dueSoon }, ids(ideas).toString())
    }

    @Test fun everydayIdeasKeepTheirOldOrderAndContent() {
        val stock = listOf(e("Eggs"), e("Cheddar"), e("Mushrooms"), e("Spaghetti"), e("Beef mince"), e("Chopped tomatoes"), e("Onions"))
        val old = mealIdeas(stock, today, limit = 5).map { it.recipe.name }
        assertEquals(old, ideasFor(stock, today, book, IdeaCuisine.EverydayUk).take(old.size).map { it.title })
        assertTrue(ideasFor(stock, today, book, IdeaCuisine.EverydayUk).all { it.source == null && it.viName == null })
    }

    @Test fun cuisineChoiceIsStoredAsText() {
        for (c in IdeaCuisine.entries) assertEquals(c, IdeaCuisine.fromStored(c.stored))
        assertEquals(IdeaCuisine.All, IdeaCuisine.fromStored(null))
        assertEquals(IdeaCuisine.All, IdeaCuisine.fromStored("klingon"))
        assertEquals("Everyday UK", IdeaCuisine.EverydayUk.label)
    }

    @Test fun vietnameseSaucesFileUnderSauces() {
        for (name in listOf("Nước mắm", "nuoc mam", "Tương ớt", "Tương đen", "Dầu hào", "Mắm tôm", "Mắm tép", "Sa tế", "Nước tương", "Fish sauce", "Oyster sauce")) {
            assertEquals(CategoryNames.SAUCES, suggestCategory(name), name)
        }
        assertEquals(CategoryNames.CUPBOARD, suggestCategory("Hạt nêm"))
        assertEquals(CategoryNames.CUPBOARD, suggestCategory("Bột canh"))
    }
}
