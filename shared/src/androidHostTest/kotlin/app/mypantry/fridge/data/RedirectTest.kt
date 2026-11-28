package app.mypantry.fridge.data

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Redirects are only followed to https Open Food Facts hosts. */
class RedirectTest {
    private val from = Url("https://images.openfoodfacts.org/images/a.jpg")

    @Test fun ruleAllowsOnlyHttpsOpenFoodFacts() {
        assertEquals("https://static.openfoodfacts.org/b.jpg", followableRedirect(from, "https://static.openfoodfacts.org/b.jpg").toString())
        assertEquals("https://images.openfoodfacts.org/c.jpg", followableRedirect(from, "/c.jpg").toString()) // relative
        assertEquals("https://openfoodfacts.org/x", followableRedirect(from, "https://openfoodfacts.org/x").toString())
        listOf(
            "http://images.openfoodfacts.org/a.jpg", "https://evil.example/a.jpg", "https://openfoodfacts.org.evil.example/a",
            "https://evilopenfoodfacts.org/a", "https://images.openfoodfacts.org:8443/a", "https://u:p@images.openfoodfacts.org/a",
            "ftp://images.openfoodfacts.org/a", "", null,
        ).forEach { assertNull(followableRedirect(from, it), "$it") }
    }

    private fun client(routes: Map<String, Pair<HttpStatusCode, String?>>, seen: MutableList<String>) = pantryHttpClient(
        MockEngine { req ->
            val url = req.url.toString(); seen += url
            val (status, location) = routes[url] ?: (HttpStatusCode.NotFound to null)
            if (location != null) respond("", status, headersOf(HttpHeaders.Location, location)) else respond("ok:$url", status)
        },
    )

    @Test fun followsWithinOpenFoodFacts() = runBlocking {
        val seen = mutableListOf<String>()
        val c = client(mapOf(
            "https://world.openfoodfacts.org/a" to (HttpStatusCode.Found to "https://world.openfoodfacts.org/b"),
            "https://world.openfoodfacts.org/b" to (HttpStatusCode.OK to null),
        ), seen)
        assertEquals("ok:https://world.openfoodfacts.org/b", c.get("https://world.openfoodfacts.org/a").bodyAsText())
        assertEquals(2, seen.size)
    }

    @Test fun neverLeavesOpenFoodFactsOrHttps() = runBlocking {
        for (target in listOf("https://evil.example/x", "http://world.openfoodfacts.org/x")) {
            val seen = mutableListOf<String>()
            val c = client(mapOf("https://world.openfoodfacts.org/a" to (HttpStatusCode.MovedPermanently to target)), seen)
            assertEquals(HttpStatusCode.MovedPermanently, c.get("https://world.openfoodfacts.org/a").status)
            assertEquals(listOf("https://world.openfoodfacts.org/a"), seen) // the other site is never asked
        }
    }

    @Test fun stopsAfterAFewHops() = runBlocking {
        val seen = mutableListOf<String>()
        val loop = (0..10).associate { "https://world.openfoodfacts.org/$it" to (HttpStatusCode.Found to "https://world.openfoodfacts.org/${it + 1}") }
        val c = client(loop, seen)
        assertEquals(HttpStatusCode.Found, c.get("https://world.openfoodfacts.org/0").status)
        assertEquals(1 + MAX_REDIRECTS, seen.size)
    }
}
