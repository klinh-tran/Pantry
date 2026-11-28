package app.mypantry.fridge.domain

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/** Whatever OCR hands over (nothing, a novel, binary-looking junk), the parsers return quickly and never throw. */
class ParserRobustnessTest {
    private val samples: List<String> by lazy {
        val rnd = Random(7)
        val junk = (0 until 20_000).map { (rnd.nextInt(32, 0x2FFF)).toChar() }.joinToString("")
        val lines = (0 until 3_000).joinToString("\n") { i -> "INDOMIE MI GRNG ${i % 7} x £0.${i % 90 + 10}" }
        listOf(
            "", " ", "\n\n\n", "£", "x", "2 x", "Qty", "@@@@", "-£-£-£", "1.2.3.4.5", "\u0000\u0001￿", "🍕🍕🍕 £1.00",
            "a".repeat(100_000), "TOTAL ".repeat(5_000), "9".repeat(50_000), junk, lines,
            "x2\nx2\nx2", "Qty 99999 milk", "999 x milk £1.00", "milk 0 x", "ZZ x bread £1.00",
        )
    }

    @Test fun receiptParserNeverThrowsAndStaysFast() {
        samples.forEach { text ->
            val start = TimeSource.Monotonic.markNow()
            val items = ReceiptText.read(text)
            val merged = ReceiptText.merge(listOf(items, items))
            merged.forEach { ReceiptText.guess(it); ReceiptText.key(it.raw) }
            val ms = start.elapsedNow().inWholeMilliseconds
            // Catches blow-ups (backtracking, quadratic loops), not speed: generous so a busy machine never fails it.
            assertTrue(ms < 60_000, "took $ms ms on a ${text.length}-char sample")
            assertTrue(merged.all { it.qty in 1.0..9_999.0 && it.raw.isNotBlank() })
        }
    }

    @Test fun photoParserNeverThrowsAndFitsTheFields() {
        samples.forEach { text ->
            val s = suggestFromPhotoText(text) ?: return@forEach
            assertTrue(s.name.length <= FieldLimits.TEXT && s.brand.length <= FieldLimits.TEXT && s.variant.length <= FieldLimits.TEXT)
        }
    }
}
