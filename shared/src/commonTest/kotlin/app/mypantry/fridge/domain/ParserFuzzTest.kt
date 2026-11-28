package app.mypantry.fridge.domain

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * Security fuzz: random and adversarial strings through the receipt parser and the photo-label
 * parser. 500 by default (a spread over every shape); all 10,000 with `-PfullFuzz`. No exception, no runaway regex (ReDoS), every result fits the field limits.
 */
class ParserFuzzTest {
    private val rnd = Random(20261127)

    private val pieces = listOf(
        "£", "£1.00", "-£0.50", "2 x ", " x2", "3 @ ", "Qty ", "@", "x", "X", "×", "*", ".", ",", ":", "/", "\\", "-", "--",
        "TOTAL", "VISA", "CLUBCARD", "TS ", "JS ", "MLK", "NDL", "CHKN", "NlSSlN", "Z x", "0", "9", "99", "100",
        "4x415g", "2.27L", "500G", "1kg", "6PK", "&", "'", "\"", "%", "0%", "12/11/2026", "18:42", "SW1A 1AA",
        "🍕", "👨‍👩‍👧", "🇬🇧", "​", "‍", "‮", "‭", "⁦", "﻿", "\u0000", "\u0007", "\u001B[31m",
        "\uD800", "\uDFFF", "�", "￿", "\t", "\r\n", "\n", " ", "́", "é", "Bánh chưng", "신라면", "辛拉麵",
        "مرحبا", "שלום", "हिन्दी", "ไทย", "Ωμέγα", "Кириллица", "<script>alert(1)</script>", "${'$'}{jndi:ldap://x}", "%s%n",
        "'; DROP TABLE Product; --", "../../etc/passwd", "rn", "l1|!", "O0o", "SAMYANG", "flavour", "pasta", "105 g",
    )

    private fun randomChars(n: Int) = buildString { repeat(n) { append(rnd.nextInt(0, 0x10000).toChar()) } }
    private fun printable(n: Int) = buildString { repeat(n) { append(rnd.nextInt(32, 127).toChar()) } }
    private fun mix(n: Int) = buildString { repeat(n) { append(pieces.random(rnd)); if (rnd.nextInt(4) == 0) append(' ') } }

    /** Shapes known to hurt backtracking regexes: long runs of one class, almost-matches, deep repetition. */
    /** Long inputs are 4× shorter in the default run so it stays quick; -PfullFuzz uses full lengths. */
    private fun upTo(n: Int) = rnd.nextInt(1, maxOf(2, if (fullFuzz) n else n / 4))

    private fun adversarial(shape: Int): String = when (shape) {
        0 -> "a".repeat(upTo(20_000))
        1 -> " ".repeat(upTo(20_000)) + "x"
        2 -> "1".repeat(upTo(20_000)) + "."
        3 -> "x ".repeat(upTo(10_000)) + "2"
        4 -> "2 x ".repeat(upTo(5_000))
        5 -> "£1.00 ".repeat(upTo(3_000))
        6 -> "-".repeat(upTo(20_000)) + "£"
        7 -> "rn".repeat(upTo(10_000))
        8 -> "\n".repeat(upTo(20_000))
        9 -> "TOTAL\n".repeat(upTo(2_000))
        10 -> "INDOMIE MI GRNG £0.45\n".repeat(upTo(300))
        11 -> "4x".repeat(upTo(10_000)) + "415g"
        12 -> "0.".repeat(upTo(10_000)) + "5L"
        13 -> "Qty ".repeat(upTo(5_000)) + "2 milk"
        14 -> "@ ".repeat(upTo(10_000))
        15 -> "🍕".repeat(upTo(10_000))
        16 -> "‮".repeat(upTo(10_000)) + "milk"
        17 -> mix(upTo(600))
        18 -> randomChars(upTo(20_000))
        else -> (1..upTo(300)).joinToString("\n") { printable(rnd.nextInt(0, 120)) }
    }

    private fun sample(i: Int): String = when {
        i < 1_000 -> adversarial(i % 20)
        i < 5_000 -> mix(rnd.nextInt(0, 60))
        i < 7_000 -> printable(rnd.nextInt(0, 400))
        i < 9_000 -> randomChars(rnd.nextInt(0, 400))
        else -> (1..rnd.nextInt(1, 40)).joinToString("\n") { mix(rnd.nextInt(1, 12)) }
    }

    @Test fun hostileStringsNeverCrashOrHang() {
        val count = if (fullFuzz) 10_000 else 500
        val step = 10_000 / count
        val total = TimeSource.Monotonic.markNow()
        var slowest = Duration.ZERO
        var slowestShape = -1
        repeat(count) { k ->
            val i = k * step + k % step // same mix of buckets and shapes as the full run
            val text = sample(i)
            val start = TimeSource.Monotonic.markNow()
            try {
                val items = ReceiptText.merge(listOf(ReceiptText.read(text), ReceiptText.read(text)))
                items.forEachIndexed { n, item ->
                    val g = if (n < ReceiptText.MAX_GUESSED_LINES) ReceiptText.guess(item) else ReceiptText.unguessed(item)
                    ReceiptText.key(item.raw)
                    assertTrue(g.name.length <= FieldLimits.TEXT && g.brand.length <= FieldLimits.TEXT && g.variant.length <= FieldLimits.TEXT, "receipt #$i")
                    assertTrue(item.qty.isFinite() && item.qty >= 1.0, "qty #$i: ${item.qty}")
                }
                suggestFromPhotoText(text)?.let { s ->
                    assertTrue(s.name.length <= FieldLimits.TEXT && s.brand.length <= FieldLimits.TEXT && s.variant.length <= FieldLimits.TEXT, "photo #$i")
                }
                suggestCategory(text)
            } catch (e: Throwable) {
                if (e is AssertionError) throw e
                fail("sample #$i (${text.length} chars, shape ${i % 20}) threw $e")
            }
            val took = start.elapsedNow()
            if (took > slowest) { slowest = took; slowestShape = i }
            // A safeguard against pathological slowness, not a speed test: wall-clock limits are generous so a
            // busy machine (R8 and lint in the same build) never fails it. Lines up to 20,000 characters, pages
            // up to ~300 lines run in well under a second; exponential backtracking would blow far past this.
            assertTrue(took.inWholeMilliseconds < 60_000, "sample #$i (${text.length} chars) took $took")
        }
        val all = total.elapsedNow()
        println("ParserFuzz: $count samples in $all, slowest $slowest (#$slowestShape)")
        assertTrue(all.inWholeSeconds < if (fullFuzz) 1_200 else 150, "whole fuzz run took $all")
    }
}
