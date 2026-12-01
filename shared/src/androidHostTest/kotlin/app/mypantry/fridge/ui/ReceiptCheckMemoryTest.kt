package app.mypantry.fridge.ui

import androidx.compose.runtime.saveable.SaverScope
import app.mypantry.fridge.domain.ReceiptItem
import app.mypantry.fridge.domain.ReceiptPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The receipt's line prices and total (for Review's banner) live in memory only: never in an
 * ItemForm (so never in saved screen state, stock items, the database, backups or saved
 * corrections), and gone when Review is left.
 */
class ReceiptCheckMemoryTest {
    private val page = ReceiptPage(
        listOf(ReceiptItem("Fresh Cut Florrin", qty = 4.0, amount = 1.44), ReceiptItem("Quibberroots", qty = 2.0, amount = 1.58)),
        total = 3.02, count = 6,
    )

    @Test fun reviewLinesCarryNoPrice() {
        val names = ItemForm::class.java.declaredFields.map { it.name.lowercase() }
        assertTrue(names.none { "price" in it || "amount" in it || "total" in it }, names.toString())
    }

    @Test fun savedScreenStateHasNoPrice() {
        val forms = receiptForms(page.items, { null }, emptyList())
        val saved = forms.map { with(ItemFormSaver) { SaverScope { true }.save(it) } }
        val numbers = saved.flatMap { it.orEmpty() }.filterIsInstance<Number>().map { it.toDouble() }
        assertTrue(numbers.none { it == 0.36 || it == 0.79 || it == 1.44 || it == 1.58 || it == 3.02 }, numbers.toString())
        val strings = saved.flatMap { it.orEmpty() }.filterIsInstance<String>()
        assertTrue(strings.none { "0.36" in it || "0.79" in it || "3.02" in it }, strings.toString())
    }

    @Test fun storedTablesHaveNoPrice() {
        for (table in listOf(app.mypantry.fridge.db.StockItem::class, app.mypantry.fridge.db.Product::class, app.mypantry.fridge.db.ReceiptAlias::class)) {
            val fields = table.java.declaredFields.map { it.name.lowercase() }
            assertTrue(fields.none { "price" in it || "amount" in it || "total" in it }, "${table.simpleName}: $fields")
        }
    }

    @Test fun goneWhenReviewIsLeft() {
        val keeper = ReceiptCheckKeeper()
        keeper.set(receiptCheckOf(page))
        assertNotNull(keeper.check.value)
        assertEquals(0.36, keeper.check.value!!.unitPrices.values.first(), 1e-9)
        keeper.forget() // Back, Confirm, closing the Add flow, a new reading, Clear all
        assertNull(keeper.check.value)
    }
}
