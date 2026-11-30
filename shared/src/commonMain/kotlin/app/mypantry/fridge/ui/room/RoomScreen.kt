package app.mypantry.fridge.ui.room

import app.mypantry.fridge.ui.AddButtonSpace
import app.mypantry.fridge.ui.LineIcons
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.traversalIndex
import app.mypantry.fridge.domain.homeFor
import app.mypantry.fridge.domain.zoneAt
import app.mypantry.fridge.domain.GestureEnd
import app.mypantry.fridge.domain.Pinch
import app.mypantry.fridge.domain.RoomGesture
import app.mypantry.fridge.domain.RoomSkip
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import app.mypantry.fridge.domain.packRows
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
import app.mypantry.fridge.domain.badge
import app.mypantry.fridge.domain.pictureEntry
import app.mypantry.fridge.domain.roomGroupKey
import app.mypantry.fridge.domain.itemEmojiFor
import app.mypantry.fridge.domain.formatQty
import app.mypantry.fridge.domain.dateLine
import app.mypantry.fridge.domain.shortLabel
import app.mypantry.fridge.domain.roomLayout
import app.mypantry.fridge.ui.ItemCard
import app.mypantry.fridge.ui.iconTextSize
import app.mypantry.fridge.ui.imageOrder
import app.mypantry.fridge.domain.FoodIcon
import app.mypantry.fridge.ui.rememberReducedMotion
import coil3.compose.AsyncImage
import kotlinx.datetime.LocalDate

/** The room's own warm kitchen colours: the same in every festival theme (only the app chrome follows the theme). */
internal object Kitchen {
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
    val SteelColors = listOf(Color(0xFF4A525A), Color(0xFF2A2F34))
    val OutlinedPill = Color(0xFFFBF5EC)
    val Shadow = Color(0xFF3A2F26)
    val Handle = listOf(Color(0xFF7F878D), Color(0xFFE8ECEF), Color(0xFF7F878D))
    val Label = Color(0xFFFFFAF0).copy(alpha = 0.92f)
    val HomeGlow = Color(0xFF4C8C5A)
    val HomeGlowFill = Color(0x2E6EAA78)
    val HoverGlowFill = Color(0x1FD9694F)
}

/** Where a box sits in the 390 x 844 design space (1 design px = 1 dp before scaling). */
private fun Modifier.at(x: Float, y: Float, w: Float, h: Float) = offset(x.dp, y.dp).size(w.dp, h.dp)
private fun Modifier.at(r: Rect) = at(r.x, r.y, r.w, r.h)

private enum class DoorKind(val squash: Float) { Wood(0.04f), SteelLeft(0.1f), SteelRight(0.1f), Drawer(0.04f), White(0.07f) }
private enum class Hinge { Left, Right, Bottom }

/** One door (or drawer) of a zone, at the demo's position; [knobX] places the knob or handle. */
private data class Door(val zone: Zone, val kind: DoorKind, val r: Rect, val hinge: Hinge, val shape: Shape, val knobX: Float = 0f) {
    /** Where a tap closes this open door: its hinge edge (the drawer's front), enlarged ([RoomGeometry.closeAreas]). */
    val closeStrip: Rect get() = RoomGeometry.closeAreas.getValue(
        zone to when (hinge) {
            Hinge.Bottom -> RoomGeometry.Edge.Bottom
            Hinge.Right -> RoomGeometry.Edge.Right
            Hinge.Left -> RoomGeometry.Edge.Left
        },
    )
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

/** Door hinge time and curve, as in the demo: transform .5s cubic-bezier(.3,.7,.3,1); the face fades in half that (.25s). */
private const val DOOR_MS = 500
private val DoorEasing = CubicBezierEasing(0.3f, 0.7f, 0.3f, 1f)
/** The demo's tile slide time (ms). */
private const val SLIDE_MS = 200
/** CSS "ease", the demo's tile slide. */
private val CssEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/** A CSS linear-gradient([degrees]) over a [w] x [h] box: 0 = up, 90 = right, the line through the centre. */
internal fun cssGradient(degrees: Float, colors: List<Color>, w: Float, h: Float): Brush {
    val a = degrees * kotlin.math.PI.toFloat() / 180f
    val dx = kotlin.math.sin(a)
    val dy = -kotlin.math.cos(a)
    val half = (kotlin.math.abs(w * dx) + kotlin.math.abs(h * dy)) / 2
    val c = Offset(w / 2, h / 2)
    return Brush.linearGradient(colors, start = c - Offset(dx, dy) * half, end = c + Offset(dx, dy) * half)
}

/** Long press before a tile lifts without moving (ms). */
private const val HOLD_MS = 300L

/** Pinch: spread past this (ratio of finger distance) enters full screen; pinch in below [PINCH_OUT] leaves. */
private const val PINCH_IN = 1.35f
private const val PINCH_OUT = 0.72f

/** The item being dragged; [pos] is the finger in design px. Read in layer lambdas, so a move redraws only the ghost. */
@Stable
private class RoomDrag {
    var tile by mutableStateOf<RoomTile?>(null)
    var pos by mutableStateOf(Offset.Zero)
    var grab = Offset.Zero
    /** Dropped, waiting for the database: hidden in its old slot so it doesn't flash back ([RoomTile.key]). */
    var settlingId by mutableStateOf<String?>(null)
    fun hoverZone(): Zone? = if (tile == null) null else zoneAt(pos.x, pos.y)
    /** The last dropped item and where its ghost was let go (top left): it slides from there to its new slot. */
    var droppedId by mutableStateOf<String?>(null)
    var dropFrom: Offset? = null
    fun hides(id: String) = tile?.key == id || settlingId == id || droppedId == id
    /** The touch in progress, so pausing the screen can cancel it. */
    var gesture: RoomGesture? = null
    /** The screen paused (Home, a call, the app going to the background): a lifted item goes back, nothing moves. */
    fun cancel() {
        gesture?.cancel()
        tile = null
    }
}

/**
 * "Tap to skip" on screen: [RoomSkip]'s rules with a monotonic clock. [skips] is read by the tiles
 * and doors, which restart on it and snap to where the room already has them.
 */
@Stable
private class RoomSkipState {
    private val rules = RoomSkip(doorMs = DOOR_MS.toLong(), slideMs = SLIDE_MS.toLong())
    private val clock = kotlin.time.TimeSource.Monotonic.markNow()
    private fun now() = clock.elapsedNow().inWholeMilliseconds
    var skips by mutableIntStateOf(0)
        private set
    private var last: Map<String, RoomGeometry.Rect>? = null

    fun actionStarted(motion: Boolean, doorsMove: Boolean) = rules.actionStarted(now(), motion, doorsMove)

    /** The room's arrangement changed: counts the items that moved (none on the first layout). */
    fun layoutChanged(layout: RoomLayout, motion: Boolean) {
        val places = layout.tiles.associate { it.key to it.slot }
        val before = last
        last = places
        if (before != null) rules.layoutChanged(now(), places.count { (id, slot) -> before[id] != slot }, motion)
    }

    /** A finger went down on the room. True = it skipped a running animation (the touch is used up). */
    fun tap(): Boolean = rules.tap(now()).also { if (it) skips = rules.skips }

    fun animates(motion: Boolean): Boolean = rules.animates(now(), motion)
}

/** What a finger landed on, in the room's own gesture handling (tiles, "+N" and close strips have no clickable). */
private sealed interface RoomHit {
    data class Tile(val tile: RoomTile) : RoomHit
    data class More(val zone: Zone) : RoomHit
    data class Strip(val zone: Zone) : RoomHit
}

/**
 * The kitchen room (ROOM_SPEC.md): the demo's 390 x 844 room, scaled as one piece to fit the
 * space it gets (shape kept, nothing clipped, taps scale with it), with "Put away" and the round +
 * at real size under the bag. Tap a door to open or close it, tap an item to edit it, hold or
 * drag an item to move it, "+N" lists a full zone, pinch to go full screen and back.
 */
@Composable
fun RoomScreen(
    entries: List<PantryEntry>, today: LocalDate, fullScreen: Boolean,
    onToggleFullScreen: () -> Unit, onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit, onAdd: () -> Unit,
    onMove: (List<PantryEntry>, Zone, Float?, Float?) -> Unit, onPutAway: () -> Unit,
    coachSeen: Boolean?, onCoachDone: () -> Unit, onReset: () -> Unit,
    modifier: Modifier = Modifier,
    /** "Use up" and "Delete" for TalkBack on each tile (the item sheet has them as buttons). */
    actions: app.mypantry.fridge.ui.RowActions? = null,
) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val layout = remember(entries, today) { roomLayout(entries, today) }
    var open by rememberSaveable { mutableStateOf(listOf(Zone.Fridge.stored)) }
    var sheetZone by rememberSaveable { mutableStateOf<String?>(null) }
    /** The grouped tile whose batches are open ([RoomTile.key]); closes by itself when the tile goes. */
    var batchTile by rememberSaveable { mutableStateOf<String?>(null) }
    val reduced = rememberReducedMotion()
    val drag = remember { RoomDrag() }
    val skip = remember { RoomSkipState() }
    LaunchedEffect(layout) { skip.layoutChanged(layout, motion = !reduced) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { drag.cancel() }
    val hover by remember { derivedStateOf { drag.hoverZone() } }
    // Hovering a closed door while dragging opens it.
    LaunchedEffect(hover) {
        val z = hover ?: return@LaunchedEffect
        if (z in doorZones && z.stored !in open) { delay(250); open = open + z.stored }
    }
    // A dropped item shows again once the room has its new place (or after a moment, if nothing changed).
    LaunchedEffect(layout) { drag.settlingId = null }
    LaunchedEffect(drag.settlingId) { if (drag.settlingId != null) { delay(800); drag.settlingId = null; drag.droppedId = null } }

    Column(modifier.fillMaxSize()) {
        if (!fullScreen) {
            Text(
                if (entries.size == 1) "1 item" else "${entries.size} items",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
            )
        }
        // The bar is measured first (it may wrap to two rows with large text), then the room is
        // scaled to leave the bar's height under the bag: the bar never covers the bag.
        SubcomposeLayout(Modifier.fillMaxWidth().weight(1f)) { c ->
            val w = c.maxWidth
            val h = c.maxHeight
            val gap = 4.dp.roundToPx()
            val covered = coachSeen == false || showHelp
            val bar = subcompose("bar") {
                RoomBar(
                    modifier = if (covered) Modifier.clearAndSetSemantics {} else Modifier,
                    onPutAway = {
                        skip.actionStarted(motion = !reduced, doorsMove = doorZones.any { it.stored !in open })
                        open = doorZones.map { it.stored }; onPutAway()
                    }, onAdd = onAdd, showAdd = fullScreen, // otherwise the + is in the top bar
                    onReset = { confirmReset = true }, onHelp = { showHelp = true },
                )
            }.map { it.measure(Constraints(maxWidth = w)) }
            val barH = bar.maxOfOrNull { it.height } ?: 0
            val scale = RoomGeometry.fitScaleWithBar(w.toDp().value, h.toDp().value, (barH + 2 * gap).toDp().value)
            val roomW = (RoomGeometry.WIDTH * scale).dp.roundToPx()
            val roomH = (RoomGeometry.HEIGHT * scale).dp.roundToPx()
            val room = subcompose("room") {
                Box(Modifier.clipToBounds().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
                    ScaledRoom(scale) {
                        Room(
                            layout, isOpen = { it.stored in open },
                            onToggle = { z -> open = if (z.stored in open) open - z.stored else open + z.stored },
                            animate = !reduced, skip = skip, drag = drag, hover = hover, scale = scale,
                            onEdit = onEdit, onMore = { sheetZone = it.stored }, onMove = onMove,
                            onPinch = { enter -> if (enter != fullScreen) onToggleFullScreen() },
                            onBatches = { batchTile = it.key },
                            actions = actions,
                        )
                    }
                    // Controls at real size on top of the room: always 48 dp, whatever the room's scale.
                    FullScreenButton(fullScreen, onToggleFullScreen, Modifier.align(Alignment.TopEnd).padding(top = if (fullScreen) 10.dp else 6.dp, end = 8.dp))
                }
            }.map { it.measure(Constraints.fixed(roomW, roomH)) }
            val coach = if (covered) subcompose("coach") { CoachCard({ showHelp = false; onCoachDone() }, Modifier.fillMaxSize()) }
                .map { it.measure(Constraints.fixed(w, h)) } else emptyList()
            layout(w, h) {
                room.forEach { it.place((w - roomW) / 2, 0) }
                val barTop = (RoomGeometry.BAG_BOTTOM * scale).dp.roundToPx() + gap
                bar.forEach { it.place((w - it.width) / 2, barTop) }
                coach.forEach { it.place(0, 0) }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset the room?") },
            text = {
                Text(
                    "Everything goes back to its suggested place and your remembered places are forgotten. You can undo this.",
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; skip.actionStarted(motion = !reduced, doorsMove = open.toSet() != setOf(Zone.Fridge.stored)); open = listOf(Zone.Fridge.stored); onReset() }) { Text("Reset room") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }

    Zone.fromStored(sheetZone)?.let { zone ->
        ZoneSheet(zone, layout.overflow(zone)?.all ?: layout.inZone(zone).flatMap { it.batches }, today,
            onDismiss = { sheetZone = null }, onEdit = { sheetZone = null; onEdit(it) }, onDelta = onDelta,
            onMove = { e, z -> onMove(listOf(e), z, null, null) })
    }
    batchTile?.let { k -> layout.tiles.firstOrNull { it.key == k } }?.let { t ->
        BatchSheet(t, onDismiss = { batchTile = null }, onEdit = { batchTile = null; onEdit(it) },
            onMove = { e, z -> onMove(listOf(e), z, null, null) }, actions = actions)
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
    layout: RoomLayout, isOpen: (Zone) -> Boolean, onToggle: (Zone) -> Unit, animate: Boolean, skip: RoomSkipState,
    drag: RoomDrag, hover: Zone?, scale: Float,
    onEdit: (PantryEntry) -> Unit, onMore: (Zone) -> Unit, onMove: (List<PantryEntry>, Zone, Float?, Float?) -> Unit,
    onPinch: (Boolean) -> Unit, onBatches: (RoomTile) -> Unit,
    actions: app.mypantry.fridge.ui.RowActions? = null,
) {
    // The gesture loop lives as long as the room; it reads the latest of these (a door opening mid-drag mustn't restart it).
    val onTile: (RoomTile) -> Unit = { t -> if (t.grouped) onBatches(t) else onEdit(t.entry) }
    val now = rememberUpdatedState(RoomInput(layout, isOpen, onToggle, onTile, onMore, onMove, onPinch, skip::tap))
    Box(
        Modifier.size(RoomGeometry.WIDTH.dp, RoomGeometry.HEIGHT.dp).background(Kitchen.Wall)
            .semantics { isTraversalGroup = true }
            .pointerInput(scale) { roomGestures(drag, scale) { now.value } },
    ) {
        // Counts are items (batches), not tiles: a group of 3 cucumbers is 3 items.
        Furniture(bagCount = layout.itemCount(Zone.Bag))
        RoomGeometry.zones.forEach { z ->
            val n = layout.itemCount(z.zone)
            ZoneLabel(z.zone, n, closed = z.zone in doorZones && !isOpen(z.zone))
        }
        // One door node each (so the hinge animates both ways): open doors sit under the food,
        // squashed to their hinge with an edge strip that closes them; closed doors cover their zone.
        doors.forEach { d ->
            val o = isOpen(d.zone)
            key(d) { DoorView(d, o, animate, skip, layout, onToggle, Modifier.zIndex(if (o) 0f else 3f)) }
            if (o) CloseStrip(d, first = doors.first { it.zone == d.zone } == d, onToggle)
        }
        layout.tiles.forEach { t ->
            key(t.key) {
                ItemTile(t, hiddenBehindDoor = t.zone in doorZones && !isOpen(t.zone), drag, animate, skip, onTile, onMove, actions)
            }
        }
        layout.overflows.forEach { o ->
            MoreChip(o.zone, o.hidden, o.slot, hiddenBehindDoor = o.zone in doorZones && !isOpen(o.zone)) { onMore(o.zone) }
        }
        drag.tile?.let { t ->
            val home = homeFor(t.entry.product.home, t.entry.categoryName, t.entry.product.name, t.entry.product.variant)
            Glow(home, Kitchen.HomeGlow, Kitchen.HomeGlowFill)
            if (hover != null && hover != home) Glow(hover, Kitchen.Alert, Kitchen.HoverGlowFill)
            key(t.key) { DraggedTile(t, drag, lift = animate) }
        }
    }
}

/** The latest room state and callbacks, for the gesture loop. */
private class RoomInput(
    val layout: RoomLayout, val isOpen: (Zone) -> Boolean, val onToggle: (Zone) -> Unit,
    /** A tap on a tile: one batch edits it, a group opens its batches. */
    val onTile: (RoomTile) -> Unit, val onMore: (Zone) -> Unit,
    val onMove: (List<PantryEntry>, Zone, Float?, Float?) -> Unit, val onPinch: (Boolean) -> Unit,
    /** A finger went down: true if it skipped a running group animation. */
    val skipTap: () -> Boolean,
) {
    fun visible(z: Zone) = z !in doorZones || isOpen(z)
    fun hit(p: Offset): RoomHit? {
        layout.tiles.firstOrNull { visible(it.zone) && it.slot.contains(p.x, p.y) }?.let { return RoomHit.Tile(it) }
        layout.overflows.firstOrNull { visible(it.zone) && it.slot.contains(p.x, p.y) }?.let { return RoomHit.More(it.zone) }
        doors.firstOrNull { isOpen(it.zone) && it.closeStrip.contains(p.x, p.y) }?.let { return RoomHit.Strip(it.zone) }
        RoomGeometry.closeBandAt(p.x, p.y)?.takeIf { it in doorZones && isOpen(it) }?.let { return RoomHit.Strip(it) }
        return null
    }
}

/**
 * Tap, hold-or-drag and pinch, in one place so they never fight: one finger on a tile lifts it
 * after [HOLD_MS] or once it moves past the touch slop, then follows the finger and drops in the
 * zone under it (outside every zone it just goes back). A second finger cancels any drag and
 * pinches instead (at most one full-screen change per gesture). Positions are in design px.
 */
private suspend fun PointerInputScope.roomGestures(drag: RoomDrag, scale: Float, input: () -> RoomInput) {
    fun design(o: Offset) = Offset(o.x / density, o.y / density)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (input().skipTap()) {
            // Tap to skip: everything is already in its final place; this touch does nothing else
            // (no edit, no lift, no door), up to the last finger leaving.
            down.consume()
            do {
                val ev = awaitPointerEvent()
                ev.changes.forEach { it.consume() }
            } while (ev.changes.any { it.pressed })
            return@awaitEachGesture
        }
        val start = design(down.position)
        val hit = input().hit(start)
        if (hit != null) down.consume()
        val g = RoomGesture(onTile = hit is RoomHit.Tile, hasTarget = hit != null, pinchIn = PINCH_IN, pinchOut = PINCH_OUT)
        drag.gesture = g
        var last = down.uptimeMillis
        fun lift(at: Offset) {
            val t = (hit as? RoomHit.Tile)?.tile ?: return
            drag.grab = start - Offset(t.slot.x, t.slot.y)
            drag.pos = at
            drag.tile = t
        }
        try {
            while (true) {
                val ev = if (g.waitingForHold) withTimeoutOrNull((down.uptimeMillis + HOLD_MS - last).coerceAtLeast(1)) { awaitPointerEvent() }
                else awaitPointerEvent()
                if (ev == null) { if (g.held()) lift(start); continue } // held still: lift
                last = ev.changes.maxOf { it.uptimeMillis }
                val pressed = ev.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    val pinch = g.fingers((pressed[0].position - pressed[1].position).getDistance())
                    drag.tile = null // two fingers never move food: it goes back
                    pinch?.let { input().onPinch(it == Pinch.Enter) }
                    ev.changes.forEach { it.consume() }
                    continue
                }
                if (pressed.isEmpty()) {
                    val end = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.first()
                    val systemCancel = RoomGesture.isSystemCancel(
                        end.isConsumed, end.uptimeMillis, end.previousUptimeMillis, end.position == end.previousPosition,
                    )
                    when (g.release(systemCancel)) {
                        GestureEnd.Drop -> {
                            val p = design(end.position)
                            val t = drag.tile
                            val zone = zoneAt(p.x, p.y)
                            if (t != null && zone != null && !(zone == t.zone && t.slot.contains(p.x, p.y))) {
                                // All of the tile's batches move (one Undo). Joining the same food already in that
                                // zone, the tile there stays put; otherwise the tile slides from the drop point.
                                val target = zone.stored + "@" + t.entry.roomGroupKey()
                                val joins = target != t.key && input().layout.tiles.any { it.key == target }
                                drag.settlingId = t.key
                                drag.dropFrom = p - drag.grab
                                drag.droppedId = if (joins) null else target
                                input().onMove(t.batches, zone, p.x, p.y)
                            }
                            drag.tile = null
                            end.consume()
                        }
                        GestureEnd.Tap -> {
                            val i = input()
                            when (hit) {
                                is RoomHit.Tile -> i.onTile(hit.tile)
                                is RoomHit.More -> i.onMore(hit.zone)
                                is RoomHit.Strip -> i.onToggle(hit.zone)
                                null -> Unit
                            }
                            end.consume()
                        }
                        GestureEnd.Nothing -> drag.tile = null // cancelled: the item goes back, nothing is saved
                    }
                    break
                }
                if (g.pinching || g.cancelled) continue // a finger left over from a pinch or a cancel does nothing
                val ch = pressed.first()
                val p = design(ch.position)
                if (g.moved((p - start).getDistance() * density * scale, viewConfiguration.touchSlop)) lift(p)
                if (g.lifted) { drag.pos = p; ch.consume() }
            }
        } finally {
            // Normal end, or cancelled (the screen went away, rotated or folded): nothing more moves.
            g.cancel()
            if (drag.gesture === g) {
                drag.gesture = null
                drag.tile = null
            }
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
    Box(Modifier.at(206f, 361f, 170f, 9f).blur(2.dp, BlurredEdgeTreatment.Unbounded).fill(Kitchen.Shadow.copy(alpha = 0.2f), 3.dp))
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
            Modifier.at(354f, 632f, 28f, 28f).background(Kitchen.Alert, CircleShape).border(2.dp, Color.White, CircleShape)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { Text("$bagCount", color = Color.White, fontSize = iconTextSize(12.dp), lineHeight = iconTextSize(24.dp), fontWeight = FontWeight.ExtraBold) }
    }
}

/** A door, squashed towards its hinge when open (~0.2 s; at once with reduced motion). */
@Composable
private fun DoorView(d: Door, open: Boolean, animate: Boolean, skip: RoomSkipState, layout: RoomLayout, onToggle: (Zone) -> Unit, modifier: Modifier) {
    val hinge = remember { Animatable(if (open) 1f else 0f) }
    val faceIn = remember { Animatable(if (open) 0f else 1f) }
    // Restarts on a skip too: the door then snaps to where it is going.
    LaunchedEffect(open, skip.skips) {
        val moving = skip.animates(animate)
        launch { if (moving) hinge.animateTo(if (open) 1f else 0f, tween(DOOR_MS, easing = DoorEasing)) else hinge.snapTo(if (open) 1f else 0f) }
        launch { if (moving) faceIn.animateTo(if (open) 0f else 1f, tween(DOOR_MS / 2)) else faceIn.snapTo(if (open) 0f else 1f) }
    }
    val p = hinge.value
    val face = faceIn.value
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
            .then(
                when (d.kind) {
                    DoorKind.Wood -> Modifier.background(Kitchen.Wood)
                    DoorKind.White -> Modifier.background(Kitchen.White)
                    else -> Modifier.drawBehind { drawRect(cssGradient(160f, Kitchen.SteelColors, size.width, size.height)) }
                },
            )
            .border(1.dp, Color.White.copy(alpha = 0.12f), d.shape)
            .then(
                // Both halves open the zone; only the first is announced, so TalkBack says it once.
                if (open) Modifier.clearAndSetSemantics {}
                else if (first) Modifier.clickable(onClickLabel = label, role = Role.Button) { onToggle(d.zone) }
                    .semantics { contentDescription = label; traversalIndex = RoomGeometry.traversal(d.zone, door = true) }
                else Modifier.clickable { onToggle(d.zone) }.clearAndSetSemantics {},
            ),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = face }) { DoorFace(d, layout) }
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
    val inside = layout.fridgePeek()
    val soon = layout.soon
    Box(modifier.background(Color(0xFF0E1215), RoundedCornerShape(9.dp)).border(1.dp, Color(0xFF3A4248), RoundedCornerShape(9.dp))) {
        Column(Modifier.offset(6.dp, 8.dp).size(65.dp, 86.dp).background(Color(0xFF1D2A33), RoundedCornerShape(7.dp)).padding(start = 4.dp, top = 3.dp)) {
            Text("Inside", color = Color(0xFF9FD8F0), fontSize = iconTextSize(11.dp), lineHeight = iconTextSize(13.dp), fontWeight = FontWeight.Bold)
            inside.chunked(3).forEach { row ->
                Row(Modifier.padding(top = 2.dp)) { row.forEach { e -> FoodPicture(e, 19.dp, photos = true, shadow = false) } }
            }
        }
        Column(Modifier.offset(6.dp, 102.dp).size(65.dp, 58.dp).background(Color(0xFF33231F), RoundedCornerShape(7.dp)).padding(start = 6.dp, top = 3.dp)) {
            Text("Eat soon", color = Color(0xFFFFB59E), fontSize = iconTextSize(11.dp), lineHeight = iconTextSize(13.dp), fontWeight = FontWeight.Bold)
            Text("$soon", color = Color.White, fontSize = iconTextSize(24.dp), lineHeight = iconTextSize(28.dp), fontWeight = FontWeight.ExtraBold)
        }
    }
}

/**
 * A zone's name for TalkBack ("Fridge, 4 items, closed"), read before its door and items. Covers
 * the zone, under everything, so touch exploration finds the items and doors first.
 */
@Composable
private fun ZoneLabel(zone: Zone, count: Int, closed: Boolean) {
    val text = zone.title + ", " + (if (count == 1) "1 item" else "$count items") + (if (closed) ", closed" else "")
    Box(
        Modifier.at(RoomGeometry.spec(zone).area).clearAndSetSemantics {
            contentDescription = text
            heading()
            traversalIndex = RoomGeometry.traversal(zone)
        },
    )
}

/** The hinge-edge strip of an open door: tap to close (the room's gestures handle the tap; items always win). */
@Composable
private fun CloseStrip(d: Door, first: Boolean, onToggle: (Zone) -> Unit) {
    val label = "Close ${d.zone.title}"
    Box(
        Modifier.zIndex(0.5f).at(d.closeStrip).then(
            if (first) Modifier.semantics {
                contentDescription = label; role = Role.Button; onClick(label) { onToggle(d.zone); true }
                traversalIndex = RoomGeometry.traversal(d.zone, door = true)
            }
            else Modifier.clearAndSetSemantics {},
        ),
    )
}

/** The picture a tile (and the fridge door's peek) shows for an item. */
internal sealed interface RoomPicture {
    data class Image(val model: String) : RoomPicture
    data class Icon(val icon: FoodIcon) : RoomPicture
    /** A recognised food without a drawing: its own colour emoji ([itemEmojiFor]). */
    data class FoodEmoji(val emoji: String) : RoomPicture
    /** Nothing recognised: the category's emoji. */
    data class Emoji(val emoji: String) : RoomPicture
}

/**
 * The one rule for an item's picture in the room: its photo or Open Food Facts image (the chosen
 * source first, skipping any in [failed] that didn't load), else its drawn food icon, else the
 * food's own colour emoji (the item matcher recognised it), else the category emoji. [failed]
 * null = pictures off (drawings only).
 */
internal fun roomPicture(e: PantryEntry, failed: Set<String>? = emptySet()): RoomPicture {
    if (failed != null) {
        imageOrder(e.product.officialImageUrl, e.stock.userPhotoPath, e.stock.showOwnPhoto)
            .firstOrNull { it !in failed }?.let { return RoomPicture.Image(it) }
    }
    foodIconFor(e.product.name)?.let { return RoomPicture.Icon(it) }
    itemEmojiFor(e.product.name)?.let { return RoomPicture.FoodEmoji(it) }
    return RoomPicture.Emoji(e.categoryEmoji)
}

/** A tile's TalkBack actions, besides double-tap to edit. */
internal sealed interface TileAction {
    data class MoveTo(val zone: Zone) : TileAction
    data object OpenBatches : TileAction
    data object UseUp : TileAction
    data object Delete : TileAction
}

/**
 * "Move to …" for every other zone (a group: all its batches), then (when [removable]) "Use up Milk"
 * and "Delete Milk". On a group those two act on the batch to eat first, and "Open batches" comes first.
 */
internal fun tileActionLabels(t: RoomTile, removable: Boolean = true): List<Pair<String, TileAction>> {
    val name = t.entry.product.name
    val moves = Zone.entries.filter { it != t.zone }.map { "Move to ${it.title}" to TileAction.MoveTo(it) }
    val open = if (t.grouped) listOf("Open batches" to TileAction.OpenBatches) else emptyList()
    val remove = when {
        !removable -> emptyList()
        t.grouped -> listOf("Use up $name, the batch to eat first" to TileAction.UseUp, "Delete $name, the batch to eat first" to TileAction.Delete)
        else -> listOf("Use up $name" to TileAction.UseUp, "Delete $name" to TileAction.Delete)
    }
    return open + moves + remove
}

/**
 * What TalkBack says for a tile, e.g. "Milk, Cravendale, in Fridge, 2, eat soon"; a group:
 * "Cucumber, 2 batches, 3 in total, in Fridge, eat soon" (eat soon when any batch is due).
 */
internal fun tileDescription(t: RoomTile): String = if (t.grouped) buildList {
    add(t.entry.product.name)
    t.entry.product.variant.takeIf { it.isNotBlank() }?.let(::add)
    add("${t.batches.size} batches")
    add("${formatQty(t.total)} in total")
    add("in ${t.zone.title}")
    if (t.soon) add("eat soon")
}.joinToString(", ") else buildList {
    add(t.entry.product.name)
    t.entry.product.brand.takeIf { it.isNotBlank() }?.let(::add)
    add("in ${t.zone.title}")
    if (t.entry.stock.qty != 1.0) add(formatQty(t.entry.stock.qty))
    if (t.soon) add("eat soon")
}.joinToString(", ")

/**
 * An item on a shelf. Its hit area is its whole slot (slots never overlap, RoomGeometry); taps and
 * drags are handled by the room. TalkBack: double tap edits, actions move it ("Move to Fridge"…),
 * use it up or delete it (to Recently deleted).
 */
@Composable
private fun ItemTile(
    t: RoomTile, hiddenBehindDoor: Boolean, drag: RoomDrag, animate: Boolean, skip: RoomSkipState,
    onTile: (RoomTile) -> Unit, onMove: (List<PantryEntry>, Zone, Float?, Float?) -> Unit,
    actions: app.mypantry.fridge.ui.RowActions? = null,
) {
    val desc = tileDescription(t)
    val id = t.key
    val pos = remember { Animatable(Offset(t.slot.x, t.slot.y), Offset.VectorConverter) }
    // Restarts on a skip too: a sliding tile then snaps to its final slot.
    LaunchedEffect(t.slot, skip.skips) {
        val target = Offset(t.slot.x, t.slot.y)
        val from = drag.dropFrom.takeIf { drag.droppedId == id }
        if (from != null) { pos.snapTo(from); drag.droppedId = null }
        if (skip.animates(animate) && pos.value != target) pos.animateTo(target, tween(SLIDE_MS, easing = CssEase)) else pos.snapTo(target)
    }
    Box(
        Modifier.zIndex(1f).offset { IntOffset(pos.value.x.dp.roundToPx(), pos.value.y.dp.roundToPx()) }
            .size(RoomGeometry.SLOT_W.dp, RoomGeometry.SLOT_H.dp)
            .graphicsLayer { alpha = if (drag.hides(id)) 0f else 1f } // read while drawing: lifting redraws, no recomposition
            .then(
                if (hiddenBehindDoor) Modifier.clearAndSetSemantics {}
                else Modifier.clearAndSetSemantics {
                    contentDescription = desc
                    role = Role.Button
                    traversalIndex = RoomGeometry.traversal(t.zone, t.slot)
                    onClick(if (t.grouped) "Open batches" else "Edit") { onTile(t); true }
                    customActions = tileActionLabels(t, removable = actions != null).map { (label, what) ->
                        CustomAccessibilityAction(label) {
                            when (what) {
                                is TileAction.MoveTo -> onMove(t.batches, what.zone, null, null)
                                TileAction.OpenBatches -> onTile(t)
                                TileAction.UseUp -> actions?.onUseUp?.invoke(t.entry)
                                TileAction.Delete -> actions?.onDelete?.invoke(t.entry)
                            }
                            true
                        }
                    }
                },
            ),
    ) { TileFace(t) }
}

@Composable
private fun TileFace(t: RoomTile) {
    Box(Modifier.size(RoomGeometry.SLOT_W.dp, RoomGeometry.SLOT_H.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            FoodPicture(t.pictureEntry, 46.dp, photos = true)
            Text(
                t.entry.product.name, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                color = Kitchen.Ink, fontSize = iconTextSize(11.dp), lineHeight = iconTextSize(14.dp), fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(y = (-1).dp).widthIn(max = 54.dp).background(Kitchen.Label, RoundedCornerShape(7.dp)).padding(horizontal = 3.dp),
            )
        }
        if (t.soon) {
            // A thin dark rim outside the demo's white ring keeps the dot visible on the bag's tan (contrast >= 3:1 everywhere).
            Box(Modifier.offset(39.dp, 1.dp).size(12.dp).background(Kitchen.Ink.copy(alpha = 0.6f), CircleShape))
            Box(Modifier.offset(40.dp, 2.dp).size(10.dp).background(Kitchen.Alert, CircleShape).border(2.dp, Color.White, CircleShape))
        }
        t.badge?.let { badge ->
            Box(
                Modifier.offset(1.dp, 0.dp).height(18.dp).widthIn(min = 20.dp).background(Kitchen.Ink, RoundedCornerShape(9.dp)).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) { Text(badge, color = Color.White, fontSize = iconTextSize(11.dp), lineHeight = iconTextSize(18.dp), fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/** The lifted item, following the finger: 1.15x with a slight tilt (none with reduced motion). Only its layer moves. */
@Composable
private fun DraggedTile(t: RoomTile, drag: RoomDrag, lift: Boolean) {
    val up = remember { Animatable(if (lift) 0f else 1f) }
    LaunchedEffect(Unit) { if (lift) up.animateTo(1f, tween(120)) }
    Box(
        Modifier.zIndex(6f).size(RoomGeometry.SLOT_W.dp, RoomGeometry.SLOT_H.dp).clearAndSetSemantics {}.graphicsLayer {
            translationX = (drag.pos.x - drag.grab.x).dp.toPx()
            translationY = (drag.pos.y - drag.grab.y).dp.toPx()
            if (lift) {
                val k = up.value
                scaleX = 1f + 0.15f * k; scaleY = 1f + 0.15f * k
                rotationZ = -3f * k
                shadowElevation = 10.dp.toPx() * k
                shape = RoundedCornerShape(12.dp); clip = false
            }
        },
    ) { TileFace(t) }
}

/** A zone's dashed glow while dragging: green = where the item usually goes, orange = under the finger. */
@Composable
private fun Glow(zone: Zone, line: Color, fill: Color) {
    val r = RoomGeometry.spec(zone).area
    Box(
        Modifier.zIndex(0.7f).at(r).clearAndSetSemantics {}.drawBehind {
            val radius = CornerRadius(14.dp.toPx())
            val w = 3.dp.toPx()
            drawRoundRect(fill, cornerRadius = radius)
            drawRoundRect(
                line, topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(14.dp.toPx() - w / 2),
                style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 2 * w))),
            )
        },
    )
}

/**
 * A tile's picture: the item's photo or Open Food Facts image (following its photo choice), else
 * a drawn food picture matched by name, else the food's colour emoji, else the category emoji (both
 * emoji in the same white circle). A failed image load falls through.
 */
@Composable
private fun FoodPicture(e: PantryEntry, size: Dp, photos: Boolean, shadow: Boolean = true) {
    var failed by remember(e.product.officialImageUrl, e.stock.userPhotoPath) { mutableStateOf(setOf<String>()) }
    val pic = remember(e, failed, photos) { roomPicture(e, if (photos) failed else null) }
    val model = (pic as? RoomPicture.Image)?.model
    val icon = (pic as? RoomPicture.Icon)?.icon
    val emoji = (pic as? RoomPicture.FoodEmoji)?.emoji ?: e.categoryEmoji
    when {
        model != null -> Box(Modifier.padding(bottom = 2.dp).size(size - 2.dp)) {
            if (shadow) Box(Modifier.offset(y = 3.dp).matchParentSize().blur(3.dp, BlurredEdgeTreatment.Unbounded)
                .background(Kitchen.Shadow.copy(alpha = 0.3f), RoundedCornerShape(10.dp)))
            AsyncImage(
                model = model, contentDescription = null, contentScale = ContentScale.Crop,
                onError = { failed = failed + model },
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).border(2.dp, Color.White, RoundedCornerShape(10.dp)),
            )
        }
        icon != null -> Box(Modifier.size(size)) {
            val painter = rememberVectorPainter(RoomArt.icon(icon))
            if (shadow) Image(
                painter, contentDescription = null, colorFilter = ColorFilter.tint(Kitchen.Shadow.copy(alpha = 0.3f)),
                modifier = Modifier.matchParentSize().offset(y = 3.dp).blur(2.dp, BlurredEdgeTreatment.Unbounded),
            )
            Image(painter, contentDescription = null, modifier = Modifier.matchParentSize())
        }
        else -> Box(
            Modifier.size(size).padding(size / 10).background(Color.White.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(emoji, fontSize = iconTextSize(size * 0.45f)) }
    }
}

/** "+N" in a full zone's last slot: opens the list of everything in that zone (the room's gestures handle the tap). */
@Composable
private fun MoreChip(zone: Zone, hidden: Int, slot: Rect, hiddenBehindDoor: Boolean, onClick: () -> Unit) {
    val desc = "$hidden more in ${zone.title}. Show all"
    Box(
        Modifier.zIndex(1f).at(slot).then(
            if (hiddenBehindDoor) Modifier.clearAndSetSemantics {}
            else Modifier.clearAndSetSemantics {
                contentDescription = desc; role = Role.Button; onClick { onClick(); true }
                traversalIndex = RoomGeometry.traversal(zone, slot)
            },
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
        modifier.size(48.dp).shadow(4.dp, CircleShape, ambientColor = Color(0x402B2A33), spotColor = Color(0x402B2A33))
            .clip(CircleShape).background(Color.White.copy(alpha = 0.88f))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Image(rememberVectorPainter(if (fullScreen) shrinkIcon else expandIcon), contentDescription = null, modifier = Modifier.size(22.dp)) }
}

/**
 * "Put away", the round + (add, only in full screen: otherwise it is in the top bar) and the more-options
 * button (Reset room) at real size, under the bag. Wraps onto another row when they don't fit ([packRows]).
 */
@Composable
private fun RoomBar(onPutAway: () -> Unit, onAdd: () -> Unit, showAdd: Boolean, onReset: () -> Unit, onHelp: () -> Unit, modifier: Modifier = Modifier) {
    Layout(
        content = {
            Pill("Put away", dark = false, onPutAway)
            if (showAdd) RoundAdd(onAdd)
            MoreMenu(onReset, onHelp)
        },
        modifier = modifier,
    ) { ms, c ->
        val gap = 12.dp.roundToPx()
        val rowGap = 8.dp.roundToPx()
        val ps = ms.map { it.measure(Constraints(maxWidth = c.maxWidth)) }
        val rows = packRows(ps.map { it.width }, c.maxWidth, gap)
        val rowW = rows.map { r -> r.sumOf { ps[it].width } + gap * (r.size - 1) }
        val rowH = rows.map { r -> r.maxOf { ps[it].height } }
        val width = rowW.maxOrNull() ?: 0
        layout(width, rowH.sum() + rowGap * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            rows.forEachIndexed { k, r ->
                var x = (width - rowW[k]) / 2
                r.forEach { i -> ps[i].place(x, y + (rowH[k] - ps[i].height) / 2); x += ps[i].width + gap }
                y += rowH[k] + rowGap
            }
        }
    }
}

/** The more-options button: a menu with "Reset room" (which asks first). */
@Composable
private fun MoreMenu(onReset: () -> Unit, onHelp: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Kitchen.OutlinedPill).border(2.dp, Kitchen.Ink, CircleShape)
                .clickable(onClickLabel = "Open menu", role = Role.Button) { open = true }
                .semantics { contentDescription = "More options" },
            contentAlignment = Alignment.Center,
        ) { Text("\u22EF", color = Kitchen.Ink, fontWeight = FontWeight.ExtraBold, fontSize = iconTextSize(22.dp), modifier = Modifier.clearAndSetSemantics {}) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("How it works") }, onClick = { open = false; onHelp() }, modifier = Modifier.heightIn(min = 48.dp))
            DropdownMenuItem(text = { Text("Reset room") }, onClick = { open = false; onReset() }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}

/** Add (full screen only): a 48 dp round button in the dark pill's colours, a line plus, read as "Add items". Fixed size: never grows with font. */
@Composable
private fun RoundAdd(onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Kitchen.Ink).border(2.dp, Kitchen.Ink, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = AddButtonSpace.LABEL },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Icon(LineIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun Pill(text: String, dark: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.heightIn(min = 48.dp).clip(shape).background(if (dark) Kitchen.Ink else Kitchen.OutlinedPill)
            .border(2.dp, Kitchen.Ink, shape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (dark) Color.White else Kitchen.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp) }
}

/** First visit: "Your kitchen", shown once ([ROOM_COACH_KEY]); blocks the room until "Got it". */
@Composable
private fun CoachCard(onDone: () -> Unit, modifier: Modifier) {
    Box(
        modifier.background(Color(0x8C3A2F26))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
            .semantics { paneTitle = "Your kitchen" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(16.dp).widthIn(max = 300.dp).background(Color.White, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState()).padding(start = 22.dp, top = 22.dp, end = 22.dp, bottom = 20.dp),
        ) {
            Text("Your kitchen", color = Kitchen.Ink, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() })
            listOf("Tap a door to open it.", "Drag food onto any shelf.", "A green glow shows where it usually goes.").forEachIndexed { i, line ->
                Text(line, color = Kitchen.Ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = if (i == 0) 12.dp else 8.dp))
            }
            Box(
                Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                    .background(Kitchen.Ink).clickable(role = Role.Button, onClick = onDone),
                contentAlignment = Alignment.Center,
            ) { Text("Got it", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
        }
    }
}

/** Everything in one zone (opened from "+N"), as the usual item cards: tap to edit, −/+ to count, "Move to…". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZoneSheet(
    zone: Zone, items: List<PantryEntry>, today: LocalDate, onDismiss: () -> Unit,
    onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit, onMove: (PantryEntry, Zone) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(items, key = { it.stock.id }) { e ->
                Column {
                    ItemCard(e, today, onClick = { onEdit(e) }, onDelta = { onDelta(e, it) })
                    MoveToButton(zone, e.product.name, onMove = { onMove(e, it) }, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }
}

/**
 * A grouped tile's batches ("Cucumber, 2 batches"): each with its brand, when it was added, its
 * estimated date, how much is left and, on the one to eat first, an "Eat first" marker. Tap a batch
 * to edit it; Use up and Delete are the usual actions (with Undo); "Move to…" moves just that batch.
 * Theme colours and line icons only; every button is at least 48 dp; text scales with the font.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BatchSheet(
    t: RoomTile, onDismiss: () -> Unit, onEdit: (PantryEntry) -> Unit, onMove: (PantryEntry, Zone) -> Unit,
    actions: app.mypantry.fridge.ui.RowActions?,
) {
    val name = t.entry.product.name
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Text(
            batchSheetTitle(t), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp).semantics { heading() },
        )
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(t.batches, key = { it.stock.id }) { e ->
                val added = e.stock.addedOn.shortLabel()
                val first = e.stock.id == t.entry.stock.id
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant)) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(onClickLabel = "Edit", role = Role.Button) { onEdit(e) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                e.product.brand.ifBlank { "No brand" }, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, color = colors.onSurface, modifier = Modifier.weight(1f),
                            )
                            if (first) {
                                Row(
                                    Modifier.padding(start = 8.dp).background(colors.secondaryContainer, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    androidx.compose.material3.Icon(
                                        app.mypantry.fridge.ui.LineIcons.Clock, contentDescription = null,
                                        tint = colors.onSecondaryContainer, modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        "Eat first", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                        color = colors.onSecondaryContainer, modifier = Modifier.padding(start = 4.dp),
                                    )
                                }
                            }
                        }
                        val left = formatQty(e.stock.qty) + (e.stock.unit?.let { " $it" } ?: "") + " left"
                        val date = app.mypantry.fridge.domain.UseByEdit.of(e.stock.addedOn, e.stock.useByDays, e.stock.useByDate).dateLine(e.stock.addedOn)
                        listOf("Added $added", date, left).forEach {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        if (actions != null) {
                            BatchButton(app.mypantry.fridge.ui.LineIcons.Check, "Use up", "Use up $name, added $added") { actions.onUseUp(e) }
                            BatchButton(app.mypantry.fridge.ui.LineIcons.Trash, "Delete", "Delete $name, added $added") { actions.onDelete(e) }
                        }
                        MoveToButton(t.zone, "$name, added $added", onMove = { onMove(e, it) })
                    }
                }
            }
        }
    }
}

/** "Cucumber, 2 batches" (the sheet stays open while its tile does, even with one batch left). */
internal fun batchSheetTitle(t: RoomTile): String =
    t.entry.product.name + ", " + if (t.batches.size == 1) "1 batch" else "${t.batches.size} batches"

@Composable
private fun BatchButton(icon: ImageVector, label: String, description: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description }) {
        androidx.compose.material3.Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(label, modifier = Modifier.padding(start = 6.dp))
    }
}
