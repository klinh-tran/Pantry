package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.TestPhotos.hasAny
import app.mypantry.fridge.data.backup.BackupContents
import app.mypantry.fridge.data.backup.BackupException
import app.mypantry.fridge.data.backup.BackupLimits
import app.mypantry.fridge.data.backup.BackupPlatform
import app.mypantry.fridge.data.backup.BackupService
import app.mypantry.fridge.data.backup.DATA_ENTRY
import app.mypantry.fridge.data.backup.ImportMode
import app.mypantry.fridge.data.backup.JvmZipCodec
import app.mypantry.fridge.data.backup.ParseResult
import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.backup.SafetyCopyStore
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.data.backup.ByteArrayInput
import app.mypantry.fridge.data.backup.ByteArrayOutput
import app.mypantry.fridge.data.backup.ByteInput
import app.mypantry.fridge.data.backup.ByteOutput
import app.mypantry.fridge.data.backup.PhotosTooBigException
import app.mypantry.fridge.data.backup.readAtMost
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.Streak
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import app.mypantry.fridge.domain.MAX_USE_BY_DAYS
import app.mypantry.fridge.domain.daysLeft
import app.mypantry.fridge.domain.effectiveUseBy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.util.Properties
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackupTest {
    private val today = LocalDate(2026, 11, 27)
    private val now = "2026-11-27T10:15:30Z"

    /** In-memory photo files; [failOnSave] simulates a full disk partway through an import. */
    private class FakePhotos(var failOnSave: Boolean = false) : PhotoStore {
        val files = mutableMapOf<String, ByteArray>()
        /** Pretend sizes (big photos without big test data); reads are counted. */
        val sizes = mutableMapOf<String, Long>()
        var reads = 0
        private var n = 0
        override fun read(path: String) = files[path].also { reads++ }
        override fun size(path: String) = sizes[path] ?: files[path]?.size?.toLong()
        override fun save(bytes: ByteArray, extension: String): String {
            if (failOnSave) throw IllegalStateException("disk full")
            return "/photos/p${n++}.$extension".also { files[it] = bytes }
        }
        override fun delete(path: String) { files.remove(path) }
    }

    private class FakeSafety(var fail: Boolean = false) : SafetyCopyStore {
        var saved: ByteArray? = null
        override fun save(fileName: String, write: (ByteOutput) -> Unit): String {
            if (fail) throw IllegalStateException("no space")
            saved = ByteArrayOutput().also(write).toByteArray()
            return "Downloads/Pantry/$fileName"
        }
    }

    private inner class Phone(seed: Boolean = true) {
        val photos = FakePhotos()
        val safety = FakeSafety()
        val db: PantryDatabase = createDatabase(
            JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
                .also { PantryDatabase.Schema.create(it) },
        )
        val categories = CategoryRepo(db).also { if (seed) it.seedIfEmpty() }
        val products = ProductRepo(db)
        val stock = StockRepo(db)
        val settings = SettingsRepo(db)
        val backup = BackupService(db, products, stock, settings, BackupPlatform(JvmZipCodec, photos, safety))
        fun cat(name: String) = categories.all().first { it.name == name }.id

        /**
         * Every table without ids, references by name, so two databases can be compared. Saved receipt
         * corrections are never exported, so comparing two phones after an export leaves them out ([aliases] false).
         */
        fun normalised(aliases: Boolean = true): List<Any?> {
            val cats = categories.all().associate { it.id to it.name }
            val prods = db.productQueries.selectAllProducts().executeAsList()
            val pname = prods.associate { it.id to "${it.name}|${it.brand}|${it.variant}" }
            return listOf(
                categories.all().map { Triple(it.name, it.emoji, it.sortOrder) },
                prods.map { listOf(it.name, it.brand, it.variant, it.barcode, cats[it.categoryId], it.officialImageUrl, it.home) }.sortedBy { it.toString() },
                stock.all().map {
                    listOf(pname[it.productId], it.qty, it.unit, it.addedOn, it.useByDays, it.useByDate, it.note, it.userPhotoPath?.let { p -> photos.files[p]?.toList() }, it.showOwnPhoto, it.deletedAt, it.location, it.shelfOrder)
                }.sortedBy { it.toString() },
                if (aliases) db.receiptAliasQueries.selectAll().executeAsList().map { it.rawText to pname[it.productId] } else "aliases left out",
                db.settingQueries.selectAll().executeAsList().map { it.key to it.value_ },
            )
        }

        fun parseOk(bytes: ByteArray): BackupContents = assertIs<ParseResult.Ok>(backup.parse(bytes)).contents
    }

    /** A pantry with the awkward cases: fractions, nulls, emoji, photo, alias and the streak settings. */
    private fun Phone.fill() {
        val milk = products.insert("Semi-skimmed milk", cat("Dairy & eggs"), "Tesco", "2L", barcode = "5000128", officialImageUrl = "https://images.openfoodfacts.org/images/products/500/0128/front_en.jpg")
        val noodles = products.insert("Instant noodles", cat("Cupboard"), "Nissin", "Chicken 🐔")
        val bananas = products.insert("Bananas", cat("Fruit & veg"))
        val milkLine = stock.add(milk, today, qty = 1.0, useByDays = 5)
        stock.add(noodles, LocalDate(2026, 11, 1), qty = 2.5, unit = "packs", useByDate = LocalDate(2027, 3, 1), note = "Top shelf 🍜")
        stock.add(noodles, LocalDate(2026, 11, 1), qty = 2.5, unit = "packs", useByDate = LocalDate(2027, 3, 1), note = "Top shelf 🍜") // real duplicate batch
        stock.add(bananas, today, qty = 5.0, userPhotoPath = "/photos/own.jpg", showOwnPhoto = true) // photo source: own photo
        photos.files["/photos/own.jpg"] = byteArrayOf(1, 2, 3, 4)
        stock.moveTo(milkLine, Zone.Fridge, shelfOrder = 7, products = products) // room: placed by hand, home remembered
        products.learnAlias("NISSIN CUP NDL CHKN", noodles)
        settings.put("theme", "christmas")
        settings.put(Streak.KEY, Streak(4, today).stored)
        settings.put(Streak.SAVED_KEY, "12")
    }

    // ---------- Backups from early Room-mode builds (schema "4" with room fields) ----------

    private fun earlyRoomBackup(): ByteArray =
        JvmZipCodec.write(mapOf(DATA_ENTRY to java.io.File("src/androidHostTest/fixtures/room-v4-pre-merge-backup.json").readBytes()))

    @Test fun earlyRoomModeBackupsImportEveryItemWithTheirPlaces() {
        for (mode in listOf(ImportMode.Merge, ImportMode.Replace)) {
            val phone = Phone()
            val (s, _) = phone.backup.import(phone.parseOk(earlyRoomBackup()), mode, now)
            assertEquals(3, s.stockAdded, "$mode")
            val byName = phone.db.productQueries.selectAllProducts().executeAsList().associateBy { it.name }
            val lines = phone.stock.all().associateBy { byName.values.first { p -> p.id == it.productId }.name }
            assertEquals(setOf("Semi-skimmed milk", "Peas", "Bananas"), lines.keys, "$mode")
            val milk = lines.getValue("Semi-skimmed milk")
            assertEquals(2.0, milk.qty); assertEquals(5L, milk.useByDays); assertEquals("Top shelf", milk.note); assertEquals(null, milk.deletedAt)
            assertEquals(LocalDate(2027, 5, 1), lines.getValue("Peas").useByDate)
            assertEquals("bags", lines.getValue("Peas").unit)
            assertEquals("5000128000017", byName.getValue("Semi-skimmed milk").barcode)
            assertEquals(1, phone.db.receiptAliasQueries.selectAll().executeAsList().size, "$mode")
            // Pantry 2 keeps the places: zone and shelf order as saved, remembered homes, and a suggested place for the unplaced one.
            assertEquals("fridge", milk.location); assertEquals(1001L, milk.shelfOrder)
            assertEquals("freezer", lines.getValue("Peas").location)
            assertEquals("counter", lines.getValue("Bananas").location)
            assertEquals("fridge", byName.getValue("Semi-skimmed milk").home)
            assertEquals("counter", byName.getValue("Bananas").home)
        }
    }

    @Test fun otherUnknownFieldsStillMakeABackupDamaged() {
        val phone = Phone()
        val json = java.io.File("src/androidHostTest/fixtures/room-v4-pre-merge-backup.json").readText()
            .replace("\"note\": \"Top shelf\"", "\"note\": \"Top shelf\", \"colour\": \"red\"")
        val r = phone.backup.parse(JvmZipCodec.write(mapOf(DATA_ENTRY to json.encodeToByteArray())))
        assertIs<ParseResult.Failed>(r)
        assertEquals(BackupService.DAMAGED, r.message)
    }

    @Test fun itemsFromTheBackupsBinAreCountedAsMovedToRecentlyDeleted() {
        val source = Phone().apply { fill() }
        source.stock.moveToBin(source.stock.all().first().id, 1_800_000_000_000L)
        val zip = source.backup.exportZip(now)
        for (mode in listOf(ImportMode.Merge, ImportMode.Replace)) {
            val phone = Phone()
            val contents = phone.parseOk(zip)
            assertEquals(3, phone.backup.preview(contents, mode).stockAdded, "$mode preview")
            val (s, safety) = phone.backup.import(contents, mode, now)
            assertEquals(3, s.stockAdded, "$mode")
            assertEquals(1, s.stockBinned, "$mode")
            val text = app.mypantry.fridge.data.backup.importResultText(mode, s, safety)
            assertTrue("3 items" in text && "1 item moved to Recently deleted" in text, text)
        }
        assertEquals("Adds 3 items (plus 1 item to Recently deleted) and 0 new products.",
            app.mypantry.fridge.data.backup.mergePreviewText(app.mypantry.fridge.data.backup.ImportSummary(stockAdded = 3, stockBinned = 1)))
        assertEquals("Added 2 items.", app.mypantry.fridge.data.backup.importResultText(ImportMode.Merge, app.mypantry.fridge.data.backup.ImportSummary(stockAdded = 2), null))
    }

    // ---------- Round trip ----------

    @Test fun roundTripRestoresEverythingIncludingStreakAndSavedCount() {
        val a = Phone().apply { fill() }
        val zip = a.backup.exportZip(now)

        val b = Phone()
        b.backup.import(b.parseOk(zip), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false))
        assertEquals("12", b.settings.get(Streak.SAVED_KEY))
        assertEquals(Streak(4, today), Streak.fromStored(b.settings.get(Streak.KEY)))
        assertEquals(1, b.photos.files.size)

        // Merging into an empty phone gives the same result too.
        val c = Phone()
        c.backup.import(c.parseOk(zip), ImportMode.Merge, now)
        assertEquals(a.normalised(aliases = false), c.normalised(aliases = false))
    }

    @Test fun exportContainsAllTablesAndVersion() {
        val a = Phone().apply { fill() }
        val entries = JvmZipCodec.read(a.backup.exportZip(now))
        val root = Json.parseToJsonElement(entries.getValue(DATA_ENTRY).decodeToString()).jsonObject
        assertEquals(PantryDatabase.Schema.version.toString(), root["schemaVersion"].toString())
        assertEquals(listOf("categories", "products", "stock", "aliases", "settings").map { true }, listOf("categories", "products", "stock", "aliases", "settings").map { root[it] is JsonArray })
        assertTrue(entries.keys.any { it.startsWith("photos/") })
    }

    // ---------- Merge ----------

    @Test fun mergeMatchesByBarcodeAndIdentityWithoutDuplicates() {
        val backupPhone = Phone().apply { fill() }
        val zip = backupPhone.backup.exportZip(now)

        val phone = Phone()
        // Same barcode, different name: same product. Same name+brand+variant (any case): same product.
        val myMilk = phone.products.insert("Milk", phone.cat("Dairy & eggs"), barcode = "5000128")
        phone.products.insert("instant NOODLES", phone.cat("Cupboard"), "nissin", "chicken 🐔")
        phone.stock.add(myMilk, today, qty = 1.0, useByDays = 5) // identical to the backup's milk line
        phone.settings.put("theme", "halloween")
        phone.settings.put(Streak.SAVED_KEY, "3")

        val contents = phone.parseOk(zip)
        val preview = phone.backup.preview(contents, ImportMode.Merge)
        assertEquals(phone.stock.all().size, 1) // preview wrote nothing
        val (s, safety) = phone.backup.import(contents, ImportMode.Merge, now)
        assertEquals(preview, s)
        assertEquals(null, safety)
        assertEquals(2, s.productsMatched)
        assertEquals(1, s.productsAdded) // bananas
        assertEquals(1, s.stockSkipped) // the milk line
        assertEquals(3, s.stockAdded) // both noodle batches + bananas
        assertEquals(3, phone.products.search("").size)
        assertEquals("Milk", phone.products.byId(myMilk)!!.name) // phone's own data wins
        assertEquals("https://images.openfoodfacts.org/images/products/500/0128/front_en.jpg", phone.products.byId(myMilk)!!.officialImageUrl) // gap filled
        assertEquals("halloween", phone.settings.get("theme"))
        assertEquals("12", phone.settings.get(Streak.SAVED_KEY)) // larger count kept, not added
        assertEquals(Streak(4, today).stored, phone.settings.get(Streak.KEY)) // missing setting filled

        // Importing the same file again adds nothing.
        val before = phone.normalised()
        val again = phone.backup.import(phone.parseOk(zip), ImportMode.Merge, now).first
        assertEquals(0, again.stockAdded)
        assertEquals(0, again.productsAdded)
        assertEquals(before, phone.normalised())
    }

    // ---------- Corrupt files ----------

    private fun Phone.rezip(zip: ByteArray, edit: (JsonObject) -> JsonElement, extra: Map<String, ByteArray> = emptyMap()): ByteArray {
        val entries = JvmZipCodec.read(zip).toMutableMap()
        val root = Json.parseToJsonElement(entries.getValue(DATA_ENTRY).decodeToString()).jsonObject
        entries[DATA_ENTRY] = edit(root).toString().encodeToByteArray()
        return JvmZipCodec.write(entries + extra)
    }

    private fun JsonObject.with(key: String, value: JsonElement) = JsonObject(this + (key to value))
    private fun JsonObject.editFirst(table: String, field: String, value: JsonElement): JsonObject {
        val rows = this[table]!!.jsonArray.toMutableList()
        rows[0] = rows[0].jsonObject.with(field, value)
        return with(table, JsonArray(rows))
    }

    @Test fun hugeUseByDaysAreCappedAtAbout100YearsAndNegativeOnesRefused() {
        val good = Phone().apply { fill() }.backup.exportZip(now)
        for ((value, expected) in listOf(Long.MAX_VALUE to MAX_USE_BY_DAYS, 36_501L to MAX_USE_BY_DAYS, 36_500L to 36_500L, 0L to 0L)) {
            for (mode in listOf(ImportMode.Merge, ImportMode.Replace)) {
                val phone = Phone()
                val zip = phone.rezip(good, { it.editFirst("stock", "useByDays", JsonPrimitive(value)).editFirst("stock", "useByDate", JsonNull) })
                phone.backup.import(phone.parseOk(zip), mode, now)
                val lines = phone.stock.all()
                assertTrue(lines.any { it.useByDays == expected }, "$value $mode")
                assertTrue(lines.all { (it.useByDays ?: 0) in 0..MAX_USE_BY_DAYS }, "$value $mode")
                lines.forEach { it.effectiveUseBy(); it.daysLeft(today) } // date sums never throw
            }
        }
        val phone = Phone()
        assertIs<ParseResult.Failed>(phone.backup.parse(phone.rezip(good, { it.editFirst("stock", "useByDays", JsonPrimitive(-1)) })))
        for (date in listOf("+999999-12-31", "3000-01-01", "1800-01-01")) {
            assertIs<ParseResult.Failed>(phone.backup.parse(phone.rezip(good, { it.editFirst("stock", "addedOn", JsonPrimitive(date)) })), date)
            assertIs<ParseResult.Failed>(phone.backup.parse(phone.rezip(good, { it.editFirst("stock", "useByDate", JsonPrimitive(date)) })), date)
        }
    }

    @Test fun theRepositoryRefusesUseByDaysOutside0To36500() {
        val phone = Phone()
        val milk = phone.products.insert("Milk", phone.cat("Dairy & eggs"))
        assertFailsWith<IllegalArgumentException> { phone.stock.add(milk, today, qty = 1.0, useByDays = MAX_USE_BY_DAYS + 1) }
        assertFailsWith<IllegalArgumentException> { phone.stock.add(milk, today, qty = 1.0, useByDays = -1) }
        phone.stock.add(milk, today, qty = 1.0, useByDays = MAX_USE_BY_DAYS)
        phone.stock.add(milk, today, qty = 1.0, useByDays = 0)
        assertEquals(setOf(0L, MAX_USE_BY_DAYS), phone.stock.all().map { it.useByDays }.toSet())
    }

    @Test fun corruptFilesAreRejectedWithAMessageAndChangeNothing() {
        val source = Phone().apply { fill() }
        val good = source.backup.exportZip(now)
        val phone = Phone().apply { fill() }
        val before = phone.normalised()
        val goodJson = JvmZipCodec.read(good).getValue(DATA_ENTRY)

        val bad = mapOf(
            "random bytes" to Random(1).nextBytes(5_000),
            "empty file" to ByteArray(0),
            "zip without data.json" to JvmZipCodec.write(mapOf("photos/a.jpg" to byteArrayOf(1))),
            "truncated json" to JvmZipCodec.write(mapOf(DATA_ENTRY to goodJson.copyOf(goodJson.size / 2))),
            "not json" to JvmZipCodec.write(mapOf(DATA_ENTRY to "hello".encodeToByteArray())),
            "other app's json" to JvmZipCodec.write(mapOf(DATA_ENTRY to """{"format":"other","schemaVersion":1}""".encodeToByteArray())),
            "missing category" to phone.rezip(good, { it.editFirst("products", "categoryId", JsonPrimitive(9_999)) }),
            "missing product" to phone.rezip(good, { it.editFirst("stock", "productId", JsonPrimitive(9_999)) }),
            "negative qty" to phone.rezip(good, { it.editFirst("stock", "qty", JsonPrimitive(-2)) }),
            "bad date" to phone.rezip(good, { it.editFirst("stock", "addedOn", JsonPrimitive("2026-13-45")) }),
            "wrong type" to phone.rezip(good, { it.editFirst("stock", "qty", JsonPrimitive("lots")) }),
            "photo path" to phone.rezip(good, { it.editFirst("stock", "photo", JsonPrimitive("../../databases/pantry.db")) }),
            "unsafe entry" to JvmZipCodec.write(JvmZipCodec.read(good) + ("../evil.txt" to byteArrayOf(1))),
            "huge setting" to phone.rezip(good, { it.editFirst("settings", "value", JsonPrimitive("x".repeat(600))) }),
            "version zero" to phone.rezip(good, { it.with("schemaVersion", JsonPrimitive(0)) }),
        )
        for ((what, bytes) in bad) {
            val r = phone.backup.parse(bytes)
            assertIs<ParseResult.Failed>(r, what)
            assertTrue(r.message.isNotBlank() && "Exception" !in r.message, "$what: ${r.message}")
        }
        assertEquals(before, phone.normalised())
    }

    @Test fun repositoryRefusesUncheckedBadData() {
        val phone = Phone()
        val good = Phone().apply { fill() }.backup.snapshot(now)
        val bad = BackupContents(good.file.copy(stock = good.file.stock.map { it.copy(qty = -1.0) }), good.photos)
        assertFailsWith<BackupException> { phone.backup.import(bad, ImportMode.Merge, now) }
        assertTrue(phone.stock.all().isEmpty())
    }

    @Test fun oversizedInputIsRefusedNotCrashed() {
        val big = java.io.ByteArrayInputStream(ByteArray(2_000_001))
        assertFailsWith<BackupException> { big.readAtMost(2_000_000) }
        // A zip whose data.json unpacks past the limit (zeros compress very well).
        val bomb = JvmZipCodec.write(mapOf(DATA_ENTRY to ByteArray((app.mypantry.fridge.data.backup.BackupLimits.MAX_DATA_JSON + 1).toInt())))
        assertIs<ParseResult.Failed>(Phone().backup.parse(bomb))
    }

    /** Whatever the app lets you save must come back from a backup (QA: long names made backups unrestorable). */
    @Test fun longestAllowedFieldsSurviveARoundTrip() {
        val a = Phone()
        val long = "x".repeat(app.mypantry.fridge.domain.FieldLimits.TEXT)
        val pid = a.products.insert(long, a.cat("Other"), long, long, barcode = "9".repeat(app.mypantry.fridge.domain.FieldLimits.BARCODE))
        a.stock.add(pid, today, unit = "u".repeat(app.mypantry.fridge.domain.FieldLimits.UNIT), note = "n".repeat(app.mypantry.fridge.domain.FieldLimits.NOTE))
        val b = Phone()
        b.backup.import(b.parseOk(a.backup.exportZip(now)), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false))
    }

    @Test fun repositoriesRejectWhatABackupWouldReject() {
        val p = Phone()
        val tooLong = "x".repeat(app.mypantry.fridge.domain.FieldLimits.TEXT + 1)
        assertFailsWith<IllegalArgumentException> { p.products.insert(tooLong, p.cat("Other")) }
        assertFailsWith<IllegalArgumentException> { p.products.insert("Milk", p.cat("Other"), brand = tooLong) }
        assertFailsWith<IllegalArgumentException> { p.products.findOrCreate("Milk", p.cat("Other"), variant = tooLong) }
        val pid = p.products.insert("Milk", p.cat("Other"))
        assertFailsWith<IllegalArgumentException> { p.products.update(p.products.byId(pid)!!.copy(name = tooLong)) }
        assertFailsWith<IllegalArgumentException> { p.stock.add(pid, today, note = "n".repeat(app.mypantry.fridge.domain.FieldLimits.NOTE + 1)) }
        assertFailsWith<IllegalArgumentException> { p.stock.add(pid, today, qty = Double.POSITIVE_INFINITY) }
        assertFailsWith<IllegalArgumentException> { p.products.insert("Jam", p.cat("Other"), officialImageUrl = "http://img/jam.jpg") }
        assertFailsWith<IllegalArgumentException> { p.products.update(p.products.byId(pid)!!.copy(officialImageUrl = "http://img/milk.jpg")) }
        // Only Open Food Facts image hosts, when saving...
        assertFailsWith<IllegalArgumentException> { p.products.insert("Jam", p.cat("Other"), officialImageUrl = "https://evil.example/jam.jpg") }
        p.products.update(p.products.byId(pid)!!.copy(officialImageUrl = "https://images.openfoodfacts.org/images/products/500/0128/front_en.jpg"))
        assertTrue(p.stock.all().isEmpty())
    }

    @Test fun importRejectsImagesFromOtherSites() {
        val phone = Phone()
        val good = Phone().apply { fill() }.backup.exportZip(now)
        for (url in listOf("https://evil.example/a.jpg", "http://images.openfoodfacts.org/a.jpg", "https://images.openfoodfacts.org@evil.example/a.jpg")) {
            val bad = phone.rezip(good, { it.editFirst("products", "officialImageUrl", JsonPrimitive(url)) })
            val r = assertIs<ParseResult.Failed>(phone.backup.parse(bad), url)
            assertTrue("Open Food Facts" in r.message, r.message)
        }
        assertIs<ParseResult.Ok>(phone.backup.parse(good)) // the real Open Food Facts link is fine
        assertTrue(phone.stock.all().isEmpty())
    }

    @Test fun aVersion1BackupStillImports() {
        val a = Phone().apply { fill() }
        val v1 = a.rezip(a.backup.exportZip(now), { it.with("schemaVersion", JsonPrimitive(1)) })
        val b = Phone()
        b.backup.import(b.parseOk(v1), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false))
    }

    @Test fun photoSourceChoiceSurvivesARoundTrip() {
        val a = Phone().apply { fill() }
        val b = Phone()
        b.backup.import(b.parseOk(a.backup.exportZip(now)), ImportMode.Replace, now)
        assertEquals(listOf(false, false, false, true), b.stock.all().sortedBy { it.id }.map { it.showOwnPhoto })
    }

    @Test fun aVersion2BackupWithoutPhotoSourceStillImports() {
        val a = Phone().apply { fill() }
        val v2 = a.rezip(a.backup.exportZip(now), { root ->
            val rows = root["stock"]!!.jsonArray.map { JsonObject(it.jsonObject - "showOwnPhoto") }
            root.with("schemaVersion", JsonPrimitive(2)).with("stock", JsonArray(rows))
        })
        assertTrue("showOwnPhoto" !in JvmZipCodec.read(v2).getValue(DATA_ENTRY).decodeToString())
        val b = Phone()
        b.backup.import(b.parseOk(v2), ImportMode.Replace, now)
        assertTrue(b.stock.all().none { it.showOwnPhoto }) // older backups: Open Food Facts image
        assertEquals(4, b.stock.all().size)
    }

    // ---------- Sauces (added after v1.1: older backups don't have it) ----------

    /** [zip] as an older version wrote it: no Sauces category, the 10 old ones numbered 0–9. */
    private fun Phone.withoutSauces(zip: ByteArray, version: Int): ByteArray = rezip(zip, { root ->
        val cats = root["categories"]!!.jsonArray.map { it.jsonObject }.filter { it["name"]!!.toString() != "\"Sauces\"" }
            .mapIndexed { i, c -> c.with("sortOrder", JsonPrimitive(i)) }
        val stock = root["stock"]!!.jsonArray.map { if (version <= 2) JsonObject(it.jsonObject - "showOwnPhoto") else it }
        root.with("schemaVersion", JsonPrimitive(version)).with("categories", JsonArray(cats)).with("stock", JsonArray(stock))
    })

    @Test fun olderBackupsWithoutSaucesStillImportAndSaucesComesBackAfterCupboard() {
        val names = app.mypantry.fridge.data.db.SeedCategories.map { it.name }
        assertEquals("Sauces", names[names.indexOf("Cupboard") + 1])
        for (version in listOf(1, 2, 3)) for (mode in ImportMode.entries) {
            val a = Phone().apply { fill() }
            val old = a.withoutSauces(a.backup.exportZip(now), version)
            assertTrue("Sauces" !in JvmZipCodec.read(old).getValue(DATA_ENTRY).decodeToString())
            val b = Phone()
            b.backup.import(b.parseOk(old), mode, now)
            assertEquals(names, b.categories.all().map { it.name }, "v$version $mode")
            assertEquals(names.indices.map { it.toLong() }, b.categories.all().map { it.sortOrder }, "v$version $mode")
            assertEquals(4, b.stock.all().size, "v$version $mode")
            // Nothing changed category: the noodles are still in Cupboard.
            val cats = b.categories.all().associate { it.id to it.name }
            val prods = b.db.productQueries.selectAllProducts().executeAsList().associate { it.name to cats[it.categoryId] }
            assertEquals(mapOf("Semi-skimmed milk" to "Dairy & eggs", "Instant noodles" to "Cupboard", "Bananas" to "Fruit & veg"), prods, "v$version $mode")
        }
    }

    @Test fun aSauceInABackupRoundTripsAndTheOfferStaysOnThePhone() {
        val a = Phone().apply { fill() }
        a.products.insert("Tomato ketchup", a.cat("Sauces"), "Squeezy Co")
        a.settings.put(app.mypantry.fridge.domain.SauceOffer.KEY, "1")
        val file = a.parseOk(a.backup.exportZip(now)).file
        assertTrue(file.settings.none { it.key == app.mypantry.fridge.domain.SauceOffer.KEY })
        val b = Phone()
        b.backup.import(b.parseOk(a.backup.exportZip(now)), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false).take(2), b.normalised(aliases = false).take(2))
    }

    // ---------- Recently deleted ----------

    private val binnedAt = 1_790_000_000_000L // in the past, so import keeps it as is

    @Test fun binItemsAndTheirDeletedTimeSurviveARoundTripAndMergingTwiceAddsNothing() {
        val a = Phone().apply { fill() }
        val bananas = a.stock.all().first { it.userPhotoPath != null }.id
        assertTrue(a.stock.moveToBin(bananas, binnedAt))
        val zip = a.backup.exportZip(now)
        assertTrue("\"deletedAt\"" in JvmZipCodec.read(zip).getValue(DATA_ENTRY).decodeToString())

        val b = Phone()
        b.backup.import(b.parseOk(zip), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false))
        val binned = b.stock.all().single { it.deletedAt != null }
        assertEquals(binnedAt, binned.deletedAt)
        assertTrue(binned.userPhotoPath != null && b.photos.files.containsKey(binned.userPhotoPath)) // its photo comes too
        assertEquals(3L, b.stock.liveCount())

        b.backup.import(b.parseOk(zip), ImportMode.Merge, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false)) // same lines, bin included: nothing added twice
    }

    @Test fun aBinLineAndTheSameLineInThePantryAreTwoLines() {
        val a = Phone().apply { fill() }
        val milk = a.stock.all().first { it.useByDays == 5L }
        val zip = a.backup.exportZip(now)
        val b = Phone()
        b.backup.import(b.parseOk(zip), ImportMode.Replace, now)
        b.stock.moveToBin(b.stock.all().first { it.useByDays == 5L }.id, binnedAt) // binned on this phone
        b.backup.import(b.parseOk(zip), ImportMode.Merge, now) // the backup has it in the pantry
        val lines = b.stock.all().filter { it.useByDays == milk.useByDays && it.qty == milk.qty }
        assertEquals(listOf(null, binnedAt), lines.map { it.deletedAt }.sortedBy { it ?: 0 })
    }

    @Test fun aVersion3BackupWithoutDeletedTimesImportsEverythingIntoThePantry() {
        val a = Phone().apply { fill() }
        val v3 = a.rezip(a.backup.exportZip(now), { root ->
            val rows = root["stock"]!!.jsonArray.map { JsonObject(it.jsonObject - "deletedAt") }
            root.with("schemaVersion", JsonPrimitive(3)).with("stock", JsonArray(rows))
        })
        assertTrue("deletedAt" !in JvmZipCodec.read(v3).getValue(DATA_ENTRY).decodeToString())
        val b = Phone()
        b.backup.import(b.parseOk(v3), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false))
        assertTrue(b.stock.all().all { it.deletedAt == null })
        assertEquals(4L, b.stock.liveCount())
    }

    @Test fun aDeletedTimeInTheFutureCountsFromNowAndANegativeOneIsDamaged() {
        val a = Phone().apply { fill() }
        val far = Long.MAX_VALUE / 2
        val future = a.rezip(a.backup.exportZip(now), { it.editFirst("stock", "deletedAt", JsonPrimitive(far)) })
        val b = Phone()
        b.backup.import(b.parseOk(future), ImportMode.Replace, now)
        val at = b.stock.all().single { it.deletedAt != null }.deletedAt!!
        assertTrue(at <= System.currentTimeMillis()) // so it is still removed after 14 days

        val negative = a.rezip(a.backup.exportZip(now), { it.editFirst("stock", "deletedAt", JsonPrimitive(-1)) })
        assertTrue(b.backup.parse(negative) !is ParseResult.Ok)
    }

    @Test fun anOldBackupWithExifPhotosIsCleanedOnImport() {
        val a = Phone().apply { fill() }
        // Backups made before photos were cleaned: the photo still carries maker, model, date and GPS.
        val old = JvmZipCodec.read(a.backup.exportZip(now)).mapValues { (name, bytes) -> if (name.startsWith("photos/")) TestPhotos.jpeg(orientation = 6) else bytes }
        assertTrue(old.filterKeys { it.startsWith("photos/") }.values.single().hasAny())
        val b = Phone()
        val (summary, _) = b.backup.import(b.parseOk(JvmZipCodec.write(old)), ImportMode.Replace, now)
        assertEquals(1, summary.photosAdded)
        val restored = b.photos.files.values.single()
        assertFalse(restored.hasAny(), "metadata survived the import")
        assertEquals(6, PhotoMetadata.orientation(restored.copyOfRange(String(restored, Charsets.ISO_8859_1).indexOf("Exif"), restored.size)))
        assertTrue(String(restored, Charsets.ISO_8859_1).contains(String(TestPhotos.scan, Charsets.ISO_8859_1)), "pixels unchanged")
    }

    @Test fun exportedPhotosCarryNoMetadata() {
        val a = Phone().apply { fill() }
        a.photos.files["/photos/own.jpg"] = TestPhotos.jpeg() // a photo stored before cleaning existed
        val exported = JvmZipCodec.read(a.backup.exportZip(now)).filterKeys { it.startsWith("photos/") }.values.single()
        assertFalse(exported.hasAny())
    }

    @Test fun tooManyPhotosAreRefusedBeforeAnyIsReadOrWritten() {
        val a = Phone().apply { fill() }
        a.photos.sizes["/photos/own.jpg"] = BackupLimits.MAX_PHOTO_BYTES + 1
        a.photos.reads = 0
        var opened = false
        val e = assertFailsWith<PhotosTooBigException> { a.backup.export({ opened = true; ByteArrayOutput() }, now) }
        assertTrue("without photos" in e.message!!, e.message)
        assertEquals(0, a.photos.reads)
        assertFalse(opened) // the file isn't even opened
    }

    @Test fun backupReminderStateStaysOnThePhone() {
        val a = Phone().apply { fill() }
        app.mypantry.fridge.domain.BackupReminder.KEYS.forEach { a.settings.put(it, "2026-11-01") }
        val keys = a.parseOk(a.backup.exportZip(now)).file.settings.map { it.key }.toSet()
        assertTrue(keys.none { it in app.mypantry.fridge.domain.BackupReminder.KEYS }, keys.toString())
    }

    @Test fun roomCoachCardStateStaysOnThePhone() {
        val a = Phone().apply { fill() }
        a.settings.put(app.mypantry.fridge.domain.ROOM_COACH_KEY, "1")
        a.settings.put(app.mypantry.fridge.domain.PantryView.key, "room")
        val keys = a.parseOk(a.backup.exportZip(now)).file.settings.map { it.key }.toSet()
        assertFalse(app.mypantry.fridge.domain.ROOM_COACH_KEY in keys, keys.toString())
        assertTrue(app.mypantry.fridge.domain.PantryView.key in keys) // the view choice is backed up
    }

    @Test fun exportWithoutPhotosKeepsAllDataAndRestores() {
        val a = Phone().apply { fill() }
        a.photos.sizes["/photos/own.jpg"] = BackupLimits.MAX_PHOTO_BYTES + 1
        val zip = a.backup.exportZip(now, withPhotos = false)
        val entries = JvmZipCodec.read(zip)
        assertEquals(setOf(DATA_ENTRY), entries.keys)
        val b = Phone()
        b.backup.import(b.parseOk(zip), ImportMode.Replace, now)
        assertEquals(a.stock.all().size, b.stock.all().size)
        assertTrue(b.stock.all().all { it.userPhotoPath == null })
        assertEquals(a.normalised(aliases = false).drop(3), b.normalised(aliases = false).drop(3)) // settings too
    }

    @Test fun replaceAllIsNeverBlockedByTheSizeOfThePhotosOnThePhone() {
        val phone = Phone().apply { fill() }
        phone.photos.sizes["/photos/own.jpg"] = BackupLimits.MAX_PHOTO_BYTES * 3 // far over one export
        val incoming = Phone().apply { products.insert("Cheddar", cat("Dairy & eggs")).let { stock.add(it, today) } }.backup.exportZip(now)
        val (s, at) = phone.backup.import(phone.parseOk(incoming), ImportMode.Replace, now)
        assertEquals(1, s.stockAdded)
        assertNotNull(at)
        // The safety copy still has every photo: nothing from the phone is lost.
        assertContentEquals(byteArrayOf(1, 2, 3, 4), JvmZipCodec.read(phone.safety.saved!!).entries.first { it.key.startsWith("photos/") }.value)
    }

    @Test fun aBackupWithMorePhotosThanOneImportHoldsRestoresTheDataAndSaysSo() {
        val a = Phone().apply { fill() }
        val good = JvmZipCodec.read(a.backup.exportZip(now))
        val data = Json.parseToJsonElement(good.getValue(DATA_ENTRY).decodeToString()).jsonObject
        // Six more lines with big photos: together more than the import budget.
        val stock = data.getValue("stock").jsonArray
        val first = stock.first().jsonObject
        val big = 19 * 1024 * 1024 // under the one-photo limit; six of them are more than one import holds
        val extra = (1..6).map { i ->
            JsonObject(first + mapOf("id" to JsonPrimitive(900L + i), "photo" to JsonPrimitive("photos/big$i.jpg")))
        }
        val newData = JsonObject(data + ("stock" to JsonArray(stock + extra)))
        val photo = TestPhotos.jpeg()
        val bigPhoto = photo + ByteArray(big - photo.size) // a valid JPEG start, padded
        val zip = JvmZipCodec.write(
            mapOf(DATA_ENTRY to newData.toString().encodeToByteArray()) + good.filterKeys { it != DATA_ENTRY } +
                (1..6).associate { "photos/big$it.jpg" to bigPhoto },
        )
        val c = Phone().parseOk(zip)
        assertTrue(c.photosLeftOut >= 1, "left out ${c.photosLeftOut}")
        val b = Phone()
        val (s, _) = b.backup.import(c, ImportMode.Replace, now)
        assertEquals(a.stock.all().size + 6, s.stockAdded) // every line restored
        assertEquals(a.stock.all().size + 6, b.stock.all().size)
    }

    @Test fun parsingStreamsFromAFileWithoutLoadingItWhole() {
        val a = Phone().apply { fill() }
        val zip = a.backup.exportZip(now)
        var reads = 0
        val input = object : ByteInput {
            val inner = ByteArrayInput(zip)
            var closed = false
            override fun read(buffer: ByteArray): Int { reads++; return inner.read(buffer) }
            override fun close() { closed = true }
        }
        assertIs<ParseResult.Ok>(a.backup.parse(input))
        assertTrue(input.closed)
        assertTrue(reads > 1)
    }

    @Test fun lookupCacheIsNotInBackups() {
        val a = Phone().apply { fill() }
        a.db.barcodeLookupQueries.put("5000128", 1, "Milk", "", "", "", null, 0)
        val root = Json.parseToJsonElement(JvmZipCodec.read(a.backup.exportZip(now)).getValue(DATA_ENTRY).decodeToString()).jsonObject
        assertTrue("Milk" !in root.toString().replace("Semi-skimmed milk", ""))
        val b = Phone()
        b.backup.import(b.parseOk(a.backup.exportZip(now)), ImportMode.Replace, now)
        assertEquals(0L, b.db.barcodeLookupQueries.count().executeAsOne())
    }

    // ---------- Newer version ----------

    @Test fun newerVersionIsRejectedAsNewerNotDamaged() {
        val phone = Phone()
        val good = Phone().apply { fill() }.backup.exportZip(now)
        val newer = phone.rezip(good, {
            it.with("schemaVersion", JsonPrimitive(PantryDatabase.Schema.version + 1)).with("shoppingList", JsonArray(emptyList()))
        })
        val r = assertIs<ParseResult.Failed>(phone.backup.parse(newer))
        assertTrue("newer version" in r.message, r.message)
        assertTrue(phone.stock.all().isEmpty())
    }

    // ---------- Replace ----------

    @Test fun replaceSavesSafetyCopyFirstAndRollsBackOnFailure() {
        val phone = Phone().apply { fill() }
        val before = phone.normalised()
        val incoming = Phone().apply {
            products.insert("Cheddar", cat("Dairy & eggs")).let { stock.add(it, today, userPhotoPath = "/photos/c.jpg") }
            photos.files["/photos/c.jpg"] = byteArrayOf(9)
        }.backup.exportZip(now)

        phone.photos.failOnSave = true // fails after the old rows were deleted, inside the transaction
        val e = assertFailsWith<BackupException> { phone.backup.import(phone.parseOk(incoming), ImportMode.Replace, now) }
        assertTrue("nothing was changed" in e.message!!)
        assertEquals(before, phone.normalised())

        // The safety copy was written first and is itself a valid backup of the old data.
        val safety = assertNotNull(phone.safety.saved)
        val restored = Phone()
        restored.backup.import(restored.parseOk(safety), ImportMode.Replace, now)
        assertEquals(phone.normalised(aliases = false), restored.normalised(aliases = false)) // corrections stay on the phone
    }

    @Test fun replaceDoesNothingIfSafetyCopyFails() {
        val phone = Phone().apply { fill() }
        val before = phone.normalised()
        val incoming = Phone().backup.exportZip(now)
        phone.safety.fail = true
        val e = assertFailsWith<BackupException> { phone.backup.import(phone.parseOk(incoming), ImportMode.Replace, now) }
        assertTrue("safety copy" in e.message!!)
        assertEquals(before, phone.normalised())
    }

    @Test fun replaceSwapsEverythingAndReportsWhereTheCopyWent() {
        val phone = Phone().apply { fill() }
        val other = Phone().apply { products.insert("Cheddar", cat("Dairy & eggs")).let { stock.add(it, today) } }
        val (s, at) = phone.backup.import(phone.parseOk(other.backup.exportZip(now)), ImportMode.Replace, now)
        assertEquals(1, s.stockAdded)
        assertTrue(at!!.startsWith("Downloads/Pantry/pantry-safety-"))
        assertEquals(other.normalised(), phone.normalised())
        assertTrue(phone.photos.files.isEmpty()) // old photo file cleaned up (it's in the safety copy)
        assertContentEquals(byteArrayOf(1, 2, 3, 4), JvmZipCodec.read(phone.safety.saved!!).entries.first { it.key.startsWith("photos/") }.value)
    }

    // ---------- Room mode (schema 4) ----------

    private fun JsonObject.mapRows(table: String, f: (Int, JsonObject) -> JsonObject): JsonObject =
        with(table, JsonArray(this[table]!!.jsonArray.mapIndexed { i, row -> f(i, row.jsonObject) }))

    private fun JsonObject.without(vararg keys: String) = JsonObject(filterKeys { it !in keys })

    private fun Phone.zoneOf(name: String): List<Pair<String?, Long>> {
        val pid = db.productQueries.selectAllProducts().executeAsList().first { it.name == name }.id
        return stock.all().filter { it.productId == pid }.sortedBy { it.id }.map { it.location to it.shelfOrder }
    }

    @Test fun newBackupsRoundTripRoomPlacesExactly() {
        val a = Phone().apply { fill() }
        assertEquals(listOf("fridge" to 7L), a.zoneOf("Semi-skimmed milk"))
        assertEquals(listOf("bag" to 1L, "bag" to 2L), a.zoneOf("Instant noodles")) // milk took bag slot 0 before it was moved
        val data = Json.parseToJsonElement(JvmZipCodec.read(a.backup.exportZip(now)).getValue(DATA_ENTRY).decodeToString()).jsonObject
        assertTrue(data["stock"]!!.jsonArray.all { "location" in it.jsonObject && "shelfOrder" in it.jsonObject })

        val b = Phone()
        b.backup.import(b.parseOk(a.backup.exportZip(now)), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false)) // locations, shelf orders and homes included
        assertEquals("fridge", b.db.productQueries.selectAllProducts().executeAsList().first { it.name == "Semi-skimmed milk" }.home)
    }

    @Test fun oldBackupsWithoutRoomFieldsImportWithSuggestedHomes() {
        val a = Phone().apply { fill() }
        val old = a.rezip(a.backup.exportZip(now), { root ->
            root.with("schemaVersion", JsonPrimitive(3))
                .mapRows("stock") { _, r -> r.without("location", "shelfOrder") }
                .mapRows("products") { _, r -> r.without("home") }
        })
        val b = Phone()
        val (s, _) = b.backup.import(b.parseOk(old), ImportMode.Replace, now)
        assertEquals(4, s.stockAdded)
        assertEquals(listOf("fridge" to 0L), b.zoneOf("Semi-skimmed milk"))
        assertEquals(listOf("cupboard" to 0L, "cupboard" to 1L), b.zoneOf("Instant noodles"))
        assertEquals(listOf("counter" to 0L), b.zoneOf("Bananas"))
        assertTrue(b.db.productQueries.selectAllProducts().executeAsList().all { it.home == null })
        // Everything else still matches the original.
        assertEquals(a.normalised()[0], b.normalised()[0])
        assertEquals(a.normalised(aliases = false).drop(3), b.normalised(aliases = false).drop(3))
    }

    // Two kinds of "version 4" file exist: v1.1.0 (the bin, no room fields) and the early Room mode
    // builds (room fields, no bin). Both import into v5, because every field is read by name.

    @Test fun aVersion4BinBackupFromV110KeepsItsBinAndGetsSuggestedHomes() {
        val a = Phone().apply { fill() }
        val bananas = a.stock.all().first { it.userPhotoPath != null }.id
        a.stock.moveToBin(bananas, binnedAt)
        val v110 = a.rezip(a.backup.exportZip(now), { root ->
            root.with("schemaVersion", JsonPrimitive(4))
                .mapRows("stock") { _, r -> r.without("location", "shelfOrder") }
                .mapRows("products") { _, r -> r.without("home") }
        })
        val b = Phone()
        b.backup.import(b.parseOk(v110), ImportMode.Replace, now)
        assertEquals(binnedAt, b.stock.all().single { it.deletedAt != null }.deletedAt)
        assertEquals(3L, b.stock.liveCount())
        assertEquals(listOf("fridge" to 0L), b.zoneOf("Semi-skimmed milk")) // placed by its suggested home
        assertEquals("counter", b.stock.all().single { it.deletedAt != null }.location) // binned lines get a place for Restore
    }

    @Test fun anEarlyRoomModeBackupMarkedVersion4KeepsItsPlaces() {
        val a = Phone().apply { fill() }
        val early = a.rezip(a.backup.exportZip(now), { root ->
            root.with("schemaVersion", JsonPrimitive(4)).mapRows("stock") { _, r -> r.without("deletedAt") }
        })
        val b = Phone()
        b.backup.import(b.parseOk(early), ImportMode.Replace, now)
        assertEquals(a.normalised(aliases = false), b.normalised(aliases = false)) // places and homes exactly, nothing binned
        assertTrue(b.stock.all().all { it.deletedAt == null })
    }

    @Test fun backupsAreVersion5Now() {
        val a = Phone().apply { fill() }
        val data = Json.parseToJsonElement(JvmZipCodec.read(a.backup.exportZip(now)).getValue(DATA_ENTRY).decodeToString()).jsonObject
        assertEquals("5", data["schemaVersion"].toString())
    }

    @Test fun hostileRoomValuesAreIgnoredOrClamped() {
        val a = Phone().apply { fill() }
        val zip = a.rezip(a.backup.exportZip(now), { root ->
            root.mapRows("stock") { i, r ->
                when (i) {
                    0 -> r.with("location", JsonPrimitive("attic")).with("shelfOrder", JsonPrimitive(-5))
                    1 -> r.with("location", JsonPrimitive("fridge")).with("shelfOrder", JsonPrimitive(-5))
                    2 -> r.with("location", JsonPrimitive("FREEZER")).with("shelfOrder", JsonPrimitive(Long.MAX_VALUE))
                    else -> r.with("location", JsonPrimitive("freezer")).with("shelfOrder", JsonPrimitive(9_000_000_000L))
                }
            }.mapRows("products") { i, r -> r.with("home", JsonPrimitive(if (i == 0) "bag" else "garage")) }
        })
        val b = Phone()
        b.backup.import(b.parseOk(zip), ImportMode.Replace, now)
        val lines = b.stock.all().sortedBy { it.id }
        assertTrue(lines.all { it.location in setOf("cupboard", "fridge", "freezer", "counter", "under-counter", "bag") }, lines.toString())
        assertTrue(lines.all { it.shelfOrder in 0..10_000 }, lines.toString())
        // milk "attic" → its suggestion (fridge, after the noodles already there); noodles "fridge"/-5 → 0;
        // noodles "FREEZER" (not a stored value) → suggestion cupboard; bananas 9e9 → clamped to 10,000.
        assertEquals(
            listOf("fridge" to 1L, "fridge" to 0L, "cupboard" to 0L, "freezer" to 10_000L),
            lines.map { it.location to it.shelfOrder },
        )
        assertTrue(b.db.productQueries.selectAllProducts().executeAsList().all { it.home == null }) // "bag" and "garage" dropped
    }

    @Test fun hostileRoomValuesInAnAddToExistingImportAreIgnoredOrClamped() {
        val a = Phone().apply { fill() }
        val zip = a.rezip(a.backup.exportZip(now), { root ->
            root.mapRows("stock") { i, r ->
                when (i) {
                    0 -> r.with("location", JsonPrimitive("attic")).with("shelfOrder", JsonPrimitive(-5))
                    1 -> r.with("location", JsonPrimitive("fridge")).with("shelfOrder", JsonPrimitive(Long.MIN_VALUE))
                    2 -> r.with("location", JsonPrimitive("FREEZER")).with("shelfOrder", JsonPrimitive(Long.MAX_VALUE))
                    else -> r.with("location", JsonPrimitive("freezer")).with("shelfOrder", JsonPrimitive(9_000_000_000L))
                }
            }.mapRows("products") { i, r -> r.with("home", JsonPrimitive(if (i == 0) "bag" else "garage")) }
        })
        // This phone already has bananas, kept on the counter by the user, and its own milk line.
        val b = Phone()
        val bananas = b.products.insert("Bananas", b.cat("Fruit & veg"))
        b.products.setHome(bananas, Zone.Counter)
        val milk = b.products.insert("Oat drink", b.cat("Drinks"))
        val own = b.stock.add(milk, today)
        b.stock.moveToSpot(own, Zone.Fridge, b.products)
        val ownBefore = b.stock.all().single()

        b.backup.import(b.parseOk(zip), ImportMode.Merge, now)
        val lines = b.stock.all()
        assertEquals(5, lines.size)
        assertTrue(lines.all { it.location in setOf("cupboard", "fridge", "freezer", "counter", "under-counter", "bag") }, lines.toString())
        assertTrue(lines.all { it.shelfOrder in 0..10_000 }, lines.toString())
        assertEquals(ownBefore, lines.first { it.id == own }) // the phone's own line is untouched
        val homes = b.db.productQueries.selectAllProducts().executeAsList().associate { it.name to it.home }
        assertEquals("counter", homes["Bananas"]) // the user's own choice wins over the file
        assertEquals("fridge", homes["Oat drink"])
        assertTrue(homes.values.none { it == "bag" || it == "garage" }, homes.toString())
    }

    @Test fun aRoomFieldOfTheWrongTypeRejectsTheFileAndChangesNothing() {
        val a = Phone().apply { fill() }
        val bad = a.rezip(a.backup.exportZip(now), { it.editFirst("stock", "shelfOrder", JsonPrimitive("first")) })
        val phone = Phone().apply { fill() }
        val before = phone.normalised()
        assertIs<ParseResult.Failed>(phone.backup.parse(bad))
        assertEquals(before, phone.normalised())
    }

    // ---------- Receipts: nothing read from a receipt leaves the phone ----------

    private fun dataJson(zip: ByteArray) = JvmZipCodec.read(zip).getValue(DATA_ENTRY).decodeToString()

    @Test fun exportsNeverContainSavedReceiptCorrectionsButKeepTheField() {
        val a = Phone().apply { fill(); products.learnAlias("ZRB CRNCH BR", products.insert("Zorbo crunch bar", cat("Snacks"))) }
        val json = dataJson(a.backup.exportZip(now))
        val root = Json.parseToJsonElement(json).jsonObject
        assertEquals(JsonArray(emptyList()), root["aliases"]) // still there, empty: every version reads the file
        assertEquals(PantryDatabase.Schema.version.toString(), root["schemaVersion"].toString()) // format version unchanged
        listOf("zrb crnch", "nissin cup ndl").forEach { assertTrue(it !in json.lowercase(), it) }
        assertEquals(2, a.db.receiptAliasQueries.selectAll().executeAsList().size) // still learned on this phone
        // Without photos too.
        assertTrue("zrb crnch" !in dataJson(a.backup.exportZip(now, withPhotos = false)).lowercase())
    }

    @Test fun theSafetyCopyNeverContainsSavedReceiptCorrections() {
        val phone = Phone().apply { fill() }
        phone.backup.import(phone.parseOk(Phone().backup.exportZip(now)), ImportMode.Replace, now)
        val json = dataJson(assertNotNull(phone.safety.saved))
        assertEquals(JsonArray(emptyList()), Json.parseToJsonElement(json).jsonObject["aliases"])
        assertTrue("nissin cup ndl" !in json.lowercase())
    }

    @Test fun exportsOnlyCarryPhotosThatItemsUseNeverAStrayReceiptPicture() {
        val a = Phone().apply { fill() }
        a.photos.files["/photos/receipt-left-behind.jpg"] = byteArrayOf(7, 7, 7) // e.g. one from before receipts had their own folder
        for (zip in listOf(a.backup.exportZip(now), run { a.backup.import(a.parseOk(Phone().backup.exportZip(now)), ImportMode.Replace, now); a.safety.saved!! })) {
            val photos = JvmZipCodec.read(zip).filterKeys { it.startsWith("photos/") }
            assertEquals(1, photos.size) // only the bananas' own photo
            assertTrue(photos.values.none { it.contentEquals(byteArrayOf(7, 7, 7)) })
        }
    }

    @Test fun anOldBackupWithSavedReceiptCorrectionsStillImports() {
        val a = Phone().apply { fill() }
        val noodles = a.db.productQueries.selectAllProducts().executeAsList().first { it.name == "Instant noodles" }.id
        // Made by a version that still exported corrections: same format, the aliases filled in.
        val old = a.rezip(a.backup.exportZip(now), { root ->
            root.with("aliases", Json.parseToJsonElement("""[{"rawText":"plnk ndl pot","productId":$noodles}]"""))
        })
        for (mode in ImportMode.entries) {
            val b = Phone()
            val (summary, _) = b.backup.import(b.parseOk(old), mode, now)
            assertEquals(1, summary.aliasesAdded, "$mode")
            val learned = b.products.productForAlias("PLNK NDL POT")
            assertEquals("Instant noodles", b.db.productQueries.selectAllProducts().executeAsList().first { it.id == learned }.name, "$mode")
        }
    }
}
