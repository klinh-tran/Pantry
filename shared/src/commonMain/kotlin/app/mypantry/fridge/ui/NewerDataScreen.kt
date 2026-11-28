package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.AppTheme
import app.mypantry.fridge.domain.Mood

/**
 * Shown instead of the app when the pantry was saved by a newer version (the database isn't
 * opened, so nothing changes). Installing the newer version again brings everything back.
 */
@Composable
fun NewerDataScreen(storedVersion: Long, supportedVersion: Long, onClose: () -> Unit) {
    val scheme = remember { themeColorScheme(AppTheme.Classic) }
    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = scheme.background) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Mascot(AppTheme.Classic, Mood.Calm, 120.dp)
                Text(
                    "This pantry was saved by a newer version of Pantry",
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                )
                Text(
                    "This copy of the app is older, so it can't open your items safely. Nothing has been changed: " +
                        "your items, photos and settings are all still here.",
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                )
                Text(
                    "Install the newer version of Pantry again to see them.",
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                Text(
                    "Saved data version $storedVersion · this app reads up to version $supportedVersion",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                Button(onClick = onClose) { Text("Close") }
            }
        }
    }
}
