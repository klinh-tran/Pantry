package app.mypantry.fridge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import app.mypantry.fridge.domain.AppTheme
import app.mypantry.fridge.domain.Mood
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.PantryView
import app.mypantry.fridge.domain.formatQty
import app.mypantry.fridge.domain.Stamp
import app.mypantry.fridge.domain.stampFor
import app.mypantry.fridge.domain.label
import app.mypantry.fridge.domain.matches
import app.mypantry.fridge.domain.eatSoonEntries
import app.mypantry.fridge.domain.MealIdea
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.datetime.LocalDate

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = AddButtonSpace.LIST_BOTTOM_DP.dp) // clear of the + button

@Composable
fun EmptyMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SearchStamp(query: String, entries: List<PantryEntry>) {
    val stamp = entries.stampFor(query) ?: return
    val cs = MaterialTheme.colorScheme
    val have = stamp is Stamp.Have
    Surface(
        color = if (have) cs.errorContainer else cs.surfaceVariant,
        contentColor = if (have) cs.onErrorContainer else cs.onSurfaceVariant,
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            if (stamp is Stamp.Have) "You have ${stamp.amounts.label()}! Don't buy" else "Not in your pantry",
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantryScreen(
    entries: List<PantryEntry>, view: PantryView?, today: LocalDate, query: String, onQuery: (String) -> Unit,
    onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit,
    showBackupReminder: Boolean = false, onBackUp: () -> Unit = {}, onDismissReminder: () -> Unit = {},
    actions: RowActions? = null,
    sauceOffer: List<app.mypantry.fridge.domain.SauceCandidate> = emptyList(),
    onMoveSauces: (Set<Long>) -> Unit = {}, onDismissSauces: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search your pantry") },
                trailingIcon = if (query.isNotEmpty()) ({ TextButton(onClick = { onQuery("") }) { Text("Clear") } }) else null,
            )
            SearchStamp(query, entries)
            if (sauceOffer.isNotEmpty() && query.isEmpty()) SauceOfferCard(sauceOffer, onMoveSauces, onDismissSauces)
            else if (showBackupReminder && query.isEmpty()) BackupReminderCard(onBackUp, onDismissReminder)
        }
        if (entries.isEmpty()) {
            EmptyMessage("Your pantry is empty.\nTap the + button to put something in.")
            return@Column
        }
        // Query already sorts by category, then name; groupBy keeps that order.
        val groups = entries.filter { it.matches(query) }.groupBy { it.product.categoryId }
        when (view) {
            null -> return@Column // setting not loaded yet; avoids flashing the wrong layout
            PantryView.Pages -> {
                if (groups.isNotEmpty()) PagesView(groups.values.toList(), today, query, onEdit, onDelta, actions)
                return@Column
            }
            PantryView.Scroll, PantryView.Room -> Unit // the room is drawn by App (RoomScreen)
        }
        LazyColumn(contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { (categoryId, group) ->
                val first = group.first()
                stickyHeader(key = "h$categoryId") {
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(first.categoryName, first.categoryEmoji)
                        Spacer(Modifier.width(10.dp))
                        Text(first.categoryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                items(group, key = { it.stock.id }) { e -> ActionItemCard(e, today, onEdit, onDelta, actions) }
            }
        }
    }
}

@Composable
fun EatSoonScreen(
    entries: List<PantryEntry>, today: LocalDate, onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit,
    actions: RowActions? = null,
) {
    val soon = entries.eatSoonEntries(today)
    if (soon.isEmpty()) {
        EmptyMessage(if (entries.isEmpty()) "Nothing to eat up yet." else "Nothing needs eating soon.")
        return
    }
    LazyColumn(contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(soon, key = { it.stock.id }) { e -> ActionItemCard(e, today, onEdit, onDelta, actions) }
    }
}

@Composable
fun IdeasScreen(
    theme: AppTheme, mood: Mood, soonCount: Int, entries: List<PantryEntry>, ideas: List<MealIdea>?,
    streak: Int, saved: Long, motion: Boolean,
) {
    val total = entries.sumOf { it.stock.qty }
    val clock by rememberClock(motion)
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Ideas and stats", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Demo "bob": up 3dp and back every 2.4s; still when motion is off.
                Box(Modifier.graphicsLayer { translationY = -3.dp.toPx() * (0.5f - 0.5f * cos(clock / 2.4f * 2f * PI.toFloat())) }) {
                    Mascot(theme, mood, 96.dp)
                }
                Spacer(Modifier.width(12.dp))
                Surface(
                    color = Color.White, contentColor = Color(0xFF2B2A33), shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.weight(1f),
                ) {
                    Text(
                        when (mood) {
                            Mood.Happy -> "Yum! Nice one, you are a star."
                            Mood.Worried -> "$soonCount things want eating soon!"
                            Mood.Calm -> "All cosy in here. ${formatQty(total)} goodies stocked."
                        },
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
        val top = ideas?.firstOrNull()
        // ideas == null: still working them out off the main thread, so show nothing rather than "no ideas".
        if (ideas != null && top == null) {
            item {
                Text(
                    if (entries.isEmpty()) "Add a few things and meal ideas will show up here."
                    else "No meal ideas from what you have yet. Add a few basics like eggs, pasta or rice.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else if (top != null) {
            item { IdeaCard(top, tonight = true) }
            if (ideas.size > 1) item { Text("More ideas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(ideas.drop(1), key = { it.recipe.name }) { IdeaCard(it, tonight = false) }
            item {
                Text(
                    "Assumes you have salt, oil and spices. Ideas use what's due soon first.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(streak.toString(), "day no-waste streak", Color(0xFFFFE3B8), Color(0xFF6B3E00), Modifier.weight(1f))
                StatTile(saved.toString(), "saved from the bin", Color(0xFFD7F0DC), Color(0xFF1D4A30), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun IdeaCard(idea: MealIdea, tonight: Boolean) {
    val bg = if (tonight) Color(0xFFEDE3FA) else MaterialTheme.colorScheme.surface
    val fg = if (tonight) Color(0xFF43286B) else MaterialTheme.colorScheme.onSurface
    Surface(
        color = bg, contentColor = fg, shape = RoundedCornerShape(20.dp),
        border = if (tonight) null else BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (tonight) Text("Tonight idea", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(LineIcons.recipe(idea.recipe.name), 32.dp)
                Spacer(Modifier.width(10.dp))
                Text(idea.recipe.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            val soon = idea.have.filter { it.dueSoon }
            if (soon.isNotEmpty()) {
                Text("Uses up soon: " + soon.joinToString { it.itemName }, fontWeight = FontWeight.Bold, color = if (tonight) fg else MaterialTheme.colorScheme.error)
            }
            Text("You have: " + idea.have.joinToString { "✓ ${it.itemName}" })
            if (idea.missing.isNotEmpty()) Text("Missing: " + idea.missing.joinToString { "✗ $it" })
            else Text("You have everything!", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, bg: Color, fg: Color, modifier: Modifier) {
    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(20.dp), modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}
