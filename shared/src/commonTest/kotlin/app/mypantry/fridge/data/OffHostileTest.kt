package app.mypantry.fridge.data

import app.mypantry.fridge.data.lookup.LookupResult
import app.mypantry.fridge.data.lookup.OpenFoodFacts
import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.ImageLinks
import app.mypantry.fridge.domain.SafeText
import io.ktor.http.Url
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Security: hostile Open Food Facts replies and redirects never produce unsafe data. */
class OffHostileTest {
    private val code = "5000128000000"

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r")
        .replace("\t", "\\t").map { c -> if (c < ' ') "\\u%04x".replace("%04x", c.code.toString(16).padStart(4, '0')) else c.toString() }.joinToString("") + "\""

    private fun body(product: String) = """{"status":1,"product":{$product}}"""

    /** Whatever was parsed must be safe to show and to save. */
    private fun assertSafe(r: LookupResult, what: String) {
        if (r !is LookupResult.Found) return
        val p = r.product
        assertEquals(code, p.barcode, what)
        for ((field, v) in listOf("name" to p.name, "brand" to p.brand, "variant" to p.variant, "hint" to p.categoryHint)) {
            assertTrue(v.length <= FieldLimits.TEXT, "$what: $field is ${v.length} chars")
            assertTrue(v.none { SafeText.isControl(it) || SafeText.isBidiControl(it) }, "$what: $field has a control character")
            assertEquals(v, v.trim(), "$what: $field not trimmed")
        }
        assertTrue(p.name.isNotBlank(), "$what: blank name accepted")
        p.imageUrl?.let { assertTrue(ImageLinks.isAllowed(it), "$what: image $it") }
    }

    @Test fun hostileNamesAreCleanedOrRefused() {
        val names = listOf(
            "x".repeat(1_000_000), "<script>alert('x')</script>", "<b>Milk</b><img src=x onerror=alert(1)>", "Milk\u0000\u0007\u001B[31mRED",
            "Milk\r\nSet-Cookie: a=b", "\u202Eklim", "Milk\u200B\u200D\uFEFF", "\uD800", "   ", "\n\n\t", "%s%s%n", "${'$'}{jndi:ldap://evil/a}",
            "'; DROP TABLE Product; --", "🍕".repeat(500), "שלום milk", "../../etc/passwd", "&lt;b&gt;", "\u0085next line",
        )
        for (n in names) {
            val r = OpenFoodFacts.parse(code, 200, body("\"product_name\":${q(n)},\"brands\":${q(n)},\"quantity\":${q(n)}"))
            assertSafe(r, n.take(30))
            if (n.isBlank()) assertIs<LookupResult.NotFound>(r, "blank name")
        }
    }

    @Test fun missingFieldsAndWrongTypesNeverThrow() {
        val bodies = listOf(
            "", "null", "[]", "{}", "\"text\"", "{\"status\":1}", "{\"status\":\"1\",\"product\":[]}", "{\"product\":null}",
            body(""), body("\"product_name\":null"), body("\"product_name\":123"), body("\"product_name\":[\"Milk\"]"),
            body("\"product_name\":{\"en\":\"Milk\"}"), body("\"product_name\":true"), body("\"product_name\":\"Milk\",\"brands\":42"),
            body("\"product_name\":\"Milk\",\"categories_tags\":\"en:milk\""), body("\"product_name\":\"Milk\",\"categories_tags\":[1,null,{},\"en:milk\"]"),
            body("\"product_name\":\"Milk\",\"image_front_url\":12"), body("\"product_name\":\"Milk\",\"quantity\":1e309"),
            "{\"status\":1,\"product\":{\"product_name\":\"Milk\"", "{" + "[".repeat(100_000), "{\"a\":" + "{\"a\":".repeat(5_000) + "1" + "}".repeat(5_001),
            "{\"status\":1,\"status\":0,\"product\":{\"product_name\":\"A\",\"product_name\":\"B\"}}",
        )
        for ((i, b) in bodies.withIndex()) {
            val r = try { OpenFoodFacts.parse(code, 200, b) } catch (e: Throwable) { fail("body #$i threw $e") }
            assertSafe(r, "body #$i")
        }
        for (status in listOf(-1, 0, 100, 204, 301, 302, 403, 404, 429, 500, 503, 999)) {
            val r = OpenFoodFacts.parse(code, status, body("\"product_name\":\"Milk\""))
            if (status !in 200..299) assertTrue(r !is LookupResult.Found, "status $status")
        }
    }

    @Test fun onlyHttpsOpenFoodFactsImagesAreKept() {
        val bad = listOf(
            "http://images.openfoodfacts.org/a.jpg", "https://evil.example/a.jpg", "https://images.openfoodfacts.org.evil.example/a.jpg",
            "https://images.openfoodfacts.org@evil.example/a.jpg", "https://images.openfoodfacts.org:444/a.jpg", "javascript:alert(1)",
            "data:image/png;base64,AAAA", "file:///data/data/app.mypantry.fridge/databases/pantry.db", "content://media/external/1",
            "//images.openfoodfacts.org/a.jpg", "https://images.openfoodfacts.org\\@evil.example/a.jpg", "https://imagеs.openfoodfacts.org/a.jpg",
            "HTTPS://evil.example/a.jpg",
        )
        for (u in bad) {
            val r = OpenFoodFacts.parse(code, 200, body("\"product_name\":\"Milk\",\"image_front_url\":${q(u)},\"image_url\":${q(u)}"))
            val f = assertIs<LookupResult.Found>(r, u)
            assertNull(f.product.imageUrl, u)
        }
        // A leading space is trimmed and the link is then a normal https Open Food Facts one: fine.
        val spaced = OpenFoodFacts.parse(code, 200, body("\"product_name\":\"Milk\",\"image_front_url\":\" https://images.openfoodfacts.org/a.jpg\""))
        assertEquals("https://images.openfoodfacts.org/a.jpg", assertIs<LookupResult.Found>(spaced).product.imageUrl)
        val good = "https://images.openfoodfacts.org/images/products/500/0128/front_en.4.400.jpg"
        val f = assertIs<LookupResult.Found>(OpenFoodFacts.parse(code, 200, body("\"product_name\":\"Milk\",\"image_front_url\":\"$good\"")))
        assertEquals(good, f.product.imageUrl)
    }

    /** C1 controls (U+0080–U+009F) and bidi marks/overrides from Open Food Facts are removed. */
    @Test fun unicodeControlAndBidiCharactersAreRemoved() {
        for (bad in listOf("", "", "‮", "⁦", "‎")) {
            val r = assertIs<LookupResult.Found>(OpenFoodFacts.parse(code, 200, body("\"product_name\":${q("Milk${bad}x")}")))
            assertTrue(bad !in r.product.name, "U+%04X kept".replace("%04X", bad[0].code.toString(16)))
        }
    }

    @Test fun hostileRedirectsAreNotFollowed() {
        val from = Url("https://world.openfoodfacts.org/api/v2/product/$code.json")
        val bad = listOf(
            "http://world.openfoodfacts.org/x", "https://evil.example/x", "//evil.example/x", "https://openfoodfacts.org.evil.example/",
            "https://evilopenfoodfacts.org/", "https://world.openfoodfacts.org@evil.example/", "https://user@world.openfoodfacts.org/",
            "https://world.openfoodfacts.org:8443/", "javascript:alert(1)", "file:///etc/passwd", "data:text/html,hi", "ftp://world.openfoodfacts.org/",
            "https://openfoodfаcts.org/", "https://world.openfoodfacts.org\r\nX-Evil: 1", "\u0000", "",
        )
        for (loc in bad) {
            val next = try { followableRedirect(from, loc) } catch (e: Throwable) { fail("$loc threw $e") }
            assertTrue(next == null || (next.protocol.name == "https" && next.host.endsWith("openfoodfacts.org") && next.host.none { it.code > 127 } &&
                (next.host == "openfoodfacts.org" || next.host.endsWith(".openfoodfacts.org"))), "$loc -> $next")
        }
        // Random garbage never throws, and anything followed is https Open Food Facts.
        val rnd = Random(7)
        repeat(2_000) {
            val loc = buildString { repeat(rnd.nextInt(0, 80)) { append(rnd.nextInt(0, 0x3000).toChar()) } }
            val next = try { followableRedirect(from, loc) } catch (e: Throwable) { fail("garbage threw $e") }
            if (next != null) assertTrue(next.protocol.name == "https" && (next.host == "openfoodfacts.org" || next.host.endsWith(".openfoodfacts.org")), "$next")
        }
    }
}
