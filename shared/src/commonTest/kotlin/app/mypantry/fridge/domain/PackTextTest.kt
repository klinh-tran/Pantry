package app.mypantry.fridge.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pack photos read by layout. Every pack here is made up; positions are like ML Kit lines on a 1000×1400 photo. */
class PackTextTest {
    /** A line of [text] whose top-left is at x,y, [w] wide and [h] tall, turned [deg] degrees about its top-left. */
    private fun piece(text: String, x: Float, y: Float, w: Float, h: Float, deg: Double = 0.0): TextPiece {
        val r = deg * PI / 180
        fun at(dx: Float, dy: Float) = Pt((x + dx * cos(r) - dy * sin(r)).toFloat(), (y + dx * sin(r) + dy * cos(r)).toFloat())
        return TextPiece(text, listOf(at(0f, 0f), at(w, 0f), at(w, h), at(0f, h)))
    }

    private fun pack(vararg p: TextPiece, w: Int = 1000, h: Int = 1400) = TextLayout(p.joinToString("\n") { it.text }, p.toList(), w, h)

    /** Turns the whole photo 90° (as if the reader gave a sideways photo's positions). */
    private fun TextPiece.turned() = copy(corners = corners.map { Pt(1400 - it.y, it.x) })

    private val badge = piece("GREAT TASTE 2026", 760f, 60f, 200f, 60f, deg = -25.0)
    private val title = piece("Crunchy Gherkins", 180f, 600f, 640f, 120f)
    private val noise = arrayOf(
        piece("Class I", 80f, 80f, 160f, 50f),
        piece("Produce of Nowhereland", 260f, 1100f, 480f, 40f),
        piece("Pickle Co Ltd, 1 Jar Lane, AB1 2CD", 200f, 1180f, 600f, 30f),
        piece("5012345678900", 380f, 1300f, 260f, 30f),
        piece("£1.25", 820f, 1250f, 120f, 50f),
        piece("Ingredients: gherkins, water, vinegar, salt", 150f, 1230f, 700f, 22f),
        piece("250 g", 420f, 980f, 160f, 70f),
    )

    @Test fun biggestCentralTextIsTheNameNotTheBadge() {
        val s = PackText.suggest(pack(badge, title, *noise))!!
        assertEquals("Crunchy Gherkins", s.name)
        assertEquals("", s.variant) // the size is left out, never in Flavour
        assertEquals(CategoryNames.CUPBOARD, s.categoryName.let { it ?: CategoryNames.CUPBOARD }) // a category is suggested or left to the user
    }

    @Test fun aBigAwardWordAloneIsNeverTheName() {
        // "Great" printed bigger than the real name.
        val s = PackText.suggest(pack(piece("Great", 200f, 200f, 600f, 180f), piece("Taste", 260f, 400f, 480f, 160f), title))!!
        assertEquals("Crunchy Gherkins", s.name)
    }

    @Test fun twoLineNamesJoin() {
        val s = PackText.suggest(pack(piece("Sweet Pickled", 200f, 560f, 600f, 110f), piece("Baby Cucumbers", 190f, 690f, 620f, 110f), *noise))!!
        assertEquals("Sweet Pickled Baby Cucumbers", s.name)
    }

    @Test fun brandLogoGoesToBrandAndTheNextTextIsTheName() {
        val s = PackText.suggest(pack(piece("TESCO", 250f, 300f, 500f, 200f), piece("Crunchy Gherkins", 220f, 620f, 560f, 110f), *noise))!!
        assertEquals("Tesco", s.brand)
        assertEquals("Crunchy gherkins".lowercase(), s.name.lowercase())
    }

    @Test fun englishWinsOnATwoLanguagePack() {
        // Made-up German-style and English lines, same size: the English one is the name; they never join.
        val s = PackText.suggest(pack(piece("Gurken mit Dill und Senf", 150f, 500f, 700f, 110f), piece("Gherkins with Dill", 200f, 640f, 600f, 110f)))!!
        assertEquals("Gherkins with Dill", s.name)
    }

    @Test fun flavourLineUnderTheName() {
        val s = PackText.suggest(pack(piece("Moonbrook Pasta", 200f, 500f, 600f, 130f), piece("Creamy Garlic Flavour", 260f, 660f, 480f, 70f), *noise))!!
        assertEquals("Moonbrook Pasta", s.name)
        assertEquals("Creamy Garlic", s.variant)
    }

    @Test fun tiltedPhotoAndSidewaysPhoto() {
        val tilted = arrayOf(badge, title, *noise).map { it.copy(corners = it.corners.map { p -> Pt(p.x + p.y * 0.14f, p.y - p.x * 0.14f) }) }
        assertEquals("Crunchy Gherkins", PackText.suggest(pack(*tilted.toTypedArray()))!!.name) // about 8°
        val sideways = arrayOf(title, *noise).map { it.turned() }
        assertEquals("Crunchy Gherkins", PackText.suggest(TextLayout("", sideways, 1400, 1000))!!.name)
    }

    @Test fun smallPrintOnlyGivesNoName() {
        // The back of a pack: everything small or filtered.
        assertNull(PackText.suggest(pack(*noise.dropLast(1).toTypedArray())))
        assertNull(PackText.suggest(pack(piece("Xbrtkl Qwzx", 200f, 500f, 600f, 120f), piece("%%# 0O0 ##", 200f, 700f, 400f, 120f))))
    }

    @Test fun shinyPackUnsureLinesAreDropped() {
        val unsure = title.copy(confidence = 0.2f)
        val s = PackText.suggest(pack(unsure, piece("Pickled Onions", 250f, 900f, 500f, 90f)))!!
        assertEquals("Pickled Onions", s.name)
    }

    @Test fun shoutingNamesAreTidied() {
        val s = PackText.suggest(pack(piece("CRUNCHY GHERKINS", 180f, 600f, 640f, 120f)))!!
        assertEquals("Crunchy gherkins", s.name)
    }

    @Test fun noPositionsFallsBackToFlatText() {
        val s = PackText.suggest(TextLayout("Great Taste 2026\ntesco moonbrook creamy garlic flavour pasta\n105 g\nProduce of Nowhereland"))!!
        assertEquals("Moonbrook pasta", s.name)
        assertEquals("Tesco", s.brand)
        assertEquals("Creamy garlic", s.variant)
    }

    @Test fun usableLineFilters() {
        for (bad in listOf("Great Taste 2026", "Class 1", "Produce of Spain", "Made in Nowhereland", "AB1 2CD", "www.example.test",
            "Keep refrigerated", "Energy 250kcal", "5012345678900", "£2.50", "Gluten free", "30% less fat", "Spain", "Xbrtkl")) {
            assertNull(PackText.usableLine(bad), bad)
        }
        assertEquals("Crunchy Gherkins", PackText.usableLine("New Crunchy Gherkins 250 g"))
        assertEquals("Original Recipe Crisps", PackText.usableLine("Original Recipe Crisps")) // "origin" is a whole word only
        assertTrue(PackText.usableLine("Energy Drink") != null)
        assertFalse(PackText.usableLine("Silver Award Winner") != null)
        assertNull(PackText.usableLine("GOLD 2026"))
        assertNull(PackText.usableLine("5 Stars"))
        assertNull(PackText.usableLine("Organic Vegan"))
        assertEquals("Cherry Tomatoes", PackText.usableLine("Class I Cherry Tomatoes"))
    }

    @Test fun claimsInsideATitleStay() {
        // Common UK titles start with a claim: the name keeps it.
        for (t in listOf("Low Fat Greek Style Yogurt", "Gluten Free Penne", "Star Anise", "Fairtrade Bananas", "No Added Sugar Squash")) {
            assertEquals(t, PackText.usableLine(t), t)
            assertEquals(t, PackText.suggest(pack(piece(t, 150f, 600f, 700f, 120f), *noise))!!.name, t)
        }
    }
}
