package app.mypantry.fridge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.AppTheme
import app.mypantry.fridge.domain.Mood
import app.mypantry.fridge.domain.PantryView
import app.mypantry.fridge.domain.ThemeChoice

@Composable
fun SettingsScreen(
    view: PantryView, onView: (PantryView) -> Unit,
    theme: ThemeChoice, autoNow: AppTheme, onTheme: (ThemeChoice) -> Unit,
    fallingFx: Boolean, onFallingFx: (Boolean) -> Unit,
    photoSuggest: Boolean = true, onPhotoSuggest: (Boolean) -> Unit = {},
    backup: @Composable () -> Unit = {},
    onOpenBin: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Header("Pantry view")
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ViewOption("Scroll", "Every category in one list. Scroll up and down.", PantryView.Scroll, view == PantryView.Scroll) {
                onView(PantryView.Scroll)
            }
            ViewOption("Pages", "Swipe left and right like turning a book. One category per page.", PantryView.Pages, view == PantryView.Pages) {
                onView(PantryView.Pages)
            }
            ViewOption("Kitchen room", "Drag food between shelves, like real life.", PantryView.Room, view == PantryView.Room) {
                onView(PantryView.Room)
            }
        }

        Header("Theme", top = 20.dp)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(theme == ThemeChoice.Auto, { onTheme(ThemeChoice.Auto) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mascot(autoNow, Mood.Calm, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Auto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Follows UK and Vietnam festivals. Right now: ${autoNow.title}.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            AppTheme.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { t ->
                        val selected = (theme as? ThemeChoice.Fixed)?.theme == t
                        Choice(selected, { onTheme(ThemeChoice.Fixed(t)) }, Modifier.weight(1f), border = Color(t.accent)) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Mascot(t, Mood.Calm, 64.dp)
                                Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(t.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Header("Effects", top = 20.dp)
        Surface(
            shape = RoundedCornerShape(22.dp), color = Color.White,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().toggleable(value = fallingFx, role = Role.Switch, onValueChange = onFallingFx),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Falling effects", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Snowflakes, lì xì, mooncakes, candy, fireworks or eggs over the screen. Off when the system asks for less motion.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = fallingFx, onCheckedChange = null)
            }
        }
        Header("Receipts", top = 20.dp)
        Surface(
            shape = RoundedCornerShape(22.dp), color = Color.White,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().toggleable(value = photoSuggest, role = Role.Switch, onValueChange = onPhotoSuggest),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Photo suggestions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Offers a pack photo for branded receipt lines. Product names are sent to Open Food Facts; you can turn this off.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = photoSuggest, onCheckedChange = null)
            }
        }

        Header("Backup", top = 20.dp)
        backup()

        Header("Recently deleted", top = 20.dp)
        androidx.compose.material3.OutlinedButton(onClick = onOpenBin, modifier = Modifier.fillMaxWidth()) { Text("Recently deleted ›") }
        Text(app.mypantry.fridge.domain.BIN_NOTE, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

        Header("About & credits", top = 20.dp)
        AboutCredits()

        Text("You can change all of this any time.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 24.dp))
    }
}

private const val OPEN_FOOD_FACTS_URL = "https://openfoodfacts.org"

/** Attribution: Open Food Facts (ODbL data, CC BY-SA images), ML Kit, bundled libraries. Opens a link only when tapped. */
@Composable
private fun AboutCredits() {
    val cs = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    Surface(
        shape = RoundedCornerShape(22.dp), color = Color.White,
        border = BorderStroke(2.dp, cs.outlineVariant), modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Product data from Open Food Facts (ODbL), openfoodfacts.org",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = cs.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = "Open openfoodfacts.org") { runCatching { uri.openUri(OPEN_FOOD_FACTS_URL) } }
                    .padding(vertical = 12.dp),
            )
            Credit("Product images from Open Food Facts are under CC BY-SA. Thank you to all its contributors.")
            Credit("Barcode and text reading: Google ML Kit (ML Kit Terms of Service). It runs on the phone; ML Kit sends usage metrics to Google.")
            Credit("Open-source libraries: Kotlin, Compose Multiplatform, AndroidX, CameraX, SQLDelight, Ktor, OkHttp, Okio, Coil, kotlinx and other Apache-2.0 libraries (Apache License 2.0); SLF4J (MIT); parts of CameraX (BSD).")
            Credit("Google Play services libraries used by ML Kit: play-services-base, play-services-basement, play-services-tasks and odml:image (Android Software Development Kit License).")
            Credit("The mascots and app icons are original artwork made for this project.")
            Credit("All rights reserved. Personal use only. Built with Claude Code.")
        }
    }
}

@Composable
private fun Credit(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Header(text: String, top: androidx.compose.ui.unit.Dp = 0.dp) =
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = top, bottom = 8.dp))

@Composable
private fun Choice(
    selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    border: Color = MaterialTheme.colorScheme.primary, content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp), color = Color.White,
        border = BorderStroke(3.dp, if (selected) border else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        content = content,
    )
}

@Composable
private fun ViewOption(title: String, description: String, preview: PantryView, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant),
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(8.dp))
            ViewPreviewIcon(preview)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
    }
}
