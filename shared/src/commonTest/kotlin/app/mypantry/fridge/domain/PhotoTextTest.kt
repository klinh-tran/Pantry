package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoTextTest {
    @Test fun theSamyangSample() {
        val s = suggestFromPhotoText("samyang tangle creamy bulgogi flavour pasta pasta with creamy bulgogi flavour sauce 105 g halal")!!
        assertEquals("Samyang", s.brand)
        assertEquals("Tangle pasta", s.name)
        assertEquals("Creamy bulgogi", s.variant)
        assertEquals(CategoryNames.CUPBOARD, s.categoryName)
    }

    @Test fun lineBreaksAndCapitalsDontMatter() {
        val s = suggestFromPhotoText("SAMYANG\nTANGLE\nCreamy Bulgogi Flavour\nPASTA\n105g")!!
        assertEquals(PhotoSuggestion("Tangle pasta", "Samyang", "Creamy bulgogi", CategoryNames.CUPBOARD), s)
    }

    @Test fun aFoodFlavourIsNotTakenForTheProductLine() {
        val s = suggestFromPhotoText("Nissin Cup Noodles Chicken Flavour 64g")!!
        assertEquals("Nissin", s.brand)
        assertEquals("Noodles", s.name)
        assertEquals("Chicken", s.variant) // sizes are left out
    }

    @Test fun brandsWithApostrophesAndSymbols() {
        assertEquals("Hellmann's", suggestFromPhotoText("HELLMANNS Real Mayonnaise 400ml")!!.brand)
        assertEquals("M&S", suggestFromPhotoText("M & S Collection lasagne 400 g")!!.brand)
        assertEquals("Lee Kum Kee", suggestFromPhotoText("Lee Kum Kee premium oyster sauce 510g")!!.brand)
        assertEquals("Nestle", suggestFromPhotoText("Nestlé KitKat chocolate 4 x 41.5 g")!!.brand)
    }

    @Test fun unknownBrandIsLeftEmpty() {
        val s = suggestFromPhotoText("Golden Lotus jasmine rice 1kg")!!
        assertEquals("", s.brand)
        assertEquals("Rice", s.name)
        assertEquals("", s.variant) // sizes are left out
    }

    @Test fun packSizesNeverGoInFlavour() {
        assertEquals("Mild", suggestFromPhotoText("tesco mild flavour cheese 2x250g")!!.variant)
        assertEquals("", suggestFromPhotoText("Coca-Cola 1,5 litres")?.variant.orEmpty())
    }

    @Test fun brandWordsInsideOtherWordsDontCount() {
        // "Asda" must be a whole word; "pasta" contains "asta", "Mamamia" isn't "Mama".
        assertEquals("", suggestFromPhotoText("Mamamia pasta 500g")!!.brand)
    }

    @Test fun nothingUsefulGivesNull() {
        assertNull(suggestFromPhotoText(""))
        assertNull(suggestFromPhotoText("   \n  "))
        assertNull(suggestFromPhotoText("best before see lid"))
    }

    @Test fun suggestionsAlwaysFitTheFieldLimits() {
        val s = suggestFromPhotoText("heinz " + "spicy ".repeat(200) + "flavour beans 415g")!!
        assertTrue(s.name.length <= FieldLimits.TEXT && s.variant.length <= FieldLimits.TEXT)
    }
}
