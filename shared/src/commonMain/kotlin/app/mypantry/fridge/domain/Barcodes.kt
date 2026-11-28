package app.mypantry.fridge.domain

/** Grocery barcodes (EAN-8, UPC-E, UPC-A, EAN-13, GTIN-14). */
object Barcodes {
    /**
     * Digits only, with spaces and dashes removed. Returns null for anything that isn't a product
     * barcode (QR codes, URLs, wrong length or a bad check digit), so it's never looked up.
     */
    fun normalise(raw: String): String? {
        val code = raw.trim().filterNot { it == ' ' || it == '-' }
        if (code.isEmpty() || !code.all { it in '0'..'9' }) return null
        return when (code.length) {
            8 -> code // EAN-8 or UPC-E (UPC-E's check digit comes from the expanded code, so not checked)
            12, 13, 14 -> code.takeIf { checkDigitOk(it) }
            else -> null
        }
    }

    /** GS1 check digit: weights 3,1,3,1… from the right, excluding the check digit. */
    private fun checkDigitOk(code: String): Boolean {
        val body = code.dropLast(1)
        val sum = body.reversed().withIndex().sumOf { (i, c) -> (c - '0') * if (i % 2 == 0) 3 else 1 }
        return (10 - sum % 10) % 10 == code.last() - '0'
    }
}
