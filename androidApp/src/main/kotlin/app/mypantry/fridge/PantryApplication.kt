package app.mypantry.fridge

import android.app.Application
import app.mypantry.fridge.data.AndroidPhotoShrinker
import app.mypantry.fridge.data.AppContainer
import app.mypantry.fridge.data.MlKitTextReader
import app.mypantry.fridge.data.backup.androidBackupPlatform
import app.mypantry.fridge.data.db.AndroidDriverFactory
import app.mypantry.fridge.data.db.DataVersion
import app.mypantry.fridge.data.db.repairPreMergeRoomDatabase
import app.mypantry.fridge.data.db.storedSchemaVersion
import java.io.File

class PantryApplication : Application() {
    /** Created once per process, so folding/rotating doesn't open a second DB driver. */
    val container: AppContainer by lazy {
        // Debug builds wrap the reader to offer "copy recognised lines"; release builds get it as is.
        val (reader, receiptExtras) = BuildExtras.receiptReader(this, MlKitTextReader(this))
        AppContainer(
            AndroidDriverFactory(this), androidBackupPlatform(this), textReader = reader, receiptExtras = receiptExtras,
            photoShrinker = AndroidPhotoShrinker(File(filesDir, "photos")),
            receiptStore = app.mypantry.fridge.data.backup.receiptStore(this),
        )
    }

    /**
     * The saved data's schema version when it's newer than this app understands (an older APK was
     * installed over a newer one), else null. Then the database is never opened, so nothing changes.
     */
    val newerDataVersion: Long? by lazy {
        // A pre-merge Room "version 4" is repaired first, or the upgrade would crash on every launch.
        repairPreMergeRoomDatabase(this)
        storedSchemaVersion(this)?.takeIf { DataVersion.isNewer(it, DataVersion.supported) }
    }

    override fun onCreate() {
        super.onCreate()
        if (newerDataVersion == null) Thread { container.categories.seedIfEmpty() }.start()
    }
}
