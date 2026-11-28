package app.mypantry.fridge.ui

import androidx.compose.runtime.saveable.SaverScope
import app.mypantry.fridge.domain.PhotoSuggestion
import app.mypantry.fridge.domain.suggestFromPhotoText
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoFillTest {
    private val sample = suggestFromPhotoText("samyang tangle creamy bulgogi flavour pasta pasta with creamy bulgogi flavour sauce 105 g halal")!!

    @Test fun emptyFormGetsEverySuggestionMarked() {
        val f = ItemForm(photoPath = "/photos/a.jpg", barcode = "8801073142336").withPhotoSuggestion(sample)
        assertEquals("Tangle pasta", f.name)
        assertEquals("Samyang", f.brand)
        assertEquals("Creamy bulgogi · 105 g", f.variant)
        assertEquals(setOf(SUGGESTED_NAME, SUGGESTED_BRAND, SUGGESTED_VARIANT), f.suggested)
        assertEquals("8801073142336", f.barcode) // a scanned barcode stays with the line
        assertEquals("/photos/a.jpg", f.photoPath)
    }

    @Test fun whatTheUserTypedIsNeverOverwritten() {
        val f = ItemForm(name = "Bulgogi pasta", brand = "").withPhotoSuggestion(sample)
        assertEquals("Bulgogi pasta", f.name)
        assertEquals("Samyang", f.brand)
        assertEquals(setOf(SUGGESTED_BRAND, SUGGESTED_VARIANT), f.suggested)
    }

    @Test fun anEmptySuggestionChangesNothing() =
        assertEquals(ItemForm(name = "Milk"), ItemForm(name = "Milk").withPhotoSuggestion(PhotoSuggestion()))

    @Test fun suggestedMarksSurviveRotation() {
        val f = ItemForm(name = "x").withPhotoSuggestion(sample)
        val saved = with(ItemFormSaver) { SaverScope { true }.save(f) }!!
        assertEquals(f, ItemFormSaver.restore(saved))
    }

    @Test fun labels() {
        assertEquals("Brand · Suggested", suggestedLabel("Brand", true))
        assertEquals("Brand", suggestedLabel("Brand", false))
    }
}
