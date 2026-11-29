package app.mypantry.fridge

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import app.mypantry.fridge.data.db.DataVersion
import app.mypantry.fridge.ui.LocalReceiptExtras
import app.mypantry.fridge.ui.NewerDataScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // All themes have light backgrounds, so keep system-bar icons dark even in system dark mode.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        val app = application as PantryApplication
        val newer = app.newerDataVersion
        if (newer != null) {
            // Saved by a newer Pantry: explain, and leave the data untouched (the database isn't opened).
            setContent { NewerDataScreen(newer, DataVersion.supported, onClose = ::finish) }
            return
        }
        val container = app.container
        setContent {
            CompositionLocalProvider(LocalReceiptExtras provides container.receiptExtras) { App(container) }
        }
    }
}
