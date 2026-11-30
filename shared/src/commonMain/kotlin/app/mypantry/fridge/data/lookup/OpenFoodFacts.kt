package app.mypantry.fridge.data.lookup

import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.ImageLinks
import app.mypantry.fridge.domain.OffCheck
import app.mypantry.fridge.domain.OffFacts
import app.mypantry.fridge.domain.SafeText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** What Open Food Facts knows about a barcode, already cleaned so it can always be saved. */
data class OffProduct(
    val barcode: String,
    val name: String,
    val brand: String = "",
    /** Pack size such as "500 g" (OFF has no flavour field; the user can change it). */
    val variant: String = "",
    /** English category words from OFF (e.g. "yogurts dairies"), only for the category suggestion. */
    val categoryHint: String = "",
    /** Only an https Open Food Facts image link, else null. */
    val imageUrl: String? = null,
    /** Language and countries of the record (null: cached before these were kept). */
    val facts: OffFacts? = null,
) {
    /** A short "check the name" note when the record doesn't look like a UK shop's ([OffCheck.note]), else null. */
    val note: String? get() = facts?.let { OffCheck.note(name, it) }
}

sealed interface LookupResult {
    data class Found(val product: OffProduct) : LookupResult
    data class NotFound(val barcode: String) : LookupResult
    /** Network or server trouble: nothing is cached, so the next scan tries again. */
    data class Failed(val barcode: String, val offline: Boolean) : LookupResult
}

object OpenFoodFacts {
    private const val FIELDS =
        "product_name,product_name_en,generic_name,generic_name_en,brands,quantity,image_front_url,image_url,categories_tags,lang,countries_tags"

    /** One https request per lookup, only the fields we use. [barcode] must already be normalised. */
    fun url(barcode: String) = "https://world.openfoodfacts.org/api/v2/product/$barcode.json?fields=$FIELDS"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Turns a reply into a result and never throws. 404 or `status: 0` means not found. 429, 5xx,
     * other codes and unreadable bodies mean Failed (not cached). A product with no usable name is
     * NotFound, so the manual form opens with the barcode filled in.
     */
    fun parse(barcode: String, httpStatus: Int, body: String): LookupResult {
        if (httpStatus == 404) return LookupResult.NotFound(barcode)
        if (httpStatus !in 200..299) return LookupResult.Failed(barcode, offline = false)
        val root = try {
            json.parseToJsonElement(body).jsonObject
        } catch (e: Exception) {
            return LookupResult.Failed(barcode, offline = false)
        }
        val status = (root["status"] as? JsonPrimitive)?.intOrNull
        if (status == 0) return LookupResult.NotFound(barcode)
        val p = root["product"] as? JsonObject ?: return LookupResult.Failed(barcode, offline = false)
        fun text(key: String) = clean((p[key] as? JsonPrimitive)?.takeIf { it.isString }?.content)
        val lang = text("lang").lowercase()
        // English fields first (the name, then the description), then the record's main name. Only
        // an _en field counts as English for the check note.
        val (name, english) = listOf(
            text("product_name_en") to true, text("generic_name_en") to true,
            text("product_name") to false, text("generic_name") to false,
        ).firstOrNull { it.first.isNotEmpty() } ?: return LookupResult.NotFound(barcode)
        val countries = (p["countries_tags"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.takeIf { t -> t.isString }?.content?.lowercase()?.take(60) }
            .take(20)
        val brand = clean(text("brands").split(',').firstOrNull())
        val image = listOf(text("image_front_url"), text("image_url")).firstOrNull { it.isNotEmpty() && ImageLinks.isAllowed(it) }
        val hint = (p["categories_tags"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.takeIf { t -> t.isString }?.content }
            .filter { it.startsWith("en:") }
            .joinToString(" ") { it.removePrefix("en:").replace('-', ' ') }
            .take(FieldLimits.TEXT)
        return LookupResult.Found(OffProduct(barcode, name, brand, text("quantity"), hint, image, OffFacts(lang.take(8), countries, english)))
    }

    /** Removes control and bidi characters, collapses whitespace, trims, and cuts to the field limit (same as the repositories). */
    internal fun clean(s: String?): String =
        SafeText.line(s ?: "").replace(spaces, " ").trim().take(FieldLimits.TEXT).trim()

    private val spaces = Regex("\\s+")
}
