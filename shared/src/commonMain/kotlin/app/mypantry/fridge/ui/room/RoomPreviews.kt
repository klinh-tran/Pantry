package app.mypantry.fridge.ui.room

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.PantryView
import app.mypantry.fridge.ui.ViewPreviewIcon
import kotlinx.datetime.LocalDate

// Previews only (Android Studio); no screenshot tests in this project.

private val previewToday = LocalDate(2026, 11, 28)

private fun sample(): List<PantryEntry> {
    var id = 0L
    fun e(name: String, emoji: String, loc: String?, qty: Double = 1.0, days: Int? = null) = (++id).let { i ->
        PantryEntry(
            StockItem(i, i, qty, null, previewToday, days?.toLong(), null, null, "", false, null, loc, i),
            Product(i, name, "", "", null, 1, null, null), "Other", emoji, 0,
        )
    }
    return listOf(
        e("Milk", "🥛", "fridge", 2.0, 1), e("Eggs", "🥛", "fridge", 6.0), e("Cheddar", "🥛", "fridge"),
        e("Chicken thighs", "🥩", "fridge", days = 2), e("Yoghurt", "🥛", "fridge", 4.0),
        e("Frozen peas", "🧊", "freezer"), e("Ice cream", "🧊", "freezer"),
        e("Bananas", "🥦", "counter", 5.0), e("Sourdough bread", "🍞", "counter"), e("Apples", "🥦", "counter", 3.0),
        e("Potatoes", "🥦", "under-counter"), e("Onions", "🥦", "under-counter"),
        e("Spaghetti", "🥫", "cupboard"), e("Basmati rice", "🥫", "cupboard"), e("Baked beans", "🥫", "cupboard", 3.0),
        e("Noodles", "🥫", "cupboard"), e("Crisps", "🍪", "cupboard"),
        e("Carrots", "🥦", "bag"), e("Sausages", "🥩", "bag"), e("Oat milk", "🧃", "bag"), e("Tea bags", "📦", "bag"),
    )
}

@Preview(widthDp = 412, heightDp = 760)
@Composable
private fun RoomPreview() = MaterialTheme {
    RoomScreen(sample(), previewToday, fullScreen = false, onToggleFullScreen = {}, onEdit = {}, onDelta = { _, _ -> }, onAdd = {},
        onMove = { _, _, _, _ -> }, onPutAway = {}, coachSeen = true, onCoachDone = {}, onReset = {})
}

/** Z Flip 5 cover screen size: the room must shrink and stay whole. */
@Preview(widthDp = 306, heightDp = 340)
@Composable
private fun RoomSmallPreview() = MaterialTheme {
    RoomScreen(sample(), previewToday, fullScreen = true, onToggleFullScreen = {}, onEdit = {}, onDelta = { _, _ -> }, onAdd = {},
        onMove = { _, _, _, _ -> }, onPutAway = {}, coachSeen = true, onCoachDone = {}, onReset = {})
}

@Preview(widthDp = 412, heightDp = 760)
@Composable
private fun RoomEmptyPreview() = MaterialTheme {
    RoomScreen(emptyList(), previewToday, fullScreen = false, onToggleFullScreen = {}, onEdit = {}, onDelta = { _, _ -> }, onAdd = {},
        onMove = { _, _, _, _ -> }, onPutAway = {}, coachSeen = true, onCoachDone = {}, onReset = {})
}

@Preview
@Composable
private fun ViewIconsPreview() = MaterialTheme {
    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PantryView.entries.forEach { ViewPreviewIcon(it) }
    }
}
