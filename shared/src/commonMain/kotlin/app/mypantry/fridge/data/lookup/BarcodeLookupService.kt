package app.mypantry.fridge.data.lookup

import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.ImageLinks
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** One HTTP GET. Throws when there's no connection or it times out. */
fun interface OffFetcher {
    suspend fun get(url: String): HttpReply
}

data class HttpReply(val status: Int, val body: String)

/** The real fetcher: the shared client (User-Agent, timeouts, no retries). */
class KtorOffFetcher(private val client: HttpClient) : OffFetcher {
    override suspend fun get(url: String): HttpReply {
        require(url.startsWith("https://")) { "https only" }
        val r = client.get(url)
        return HttpReply(r.status.value, r.bodyAsText())
    }
}

/**
 * Barcode → product, asking Open Food Facts at most once per barcode: answers are kept in the
 * BarcodeLookup table. "Not found" is kept too, but asked again after [NOT_FOUND_RETRY_DAYS] in case
 * someone has added the product since. Failures are never kept. Never throws, except to cancel.
 */
class BarcodeLookupService(
    private val db: PantryDatabase,
    private val fetcher: OffFetcher,
    private val today: () -> LocalDate,
) {
    private val q get() = db.barcodeLookupQueries
    private val oneAtATime = Mutex()

    suspend fun lookup(barcode: String): LookupResult = oneAtATime.withLock {
        cached(barcode)?.let { return@withLock it }
        val result = try {
            val reply = fetcher.get(OpenFoodFacts.url(barcode))
            OpenFoodFacts.parse(barcode, reply.status, reply.body)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LookupResult.Failed(barcode, offline = true) // no connection, DNS, timeout…
        }
        keep(result)
        result
    }

    /** The cached answer, or null if there's none (or the "not found" is old). */
    fun cached(barcode: String): LookupResult? {
        val row = try { q.get(barcode).executeAsOneOrNull() } catch (e: Exception) { null } ?: return null
        if (row.found == 0L) {
            val age = today().toEpochDays() - row.fetchedOn
            return if (age in 0 until NOT_FOUND_RETRY_DAYS) LookupResult.NotFound(barcode) else null
        }
        return LookupResult.Found(
            OffProduct(barcode, row.name, row.brand, row.variant, row.categoryHint, row.imageUrl?.takeIf(ImageLinks::isAllowed)),
        )
    }

    private fun keep(r: LookupResult) {
        val day = today().toEpochDays()
        try {
            when (r) {
                is LookupResult.Found -> with(r.product) { q.put(barcode, 1, name, brand, variant, categoryHint, imageUrl, day) }
                is LookupResult.NotFound -> q.put(r.barcode, 0, "", "", "", "", null, day)
                is LookupResult.Failed -> Unit
            }
        } catch (e: Exception) {
            // A failed cache write only means asking again next time.
        }
    }

    companion object {
        const val NOT_FOUND_RETRY_DAYS = 30L
    }
}
