package app.mypantry.fridge.ui

import app.mypantry.fridge.db.Category
import app.mypantry.fridge.db.Product
import app.mypantry.fridge.domain.ReceiptItem
import app.mypantry.fridge.domain.ReceiptText

/** ItemForm.receiptNote values. */
const val RECEIPT_PLAIN = 0
/** "Not sure about this one. Please check." */
const val RECEIPT_CHECK = 1
/** "Matched from your earlier corrections." */
const val RECEIPT_LEARNED = 2

/** What the line looked like when suggested, so a correction can be noticed at Confirm. */
fun ItemForm.receiptFingerprint(): String = listOf(name.trim(), brand.trim(), variant.trim(), categoryId?.toString().orEmpty()).joinToString("|")

/**
 * The ReceiptAlias key to remember for this line, or null. Learned only when the user corrected
 * the suggestion (name, brand, flavour or category), so the same receipt text matches next time.
 * A "Check this" line confirmed unchanged isn't learned: it stays flagged.
 */
fun ItemForm.aliasToLearn(): String? {
    val raw = receiptRaw ?: return null
    return if (receiptFingerprint() != receiptGuess) ReceiptText.key(raw) else null
}

/**
 * Review lines for receipt items: your earlier correction (ReceiptAlias → product) first,
 * otherwise the local suggestion. Nothing is saved here.
 */
fun receiptForms(items: List<ReceiptItem>, productForAlias: (String) -> Product?, categories: List<Category>): List<ItemForm> =
    items.mapIndexed { index, item ->
        val known = productForAlias(ReceiptText.key(item.raw))
        val form = if (known != null) {
            ItemForm(
                name = known.name, brand = known.brand, variant = known.variant, categoryId = known.categoryId,
                imageUrl = known.officialImageUrl, barcode = known.barcode, qty = item.qty,
                receiptRaw = item.raw, receiptNote = RECEIPT_LEARNED,
            )
        } else {
            val g = if (index < ReceiptText.MAX_GUESSED_LINES) ReceiptText.guess(item) else ReceiptText.unguessed(item)
            ItemForm(
                name = g.name, brand = g.brand, variant = g.variant, qty = item.qty,
                categoryId = categories.idForName(g.categoryName) ?: categories.otherId(),
                // Follows the name as it's edited; the line's other words (brand, flavour) stay as the fallback.
                categoryGuessed = true, categoryHint = g.categoryName,
                receiptRaw = item.raw, receiptNote = if (g.uncertain) RECEIPT_CHECK else RECEIPT_PLAIN,
            )
        }
        form.copy(receiptGuess = form.receiptFingerprint())
    }
