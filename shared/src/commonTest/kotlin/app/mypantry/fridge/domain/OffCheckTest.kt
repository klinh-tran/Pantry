package app.mypantry.fridge.domain

import app.mypantry.fridge.data.lookup.LookupResult
import app.mypantry.fridge.data.lookup.OpenFoodFacts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The "check the name" note on scanned lines. Made-up names and records only. */
class OffCheckTest {
    private fun note(name: String, lang: String, vararg countries: String, english: Boolean = false) =
        OffCheck.note(name, OffFacts(lang, countries.toList(), english))

    @Test fun englishOrUkRecordsHaveNoNote() {
        assertNull(note("Crunchy gherkins", "en", "en:france"))
        assertNull(note("Crunchy gherkins", "de", "en:germany", english = true)) // came from product_name_en
        assertNull(note("Gurken mit Dill", "de", "en:germany", "en:united-kingdom"))
    }

    @Test fun italianAndSpanishShopNamesListedForTheUkAreFine() {
        assertNull(note("Pasta di Semola", "it", "en:italy", "en:united-kingdom"))
        assertNull(note("Pasta di Semola", "en", "en:united-kingdom"))
        assertNull(note("Pollo con Arroz", "es", "en:spain", "en:united-kingdom"))
        assertNull(note("Salsa de Tomate con Ajo", "es", "en:united-kingdom"))
        assertNull(note("Tortellini al Formaggio e Spinaci", "it", "en:united-kingdom", "en:italy"))
    }

    @Test fun otherLanguagesGetNeutralWording() {
        assertEquals("Listed in Vietnamese. Check the name.", note("Bánh tráng mè", "vi", "en:vietnam"))
        assertEquals("Listed in Korean. Check the name.", note("Ramyeon", "ko", "en:south-korea"))
        assertEquals("Listed in Chinese. Check the name.", note("Mian", "zh", "en:china"))
        assertEquals("Listed in Thai. Check the name.", note("Nam pla", "th", "en:thailand"))
        assertEquals("Listed in Japanese. Check the name.", note("Senbei", "ja", "en:japan"))
        assertEquals("Listed in another language. Check the name.", note("Something", "xx", "en:nowhere"))
        // A European language without its small words, or with no countries at all: still neutral.
        assertEquals("Listed in German. Check the name.", note("Snackgurken", "de", "en:germany"))
        assertEquals("Listed in German. Check the name.", note("Gurken mit Dill", "de"))
    }

    @Test fun strongWordingOnlyWhenLanguageCountryAndWordsAllLookWrong() {
        val strong = note("Gurken mit Dill", "de", "en:germany")!!
        assertEquals("Check this: Open Food Facts lists this in German, for Germany. Name or photo may be wrong.", strong)
        assertTrue(note("Haricots verts avec beurre", "fr", "en:france", "en:belgium")!!.endsWith("Name or photo may be wrong."))
        // English record but two foreign small words, sold elsewhere: neutral. One is an English dish name.
        assertEquals("The name may not be English. Check the name.", note("Gurken mit Dill und Senf", "en", "en:germany"))
        assertNull(note("Chilli con carne", "en", "en:united-states"))
        assertNull(note("Potatoes au gratin", "en", "en:united-states"))
        // Vietnamese with no UK listing is never the strong note.
        assertEquals("Listed in Vietnamese. Check the name.", note("Bún và mì", "vi", "en:vietnam"))
    }

    @Test fun accentsAloneNeverFlag() {
        assertNull(note("Crème fraîche", "en", "en:france"))
        assertNull(note("Phở noodles", "en", "en:vietnam"))
    }

    @Test fun parserPrefersEnglishAndKeepsFacts() {
        val body = """{"status":1,"product":{"product_name":"Gurken mit Dill","product_name_en":"Gherkins with dill","lang":"de","countries_tags":["en:germany"]}}"""
        val en = assertIs<LookupResult.Found>(OpenFoodFacts.parse("12345670", 200, body)).product
        assertEquals("Gherkins with dill", en.name)
        assertNull(en.note)
        val noEnglish = """{"status":1,"product":{"product_name":"Gurken mit Dill","lang":"de","countries_tags":["en:germany"]}}"""
        val de = assertIs<LookupResult.Found>(OpenFoodFacts.parse("12345670", 200, noEnglish)).product
        assertEquals("Gurken mit Dill", de.name)
        assertTrue(de.note!!.startsWith("Check this:"))
        val ukListed = """{"status":1,"product":{"product_name":"Pasta di Semola","lang":"it","countries_tags":["en:italy","en:united-kingdom"]}}"""
        assertNull(assertIs<LookupResult.Found>(OpenFoodFacts.parse("12345670", 200, ukListed)).product.note)
        // A record that says it's English but isn't, sold only in Germany (made-up): neutral note via the parser.
        val enLabelled = """{"status":1,"product":{"product_name":"Gurken mit Dill und Senf","lang":"en","countries_tags":["en:germany"]}}"""
        assertEquals("The name may not be English. Check the name.", assertIs<LookupResult.Found>(OpenFoodFacts.parse("12345670", 200, enLabelled)).product.note)
        // An English description wins over a German main name.
        val generic = """{"status":1,"product":{"product_name":"Gurken mit Dill","generic_name_en":"Gherkins in vinegar","lang":"de","countries_tags":["en:germany"]}}"""
        val g = assertIs<LookupResult.Found>(OpenFoodFacts.parse("12345670", 200, generic)).product
        assertEquals("Gherkins in vinegar", g.name)
        assertNull(g.note)
        // Odd values never break parsing.
        val odd = """{"status":1,"product":{"product_name":"Oat bar","lang":7,"countries_tags":"en:uk"}}"""
        assertNull(assertIs<LookupResult.Found>(OpenFoodFacts.parse("12345670", 200, odd)).product.note)
    }

    @Test fun factsRoundTripThroughTheCacheHint() {
        val facts = OffFacts("de", listOf("en:germany", "en:austria"), englishName = false)
        val stored = OffCheck.withFacts("pickles", facts)
        assertEquals("pickles" to facts, OffCheck.splitFacts(stored))
        assertEquals("pickles" to null, OffCheck.splitFacts("pickles")) // cached before facts were kept
        assertEquals("" to facts, OffCheck.splitFacts(OffCheck.withFacts("", facts)))
        // Odd tags are left out, never stored.
        assertEquals(listOf("en:germany"), OffCheck.splitFacts(OffCheck.withFacts("x", OffFacts("de", listOf("en:germany", "bad tag #off"), false))).second!!.countries)
    }
}
