package app.mypantry.fridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.dotIndexAt
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.math.abs

private const val TURN_DEGREES = 58f // matches the demo's rotateY(58deg) page turn

/** Pages mode: one category per page, turned by swipe, arrows, or scrubbing the dots. */
@Composable
fun PagesView(
    groups: List<List<PantryEntry>>, today: LocalDate, query: String,
    onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit,
    actions: RowActions? = null,
) {
    val reduced = rememberReducedMotion()
    val pager = rememberPagerState { groups.size }
    val scope = rememberCoroutineScope()
    fun go(k: Int, animate: Boolean = true) {
        if (k !in groups.indices) return
        scope.launch { if (animate && !reduced) pager.animateScrollToPage(k) else pager.scrollToPage(k) }
    }

    // A new search starts again from the first page (but rotation/restore keeps the page).
    var lastQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != lastQuery) { lastQuery = query; pager.scrollToPage(0) }
    }

    Column(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),
            key = { groups[it].first().product.categoryId },
        ) { page ->
            val group = groups[page]
            // A clearly visible page (surface colour and outline, like the item cards), filling the space down to the arrows.
            Surface(
                shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, shadowElevation = 3.dp,
                border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp).graphicsLayer {
                    if (reduced) return@graphicsLayer
                    // -1 = page waiting on the right, 0 = centred, +1 = page leaving on the left.
                    val o = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                    transformOrigin = TransformOrigin(if (o < 0f) 0f else 1f, 0.5f) // hinge on the spine side
                    rotationY = -o * TURN_DEGREES
                    cameraDistance = 12f * density
                    alpha = 1f - 0.6f * abs(o)
                },
            ) {
                Column {
                    androidx.compose.foundation.layout.Row(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        CategoryBadge(group.first().categoryName, group.first().categoryEmoji, 32.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                        Text(group.first().categoryName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Swiping here turns the page, so rows keep only their TalkBack actions (and the item screen's buttons).
                        items(group, key = { it.stock.id }) { e -> ActionItemCard(e, today, onEdit, onDelta, actions, swipe = false) }
                    }
                }
            }
        }

        val current = pager.currentPage.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
        // Just above the bottom tabs (the + is in the top bar now).
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = AddButtonSpace.PAGES_BOTTOM_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArrowButton("‹", "Previous page", enabled = current > 0) { go(current - 1) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                ScrubDots(
                    count = groups.size, current = current,
                    labels = groups.map { "Go to ${it.first().categoryName}" },
                    onSelect = { k, animate -> go(k, animate) },
                )
                Text(
                    "${groups[current].first().categoryName} · ${current + 1}/${groups.size}",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, // wraps at large font, never "…"
                )
            }
            ArrowButton("›", "Next page", enabled = current < groups.size - 1) { go(current + 1) }
        }
    }
}

@Composable
private fun ArrowButton(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(width = 60.dp, height = 48.dp).semantics { contentDescription = description },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) { Text(glyph, fontSize = iconTextSize(24.dp), fontWeight = FontWeight.ExtraBold, modifier = Modifier.clearAndSetSemantics {}) }
}

/**
 * Instagram-style dots. Tap one to jump; press and slide across them to scrub through pages.
 * Each dot is also a separate accessibility target ("Go to Dairy & eggs").
 */
@Composable
private fun ScrubDots(count: Int, current: Int, labels: List<String>, onSelect: (Int, Boolean) -> Unit) {
    if (count <= 1) return
    val select by rememberUpdatedState(onSelect)
    Row(
        Modifier.widthIn(max = (22 * count).dp).fillMaxWidth().height(48.dp).pointerInput(count) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var last = dotIndexAt(down.position.x, size.width.toFloat(), count)
                select(last, true)
                down.consume()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val k = dotIndexAt(change.position.x, size.width.toFloat(), count)
                    if (k != last) { last = k; select(k, false) } // instant while scrubbing
                    change.consume()
                }
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cs = MaterialTheme.colorScheme
        repeat(count) { k ->
            val isCurrent = k == current
            Box(
                Modifier.weight(1f).fillMaxSize().semantics {
                    contentDescription = labels[k]; role = Role.Tab; selected = isCurrent
                    onClick { select(k, true); true }
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(if (isCurrent) 11.dp else 7.dp).clip(CircleShape)
                        .background(if (isCurrent) cs.primary else cs.outline),
                )
            }
        }
    }
}
