package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.backup.BackupPlatform
import app.mypantry.fridge.data.backup.BackupException
import app.mypantry.fridge.data.backup.BackupService
import app.mypantry.fridge.data.backup.DATA_ENTRY
import app.mypantry.fridge.data.backup.FilePhotoStore
import app.mypantry.fridge.data.backup.ImportMode
import app.mypantry.fridge.data.backup.JvmZipCodec
import app.mypantry.fridge.data.backup.ParseResult
import app.mypantry.fridge.data.backup.SafetyCopyStore
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.ImageLinks
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.TimeSource

/**
 * Security fuzz of "Import backup" with 200+ hostile files, through the real zip reader, a real
 * in-memory database and a real photo folder. For every file: no crash, no file written outside
 * the app's folder, done within a few seconds, and when refused, the database is exactly as before.
 */
class BackupFuzzTest {
    private val now = "2026-11-27T10:15:30Z"
    private val today = LocalDate(2026, 11, 27)
    private val root: File = Files.createTempDirectory("pantry-fuzz").toFile()
    private val rnd = Random(1127)

    @AfterTest fun cleanUp() { root.deleteRecursively() }

    /** One phone: its "app storage" is [appDir]; nothing may appear outside it. */
    private inner class Phone(name: String) {
        val sandbox = File(root, name).also { it.mkdirs() }
        val appDir = File(sandbox, "app").also { it.mkdirs() }
        val photoDir = File(appDir, "photos")
        val db: PantryDatabase = createDatabase(
            JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
        )
        val categories = CategoryRepo(db).also { it.seedIfEmpty() }
        val products = ProductRepo(db)
        val stock = StockRepo(db)
        val settings = SettingsRepo(db)
        private val safety = SafetyCopyStore { fileName, write ->
            val zip = app.mypantry.fridge.data.backup.ByteArrayOutput().also(write).toByteArray()
            File(appDir, "safety").apply { mkdirs() }.resolve(fileName.substringAfterLast('/')).writeBytes(zip); "Downloads/Pantry/$fileName"
        }
        val backup = BackupService(db, products, stock, settings, BackupPlatform(JvmZipCodec, FilePhotoStore(photoDir), safety))

        fun fill() {
            val dairy = categories.all().first { it.name == "Dairy & eggs" }.id
            val milk = products.insert("Milk", dairy, "Tesco", "2L", barcode = "5000128", officialImageUrl = "https://images.openfoodfacts.org/images/products/500/0128/front_en.jpg")
            val photo = FilePhotoStore(photoDir).save(TestPhotos.jpeg(), "jpg")
            stock.add(milk, today, qty = 2.0, useByDays = 5, userPhotoPath = photo, note = "Top")
            products.learnAlias("TS MLK", milk)
            settings.put("theme", "christmas")
        }

        /** Every table, so "unchanged" means unchanged. */
        fun fingerprint(): List<Any> = listOf(
            db.categoryQueries.selectAll().executeAsList(), db.productQueries.selectAllProducts().executeAsList(),
            db.stockItemQueries.selectAll().executeAsList(), db.receiptAliasQueries.selectAll().executeAsList(),
            db.settingQueries.selectAll().executeAsList(), filesIn(sandbox),
        )
    }

    private fun filesIn(dir: File): List<String> = dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).path to it.length() }.map { it.toString() }.sorted().toList()

    private fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }

    // ---------- The corpus ----------

    private val source = Phone("source").apply { fill() }
    private val good: ByteArray = source.backup.exportZip(now)
    private val goodEntries: Map<String, ByteArray> = JvmZipCodec.read(good)
    // Exports no longer carry saved receipt corrections; older backups do, so the corpus starts from
    // that shape (one row, as an older version wrote it) and hostile aliases are still tried.
    private val goodJson: JsonObject = Json.parseToJsonElement(goodEntries.getValue(DATA_ENTRY).decodeToString()).jsonObject.let { j ->
        val milkId = source.db.productQueries.selectAllProducts().executeAsList().first().id
        JsonObject(j + ("aliases" to Json.parseToJsonElement("""[{"rawText":"ts mlk","productId":$milkId}]""")))
    }
    private val photoName = goodEntries.keys.first { it.startsWith("photos/") }

    private fun withData(data: String, extra: List<Pair<String, ByteArray>> = emptyList()) =
        zip(listOf(DATA_ENTRY to data.encodeToByteArray(), photoName to goodEntries.getValue(photoName)) + extra)
    private fun withJson(j: JsonElement) = withData(j.toString())
    private fun JsonObject.set(key: String, v: JsonElement) = JsonObject(this + (key to v))
    private fun JsonObject.setRow(table: String, field: String, v: JsonElement): JsonObject {
        val rows = this[table]!!.jsonArray.toMutableList()
        rows[0] = rows[0].jsonObject.set(field, v)
        return set(table, JsonArray(rows))
    }

    private val hostileText = listOf(
        "x".repeat(FieldLimits.TEXT + 1), "x".repeat(2_000_000), "\u0000", "\u202Eevil", "\u200B\uFEFF", "\uD800", "<script>alert(1)</script>",
        "'; DROP TABLE Product; --", "../../databases/pantry.db", "/data/data/app.mypantry.fridge/databases/pantry.db", "C:\\Windows\\win.ini",
        "\r\n", "🍕".repeat(300), "%n%s", "",
    )
    private val hostileValues: List<JsonElement> = listOf(
        JsonNull, JsonPrimitive(-1), JsonPrimitive(0), JsonPrimitive(Long.MAX_VALUE), JsonPrimitive(Long.MIN_VALUE), JsonPrimitive(1e308),
        JsonPrimitive(-1e308), JsonPrimitive(0.5), JsonPrimitive("NaN"), JsonPrimitive("Infinity"), JsonPrimitive(true), JsonPrimitive("12"),
        JsonArray(listOf(JsonPrimitive(1))), JsonObject(mapOf("a" to JsonPrimitive(1))),
    ) + hostileText.map { JsonPrimitive(it) }

    private fun corpus(): List<Pair<String, ByteArray>> {
        val c = mutableListOf<Pair<String, ByteArray>>()
        // Random bytes, truncated and bit-flipped zips.
        repeat(25) { i -> c += "random bytes #$i" to Random(i).nextBytes(rnd.nextInt(0, 200_000)) }
        repeat(25) { i -> c += "truncated #$i" to good.copyOf(rnd.nextInt(0, good.size)) }
        repeat(25) { i -> c += "flipped #$i" to good.copyOf().also { b -> repeat(rnd.nextInt(1, 20)) { b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() } } }
        c += "empty file" to ByteArray(0)
        c += "zip with no entries" to zip(emptyList())
        // Zip bombs: tiny files that unpack huge.
        c += "bomb: 60 MB data.json" to zip(listOf(DATA_ENTRY to ByteArray(60 * 1024 * 1024) { ' '.code.toByte() }))
        c += "bomb: 120 MB photo" to zip(listOf(DATA_ENTRY to goodEntries.getValue(DATA_ENTRY), photoName to ByteArray(120 * 1024 * 1024)))
        c += "bomb: 6000 entries" to zip(listOf(DATA_ENTRY to goodEntries.getValue(DATA_ENTRY)) + (0 until 6_000).map { "photos/p$it.jpg" to ByteArray(10) })
        c += "bomb: nested zip" to zip(listOf(DATA_ENTRY to goodEntries.getValue(DATA_ENTRY), "photos/inner.jpg" to good))
        c += "too big outright" to ByteArray(49 * 1024 * 1024)
        // Path tricks in entry names, and as the stock line's photo name.
        val names = listOf(
            "../evil.txt", "../../evil.jpg", "/evil.jpg", "/data/data/app.mypantry.fridge/databases/pantry.db", "photos/../../evil.jpg",
            "photos/..\\..\\evil.jpg", "C:\\evil.jpg", "\\\\server\\share\\evil.jpg", "photos/a.jpg\u0000.txt", "photos/\u202Egpj.exe",
            "photos/" + "a".repeat(300) + ".jpg", "photos/a.exe", "photos/.jpg", "photos//a.jpg", "./photos/a.jpg", "photos/a.jpg/",
        )
        names.forEach { n ->
            c += "entry name $n" to zip(listOf(DATA_ENTRY to goodEntries.getValue(DATA_ENTRY), n to byteArrayOf(1, 2, 3)))
            c += "photo field $n" to zip(listOf(DATA_ENTRY to goodJson.setRow("stock", "photo", JsonPrimitive(n)).toString().encodeToByteArray(), n to byteArrayOf(1, 2, 3)))
        }
        c += "duplicate entry" to zip(listOf(DATA_ENTRY to goodEntries.getValue(DATA_ENTRY))).let { z ->
            // Two data.json entries (written by hand: ZipOutputStream refuses duplicates).
            val a = zip(listOf(DATA_ENTRY to goodEntries.getValue(DATA_ENTRY)))
            a + z
        }
        // JSON shape attacks.
        c += "deep arrays 100k" to withData("[".repeat(100_000) + "]".repeat(100_000))
        c += "deep objects 50k" to withData("{\"a\":".repeat(50_000) + "1" + "}".repeat(50_000))
        c += "deep inside a field" to withData(goodJson.toString().replace("\"note\":\"Top\"", "\"note\":" + "[".repeat(20_000) + "]".repeat(20_000)))
        c += "not JSON" to withData("not json at all")
        c += "JSON array root" to withData("[]")
        c += "JSON string root" to withData("\"pantry-backup\"")
        c += "truncated JSON" to withData(goodJson.toString().dropLast(5))
        c += "duplicate keys: format" to withData(goodJson.toString().replaceFirst("{", "{\"format\":\"evil\","))
        c += "duplicate keys: version" to withData(goodJson.toString().replaceFirst("{", "{\"schemaVersion\":999,"))
        c += "duplicate keys: qty" to withData(goodJson.toString().replace("\"qty\":2.0", "\"qty\":2.0,\"qty\":-5"))
        c += "huge whitespace" to withData(" ".repeat(4_000_000) + goodJson.toString())
        c += "BOM" to withData("\uFEFF" + goodJson)
        listOf(JsonPrimitive(0), JsonPrimitive(-1), JsonPrimitive(4), JsonPrimitive(999_999_999_999), JsonPrimitive("3"), JsonPrimitive(3.5), JsonNull)
            .forEach { c += "schemaVersion $it" to withJson(goodJson.set("schemaVersion", it)) }
        listOf("categories", "products", "stock", "aliases", "settings").forEach { t ->
            c += "missing $t" to withJson(JsonObject(goodJson - t))
            c += "$t not a list" to withJson(goodJson.set(t, JsonPrimitive("x")))
            c += "$t 30k rows" to withJson(goodJson.set(t, JsonArray(List(30_000) { goodJson[t]!!.jsonArray.firstOrNull() ?: JsonNull })))
        }
        // Wrong types, negative/huge numbers and hostile strings in every field of every table.
        val fields = mapOf(
            "categories" to listOf("id", "name", "emoji", "sortOrder"),
            "products" to listOf("id", "name", "brand", "variant", "barcode", "categoryId", "officialImageUrl"),
            "stock" to listOf("id", "productId", "qty", "unit", "addedOn", "useByDays", "useByDate", "photo", "note", "showOwnPhoto"),
            "aliases" to listOf("rawText", "productId"),
            "settings" to listOf("key", "value"),
        )
        for ((table, fs) in fields) for (f in fs) {
            hostileValues.shuffled(rnd).take(4).forEach { v -> c += "$table.$f = ${v.toString().take(40)}" to withJson(goodJson.setRow(table, f, v)) }
        }
        // Image links that aren't https Open Food Facts.
        listOf(
            "http://images.openfoodfacts.org/a.jpg", "https://evil.example/a.jpg", "https://images.openfoodfacts.org.evil.example/a.jpg",
            "https://images.openfoodfacts.org@evil.example/a.jpg", "https://images.openfoodfacts.org:8443/a.jpg", "javascript:alert(1)",
            "file:///data/data/app.mypantry.fridge/databases/pantry.db", "content://evil/a", "data:image/png;base64,AA", "//evil.example/a.jpg",
        ).forEach { u -> c += "image $u" to withJson(goodJson.setRow("products", "officialImageUrl", JsonPrimitive(u))) }
        // Dates.
        listOf("2026-02-30", "", "0000-00-00", "99999-01-01", "2026-1-1", "yesterday", "2026-11-27T00:00:00Z")
            .forEach { d -> c += "addedOn $d" to withJson(goodJson.setRow("stock", "addedOn", JsonPrimitive(d))) }
        // Control and right-to-left text in names (may be accepted, but must stay within limits).
        listOf("Milk\u0000", "\u202Eklim", "Milk\u200B", "مرحبا", "\u0007", "\uD800x").forEach { t ->
            c += "name $t" to withJson(goodJson.setRow("products", "name", JsonPrimitive(t)))
        }
        return c
    }

    @Test fun twoHundredPlusHostileBackupsNeverCrashEscapeOrChangeAnythingWhenRefused() {
        val cases = corpus()
        assertTrue(cases.size >= 200, "only ${cases.size} cases")
        var refused = 0
        var accepted = 0
        var slowest = 0L
        cases.forEachIndexed { i, (what, bytes) ->
            val phone = Phone("case$i").apply { fill() }
            val before = phone.fingerprint()
            val start = TimeSource.Monotonic.markNow()
            try {
                when (val r = phone.backup.parse(bytes)) {
                    is ParseResult.Failed -> {
                        refused++
                        assertTrue(r.message.isNotBlank() && "Exception" !in r.message && r.message.length < 300, "$what: message '${r.message}'")
                        assertEquals(before, phone.fingerprint(), "$what: refused but something changed")
                    }
                    is ParseResult.Ok -> for (mode in listOf(ImportMode.Merge, ImportMode.Replace)) {
                        val p = if (mode == ImportMode.Merge) phone else Phone("case$i-replace").apply { fill() }
                        val pBefore = p.fingerprint()
                        try {
                            p.backup.import(r.contents, mode, now)
                            accepted++
                            // Accepted: everything saved is within the rules.
                            p.stock.all().forEach { s ->
                                assertTrue(s.qty >= 0 && s.qty.isFinite(), "$what: qty ${s.qty}")
                                s.userPhotoPath?.let { path -> assertTrue(File(path).canonicalFile.parentFile == p.photoDir.canonicalFile, "$what: photo at $path") }
                            }
                            p.db.productQueries.selectAllProducts().executeAsList().forEach { pr ->
                                assertTrue(pr.name.isNotBlank() && pr.name.length <= FieldLimits.TEXT, "$what: product name")
                                pr.officialImageUrl?.let { u -> assertTrue(ImageLinks.isAllowed(u), "$what: image $u") }
                            }
                        } catch (e: BackupException) {
                            refused++
                            assertEquals(pBefore.dropLast(1), p.fingerprint().dropLast(1), "$what ($mode): failed import changed the database")
                        }
                        // Never anything outside the app's own folder.
                        val outside = p.sandbox.walkTopDown().filter { it.isFile && !it.canonicalPath.startsWith(p.appDir.canonicalPath + File.separator) }.toList()
                        assertTrue(outside.isEmpty(), "$what ($mode): wrote outside app storage: $outside")
                        val stray = p.appDir.walkTopDown().filter { it.isFile }.filter { f ->
                            val parent = f.parentFile!!.canonicalFile
                            parent != p.photoDir.canonicalFile && parent != File(p.appDir, "safety").canonicalFile
                        }.toList()
                        assertTrue(stray.isEmpty(), "$what ($mode): unexpected files $stray")
                    }
                }
            } catch (e: AssertionError) {
                throw e
            } catch (e: Throwable) {
                fail("$what: crashed with $e")
            }
            val ms = start.elapsedNow().inWholeMilliseconds
            slowest = maxOf(slowest, ms)
            // Catches a hang or blow-up, not speed: generous so a busy machine never fails it.
            assertTrue(ms < 60_000, "$what took $ms ms")
            // Nothing escaped the sandbox at the root level either.
            assertTrue(root.listFiles()!!.all { it.isDirectory }, "$what: file written at the fuzz root")
        }
        println("BackupFuzz: ${cases.size} files, refused $refused, accepted $accepted imports, slowest $slowest ms")
    }
}
