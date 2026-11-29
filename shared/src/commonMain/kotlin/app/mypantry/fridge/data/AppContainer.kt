package app.mypantry.fridge.data

import app.mypantry.fridge.data.db.DriverFactory
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.data.backup.BackupPlatform
import app.mypantry.fridge.data.backup.BackupService
import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.lookup.BarcodeLookupService
import app.mypantry.fridge.data.lookup.KtorOffFetcher
import app.mypantry.fridge.data.lookup.OffFetcher
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** One per process: the platform creates it once (not per Activity/config change). */
class AppContainer(
    driverFactory: DriverFactory,
    backupPlatform: BackupPlatform = BackupPlatform.Unsupported,
    offFetcher: OffFetcher? = null,
    /** On-device text recognition (ML Kit on Android); none on other platforms yet. */
    val textReader: TextReader = TextReader.None,
    /** Makes smaller copies of big item photos (Android); none on other platforms yet. */
    photoShrinker: PhotoShrinker = PhotoShrinker.None,
    /** Receipt and checkout photos, in their own folder (files/receipts on Android), kept only until read. */
    receiptStore: PhotoStore = ReceiptImages.NoStore,
    /** Extras on the receipt screens that only a debug build supplies; always null in a release build. */
    val receiptExtras: app.mypantry.fridge.ui.ReceiptExtras? = null,
) {
    private val driver = driverFactory.create()
    val db = createDatabase(driver)
    val categories = CategoryRepo(db)
    val products = ProductRepo(db)
    val stock = StockRepo(db)
    val settings = SettingsRepo(db)
    val backup = BackupService(db, products, stock, settings, backupPlatform)
    /** The user's own item photos (app-private files). */
    val photos = backupPlatform.photos
    /** One-time shrink of big photos saved before shrinking existed (and after a restore). */
    val photoShrink = PhotoShrinkPass(stock, settings, photos, photoShrinker)
    /** Receipt photos waiting to be read; deleted on every way out ([ReceiptImages]). */
    val receiptImages = ReceiptImages(receiptStore)
    /** "Clear all data" (Settings). */
    val wipe = DataWipe(db, photos, receiptImages) {
        driver.execute(null, "VACUUM", 0) // deleted rows don't stay readable inside the file
    }
    /** The one network client, built on first use (a scan or a receipt photo suggestion), not at launch. */
    val network: OffFetcher by lazy { offFetcher ?: KtorOffFetcher(pantryHttpClient()) }
    /** Built on first scan. */
    val lookup by lazy {
        BarcodeLookupService(db, network) { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    }
}
