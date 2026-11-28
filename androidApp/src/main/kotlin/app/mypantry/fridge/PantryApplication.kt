package app.mypantry.fridge

import android.app.Application
import app.mypantry.fridge.data.AppContainer
import app.mypantry.fridge.data.MlKitTextReader
import app.mypantry.fridge.data.backup.androidBackupPlatform
import app.mypantry.fridge.data.db.AndroidDriverFactory

class PantryApplication : Application() {
    /** Created once per process, so folding/rotating doesn't open a second DB driver. */
    val container: AppContainer by lazy { AppContainer(AndroidDriverFactory(this), androidBackupPlatform(this), textReader = MlKitTextReader(this)) }

    override fun onCreate() {
        super.onCreate()
        Thread { container.categories.seedIfEmpty() }.start()
    }
}
