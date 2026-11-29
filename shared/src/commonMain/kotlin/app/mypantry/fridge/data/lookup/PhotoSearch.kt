package app.mypantry.fridge.data.lookup

import app.mypantry.fridge.domain.ImageLinks
import app.mypantry.fridge.domain.OffCandidate
import app.mypantry.fridge.domain.PhotoQuery
import app.mypantry.fridge.domain.PhotoSuggest
import app.mypantry.fridge.domain.PackPhoto
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.cancellation.CancellationException

/** Open Food Facts text search, for receipt photo suggestions (only the cleaned words are sent). */
object OffSearch {
    private const val FIELDS = "product_name,product_name_en,brands,quantity,image_front_url"
    private const val MAX_RESULTS = 50

    /** One https GET: the words, UK products, 20 results, only the fields used. Nothing else about the receipt. */
    fun url(q: PhotoQuery): String =
        "https://world.openfoodfacts.org/cgi/search.pl?search_terms=" + q.words.joinToString("+") { it.encodeURLParameter() } +
            "&search_simple=1&action=process&json=1&page_size=20&fields=$FIELDS" +
            "&tagtype_0=countries&tag_contains_0=contains&tag_0=united-kingdom"

    sealed interface Reply {
        data class Results(val candidates: List<OffCandidate>) : Reply
        /** Busy (429), server trouble (5xx) or an unreadable reply: try again later. */
        data object Failed : Reply
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Never throws. Other 4xx answers mean "nothing for this search" (not retried). */
    fun parse(status: Int, body: String): Reply {
        if (status == 429 || status >= 500) return Reply.Failed
        if (status !in 200..299) return Reply.Results(emptyList())
        val root = try { json.parseToJsonElement(body).jsonObject } catch (e: Exception) { return Reply.Failed }
        val products = root["products"] as? JsonArray ?: return Reply.Results(emptyList())
        return Reply.Results(products.take(MAX_RESULTS).mapNotNull { p ->
            val o = p as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = OpenFoodFacts.clean((o[key] as? JsonPrimitive)?.takeIf { it.isString }?.content)
            val name = text("product_name_en").ifEmpty { text("product_name") }
            if (name.isEmpty()) return@mapNotNull null
            OffCandidate(name, text("brands"), text("quantity"), text("image_front_url").takeIf { it.isNotEmpty() && ImageLinks.isAllowed(it) })
        })
    }
}

/** When the last Open Food Facts search started (one per app, shared by every [PhotoSearchQueue]). */
class LastSearch { var at: Long? = null }

/** How a lookup ended. */
sealed interface PhotoSearchOutcome {
    /** Asked: the photo to offer, or null (no good match). */
    data class Done(val suggestion: PackPhoto?) : PhotoSearchOutcome
    /** Offline, or Open Food Facts kept failing: no more lookups for this receipt. */
    data object Stopped : PhotoSearchOutcome
}

/** A slow or dropped connection (back off and retry), as opposed to none at all (stop). */
fun isTimeout(e: Throwable): Boolean =
    e is HttpRequestTimeoutException || e is ConnectTimeoutException || e is SocketTimeoutException

/**
 * One lookup at a time, at least [MIN_GAP_MS] apart (Open Food Facts allows about 10 searches a
 * minute). A busy or failing server or a timeout backs off ([MIN_GAP_MS], then double) and retries;
 * after [MAX_FAILURES] in a row it stops for good. No connection at all stops at once, quietly.
 * Not thread-safe: one caller at a time (the view model's single worker). [now] and [sleep] are
 * injectable for tests.
 */
class PhotoSearchQueue(
    private val fetcher: OffFetcher,
    private val now: () -> Long,
    private val sleep: suspend (Long) -> Unit,
    private val timeout: (Throwable) -> Boolean = ::isTimeout,
    /** When the last search started, kept across queues so a new Add flow still waits its turn. */
    private val lastStartBox: LastSearch = LastSearch(),
) {
    var stopped = false
        private set
    private var lastStart: Long?
        get() = lastStartBox.at
        set(v) { lastStartBox.at = v }
    private var failures = 0

    suspend fun search(q: PhotoQuery): PhotoSearchOutcome {
        while (!stopped) {
            lastStart?.let { val wait = MIN_GAP_MS - (now() - it); if (wait > 0) sleep(wait) }
            lastStart = now()
            val reply = try {
                fetcher.get(OffSearch.url(q)).let { OffSearch.parse(it.status, it.body) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!timeout(e)) { stopped = true; break } // offline: stop quietly
                OffSearch.Reply.Failed
            }
            when (reply) {
                is OffSearch.Reply.Results -> { failures = 0; return PhotoSearchOutcome.Done(PhotoSuggest.pick(q, reply.candidates)) }
                OffSearch.Reply.Failed -> {
                    failures++
                    if (failures >= MAX_FAILURES) { stopped = true; break }
                    sleep(backoffMs(failures))
                }
            }
        }
        return PhotoSearchOutcome.Stopped
    }

    companion object {
        /** 6 s between searches: 10 a minute. */
        const val MIN_GAP_MS = 6_000L
        const val MAX_FAILURES = 3
        const val MAX_BACKOFF_MS = 60_000L

        /** 6 s after the first failure, 12 s after the second… at most a minute. */
        fun backoffMs(failures: Int): Long = (MIN_GAP_MS shl (failures - 1).coerceIn(0, 10)).coerceAtMost(MAX_BACKOFF_MS)
    }
}

/**
 * Which receipt lines to search, for one Add flow: each name once (sizes and repeats share a
 * search), at most [PhotoSuggest.MAX_PER_RECEIPT], in screen order. A line edited away before its
 * turn is skipped and doesn't use up the allowance.
 */
class PhotoAsks {
    private val asked = mutableSetOf<String>()
    private var wanted = emptySet<String>()

    /** The lines on screen now; returns the new searches to queue. */
    fun want(queries: List<PhotoQuery>): List<PhotoQuery> {
        wanted = queries.map { it.key }.toSet()
        val fresh = mutableListOf<PhotoQuery>()
        for (q in queries) {
            if (asked.size >= PhotoSuggest.MAX_PER_RECEIPT) break
            if (asked.add(q.key)) fresh += q
        }
        return fresh
    }

    /** At its turn: still on screen? If not, it is forgotten (it may be asked again later). */
    fun stillWanted(q: PhotoQuery): Boolean = (q.key in wanted).also { if (!it) asked -= q.key }
}
