package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.ReceiptText
import app.mypantry.fridge.domain.SaveResult
import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.RECEIPT_CHECK
import app.mypantry.fridge.ui.RECEIPT_LEARNED
import app.mypantry.fridge.ui.RECEIPT_PLAIN
import app.mypantry.fridge.ui.aliasToLearn
import app.mypantry.fridge.ui.idForName
import app.mypantry.fridge.ui.photoQuery
import app.mypantry.fridge.ui.receiptForms
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Receipt → review lines → confirm, and learning from corrections (ReceiptAlias). */
class ReceiptAliasTest {
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
            .also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 27)

    private val receipt = "TS SEMI SKIM MLK 2L £1.45\nSNK BR MLTPK £2.50\nBANANAS LOOSE x5 £0.75\nTOTAL £4.70"

    private fun read(text: String = receipt) =
        receiptForms(ReceiptText.merge(listOf(ReceiptText.read(text))), { key -> products.productForAlias(key)?.let(products::byId) }, categories.all())

    @Test fun realReceiptLinesGivePhotoSearches() {
        // What is actually searched for, straight from receipt text (store codes become the brand).
        val forms = read("TS SEMI SKIM MLK 2L £1.45\nPEPSI MAX 2L £2.15\nCADBURY DAIRY MILK 110G £1.85\nBANANAS LOOSE x5 £0.75\nTOTAL £6.20")
        val keys = forms.map { it.photoQuery()?.key }
        assertEquals("tesco semi skimmed milk", keys[0])
        assertEquals("pepsi max", keys[1])
        assertEquals("cadbury dairy milk", keys[2])
        assertNull(keys[3]) // loose bananas: no brand, no search
    }

    private fun confirm(lines: List<ItemForm>) = stock.tryAddAll(
        lines.map { NewStock(it.name, it.categoryId!!, it.brand, it.variant, it.qty, aliasRaw = it.aliasToLearn()) }, today, products,
    )

    @Test fun aCorrectedLineIsMatchedNextTime() {
        val first = read()
        assertEquals(listOf("Semi skimmed milk", "Snack br multipack", "Bananas"), first.map { it.name })
        assertEquals(listOf(RECEIPT_PLAIN, RECEIPT_CHECK, RECEIPT_PLAIN), first.map { it.receiptNote })
        assertEquals(5.0, first[2].qty)

        // The user fixes the uncertain line, and leaves the others as suggested.
        val snacks = categories.all().idForName(CategoryNames.SNACKS)
        val fixed = first.toMutableList().also {
            it[1] = it[1].copy(name = "Cereal bars", brand = "Nature Valley", variant = "Oats & honey", categoryId = snacks)
        }
        assertNull(fixed[0].aliasToLearn()) // unchanged, not flagged: nothing to learn
        assertIs<SaveResult.Saved>(confirm(fixed))
        assertEquals(1, db.receiptAliasQueries.selectAll().executeAsList().size)

        // Same receipt again, even with OCR look-alikes: the corrected line comes back as the user's product.
        val again = read(receipt.replace("SNK BR MLTPK", "SNK BR MLTPK".replace("L", "l")))
        assertEquals(RECEIPT_LEARNED, again[1].receiptNote)
        assertEquals(listOf("Cereal bars", "Nature Valley", "Oats & honey", snacks), again[1].let { listOf(it.name, it.brand, it.variant, it.categoryId) })
        assertEquals(RECEIPT_PLAIN, again[0].receiptNote) // still a suggestion
    }

    @Test fun aCheckLineConfirmedUnchangedIsNotLearnedAndStaysFlagged() {
        assertIs<SaveResult.Saved>(confirm(read()))
        assertEquals(0, db.receiptAliasQueries.selectAll().executeAsList().size)
        assertEquals(RECEIPT_CHECK, read()[1].receiptNote)
    }

    @Test fun aLaterCorrectionReplacesTheEarlierOne() {
        val first = read()
        confirm(first.toMutableList().also { it[1] = it[1].copy(name = "Granola bars") })
        val second = read()
        assertEquals("Granola bars", second[1].name)
        confirm(second.toMutableList().also { it[1] = it[1].copy(name = "Flapjacks") })
        assertEquals("Flapjacks", read()[1].name)
        assertEquals(1, db.receiptAliasQueries.selectAll().executeAsList().size)
    }

    @Test fun nothingIsSavedBeforeConfirm() {
        read()
        read()
        assertEquals(0, stock.all().size)
        assertEquals(0, db.receiptAliasQueries.selectAll().executeAsList().size)
    }
}
