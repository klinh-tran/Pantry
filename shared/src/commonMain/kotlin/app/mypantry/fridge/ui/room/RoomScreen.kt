package app.mypantry.fridge.ui.room

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.RoomGeometry
import app.mypantry.fridge.domain.RoomGeometry.Rect
import app.mypantry.fridge.domain.RoomLayout
import app.mypantry.fridge.domain.RoomTile
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.foodIconFor
import app.mypantry.fridge.domain.formatQty
import app.mypantry.fridge.domain.roomLayout
import app.mypantry.fridge.ui.ItemCard
import app.mypantry.fridge.ui.iconTextSize
import app.mypantry.fridge.ui.imageOrder
import app.mypantry.fridge.ui.rememberReducedMotion
import coil3.compose.AsyncImage
import kotlinx.datetime.LocalDate

/** The room's own warm kitchen colours: the same in every festival theme (only the app chrome follows the theme). */
private object Kitchen {
    val Wall = Color(0xFFF3E4CF)
    val Ink = Color(0xFF3A2F26)
    val Wood = Color(0xFFC79B66)
    val WoodFrame = Color(0xFFB98F5E)
    val WoodInside = Color(0xFFEFDFC4)
    val WoodShelf = Color(0xFFC9A97A)
    val FridgeBody = Color(0xFF20252A)
    val FridgeInside = Color(0xFFF4FAFB)
    val FridgeShelf = Color(0xFFCCDDE2)
    val FreezerInside = Color(0xFFDCEBF6)
    val FreezerShelf = Color(0xFFB9D2E6)
    val Tiles = Color(0xFFF8F0E3)
    val TileLine = Color(0xFFE6D9C3)
    val Worktop = Color(0xFFC79A63)
    val WorktopEdge = Color(0xFFDDB27B)
    val White = Color(0xFFECE8DF)
    val UnderInside = Color(0xFFDCD5C7)
    val UnderShelf = Color(0xFFC4BBA8)
    val Plinth = Color(0xFF8C8478)
    val Bag = Color(0xFFC9A06A)
    val BagTop = Color(0xFFB58A55)
    val Floor = Color(0xFFD2AF80)
    val Alert = Color(0xFFD9694F)
    val Steel = Brush.linearGradient(listOf(Color(0xFF4A525A), Color(0xFF2A2F34)), start = Offset.Zero, end = Offset(0.94f * 200, 0.34f * 200))
    val Handle = listOf(Color(0xFF7F878D), Color(0xFFE8ECEF), Color(0xFF7F878D))
    val Label = Color(0xFFFFFAF0).copy(alpha = 0.92f)
}

/** Where a box sits in the 390 x 844 design space (1 design px = 1 dp before scaling). */
private fun Modifier.at(x: Float, y: Float, w: Float, h: Float) = offset(x.dp, y.dp).size(w.dp, h.dp)
private fun Modifier.at(r: Rect) = at(r.x, r.y, r.w, r.h)

private enum class DoorKind(val squash: Float) { Wood(0.04f), SteelLeft(0.1f), SteelRight(0.1f), Drawer(0.04f), White(0.07f) }
private enum class Hinge { Left, Right, Bottom }

/** One door (or drawer) of a zone, at the demo's position; [knobX] places the knob or handle. */
private data class Door(val zone: Zone, val kind: DoorKind, val r: Rect, val hinge: Hinge, val shape: Shape, val knobX: Float = 0f) {
    /** The strip that closes an open door: its hinge edge (the drawer's front). */
    val closeStrip: Rect get() = when (hinge) {
        Hinge.Bottom -> Rect(r.x, r.bottom - 36f, r.w, 36f)
        Hinge.Right -> Rect(r.right - 34f, r.y, 34f, r.h)
        Hinge.Left -> Rect(r.x, r.y, 34f, r.h)
    }
}

private val doors = listOf(
    Door(Zone.Cupboard, DoorKind.Wood, Rect(14f, 76f, 181f, 176f), Hinge.Left, RoundedCornerShape(18.dp, 3.dp, 3.dp, 18.dp), 158f),
    Door(Zone.Cupboard, DoorKind.Wood, Rect(195f, 76f, 181f, 176f), Hinge.Right, RoundedCornerShape(3.dp, 18.dp, 18.dp, 3.dp), 10f),
    Door(Zone.Fridge, DoorKind.SteelLeft, Rect(14f, 262f, 91f, 286f), Hinge.Left, RoundedCornerShape(20.dp, 3.dp, 3.dp, 3.dp)),
    Door(Zone.Fridge, DoorKind.SteelRight, Rect(105f, 262f, 91f, 286f), Hinge.Right, RoundedCornerShape(3.dp, 20.dp, 3.dp, 3.dp)),
    Door(Zone.Freezer, DoorKind.Drawer, Rect(14f, 552f, 182f, 210f), Hinge.Bottom, RoundedCornerShape(4.dp, 4.dp, 22.dp, 22.dp)),
    Door(Zone.UnderCounter, DoorKind.White, Rect(206f, 462f, 85f, 140f), Hinge.Left, RoundedCornerShape(0.dp, 0.dp, 0.dp, 4.dp), 71f),
    Door(Zone.UnderCounter, DoorKind.White, Rect(291f, 462f, 85f, 140f), Hinge.Right, RoundedCornerShape(0.dp, 0.dp, 4.dp, 0.dp), 9f),
)

/** Zones with doors; the counter and bag are open. Like the demo, the fridge starts open. */
private val doorZones = listOf(Zone.Cupboard, Zone.Fridge, Zone.Freezer, Zone.UnderCounter)

/**
 * The kitchen room (ROOM_SPEC.md): the demo's 390 x 844 room, scaled as one piece to fit the
 * space it gets (shape kept, nothing clipped, taps scale with it). Look only for now: tap a door to
 * open or close it, tap an item to edit it, "+N" lists a full zone. Dragging comes later.
 */
@Composable
fun RoomScreen(
    entries: List<PantryEntry>, today: LocalDate, fullScreen: Boolean,
    onToggleFullScreen: () -> Unit, onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit, onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = remember(entries, today) { roomLayout(entries, today) }
    var open by rememberSaveable { mutableStateOf(listOf(Zone.Fridge.stored)) }
    var sheetZone by rememberSaveable { mutableStateOf<String?>(null) }
    val reduced = rememberReducedMotion()

    Column(modifier.fillMaxSize()) {
        if (!fullScreen) {
            Text(
                if (entries.size == 1) "1 item" else "${entries.size} items",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            val scale = RoomGeometry.fitScale(maxWidth.value, maxHeight.value)
            val roomW = (RoomGeometry.WIDTH * scale).dp
            val roomH = (RoomGeometry.HEIGHT * scale).dp
            Box(Modifier.size(roomW, roomH).clipToBounds()) {
                ScaledRoom(scale) {
                    Room(
                        layout, isOpen = { it.stored in open },
                        onToggle = { z -> open = if (z.stored in open) open - z.stored else open + z.stored },
                        animate = !reduced, onEdit = onEdit, onMore = { sheetZone = it.stored },
                    )
                }
                // Controls at real size on top of the room: always 48 dp, whatever the room's scale.
                FullScreenButton(fullScreen, onToggleFullScreen, Modifier.align(Alignment.TopEnd).padding(4.dp))
                val floorMid = (RoomGeometry.HEIGHT - 31f) * scale
                AddPill(onAdd, Modifier.align(Alignment.TopCenter).offset(y = minOf(floorMid.dp - 24.dp, roomH - 48.dp)))
            }
        }
    }

    Zone.fromStored(sheetZone)?.let { zone ->
        ZoneSheet(zone, layout.overflow(zone)?.all ?: layout.inZone(zone).map { it.entry }, today,
            onDismiss = { sheetZone = null }, onEdit = { sheetZone = null; onEdit(it) }, onDelta = onDelta)
    }
}

/** Lays the room out at its design size, then draws and hit-tests it scaled by [scale] from the top left. */
@Composable
private fun ScaledRoom(scale: Float, content: @Composable () -> Unit) {
    Box(
        Modifier.layout { measurable, _ ->
            val p = measurable.measure(Constraints.fixed(RoomGeometry.WIDTH.dp.roundToPx(), RoomGeometry.HEIGHT.dp.roundToPx()))
            layout((p.width * scale).toInt(), (p.height * scale).toInt()) {
                p.placeWithLayer(0, 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
            }
        },
    ) { content() }
}

@Composable
private fun Room(
    layout: RoomLayout, isOpen: (Zone) -> Boolean, onToggle: (Zone) -> Unit, animate: Boolean,
    onEdit: (PantryEntry) -> Unit, onMore: (Zone) -> Unit,
) {
    Box(Modifier.size(RoomGeometry.WIDTH.dp, RoomGeometry.HEIGHT.dp).background(Kitchen.Wall)) {
        Furniture(bagCount = layout.inZone(Zone.Bag).size + (layout.overflow(Zone.Bag)?.hidden ?: 0))
        // One door node each (so the hinge animates both ways): open doors sit under the food,
        // squashed to their hinge with an edge strip that closes them; closed doors cover their zone.
        doors.forEach { d ->
            val o = isOpen(d.zone)
            key(d) { DoorView(d, o, animate, layout, onToggle, Modifier.zIndex(if (o) 0f else 3f)) }
            if (o) CloseStrip(d, first = doors.first { it.zone == d.zone } == d, onToggle)
        }
        layout.tiles.forEach { t ->
            key(t.entry.stock.id) { ItemTile(t, hiddenBehindDoor = t.zone in doorZones && !isOpen(t.zone), onEdit) }
        }
        layout.overflows.forEach { o ->
            MoreChip(o.zone, o.hidden, o.slot, hiddenBehindDoor = o.zone in doorZones && !isOpen(o.zone)) { onMore(o.zone) }
        }
    }
}

/** Everything that doesn't move: the cupboard, fridge, freezer, counter, under-counter cupboard, bag and floor. */
@Composable
private fun Furniture(bagCount: Int) {
    fun Modifier.fill(c: Color, r: Dp = 0.dp) = background(c, RoundedCornerShape(r))
    // Wall cupboard
    Box(Modifier.at(14f, 76f, 362f, 176f).fill(Kitchen.WoodFrame, 18.dp))
    Box(Modifier.at(22f, 84f, 346f, 160f).fill(Kitchen.WoodInside, 12.dp))
    Box(Modifier.at(22f, 158f, 346f, 6f).fill(Kitchen.WoodShelf))
    Box(Modifier.at(22f, 236f, 346f, 6f).fill(Kitchen.WoodShelf))
    // Fridge-freezer
    Box(Modifier.at(14f, 262f, 182f, 500f).fill(Kitchen.FridgeBody, 22.dp))
    Box(Modifier.at(24f, 272f, 162f, 272f).fill(Kitchen.FridgeInside, 14.dp))
    listOf(352f, 440f, 528f).forEach { Box(Modifier.at(24f, it, 162f, 6f).fill(Kitchen.FridgeShelf)) }
    Box(Modifier.at(24f, 556f, 162f, 196f).fill(Kitchen.FreezerInside, 14.dp))
    listOf(632f, 726f).forEach { Box(Modifier.at(24f, it, 162f, 8f).fill(Kitchen.FreezerShelf)) }
    // Counter: tiled wall, open shelf, worktop
    Box(
        Modifier.at(206f, 280f, 170f, 166f).clip(RoundedCornerShape(8.dp)).background(Kitchen.Tiles).drawBehind {
            val step = 28.dp.toPx()
            var x = 0f
            while (x < size.width) { drawRect(Kitchen.TileLine, Offset(x, 0f), androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)); x += step }
            var y = 0f
            while (y < size.height) { drawRect(Kitchen.TileLine, Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())); y += step }
        },
    )
    Box(Modifier.at(206f, 360f, 170f, 8f).fill(Kitchen.Worktop, 3.dp))
    Box(Modifier.at(202f, 446f, 178f, 16f).fill(Kitchen.Worktop, 5.dp)) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(Kitchen.WorktopEdge, RoundedCornerShape(5.dp, 5.dp, 0.dp, 0.dp)))
    }
    // Under-counter cupboard
    Box(Modifier.at(206f, 462f, 170f, 140f).background(Kitchen.White, RoundedCornerShape(0.dp, 0.dp, 4.dp, 4.dp)))
    Box(Modifier.at(212f, 468f, 158f, 130f).fill(Kitchen.UnderInside, 4.dp))
    Box(Modifier.at(212f, 592f, 158f, 6f).fill(Kitchen.UnderShelf))
    Box(Modifier.at(206f, 602f, 170f, 8f).fill(Kitchen.Plinth))
    // Shopping bag
    Box(Modifier.at(208f, 644f, 166f, 124f).background(Kitchen.Bag, RoundedCornerShape(6.dp, 6.dp, 10.dp, 10.dp)))
    Box(Modifier.at(208f, 644f, 166f, 12f).background(Kitchen.BagTop, RoundedCornerShape(6.dp, 6.dp, 0.dp, 0.dp)))
    Box(Modifier.at(208f, 656f, 12f, 112f).background(Color(0x1F503214)))
    Box(Modifier.at(362f, 656f, 12f, 112f).background(Color(0x1F503214)))
    // Floor
    Box(Modifier.at(0f, 782f, 390f, 62f).background(Kitchen.Floor))
    if (bagCount > 0) {
        Box(
            Modifier.at(354f, 632f, 24f, 24f).background(Kitchen.Alert, CircleShape).border(2.dp, Color.White, CircleShape)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { Text("$bagCount", color = Color.White, fontSize = iconTextSize(12.dp), fontWeight = FontWeight.ExtraBold) }
    }
}

/** A door, squashed towards its hinge when open (~0.2 s; at once with reduced motion). */
@Composable
private fun DoorView(d: Door, open: Boolean, animate: Boolean, layout: RoomLayout, onToggle: (Zone) -> Unit, modifier: Modifier) {
    val p by animateFloatAsState(if (open) 1f else 0f, if (animate) tween(200) else snap(), label = "door")
    val squash = 1f - p * (1f - d.kind.squash)
    val first = doors.first { it.zone == d.zone } == d
    val label = "Open ${d.zone.title}"
    Box(
        modifier.at(d.r)
            .graphicsLayer {
                transformOrigin = when (d.hinge) {
                    Hinge.Left -> TransformOrigin(0f, 0.5f)
                    Hinge.Right -> TransformOrigin(1f, 0.5f)
                    Hinge.Bottom -> TransformOrigin(0.5f, 1f)
                }
                if (d.hinge == Hinge.Bottom) scaleY = squash else scaleX = squash
            }
            .clip(d.shape)
            .then(if (d.kind == DoorKind.Wood) Modifier.background(Kitchen.Wood) else if (d.kind == DoorKind.White) Modifier.background(Kitchen.White) else Modifier.background(Kitchen.Steel))
            .border(1.dp, Color.White.copy(alpha = 0.12f), d.shape)
            .then(
                // Both halves open the zone; only the first is announced, so TalkBack says it once.
                if (open) Modifier.clearAndSetSemantics {}
                else if (first) Modifier.clickable(onClickLabel = label, role = Role.Button) { onToggle(d.zone) }.semantics { contentDescription = label }
                else Modifier.clickable { onToggle(d.zone) }.clearAndSetSemantics {},
            ),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - p }) { DoorFace(d, layout) }
    }
}

@Composable
private fun DoorFace(d: Door, layout: RoomLayout) {
    when (d.kind) {
        DoorKind.Wood -> {
            Box(Modifier.offset(12.dp, 12.dp).size((d.r.w - 24).dp, (d.r.h - 24).dp).border(2.dp, Color(0x38503214), RoundedCornerShape(8.dp)))
            Box(Modifier.offset(d.knobX.dp, 80.dp).size(12.dp).background(Color(0xFF6B4A2B), CircleShape))
        }
        DoorKind.SteelLeft -> {
            FridgeDisplay(layout, Modifier.offset(7.dp, 14.dp).size(77.dp, 168.dp))
            Box(Modifier.offset(78.dp, 196.dp).size(6.dp, 70.dp).background(Brush.horizontalGradient(Kitchen.Handle), RoundedCornerShape(3.dp)))
        }
        DoorKind.SteelRight ->
            Box(Modifier.offset(7.dp, 130.dp).size(6.dp, 130.dp).background(Brush.horizontalGradient(Kitchen.Handle), RoundedCornerShape(3.dp)))
        DoorKind.Drawer ->
            Box(Modifier.offset(46.dp, 14.dp).size(90.dp, 8.dp).background(Brush.verticalGradient(Kitchen.Handle), RoundedCornerShape(4.dp)))
        DoorKind.White ->
            Box(Modifier.offset(d.knobX.dp, 18.dp).size(5.dp, 36.dp).background(Color(0xFF9AA0A5), RoundedCornerShape(3.dp)))
    }
}

/** The fridge door's little screen: a peek at what's inside and how many things to eat soon. */
@Composable
private fun FridgeDisplay(layout: RoomLayout, modifier: Modifier) {
    val inside = layout.inZone(Zone.Fridge).take(6)
    val soon = layout.soon
    Box(modifier.background(Color(0xFF0E1215), RoundedCornerShape(9.dp)).border(1.dp, Color(0xFF3A4248), RoundedCornerShape(9.dp))) {
        Column(Modifier.offset(6.dp, 8.dp).size(65.dp, 86.dp).background(Color(0xFF1D2A33), RoundedCornerShape(7.dp)).padding(start = 4.dp, top = 3.dp)) {
            Text("Inside", color = Color(0xFF9FD8F0), fontSize = iconTextSize(11.dp), fontWeight = FontWeight.Bold)
            inside.chunked(3).forEach { row ->
                Row { row.forEach { t -> FoodPicture(t.entry, 19.dp, photos = false) } }
            }
        }
        Column(Modifier.offset(6.dp, 102.dp).size(65.dp, 58.dp).background(Color(0xFF33231F), RoundedCornerShape(7.dp)).padding(start = 6.dp, top = 3.dp)) {
            Text("Eat soon", color = Color(0xFFFFB59E), fontSize = iconTextSize(11.dp), fontWeight = FontWeight.Bold)
            Text("$soon", color = Color.White, fontSize = iconTextSize(24.dp), fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** The hinge-edge strip of an open door: tap to close (under the food, so items always win). */
@Composable
private fun CloseStrip(d: Door, first: Boolean, onToggle: (Zone) -> Unit) {
    val label = "Close ${d.zone.title}"
    Box(
        Modifier.zIndex(0.5f).at(d.closeStrip).then(
            if (first) Modifier.clickable(onClickLabel = label, role = Role.Button) { onToggle(d.zone) }.semantics { contentDescription = label }
            else Modifier.clickable { onToggle(d.zone) }.clearAndSetSemantics {},
        ),
    )
}

/** What TalkBack says for a tile, e.g. "Milk, Cravendale, in Fridge, 2, eat soon". */
internal fun tileDescription(t: RoomTile): String = buildList {
    add(t.entry.product.name)
    t.entry.product.brand.takeIf { it.isNotBlank() }?.let(::add)
    add("in ${t.zone.title}")
    if (t.entry.stock.qty != 1.0) add(formatQty(t.entry.stock.qty))
    if (t.soon) add("eat soon")
}.joinToString(", ")

/** An item on a shelf. Its hit area is its whole slot; slots never overlap (RoomGeometry). */
@Composable
private fun ItemTile(t: RoomTile, hiddenBehindDoor: Boolean, onEdit: (PantryEntry) -> Unit) {
    val desc = tileDescription(t)
    Box(
        Modifier.zIndex(1f).at(t.slot).then(
            if (hiddenBehindDoor) Modifier.clearAndSetSemantics {}
            else Modifier.clickable(onClickLabel = "Edit", role = Role.Button) { onEdit(t.entry) }.clearAndSetSemantics {
                contentDescription = desc; role = Role.Button
            },
        ),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            FoodPicture(t.entry, 46.dp, photos = true)
            Text(
                t.entry.product.name, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                color = Kitchen.Ink, fontSize = iconTextSize(11.dp), fontWeight = FontWeight.Bold,
                modifier = Modifier.widthIn(max = 54.dp).background(Kitchen.Label, RoundedCornerShape(7.dp)).padding(horizontal = 3.dp),
            )
        }
        if (t.soon) {
            Box(Modifier.offset(40.dp, 2.dp).size(10.dp).background(Kitchen.Alert, CircleShape).border(2.dp, Color.White, CircleShape))
        }
        if (t.entry.stock.qty > 1.0) {
            Box(
                Modifier.offset(1.dp, 0.dp).heightIn(min = 18.dp).widthIn(min = 20.dp).background(Kitchen.Ink, RoundedCornerShape(9.dp)).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) { Text(formatQty(t.entry.stock.qty), color = Color.White, fontSize = iconTextSize(11.dp), fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/**
 * A tile's picture: the item's photo or Open Food Facts image (following its photo choice), else
 * a drawn food picture matched by name, else the category emoji. A failed image load falls through.
 */
@Composable
private fun FoodPicture(e: PantryEntry, size: Dp, photos: Boolean) {
    var failed by remember(e.product.officialImageUrl, e.stock.userPhotoPath) { mutableStateOf(setOf<String>()) }
    val model = if (photos) {
        imageOrder(e.product.officialImageUrl, e.stock.userPhotoPath, e.stock.showOwnPhoto).firstOrNull { it !in failed }
    } else null
    val icon = remember(e.product.name) { foodIconFor(e.product.name) }
    when {
        model != null -> AsyncImage(
            model = model, contentDescription = null, contentScale = ContentScale.Crop,
            onError = { failed = failed + model },
            modifier = Modifier.padding(bottom = 2.dp).size(size - 2.dp).clip(RoundedCornerShape(10.dp))
                .border(2.dp, Color.White, RoundedCornerShape(10.dp)),
        )
        icon != null -> Image(rememberVectorPainter(RoomArt.icon(icon)), contentDescription = null, modifier = Modifier.size(size))
        else -> Box(
            Modifier.size(size).padding(size / 10).background(Color.White.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(e.categoryEmoji, fontSize = iconTextSize(size * 0.45f)) }
    }
}

/** "+N" in a full zone's last slot: opens the list of everything in that zone. */
@Composable
private fun MoreChip(zone: Zone, hidden: Int, slot: Rect, hiddenBehindDoor: Boolean, onClick: () -> Unit) {
    val desc = "$hidden more in ${zone.title}. Show all"
    Box(
        Modifier.zIndex(1f).at(slot).then(
            if (hiddenBehindDoor) Modifier.clearAndSetSemantics {}
            else Modifier.clickable(role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = desc; role = Role.Button },
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(44.dp).background(Kitchen.Ink, CircleShape).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text("+$hidden", color = Color.White, fontSize = iconTextSize(14.dp), fontWeight = FontWeight.ExtraBold)
        }
    }
}

private val expandIcon by lazy { strokeIcon("M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5") }
private val shrinkIcon by lazy { strokeIcon("M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5") }

private fun strokeIcon(d: String) = ImageVector.Builder("fs", 24.dp, 24.dp, 24f, 24f).addPath(
    addPathNodes(d), stroke = SolidColor(Color(0xFF2B2A33)), strokeLineWidth = 2.4f,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

@Composable
private fun FullScreenButton(fullScreen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val label = if (fullScreen) "Exit full screen" else "Full screen"
    Box(
        modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.88f))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Image(rememberVectorPainter(if (fullScreen) shrinkIcon else expandIcon), contentDescription = null, modifier = Modifier.size(22.dp)) }
}

/** "+ Add" on the floor strip (the list's floating button is hidden in room mode). */
@Composable
private fun AddPill(onAdd: () -> Unit, modifier: Modifier) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Kitchen.Ink)
            .clickable(role = Role.Button, onClick = onAdd).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text("+ Add", color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelLarge) }
}

/** Everything in one zone (opened from "+N"), as the usual item cards: tap to edit, −/+ to count. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZoneSheet(
    zone: Zone, items: List<PantryEntry>, today: LocalDate, onDismiss: () -> Unit,
    onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Text(
            "${zone.title} · ${if (items.size == 1) "1 item" else "${items.size} items"}",
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.stock.id }) { e -> ItemCard(e, today, onClick = { onEdit(e) }, onDelta = { onDelta(e, it) }) }
        }
    }
}
