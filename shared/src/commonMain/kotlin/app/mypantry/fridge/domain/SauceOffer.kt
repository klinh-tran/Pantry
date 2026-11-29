package app.mypantry.fridge.domain

/** A product that looks like a sauce but sits in another built-in category. */
data class SauceCandidate(val productId: Long, val name: String, val brand: String, val categoryName: String)

/**
 * The one-time "N items look like sauces. Move them?" offer, after the Sauces category arrived.
 * Nothing moves by itself: the user ticks what moves. Once Move or Not now is chosen (or there was
 * nothing to offer) [KEY] is set and it never shows again on this phone (device-only, not backed up).
 */
object SauceOffer {
    const val KEY = "saucesOffered"

    /**
     * Products in a built-in category other than Sauces whose name suggests Sauces, once each, in
     * pantry order. Items in categories the user added are left out (they were put there on purpose).
     */
    fun candidates(entries: List<PantryEntry>): List<SauceCandidate> =
        entries.asSequence()
            .filter { !it.categoryName.trim().equals(CategoryNames.SAUCES, ignoreCase = true) && categoryIconFor(it.categoryName) != null }
            .filter { suggestCategory(it.product.name) == CategoryNames.SAUCES }
            .sortedWith(compareBy({ it.categorySortOrder }, { it.product.name.lowercase() }))
            .distinctBy { it.product.id }
            .map { SauceCandidate(it.product.id, it.product.name, it.product.brand, it.categoryName) }
            .toList()

    /** "3 items look like sauces. Move them?" */
    fun question(n: Int): String = if (n == 1) "1 item looks like a sauce. Move it?" else "$n items look like sauces. Move them?"

    /** "Moved 3 items to Sauces." */
    fun moved(n: Int): String = if (n == 1) "Moved 1 item to Sauces." else "Moved $n items to Sauces."
}
