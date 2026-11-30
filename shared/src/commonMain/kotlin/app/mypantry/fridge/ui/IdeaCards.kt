package app.mypantry.fridge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.Idea
import app.mypantry.fridge.domain.IdeaCuisine
import app.mypantry.fridge.domain.IdeaKind

/** The agreed green (as the "saved from the bin" tile). */
private val TagBg = Color(0xFFD7F0DC)
private val TagFg = Color(0xFF1D4A30)

/** All / Vietnamese / Everyday UK; wraps onto a second line with large text. Each chip is at least 48 dp tall. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CuisineFilter(selected: IdeaCuisine, onSelect: (IdeaCuisine) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Ideas from" },
    ) {
        IdeaCuisine.entries.forEach { c ->
            FilterChip(
                selected = c == selected, onClick = { onSelect(c) },
                label = { Text(c.label, fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TagBg, selectedLabelColor = TagFg),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

/** Classic / Improvised / Everyday, in the agreed green. */
@Composable
private fun KindTag(kind: IdeaKind) {
    Surface(color = TagBg, contentColor = TagFg, shape = RoundedCornerShape(50)) {
        Text(kind.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

/**
 * One idea: what you have and what's missing; tap to see the sauces, a short note and the source.
 * Improvised ideas say "Source: none" and are never called traditional.
 */
@Composable
fun IdeaCard(idea: Idea, tonight: Boolean) {
    var open by rememberSaveable(idea.id) { mutableStateOf(false) }
    val bg = if (tonight) Color(0xFFEDE3FA) else MaterialTheme.colorScheme.surface
    val fg = if (tonight) Color(0xFF43286B) else MaterialTheme.colorScheme.onSurface
    Surface(
        color = bg, contentColor = fg, shape = RoundedCornerShape(20.dp),
        border = if (tonight) null else BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Column(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (open) "Hide sauces and source" else "Show sauces and source") { open = !open }
                    .semantics(mergeDescendants = true) { stateDescription = if (open) "Expanded" else "Collapsed" }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (tonight) Text("Tonight idea", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(idea.icon?.let(LineIcons::of) ?: LineIcons.Utensils, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(idea.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        idea.viName?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
                        KindTag(idea.kind)
                    }
                }
                val soon = (idea.have + idea.saucesHave).filter { it.dueSoon }
                if (soon.isNotEmpty()) {
                    Text("Uses up soon: " + soon.joinToString { it.itemName }, fontWeight = FontWeight.Bold, color = if (tonight) fg else MaterialTheme.colorScheme.error)
                }
                Text("You have: " + idea.have.joinToString { "✓ ${it.itemName}" })
                if (idea.missing.isNotEmpty()) Text("Missing: " + idea.missing.joinToString { "✗ $it" })
                else Text(if (idea.kind == IdeaKind.Everyday) "You have everything!" else "You have the main ingredients!", fontWeight = FontWeight.Bold)
                Text(
                    if (open) "Hide details" else "Sauces and source",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (tonight) fg else TagFg,
                )
            }
            if (open) IdeaDetails(idea, fg)
        }
    }
}

@Composable
private fun IdeaDetails(idea: Idea, fg: Color) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (idea.saucesHave.isNotEmpty()) Text("Sauces you have: " + idea.saucesHave.joinToString { "✓ ${it.itemName}" })
        if (idea.saucesMissing.isNotEmpty()) Text("Sauces missing: " + idea.saucesMissing.joinToString { "✗ $it" })
        idea.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        val source = idea.source
        if (source != null) {
            val uri = LocalUriHandler.current
            TextButton(
                onClick = { runCatching { uri.openUri(source.url) } }, // no browser: nothing happens
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Source: ${source.site}, opens in your browser" },
            ) { Text("Source: ${source.site}", fontWeight = FontWeight.Bold, color = if (fg == MaterialTheme.colorScheme.onSurface) TagFg else fg) }
        } else {
            Text(
                when (idea.kind) {
                    IdeaKind.Improvised -> "Source: none. An improvised idea from what you have, not a traditional recipe."
                    else -> "Source: none. An everyday UK home meal."
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
