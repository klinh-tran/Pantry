package app.mypantry.fridge.data.backup

import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.clampShelfOrder
import app.mypantry.fridge.data.PhotoMetadata
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.normaliseAlias
import app.mypantry.fridge.data.repo.tidy
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.Streak
import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.ImageLinks
import app.mypantry.fridge.domain.clampUseByDays
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.cancellation.CancellationException

/**
 * A checked backup, ready to import: data.json plus its photo bytes (by entry name).
 * [photosLeftOut]: photos that didn't fit in one import (the data is all there).
 */
class BackupContents(val file: BackupFile, val photos: Map<String, ByteArray>, val photosLeftOut: Int = 0)

sealed interface ParseResult {
    data class Ok(val contents: BackupContents) : ParseResult
    data class Failed(val message: String) : ParseResult
}

enum class ImportMode { Merge, Replace }

/** What an import adds (or would add, for the review screen). */
data class ImportSummary(
    val categoriesAdded: Int = 0,
    val productsAdded: Int = 0,
    val productsMatched: Int = 0,
    /** Items put in the pantry. */
    val stockAdded: Int = 0,
    /** Items that were in the backup's Recently deleted: they go straight to the bin, not the pantry. */
    val stockBinned: Int = 0,
    val stockSkipped: Int = 0,
    val aliasesAdded: Int = 0,
    val settingsAdded: Int = 0,
    val photosAdded: Int = 0,
)

private val json = Json { prettyPrint = true; encodeDefaults = true }

/** Settings about this phone, not the pantry: never exported. */
internal val DEVICE_ONLY_SETTINGS = setOf(app.mypantry.fridge.data.PhotoShrink.DONE_KEY, app.mypantry.fridge.data.TIDY_ALL_PHOTOS_KEY, app.mypantry.fridge.domain.ROOM_COACH_KEY, app.mypantry.fridge.domain.SauceOffer.KEY) + app.mypantry.fridge.domain.BackupReminder.KEYS

/** Exports and imports the whole database. Every import is one transaction: all or nothing. */
class BackupService(
    private val db: PantryDatabase,
    private val products: ProductRepo,
    private val stock: StockRepo,
    private val settings: SettingsRepo,
    private val platform: BackupPlatform,
) {
    val schemaVersion: Int get() = PantryDatabase.Schema.version.toInt()

    // ---------- Export ----------

    /** data.json for an export, plus which photo file goes in which zip entry (photos not read yet). */
    private class ExportPlan(val file: BackupFile, val photos: List<Pair<String, String>>)

    /**
     * Every table, read in one transaction so it's consistent. With [withPhotos] and [limit], photo
     * sizes are added up from the files first, so a too-big export is refused before any is read.
     */
    private fun plan(exportedOn: String, withPhotos: Boolean, limit: Boolean): ExportPlan = db.transactionWithResult {
        if (withPhotos && limit) {
            val photoBytes = db.stockItemQueries.photoPaths().executeAsList().filterNotNull().sumOf { platform.photos.size(it) ?: 0L }
            if (photoBytes > BackupLimits.MAX_PHOTO_BYTES) throw PhotosTooBigException((photoBytes + 1024 * 1024 - 1) / (1024 * 1024))
        }
        val photos = mutableListOf<Pair<String, String>>()
        val stockRows = db.stockItemQueries.selectAll().executeAsList().sortedBy { it.id }.map { s ->
            val entry = s.userPhotoPath?.takeIf { withPhotos && platform.photos.size(it) != null }?.let { path ->
                val ext = path.substringAfterLast('.', "jpg").lowercase().takeIf { it in setOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
                "${PHOTO_DIR}item-${s.id}.$ext".also { photos += it to path }
            }
            StockRow(
                s.id, s.productId, s.qty, s.unit, s.addedOn.toString(), s.useByDays, s.useByDate?.toString(), entry, s.note, s.showOwnPhoto,
                deletedAt = s.deletedAt, location = s.location, shelfOrder = s.shelfOrder,
            )
        }
        val file = BackupFile(
            format = BACKUP_FORMAT, schemaVersion = schemaVersion, exportedOn = exportedOn,
            categories = db.categoryQueries.selectAll().executeAsList().map { CategoryRow(it.id, it.name, it.emoji, it.sortOrder) },
            products = db.productQueries.selectAllProducts().executeAsList()
                .map { ProductRow(it.id, it.name, it.brand, it.variant, it.barcode, it.categoryId, it.officialImageUrl, it.home) },
            stock = stockRows,
            // Saved receipt corrections are words read from receipts: they stay on this phone and are
            // never exported (exports and the safety copy alike). The field stays, empty, so every
            // version reads the file; older backups that have some still import them.
            aliases = emptyList(),
            // Per-phone bookkeeping (has this phone's photo shrink run?) isn't carried to another phone.
            settings = db.settingQueries.selectAll().executeAsList().filter { it.key !in DEVICE_ONLY_SETTINGS }.map { SettingRow(it.key, it.value_) },
        )
        ExportPlan(file, photos)
    }

    /** Streams the zip: data.json first, then each photo, read (and cleaned) one at a time. */
    private fun write(out: ByteOutput, plan: ExportPlan) {
        val data = DATA_ENTRY to { json.encodeToString(BackupFile.serializer(), plan.file).encodeToByteArray() }
        // Metadata (EXIF location, phone model, time) never leaves the phone; unreadable photos are left out.
        val photos = plan.photos.asSequence().map { (entry, path) -> entry to { platform.photos.read(path)?.let(PhotoMetadata::clean) } }
        platform.zip.writeTo(out, sequenceOf<Pair<String, () -> ByteArray?>>(data) + photos)
    }

    /**
     * Saves a backup to the file [open] gives (opened only once the size check has passed).
     * With photos, throws [PhotosTooBigException] before anything is written when they are more than
     * one backup can restore; [withPhotos] = false leaves every photo out.
     */
    fun export(open: () -> ByteOutput, exportedOn: String, withPhotos: Boolean = true) {
        val plan = plan(exportedOn, withPhotos, limit = true)
        open().use { write(it, plan) }
    }

    fun exportZip(exportedOn: String, withPhotos: Boolean = true): ByteArray =
        ByteArrayOutput().also { out -> export({ out }, exportedOn, withPhotos) }.toByteArray()

    /** Everything in memory (for tests and checks). */
    fun snapshot(exportedOn: String): BackupContents {
        val plan = plan(exportedOn, withPhotos = true, limit = true)
        val photos = plan.photos.mapNotNull { (entry, path) -> platform.photos.read(path)?.let(PhotoMetadata::clean)?.let { entry to it } }.toMap()
        return BackupContents(plan.file, photos)
    }

    // ---------- Read and check ----------

    /** Never throws (except cancellation): any problem becomes a friendly [ParseResult.Failed]. */
    fun parse(bytes: ByteArray): ParseResult = parse(ByteArrayInput(bytes))

    /** Reads the file as it streams in (closing it). Never throws, like the other [parse]. */
    fun parse(input: ByteInput): ParseResult = try {
        ParseResult.Ok(input.use { parseOrThrow(it) })
    } catch (e: CancellationException) {
        throw e
    } catch (e: BackupException) {
        ParseResult.Failed(e.message ?: DAMAGED)
    } catch (e: Throwable) { // includes OutOfMemoryError from a crafted file: import must never crash
        ParseResult.Failed(DAMAGED)
    }

    private fun parseOrThrow(input: ByteInput): BackupContents {
        val zip = platform.zip.read(input)
        val entries = zip.entries
        val data = entries[DATA_ENTRY] ?: throw BackupException(NOT_OURS)
        val root = try {
            json.parseToJsonElement(data.decodeToString()).jsonObject
        } catch (e: Exception) {
            throw BackupException(DAMAGED)
        }
        // Check the marker and version before strict decoding, so a newer file is reported as newer, not damaged.
        if ((root["format"] as? JsonPrimitive)?.content != BACKUP_FORMAT) throw BackupException(NOT_OURS)
        val version = (root["schemaVersion"] as? JsonPrimitive)?.intOrNull ?: throw BackupException(DAMAGED)
        if (version > schemaVersion) {
            throw BackupException("This backup was made by a newer version of Pantry. Update the app, then try again.")
        }
        if (version < 1) throw BackupException(DAMAGED)
        val file = try {
            json.decodeFromJsonElement(BackupFile.serializer(), root)
        } catch (e: Exception) {
            throw BackupException(DAMAGED)
        }
        validateBackup(file)?.let { throw BackupException("This backup is damaged: $it") }
        // Photos that are referenced and present; a missing photo just falls back to the emoji.
        val photos = file.stock.mapNotNull { it.photo }.distinct()
            .mapNotNull { name -> entries[name]?.let { name to it } }.toMap()
        return BackupContents(file, photos, photosLeftOut = zip.photosLeftOut)
    }

    // ---------- Import ----------

    /** What [import] would do, computed by running it and rolling back. Writes nothing (no photos either). */
    fun preview(contents: BackupContents, mode: ImportMode): ImportSummary = db.transactionWithResult {
        val s = applyRows(contents, mode, dryRun = true, written = mutableListOf())
        rollback(s)
    }

    /**
     * Imports in a single transaction. Replace first saves a safety copy of the current data;
     * if that fails nothing is changed. Throws [BackupException] with a friendly message on failure,
     * and the database is left exactly as it was.
     */
    fun import(contents: BackupContents, mode: ImportMode, now: String): Pair<ImportSummary, String?> {
        validateBackup(contents.file)?.let { throw BackupException("This backup is damaged: $it") } // repo-level check too
        var safetyAt: String? = null
        var oldPhotos = emptyList<String>()
        if (mode == ImportMode.Replace) {
            // Every photo goes in, however many: the copy is streamed, so its size never blocks "Replace all".
            val current = plan(now, withPhotos = true, limit = false)
            safetyAt = try {
                platform.safety.save("pantry-safety-${now.take(19).replace(':', '-')}.zip") { out -> write(out, current) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw BackupException("Couldn't save a safety copy first, so nothing was replaced. ${e.message ?: ""}".trim())
            }
            oldPhotos = db.stockItemQueries.selectAll().executeAsList().mapNotNull { it.userPhotoPath }
        }
        val written = mutableListOf<String>()
        val summary: ImportSummary = try {
            db.transactionWithResult<ImportSummary> {
                if (mode == ImportMode.Replace) {
                    db.receiptAliasQueries.deleteAll()
                    db.stockItemQueries.deleteAll()
                    db.productQueries.deleteAll()
                    db.categoryQueries.deleteAll()
                    db.settingQueries.deleteAll()
                }
                applyRows(contents, mode, dryRun = false, written = written)
                    .also { app.mypantry.fridge.data.repo.CategoryRepo(db).ensureBuiltIns() } // an older backup has no Sauces
            }
        } catch (e: CancellationException) {
            written.forEach { runCatching { platform.photos.delete(it) } }
            throw e
        } catch (e: Exception) {
            written.forEach { runCatching { platform.photos.delete(it) } }
            throw BackupException(
                "Import failed, so nothing was changed. " + if (e is BackupException || e is IllegalArgumentException) e.message.orEmpty() else "Please try again.",
            )
        }
        // Replaced rows' photo files are no longer referenced (they're in the safety copy).
        oldPhotos.forEach { runCatching { platform.photos.delete(it) } }
        return summary to safetyAt
    }

    /** Shared by Merge and Replace (Replace runs it on empty tables). Backup ids are remapped to new ids. */
    private fun applyRows(c: BackupContents, mode: ImportMode, dryRun: Boolean, written: MutableList<String>): ImportSummary {
        val f = c.file
        var s = ImportSummary()
        val nowMillis = kotlin.time.Clock.System.now().toEpochMilliseconds()

        // Categories: same name (any case) is the same category; new ones go after the existing ones.
        val existingCats = db.categoryQueries.selectAll().executeAsList()
        var nextSort = (existingCats.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val catIds = mutableMapOf<Long, Long>()
        for (row in f.categories.sortedBy { it.sortOrder }) {
            val name = tidy(row.name)
            val hit = existingCats.firstOrNull { it.name.equals(name, ignoreCase = true) }
            catIds[row.id] = hit?.id ?: run {
                val sort = if (mode == ImportMode.Replace) row.sortOrder else nextSort++
                db.categoryQueries.insert(name.ifEmpty { "Other" }, tidy(row.emoji), sort)
                s = s.copy(categoriesAdded = s.categoriesAdded + 1)
                db.productQueries.lastInsertRowId().executeAsOne()
            }
        }

        // Products: same barcode, else same name + brand + variant (any case), is the same product.
        val productIds = mutableMapOf<Long, Long>()
        for (row in f.products) {
            // Unknown homes (and the bag, which is never a home) are dropped: the suggestion is used instead.
            val home = Zone.fromStored(row.home)?.takeIf { it != Zone.Bag }
            val existing = row.barcode?.let { products.byBarcode(it) }
                ?: db.productQueries.selectByIdentity(tidy(row.name), tidy(row.brand), tidy(row.variant)).executeAsOneOrNull()
            productIds[row.id] = if (existing != null) {
                // Fill gaps only; never overwrite what's already on this phone.
                val barcode = existing.barcode ?: row.barcode?.takeIf { products.byBarcode(it) == null }
                val image = existing.officialImageUrl ?: row.officialImageUrl
                if (barcode != existing.barcode || image != existing.officialImageUrl) {
                    products.update(existing.copy(barcode = barcode, officialImageUrl = image))
                }
                if (existing.home == null && home != null) products.setHome(existing.id, home)
                s = s.copy(productsMatched = s.productsMatched + 1)
                existing.id
            } else {
                s = s.copy(productsAdded = s.productsAdded + 1)
                products.insert(row.name, catIds.getValue(row.categoryId), row.brand, row.variant, row.barcode, row.officialImageUrl)
                    .also { id -> if (home != null) products.setHome(id, home) }
            }
        }

        // Stock: a line identical to one already on the phone is skipped, so importing twice adds nothing.
        // Each existing line can absorb only one backup line, so real duplicates inside the backup survive.
        val absorbed = mutableMapOf<List<Any?>, Long>() // existing lines already matched by a backup line
        val inserted = mutableMapOf<List<Any?>, Long>() // lines this import added (not "existing")
        for (row in f.stock.sortedBy { it.id }) {
            val pid = productIds.getValue(row.productId)
            val addedOn = LocalDate.parse(row.addedOn)
            val useByDate = row.useByDate?.let { LocalDate.parse(it) }
            val useByDays = clampUseByDays(row.useByDays) // more than ~100 years (a damaged or edited file) counts as 100
            // A deleted time in the future (another phone's clock) counts from now, so it is still purged after 14 days.
            val deletedAt = row.deletedAt?.coerceAtMost(nowMillis)
            val key = listOf(pid, row.qty, row.unit, addedOn, useByDays, useByDate, row.note, deletedAt)
            if (mode == ImportMode.Merge) {
                val same = db.stockItemQueries.countSame(pid, row.qty, row.unit, addedOn, useByDays, useByDate, row.note, deletedAt).executeAsOne()
                val free = same - (inserted[key] ?: 0) - (absorbed[key] ?: 0)
                if (free > 0) {
                    absorbed[key] = (absorbed[key] ?: 0) + 1
                    s = s.copy(stockSkipped = s.stockSkipped + 1)
                    continue
                }
            }
            // Restored photos are cleaned of metadata too (older backups kept it); unreadable ones are skipped.
            val photoPath = row.photo?.let { c.photos[it] }?.let(PhotoMetadata::clean)?.let { bytes ->
                if (dryRun) "dry-run" else platform.photos.save(bytes, row.photo.substringAfterLast('.')).also { written += it }
            }
            if (photoPath != null) s = s.copy(photosAdded = s.photosAdded + 1)
            // Room place as saved; none (older backups) or unknown = placed below by its suggested home.
            // A binned line keeps its place too, so Restore puts it back where it was.
            val location = Zone.fromStored(row.location)
            val newId = stock.add(
                pid, addedOn, row.qty, row.unit, useByDays, useByDate, photoPath, row.note, row.showOwnPhoto,
                location = location, shelfOrder = location?.let { clampShelfOrder(row.shelfOrder) },
            )
            if (deletedAt != null) stock.moveToBin(newId, deletedAt)
            inserted[key] = (inserted[key] ?: 0) + 1
            s = if (deletedAt != null) s.copy(stockBinned = s.stockBinned + 1) else s.copy(stockAdded = s.stockAdded + 1)
        }

        stock.placeUnplaced() // same transaction: restored items are never left without a place

        // Aliases: the phone's own corrections win.
        for (row in f.aliases) {
            val raw = normaliseAlias(row.rawText)
            if (raw.isEmpty()) continue
            val before = db.receiptAliasQueries.productIdFor(raw).executeAsOneOrNull()
            if (before == null) {
                db.receiptAliasQueries.insertOrIgnore(raw, productIds.getValue(row.productId))
                s = s.copy(aliasesAdded = s.aliasesAdded + 1)
            }
        }

        // Settings: Replace restores them all. Merge keeps this phone's choices and only fills
        // missing ones, except "saved from the bin", which keeps the larger count (never added together).
        for (row in f.settings) {
            val current = settings.get(row.key)
            when {
                current == null -> { settings.put(row.key, row.value); s = s.copy(settingsAdded = s.settingsAdded + 1) }
                row.key == Streak.SAVED_KEY -> {
                    val best = maxOf(Streak.savedFromStored(current), Streak.savedFromStored(row.value))
                    if (best.toString() != current) settings.put(row.key, best.toString())
                }
            }
        }
        return s
    }

    companion object {
        const val NOT_OURS = "That file isn't a Pantry backup."
        const val DAMAGED = "This backup is damaged and can't be read."
    }
}

/** Returns what's wrong (for the message), or null if the backup is safe to import. */
/** A real calendar date in a sane range (years 1900–2200), so date sums can never overflow. */
private fun plausibleDate(text: String): Boolean =
    runCatching { LocalDate.parse(text) }.getOrNull()?.let { it.year in 1900..2200 } ?: false

/** "5 items", "1 item". */
private fun items(n: Int) = "$n ${if (n == 1) "item" else "items"}"

/** ", and 2 items moved to Recently deleted" when the backup had binned items, else "". */
private fun binnedPart(s: ImportSummary) = if (s.stockBinned > 0) ", and ${items(s.stockBinned)} moved to Recently deleted" else ""

/** The message after an import. Items from the backup's bin are counted apart: they aren't in the pantry. */
fun importResultText(mode: ImportMode, s: ImportSummary, safetyCopy: String?): String = when (mode) {
    ImportMode.Merge -> "Added ${items(s.stockAdded)}" + binnedPart(s) + (if (s.stockSkipped > 0) " (${s.stockSkipped} already here)" else "") + "."
    ImportMode.Replace -> "Restored ${items(s.stockAdded)}" + binnedPart(s) + ". Your old data was saved to $safetyCopy."
}

/** The review screen's "Add to existing" summary. */
fun mergePreviewText(m: ImportSummary): String =
    "Adds ${items(m.stockAdded)}" + (if (m.stockBinned > 0) " (plus ${items(m.stockBinned)} to Recently deleted)" else "") +
        " and ${m.productsAdded} new products." +
        (if (m.stockSkipped > 0) " ${m.stockSkipped} items are already here and are skipped." else "")

fun validateBackup(f: BackupFile): String? {
    if (f.format != BACKUP_FORMAT) return "unknown format"
    val rows = f.categories.size + f.products.size + f.stock.size + f.aliases.size + f.settings.size
    if (rows > BackupLimits.MAX_ROWS) return "too many rows"
    if (f.categories.isEmpty()) return "no categories"
    fun <T> dupes(xs: List<T>) = xs.size != xs.toSet().size
    if (dupes(f.categories.map { it.id })) return "repeated category id"
    if (dupes(f.categories.map { it.name.trim().lowercase() })) return "repeated category name"
    if (f.categories.any { it.name.isBlank() || it.name.length > FieldLimits.CATEGORY_NAME || it.emoji.length > FieldLimits.EMOJI }) return "bad category"
    val catIds = f.categories.map { it.id }.toSet()
    if (dupes(f.products.map { it.id })) return "repeated product id"
    if (dupes(f.products.mapNotNull { it.barcode })) return "repeated barcode"
    for (p in f.products) {
        if (p.name.isBlank()) return "a product has no name"
        if (listOf(p.name, p.brand, p.variant).any { it.trim().length > FieldLimits.TEXT } || (p.barcode?.length ?: 0) > FieldLimits.BARCODE) return "a product field is too long"
        if (p.categoryId !in catIds) return "a product's category is missing"
        if (p.officialImageUrl != null && !ImageLinks.isAllowed(p.officialImageUrl)) return "an image link isn't from Open Food Facts"
    }
    val productIds = f.products.map { it.id }.toSet()
    if (dupes(f.stock.map { it.id })) return "repeated item id"
    for (s in f.stock) {
        if (s.productId !in productIds) return "an item's product is missing"
        if (!s.qty.isFinite() || s.qty < 0) return "an item has a negative or invalid quantity"
        if ((s.useByDays ?: 0) < 0) return "an item has negative use-by days"
        if ((s.deletedAt ?: 0) < 0) return "an item has a bad deleted time"
        if (!plausibleDate(s.addedOn)) return "an item has a bad date"
        if (s.useByDate != null && !plausibleDate(s.useByDate)) return "an item has a bad use-by date"
        if (s.photo != null && !isSafePhotoEntry(s.photo)) return "an item has a bad photo name"
        if (s.note.length > FieldLimits.NOTE || (s.unit?.length ?: 0) > FieldLimits.UNIT) return "an item field is too long"
    }
    if (dupes(f.aliases.map { it.rawText })) return "repeated receipt alias"
    if (f.aliases.any { it.rawText.isBlank() || it.productId !in productIds }) return "a receipt alias points nowhere"
    if (dupes(f.settings.map { it.key })) return "repeated setting"
    if (f.settings.any { it.key.isBlank() || it.key.length > 100 || it.value.length > 500 }) return "a setting is invalid"
    return null
}
