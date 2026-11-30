package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.lookup.BarcodeLookupService
import app.mypantry.fridge.data.lookup.HttpReply
import app.mypantry.fridge.data.lookup.LookupResult
import app.mypantry.fridge.data.lookup.OffFetcher
import app.mypantry.fridge.data.lookup.OffProduct
import app.mypantry.fridge.data.lookup.OpenFoodFacts
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.Barcodes
import app.mypantry.fridge.domain.FieldLimits
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.io.IOException
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BarcodeLookupTest {
    private val code = "5000128000000".let { it.dropLast(1) + check(it.dropLast(1)) }

    private fun check(body: String): Int {
        val sum = body.reversed().withIndex().sumOf { (i, c) -> (c - '0') * if (i % 2 == 0) 3 else 1 }
        return (10 - sum % 10) % 10
    }

    private val fage = """
        {"code":"$code","status":1,"product":{
          "product_name":"Total 0% Greek Yoghurt","product_name_en":"  Greek   yoghurt ",
          "brands":"Fage, Fage UK","quantity":"500 g",
          "image_front_url":"https://images.openfoodfacts.org/images/products/520/front_en.jpg",
          "categories_tags":["en:dairies","en:yogurts","fr:yaourts"]}}
    """.trimIndent()

    // ---------- Parsing ----------

    @Test fun parsesAndCleansAProduct() {
        val r = assertIs<LookupResult.Found>(OpenFoodFacts.parse(code, 200, fage))
        assertEquals(
            OffProduct(code, "Greek yoghurt", "Fage", "500 g", "dairies yogurts", "https://images.openfoodfacts.org/images/products/520/front_en.jpg", app.mypantry.fridge.domain.OffFacts("", emptyList(), true)),
            r.product,
        )
    }

    @Test fun notFoundAndFailures() {
        assertIs<LookupResult.NotFound>(OpenFoodFacts.parse(code, 404, """{"status":0}"""))
        assertIs<LookupResult.NotFound>(OpenFoodFacts.parse(code, 200, """{"status":0,"status_verbose":"product not found"}"""))
        assertIs<LookupResult.NotFound>(OpenFoodFacts.parse(code, 200, """{"status":1,"product":{"brands":"X"}}""")) // no name
        assertIs<LookupResult.Failed>(OpenFoodFacts.parse(code, 429, ""))
        assertIs<LookupResult.Failed>(OpenFoodFacts.parse(code, 503, "<html>"))
        assertIs<LookupResult.Failed>(OpenFoodFacts.parse(code, 200, "<html>not json</html>"))
        assertIs<LookupResult.Failed>(OpenFoodFacts.parse(code, 200, """{"status":1}"""))
        assertIs<LookupResult.Failed>(OpenFoodFacts.parse(code, 200, "[1,2]"))
    }

    @Test fun keepsOnlyWhatCanBeSaved() {
        val long = "x".repeat(FieldLimits.TEXT + 50)
        val body = """{"status":1,"product":{"product_name":"$long","brands":"  ","quantity":12,
            "image_front_url":"http://images.openfoodfacts.org/a.jpg","image_url":"https://evil.example/a.jpg"}}"""
        val p = assertIs<LookupResult.Found>(OpenFoodFacts.parse(code, 200, body)).product
        assertEquals(FieldLimits.TEXT, p.name.length)
        assertEquals("", p.brand)
        assertEquals("", p.variant) // a number, not text
        assertNull(p.imageUrl) // http and other hosts are dropped
    }

    @Test fun urlIsHttpsOpenFoodFacts() =
        assertTrue(OpenFoodFacts.url(code).startsWith("https://world.openfoodfacts.org/api/v2/product/$code.json"))

    @Test fun barcodesAreChecked() {
        assertEquals(code, Barcodes.normalise(" ${code.take(1)} ${code.drop(1)} "))
        assertEquals("96385074", Barcodes.normalise("96385074"))
        assertNull(Barcodes.normalise(code.dropLast(1) + ((code.last() - '0' + 1) % 10))) // bad check digit
        assertNull(Barcodes.normalise("https://example.com"))
        assertNull(Barcodes.normalise("12345"))
        assertNull(Barcodes.normalise(""))
    }

    // ---------- Cache ----------

    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
            .also { PantryDatabase.Schema.create(it) },
    )
    private var day = LocalDate(2026, 11, 27)

    private class FakeFetcher(var reply: () -> HttpReply) : OffFetcher {
        val urls = mutableListOf<String>()
        override suspend fun get(url: String): HttpReply { urls += url; return reply() }
    }

    private fun service(f: FakeFetcher) = BarcodeLookupService(db, f) { day }

    @Test fun foundIsAskedOnceThenServedFromTheCache() = runBlocking {
        val f = FakeFetcher { HttpReply(200, fage) }
        val s = service(f)
        val first = assertIs<LookupResult.Found>(s.lookup(code))
        f.reply = { throw IOException("offline now") }
        day = day.plus(DatePeriod(years = 1))
        assertEquals(first, s.lookup(code)) // offline a year later: still there
        assertEquals(1, f.urls.size)
        assertEquals(first, service(FakeFetcher { error("not called") }).lookup(code)) // survives a restart (same DB)
    }

    @Test fun notFoundIsCachedFor30Days() = runBlocking {
        val f = FakeFetcher { HttpReply(404, """{"status":0}""") }
        val s = service(f)
        assertIs<LookupResult.NotFound>(s.lookup(code))
        day = day.plus(DatePeriod(days = 29))
        assertIs<LookupResult.NotFound>(s.lookup(code))
        assertEquals(1, f.urls.size)
        f.reply = { HttpReply(200, fage) } // someone added it since
        day = day.plus(DatePeriod(days = 1))
        assertIs<LookupResult.Found>(s.lookup(code))
        assertEquals(2, f.urls.size)
    }

    @Test fun failuresAreNeverCachedAndNeverThrow() = runBlocking {
        val f = FakeFetcher { throw IOException("no connection") }
        val s = service(f)
        assertEquals(LookupResult.Failed(code, offline = true), s.lookup(code))
        f.reply = { HttpReply(503, "busy") }
        assertEquals(LookupResult.Failed(code, offline = false), s.lookup(code))
        f.reply = { HttpReply(200, fage) }
        assertIs<LookupResult.Found>(s.lookup(code)) // asked again each time
        assertEquals(3, f.urls.size)
        assertEquals(1L, db.barcodeLookupQueries.count().executeAsOne())
    }
}
