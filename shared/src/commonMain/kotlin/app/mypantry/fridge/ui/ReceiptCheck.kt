package app.mypantry.fridge.ui

import app.mypantry.fridge.domain.ReceiptPage
import app.mypantry.fridge.domain.ReceiptText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.round

/**
 * What a read receipt or checkout screen says its lines should add up to, for the Review banner.
 * [unitPrices]: the price of one, by the line's "Read as" key ([ReceiptText.key]).
 *
 * In memory only: it is never part of an [ItemForm], so it never reaches stock items, the database,
 * backups, saved corrections or saved screen state, and it is never logged. [ReceiptCheckKeeper]
 * drops it when Review is left.
 */
data class ReceiptCheck(
    val total: Double?,
    val count: Int?,
    val discounts: Double,
    val unitPrices: Map<String, Double>,
)

/** The check for a read receipt, or null when it shows neither a total nor an item count. */
fun receiptCheckOf(page: ReceiptPage): ReceiptCheck? {
    if (page.total == null && page.count == null) return null
    val prices = page.items.mapNotNull { item ->
        val a = item.amount ?: return@mapNotNull null
        if (item.qty <= 0) null else ReceiptText.key(item.raw) to a / item.qty
    }.toMap()
    return ReceiptCheck(page.total, page.count, page.discounts, prices)
}

/**
 * One short line for Review: the receipt lines' prices times their quantities (as edited now) against
 * the total, and on a checkout screen their quantities against its item count. Null when there's
 * nothing to compare. It never blocks Confirm.
 */
fun receiptBanner(lines: List<ItemForm>, check: ReceiptCheck?): String? {
    check ?: return null
    val priced = lines.mapNotNull { f -> f.receiptRaw?.let { check.unitPrices[ReceiptText.key(it)] }?.let { it to f.qty } }
    val parts = mutableListOf<String>()
    check.total?.let { total ->
        val net = cents(priced.sumOf { (p, q) -> p * q } - check.discounts)
        val off = if (check.discounts > 0.004) " after ${money(check.discounts)} off" else ""
        parts += if (abs(net - total) < 0.005) "Lines add up to ${money(net)}$off, matching the total."
        else "Lines add up to ${money(net)}$off but the total is ${money(total)}. A line may be missing, doubled or misread."
    }
    check.count?.let { expected ->
        val n = round(lines.filter { f -> f.receiptRaw?.let { ReceiptText.key(it) in check.unitPrices } == true }.sumOf { it.qty }).toInt()
        parts += if (n == expected) "${items(n)}, matching the screen's count." else "${items(n)} found but the screen shows $expected."
    }
    return parts.joinToString(" ").ifEmpty { null }
}

private fun items(n: Int) = if (n == 1) "1 item" else "$n items"

private fun cents(d: Double) = round(d * 100) / 100

/** £12.34 */
internal fun money(d: Double): String {
    val c = round(d * 100).toLong()
    val sign = if (c < 0) "-" else ""
    val a = abs(c)
    return "$sign£${a / 100}.${(a % 100).toString().padStart(2, '0')}"
}

/** Holds the current [ReceiptCheck] in memory while Review is showing; [forget] drops it. */
class ReceiptCheckKeeper {
    private val _check = MutableStateFlow<ReceiptCheck?>(null)
    val check: StateFlow<ReceiptCheck?> = _check.asStateFlow()

    fun set(check: ReceiptCheck?) { _check.value = check }

    /** Review left (Back, Confirm, the Add flow closed), a new reading, Clear all, or the screen gone. */
    fun forget() { _check.value = null }
}
