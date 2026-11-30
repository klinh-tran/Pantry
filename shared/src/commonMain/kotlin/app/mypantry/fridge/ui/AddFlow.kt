package app.mypantry.fridge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationEventHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.mypantry.fridge.db.Category
import app.mypantry.fridge.domain.text
import app.mypantry.fridge.domain.formatQty
import app.mypantry.fridge.domain.shortLabel
import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.AddNext
import app.mypantry.fridge.domain.AddStage
import app.mypantry.fridge.domain.SaveResult
import app.mypantry.fridge.domain.addFlowNext
import app.mypantry.fridge.domain.suggestCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FridgeBody = Color(0xFFFFF3C9)
private val FridgeDoorColor = Color(0xFFCFE8F7)
private val FridgeLine = Color(0xFF2B4A5E)
private val Shelf = Color(0xFFE3D49A)

/** Line being edited in the sheet: index into the lines, or -1 for a new line. */
private const val NEW_LINE = -1
private const val NO_SHEET = -2

/**
 * Full-screen Add flow: fridge door opens → pick a source → review editable lines → confirm →
 * items hop into the fridge. Nothing is saved until Confirm. [motion] false = no animations
 * (reduced motion or the effects switch is off).
 */
@Composable
fun AddFlow(
    categories: List<Category>, saving: Boolean, motion: Boolean, saveResult: SaveResult,
    lookup: LookupUi, onScan: (String) -> Unit, onLookupUsed: (Long) -> Unit, onCancelLookup: () -> Unit,
    readText: (suspend (String) -> app.mypantry.fridge.domain.TextLayout?)?,
    receipt: ReceiptUi, onReadReceipt: () -> Unit, onReceiptUsed: (Long) -> Unit,
    /** Receipt photos waiting to be read (kept by the view model, never in saved state). */
    receiptPhotos: List<String>,
    onCancelReceipt: () -> Unit, onRemoveReceiptPhoto: (String) -> Unit, onReceiptPhotoAdded: (String) -> Unit,
    onConfirm: (List<ItemForm>) -> Boolean, onClose: () -> Unit,
    /** Receipt photo suggestions: what's been found, the Settings switch, and asking/dismissing. */
    photos: PhotoSuggestUi = PhotoSuggestUi(), photoSuggestOn: Boolean = false,
    onWantPhotos: (List<app.mypantry.fridge.domain.PhotoQuery>) -> Unit = {}, onDismissPhoto: (String) -> Unit = {},
    /** The read receipt's total and line prices (view model memory only); dropped by [onLeaveReview]. */
    receiptCheck: ReceiptCheck? = null, onLeaveReview: () -> Unit = {},
) {
    var stage by rememberSaveable { mutableStateOf(AddStage.Choose) }
    var lines by rememberSaveable(stateSaver = ItemFormListSaver) { mutableStateOf(emptyList<ItemForm>()) }
    var sheetFor by rememberSaveable { mutableIntStateOf(NO_SHEET) }
    /** The edit sheet opens straight on the camera ("Take photo" on a scanned line). */
    var sheetCamera by rememberSaveable { mutableStateOf(false) }
    // Lines shown before this count slide in one after another; later ones slide in on their own.
    var staggered by rememberSaveable { mutableIntStateOf(0) }
    var filingDone by rememberSaveable { mutableStateOf(false) }
    // A new line's starting values (from a scan or photo) and the note shown above the form.
    var draft by rememberSaveable(stateSaver = NullableItemFormSaver) { mutableStateOf<ItemForm?>(null) }
    var sheetNote by rememberSaveable { mutableStateOf<String?>(null) }
    // Review's undo bar after ×, "Remove lines marked Check this" or "Clear all lines": the lines taken
    // off and their places (survives rotation). Only the list changes; nothing is saved until Confirm.
    var undoSeq by rememberSaveable { mutableStateOf(0L) }
    var undoShowing by rememberSaveable { mutableStateOf(false) }
    var undoText by rememberSaveable { mutableStateOf("") }
    var undoForms by rememberSaveable(stateSaver = ItemFormListSaver) { mutableStateOf(emptyList<ItemForm>()) }
    var undoPlaces by rememberSaveable { mutableStateOf("") }
    val takeOff = { r: Pair<List<ItemForm>, RemovedLines>? ->
        if (r != null) {
            lines = r.first
            staggered = minOf(staggered, lines.size)
            undoForms = r.second.removed.map { it.second }
            undoPlaces = r.second.removed.joinToString(",") { it.first.toString() }
            undoText = r.second.text
            undoSeq += 1
            undoShowing = true
        }
    }
    val putBack = {
        if (undoShowing) {
            val places = undoPlaces.split(',').filter { it.isNotEmpty() }.map { it.toInt() }
            lines = ReviewBulk.restore(lines, RemovedLines(places.zip(undoForms), undoText))
            undoShowing = false
        }
    }
    LaunchedEffect(stage) {
        if (stage != AddStage.Review) {
            undoShowing = false
            onLeaveReview() // the receipt's prices and total don't outlive Review
        }
    }
    val leaveCamera = { onCancelLookup(); stage = if (lines.isEmpty()) AddStage.Choose else AddStage.Review }
    var receiptMessage by rememberSaveable { mutableStateOf<String?>(null) }
    // Back or Cancel on the receipt screen: the view model stops any reading and deletes every receipt photo.
    val leaveReceipt = {
        onCancelReceipt()
        receiptMessage = null
        stage = if (lines.isEmpty()) AddStage.Choose else AddStage.Review
    }

    // Receipt read: its lines join the review (all editable); nothing found keeps you on the receipt screen.
    LaunchedEffect(receipt) {
        val r = receipt as? ReceiptUi.Ready ?: return@LaunchedEffect
        if (r.forms.isNotEmpty()) {
            if (lines.isEmpty()) staggered = r.forms.size
            lines = lines + r.forms.map { it.withSuggestedUseBy(categories) } // receipts have no dates: "Usually best within"
            receiptMessage = null
            stage = AddStage.Review
        } else {
            receiptMessage = r.message
        }
        onReceiptUsed(r.id)
    }

    // A lookup answer: found → a review line; otherwise the manual form with the barcode filled in.
    LaunchedEffect(lookup) {
        val r = lookup as? LookupUi.Ready ?: return@LaunchedEffect
        val form = when {
            r.form.categoryId != null -> r.form // your own product: its category
            else -> r.form.copy(categoryHint = r.categoryName).let { it.copy(categoryId = categories.idForName(it.suggestedCategoryName()) ?: categories.otherId(), categoryGuessed = true) }
        }
        if (r.found && form.name.isNotBlank()) {
            if (lines.isEmpty()) staggered = 1
            lines = lines + form.withSuggestedUseBy(categories)
            stage = AddStage.Review
        } else {
            draft = form
            sheetNote = r.message
            sheetFor = NEW_LINE
            stage = if (lines.isEmpty()) AddStage.Choose else AddStage.Review
        }
        onLookupUsed(r.id)
    }

    // Close only once saved (and the hop has finished); a failure returns to Review with the lines intact.
    LaunchedEffect(stage, filingDone, saveResult) {
        when (addFlowNext(stage, filingDone, saveResult)) {
            AddNext.Close -> onClose()
            AddNext.BackToReview -> { stage = AddStage.Review; filingDone = false }
            AddNext.Stay -> Unit
        }
    }

    // System back steps back one stage; ignored while the hop animation plays.
    NavigationEventHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = {
            // While saving, stay put: leaving now could drop the result or the lines.
            if (!saving) when (stage) {
                AddStage.Review -> stage = AddStage.Choose
                AddStage.Choose -> onClose()
                AddStage.Scan, AddStage.Photo -> leaveCamera()
                AddStage.Receipt -> leaveReceipt()
                AddStage.Filing -> Unit
            }
        },
    )

    // Receipt lines that could get a pack photo: asked once the lines settle (typing doesn't fire a search per letter).
    val photoQueries = if (photoSuggestOn) lines.mapNotNull { it.photoQuery() }.distinctBy { it.key } else emptyList()
    LaunchedEffect(photoQueries.map { it.key }) {
        delay(1_200)
        onWantPhotos(photoQueries)
    }

    val pictureFor = { f: ItemForm ->
        categories.firstOrNull { it.id == f.categoryId }.let { HopPicture(f.name, it?.name, it?.emoji ?: "🛒") }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Box(Modifier.fillMaxSize().safeDrawingPadding()) { // drawn outside the Scaffold, so keep clear of system bars
        when (stage) {
            AddStage.Choose -> ChooseSource(
                motion = motion, pending = lines.size,
                onType = { draft = null; sheetNote = null; sheetFor = NEW_LINE },
                onScan = { stage = AddStage.Scan },
                onPhoto = { stage = AddStage.Photo },
                onReceipt = { receiptMessage = null; stage = AddStage.Receipt },
                onBackToReview = { stage = AddStage.Review },
                onClose = onClose,
            )
            AddStage.Review -> ReviewLines(
                lines = lines, categories = categories, saving = saving, motion = motion, staggered = staggered,
                error = (saveResult as? SaveResult.Failed)?.message,
                banner = receiptBanner(lines, receiptCheck),
                onChange = { i, f -> lines = lines.toMutableList().also { it[i] = f } },
                onRemove = { i -> takeOff(ReviewBulk.removeAt(lines, i)) },
                onRemoveCheckThis = { takeOff(ReviewBulk.removeCheckThis(lines)) },
                onClearAll = { takeOff(ReviewBulk.clearAll(lines)) },
                undoBar = {
                    if (undoShowing) ReviewUndoBar(undoSeq, undoText, motion, onUndo = putBack, onHide = { undoShowing = false })
                },
                onEditDetails = { sheetCamera = false; sheetFor = it },
                onTakePhoto = { sheetCamera = true; sheetFor = it },
                photos = photos, onDismissPhoto = onDismissPhoto,
                onAddLine = { draft = null; sheetNote = null; sheetFor = NEW_LINE },
                onBack = { stage = AddStage.Choose },
                onConfirm = {
                    if (onConfirm(lines) && motion) { filingDone = false; stage = AddStage.Filing }
                },
            )
            AddStage.Scan -> CameraScreen(
                CameraMode.Barcode, motion, lookingUp = lookup is LookupUi.Looking,
                onBarcode = onScan, onPhoto = {}, onCancel = leaveCamera,
            )
            AddStage.Photo -> CameraScreen(
                CameraMode.Photo, motion, lookingUp = false, onBarcode = {},
                onPhoto = { path ->
                    draft = ItemForm(photoPath = path)
                    sheetNote = null // the sheet reads the label and says what it found
                    sheetFor = NEW_LINE
                    stage = if (lines.isEmpty()) AddStage.Choose else AddStage.Review
                },
                onCancel = leaveCamera,
            )
            AddStage.Receipt -> ReceiptCapture(
                photos = receiptPhotos, reading = receipt is ReceiptUi.Reading, message = receiptMessage, motion = motion,
                onAddPhoto = { p -> onReceiptPhotoAdded(p); receiptMessage = null },
                onRemovePhoto = onRemoveReceiptPhoto,
                onRead = onReadReceipt,
                onCancel = leaveReceipt,
            )
            AddStage.Filing -> FilingAnimation(lines.filter { it.name.isNotBlank() }.map(pictureFor), onDone = { filingDone = true })
        }
      }
    }

    if (sheetFor != NO_SHEET) {
        val idx = sheetFor
        EditSheet(
            initial = lines.getOrNull(idx) ?: draft ?: ItemForm(),
            categories = categories, saving = false,
            title = if (idx == NEW_LINE) "Type a name" else "Edit line",
            saveLabel = if (idx == NEW_LINE) "Add to review" else "Done",
            note = if (idx == NEW_LINE) sheetNote else null,
            readText = readText,
            readInitialPhoto = idx == NEW_LINE && draft?.photoPath != null,
            openCamera = sheetCamera && idx != NEW_LINE,
            onDismiss = { sheetFor = NO_SHEET; sheetCamera = false; draft = null; sheetNote = null },
            onSave = { f ->
                draft = null; sheetNote = null
                if (idx in lines.indices) {
                    val old = lines[idx]
                    // A typed name replaces the looked-up one: its check note no longer applies.
                    val kept = if (f.name != old.name) f.copy(lookupNote = null) else f
                    lines = lines.toMutableList().also { it[idx] = kept }
                } else {
                    if (stage == AddStage.Choose && lines.isEmpty()) staggered = 1
                    lines = lines + f
                }
                sheetFor = NO_SHEET
                sheetCamera = false
                stage = AddStage.Review
            },
            onUseUp = {},
        )
    }
}

/** The fridge: body, optional contents, and a door hinged on the left (no face). */
@Composable
private fun Fridge(width: Dp, height: Dp, doorAngle: () -> Float, contents: @Composable BoxScope.() -> Unit = {}) {
    val shape = RoundedCornerShape(width * 0.17f)
    Box(Modifier.size(width, height).clearAndSetSemantics {}) {
        Box(Modifier.fillMaxSize().background(FridgeBody, shape).border(3.dp, FridgeLine, shape), content = contents)
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    rotationY = doorAngle()
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    cameraDistance = 10f * density
                }
                .background(FridgeDoorColor, shape).border(3.dp, FridgeLine, shape),
        )
    }
}

@Composable
private fun ChooseSource(
    motion: Boolean, pending: Int, onType: () -> Unit, onScan: () -> Unit, onPhoto: () -> Unit, onReceipt: () -> Unit,
    onBackToReview: () -> Unit, onClose: () -> Unit,
) {
    val door = remember { Animatable(if (motion) 0f else -108f) }
    LaunchedEffect(Unit) {
        if (motion) { delay(150); door.animateTo(-108f, tween(900, easing = FastOutSlowInEasing)) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Add to pantry", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close") }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Fridge(112.dp, 148.dp, { door.value })
        }
        SourceCard("Type a name", "Always available.", primary = true, onClick = onType)
        SourceCard("Scan a barcode", "Name, brand and picture from Open Food Facts. You check it first.", onClick = onScan)
        SourceCard("Photo of an item", "For loose produce. Your photo is kept as the image.", onClick = onPhoto)
        SourceCard("Receipt / checkout screen", "Paper receipt or self-checkout screen. Several photos for a long one.", onClick = onReceipt)
        if (pending > 0) {
            OutlinedButton(onClick = onBackToReview, modifier = Modifier.fillMaxWidth()) {
                Text("Back to review ($pending ${if (pending == 1) "line" else "lines"})")
            }
        }
    }
}

/** A source option; with no [onClick] it shows a "Coming soon" state and can't be tapped. */
@Composable
private fun SourceCard(title: String, sub: String, primary: Boolean = false, onClick: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val enabled = onClick != null
    val colors = if (primary) CardDefaults.cardColors(containerColor = cs.primary, contentColor = cs.onPrimary)
    else CardDefaults.cardColors(containerColor = cs.surface, contentColor = cs.onSurface)
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = if (primary) cs.onPrimary else cs.onSurfaceVariant)
            }
            if (!enabled) {
                Surface(color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shape = RoundedCornerShape(50)) {
                    Text("Coming soon", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
    }
    val shape = RoundedCornerShape(22.dp)
    val border = if (primary) null else BorderStroke(2.dp, cs.outlineVariant)
    if (onClick != null) Card(onClick = onClick, shape = shape, colors = colors, border = border, modifier = Modifier.fillMaxWidth()) { body() }
    else Card(shape = shape, colors = colors, border = border, modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = 0.6f }) { body() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewLines(
    lines: List<ItemForm>, categories: List<Category>, saving: Boolean, motion: Boolean, staggered: Int, error: String?,
    banner: String? = null,
    onChange: (Int, ItemForm) -> Unit, onRemove: (Int) -> Unit, onEditDetails: (Int) -> Unit,
    onAddLine: () -> Unit, onBack: () -> Unit, onConfirm: () -> Unit,
    photos: PhotoSuggestUi = PhotoSuggestUi(), onDismissPhoto: (String) -> Unit = {},
    onRemoveCheckThis: () -> Unit = {}, onClearAll: () -> Unit = {}, undoBar: @Composable () -> Unit = {},
    onTakePhoto: (Int) -> Unit = {},
) {
    val count = lines.count { it.name.isNotBlank() }
    val checkCount = lines.count { it.showsCheckThis() }
    val valid = count > 0 && lines.all { it.name.isBlank() || (it.canSave && it.qty > 0 && it.qty <= app.mypantry.fridge.domain.MAX_QTY) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)) {
            TextButton(onClick = onBack, enabled = !saving, modifier = Modifier.offset(x = (-12).dp)) { Text("‹ Back") }
            Text("Review", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                when {
                    lines.any { it.receiptRaw != null } -> "Read from your receipt. Lines marked \"Check this\" need a look."
                    lines.any { it.barcode != null } -> "Scanned lines come from Open Food Facts or your pantry"
                    else -> "Typed by you"
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Nothing is saved until you confirm. Everything is editable. Brands and flavours stay separate.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            // The receipt's total against the lines (and a screen's item count). Wraps at any font size; never blocks Confirm.
            if (banner != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics {
                        contentDescription = "Receipt check: $banner"
                        liveRegion = LiveRegionMode.Polite
                    },
                ) { Text(banner, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive },
                ) { Text("⚠️ $error", fontWeight = FontWeight.Bold, modifier = Modifier.padding(14.dp)) }
            }
            // Bulk remove: no dialog, the undo bar brings them back. They wrap under each other at large font sizes.
            if (lines.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (checkCount > 0) {
                        OutlinedButton(
                            onClick = onRemoveCheckThis, enabled = !saving,
                            modifier = Modifier.heightIn(min = ReviewSpace.TOUCH_DP.dp).semantics {
                                contentDescription = "Remove lines marked Check this, ${linesText(checkCount)}"
                            },
                        ) { Text("Remove lines marked Check this") }
                    }
                    OutlinedButton(
                        onClick = onClearAll, enabled = !saving,
                        modifier = Modifier.heightIn(min = ReviewSpace.TOUCH_DP.dp).semantics {
                            contentDescription = "Clear all lines, ${linesText(lines.size)}"
                        },
                    ) { Text("Clear all lines", color = MaterialTheme.colorScheme.error) }
                }
            }
            lines.forEachIndexed { i, f ->
                key(i) {
                    SlideIn(motion, delayMs = if (i < staggered) i * 120 else 0) {
                        ReviewLine(
                            f, categories, { onChange(i, it) }, { onRemove(i) }, { onEditDetails(i) },
                            photo = f.packPhoto(photos), motion = motion, onDismissPhoto = onDismissPhoto,
                            onNotThis = { onChange(i, f.notThisProduct()); onEditDetails(i) },
                            onTakePhoto = { onTakePhoto(i) },
                        )
                    }
                }
            }
            OutlinedButton(onClick = onAddLine, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("+ Add a missing line") }
            if (lines.any { it.receiptRaw != null }) LocalReceiptExtras.current?.Tool() // debug builds only
        }
        undoBar() // above Confirm, never over a line
        Surface(tonalElevation = 2.dp) {
          Column {
            skippedLinesText(lines.size - count, done = false)?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(
                onClick = onConfirm, enabled = valid && !saving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 54.dp), // grows at large font sizes
            ) {
                Text(
                    when {
                        saving -> "Saving…"
                        error != null -> "Try again"
                        count == 1 -> "Add 1 item to pantry"
                        else -> "Add $count items to pantry"
                    },
                    fontWeight = FontWeight.ExtraBold,
                )
            }
          }
        }
    }
}

/**
 * A pack photo suggested from Open Food Facts for a receipt line with no picture: Use photo puts it
 * on the line (saved on Confirm), Dismiss hides it. Never applied by itself. Credited (CC BY-SA).
 * Buttons are 48 dp and wrap under each other at large font sizes. Hidden if the image won't load.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PackPhotoCard(itemName: String, p: app.mypantry.fridge.domain.PackPhoto, motion: Boolean, onUse: () -> Unit, onDismiss: () -> Unit) {
    var failed by remember(p.imageUrl) { mutableStateOf(false) }
    if (failed) return
    val cs = MaterialTheme.colorScheme
    val shown = remember(p.imageUrl) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(p.imageUrl) { if (motion) shown.animateTo(1f, tween(250)) }
    Surface(
        shape = RoundedCornerShape(16.dp), color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = shown.value },
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Suggested photo for $itemName: ${p.label}, from Open Food Facts" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                coil3.compose.AsyncImage(
                    model = p.imageUrl, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    onError = { failed = true },
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(cs.surface),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Suggested photo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(p.label, style = MaterialTheme.typography.bodyMedium)
                    Text("Photo: Open Food Facts, CC BY-SA", style = MaterialTheme.typography.bodySmall)
                }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onUse, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Use this photo for $itemName" }) {
                    androidx.compose.material3.Icon(LineIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Use photo", modifier = Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Dismiss suggested photo for $itemName" }) {
                    Text("Dismiss")
                }
            }
        }
    }
}

/**
 * The review's "Removed Milk. Undo" bar: the shared [UndoBar] (swipe away, waits while held), timed
 * like the pantry's ([app.mypantry.fridge.domain.MessageTimer]). The Add flow covers the main
 * screen's bar, so it has its own.
 */
@Composable
private fun ReviewUndoBar(id: Long, text: String, motion: Boolean, onUndo: () -> Unit, onHide: () -> Unit) {
    val now = { kotlin.time.Clock.System.now().toEpochMilliseconds() }
    val shownAt = remember(id) { now() }
    var heldSince by remember(id) { mutableStateOf<Long?>(null) }
    var releasedAt by remember(id) { mutableStateOf<Long?>(null) }
    val hide by rememberUpdatedState(onHide)
    LaunchedEffect(id, heldSince, releasedAt) {
        delay((app.mypantry.fridge.domain.MessageTimer.deadline(shownAt, heldSince, releasedAt) - now()).coerceAtLeast(0))
        hide()
    }
    UndoBar(
        UndoUi(id, text), motion, onUndo = onUndo, onHide = onHide,
        onHold = { heldSince = now(); releasedAt = null }, onRelease = { heldSince = null; releasedAt = now() },
    )
}

/** Demo "slideIn": 40dp from the right and faded, to place, over 0.4s. */
@Composable
private fun SlideIn(motion: Boolean, delayMs: Int, content: @Composable () -> Unit) {
    val t = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { if (motion) t.animateTo(1f, tween(400, delayMillis = delayMs, easing = FastOutSlowInEasing)) }
    Box(Modifier.graphicsLayer { translationX = (1f - t.value) * 40.dp.toPx(); alpha = t.value }) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewLine(
    f: ItemForm, categories: List<Category>, onChange: (ItemForm) -> Unit, onRemove: () -> Unit, onDetails: () -> Unit,
    photo: Pair<String, app.mypantry.fridge.domain.PackPhoto>? = null, motion: Boolean = false, onDismissPhoto: (String) -> Unit = {},
    onNotThis: () -> Unit = {}, onTakePhoto: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val category = categories.firstOrNull { it.id == f.categoryId }
    val suggested = f.categoryGuessed && f.suggestedCategoryName() != null
    Card(
        shape = RoundedCornerShape(20.dp), border = BorderStroke(2.dp, cs.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = cs.surface), modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (f.needsName) NeedsNameTag()
            f.receiptRaw?.let { Text("Read as: $it", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            val scanned = f.lookupLabel() != null
            if (scanned) ScannedLinePanel(f, onNotThis, onTakePhoto, onRemovePhoto = { onChange(f.withoutLookedUpPhoto()) })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Scanned lines show the looked-up picture bigger, so a wrong one is easy to spot.
                    ItemImage(f.imageUrl, f.photoPath, category?.emoji ?: "🛒", size = if (scanned) 96.dp else 56.dp, showOwnPhoto = f.showOwnPhoto, categoryName = category?.name, itemName = f.name)
                    TextButton(onClick = onDetails) { Text("Details") }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(f.name, { onChange(f.copy(name = it.take(FieldLimits.TEXT), suggested = f.suggested - SUGGESTED_NAME, lookupNote = null).withSuggestedCategory(categories).withSuggestedUseBy(categories)) }, label = { Text(suggestedLabel("Item name", SUGGESTED_NAME in f.suggested), maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    // Labels stay on one line: side by side only when both fit, else under each other.
                    val brandLabel = suggestedLabel("Brand", SUGGESTED_BRAND in f.suggested)
                    val variantLabel = suggestedLabel("Flavour / type", SUGGESTED_VARIANT in f.suggested)
                    val brandField: @Composable (Modifier) -> Unit = { m ->
                        OutlinedTextField(f.brand, { onChange(f.copy(brand = it.take(FieldLimits.TEXT), suggested = f.suggested - SUGGESTED_BRAND)) }, label = { Text(brandLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = m)
                    }
                    val variantField: @Composable (Modifier) -> Unit = { m ->
                        OutlinedTextField(f.variant, { onChange(f.copy(variant = it.take(FieldLimits.TEXT), suggested = f.suggested - SUGGESTED_VARIANT)) }, label = { Text(variantLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = m)
                    }
                    val measurer = rememberTextMeasurer()
                    val labelStyle = MaterialTheme.typography.bodyLarge // an empty box shows its label at this size
                    val density = LocalDensity.current
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val widest = remember(brandLabel, variantLabel, labelStyle, density) {
                            listOf(brandLabel, variantLabel).maxOf { with(density) { measurer.measure(it, labelStyle, maxLines = 1).size.width.toDp().value } }
                        }
                        if (stackBrandAndFlavour(maxWidth.value, widest)) {
                            Column(verticalArrangement = Arrangement.spacedBy(ReviewSpace.FIELD_GAP_DP.dp)) {
                                brandField(Modifier.fillMaxWidth()); variantField(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(ReviewSpace.FIELD_GAP_DP.dp)) {
                                brandField(Modifier.weight(1f)); variantField(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            photo?.let { (key, p) ->
                PackPhotoCard(f.name.ifBlank { "this line" }, p, motion, onUse = { onChange(f.withPackPhoto(p)) }, onDismiss = { onDismissPhoto(key) })
            }
            var qtyMessage by remember { mutableStateOf<FieldMessage?>(null) }
            // Wraps: when the chip leaves no room (long or "Suggested" category, large font), the −/+/× group
            // moves under it as one piece, at the right, so every button stays on screen.
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ReviewSpace.GAP_DP.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                var open by remember { mutableStateOf(false) }
                Box {
                    Surface(
                        onClick = { open = true }, shape = RoundedCornerShape(50),
                        color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer,
                        modifier = Modifier.semantics {
                            contentDescription = "Category: ${category?.name ?: "none"}${if (suggested) ", suggested" else ""}. Change"
                        },
                    ) {
                        Row(Modifier.padding(start = if (category != null) 8.dp else 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (category != null) { CategoryBadge(category.name, category.emoji, 24.dp); Spacer(Modifier.width(8.dp)) }
                            Text(
                                "${category?.name ?: "Choose category"}${if (suggested) " · Suggested" else ""} ▾",
                                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        categories.forEach { c ->
                            DropdownMenuItem(text = { Text(c.name) }, leadingIcon = { CategoryBadge(c.name, c.emoji) }, onClick = { onChange(f.copy(categoryId = c.id, categoryGuessed = false).withSuggestedUseBy(categories)); open = false })
                        }
                    }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    QtyField(
                        f.qty, "${f.name.ifBlank { "line" }} quantity", original = f.qty, newLine = true,
                        onChange = { q -> onChange(f.copy(qty = q)) }, onMessage = { qtyMessage = it },
                    )
                    IconButton(onClick = onRemove, modifier = Modifier.size(ReviewSpace.TOUCH_DP.dp).semantics { contentDescription = "Remove line" }) {
                        Text("×", fontSize = iconTextSize(24.dp), color = cs.error, modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }
            FieldMessageText(qtyMessage)
            val hint = if (SUGGESTED_USE_BY in f.suggested) f.useWithinSuggestion(categories) else null
            val typedDate = f.useBy.date
            when {
                hint != null -> Text("${hint.text()} · Suggested", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                typedDate != null -> Text("Use by ${typedDate.shortLabel()} ${typedDate.year}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                else -> f.useBy.days?.let {
                    Text("Use within $it ${if (it == 1L) "day" else "days"}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            when {
                f.receiptNote == RECEIPT_CHECK && f.receiptFingerprint() == f.receiptGuess ->
                    Text("Check this: not sure about this one.", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF8A3B12))
                f.receiptNote == RECEIPT_LEARNED && f.receiptFingerprint() == f.receiptGuess ->
                    Text("Matched from your earlier corrections.", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1D4A30))
                f.receiptRaw != null && f.receiptFingerprint() != f.receiptGuess ->
                    Text("Corrected: this receipt line will be recognised next time.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

/** What a tile hopping into the fridge shows: the food's icon, else its category's, else the emoji (photos aren't loaded here). */
private class HopPicture(val itemName: String, val categoryName: String?, val emoji: String)

@Composable
private fun HopTilePicture(p: HopPicture) {
    // Photos aren't loaded for the hop (as before), so every tile shows its food or category icon.
    when (val pic = app.mypantry.fridge.domain.noPhotoPicture(hasPicture = false, p.itemName, p.categoryName)) {
        is app.mypantry.fridge.domain.NoPhotoPicture.Food -> IconBadge(FoodIcons.of(pic.icon), 36.dp)
        is app.mypantry.fridge.domain.NoPhotoPicture.Category -> IconBadge(LineIcons.of(pic.icon), 36.dp)
        null -> Text(p.emoji, style = MaterialTheme.typography.titleLarge)
    }
}

/** The hop's length on its own clock (seconds): the door closes at the end. */
private const val HOP_END = 2.6f

/**
 * Door swings open, items hop onto the shelves (up to 6 shown), door closes, then [onDone], once.
 * A tap anywhere skips to the last frame and finishes at once ([AnimationSkip]); with a screen
 * reader on it starts at the last frame. Saving runs apart from this, so skipping changes nothing
 * else: the flow still closes when the items are saved, with the same "Added" message and Undo.
 */
@Composable
private fun FilingAnimation(emojis: List<HopPicture>, onDone: () -> Unit) {
    val shown = emojis.take(6)
    val clock = remember { Animatable(0f) }
    val skip = remember { app.mypantry.fridge.domain.AnimationSkip() }
    val screenReader = rememberScreenReaderOn()
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        // This screen only shows with motion on (reduced motion never gets here).
        if (!skip.start(motion = true, screenReader = screenReader)) {
            clock.snapTo(HOP_END)
            done()
            return@LaunchedEffect
        }
        clock.animateTo(HOP_END, tween(2600, easing = LinearEasing))
        delay(200)
        if (skip.finished()) done()
    }
    Column(
        // Top gap leaves room for the "Added N items" banner above the title.
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (skip.tap()) {
                        scope.launch { clock.snapTo(HOP_END) } // stops the hop on its last frame
                        done()
                    }
                }
            }
            .padding(start = 20.dp, end = 20.dp, top = 140.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val n = emojis.size
        Text(
            "Putting $n ${if (n == 1) "item" else "items"} away…",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
        )
        Text("Almost done", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            val doorAngle = {
                val f = clock.value / HOP_END
                keyframes(f, 0f to 0f, 0.12f to -108f, 0.82f to -108f, 1f to 0f)
            }
            Fridge(170.dp, 224.dp, doorAngle) {
                Box(Modifier.offset(y = 74.dp).fillMaxWidth().height(3.dp).background(Shelf))
                Box(Modifier.offset(y = 148.dp).fillMaxWidth().height(3.dp).background(Shelf))
                shown.forEachIndexed { k, picture ->
                    val start = 0.5f + k * 0.28f
                    Box(
                        Modifier.offset(x = if (k % 2 == 0) 16.dp else 96.dp, y = (12 + (k / 2) * 74).dp).size(44.dp)
                            .graphicsLayer {
                                // Demo "hop": up from below, overshoot to 1.12, settle.
                                val p = ((clock.value - start) / 0.5f).coerceIn(0f, 1f)
                                translationY = keyframes(p, 0f to 90f, 0.6f to -10f, 1f to 0f) * density
                                val s = keyframes(p, 0f to 0.4f, 0.6f to 1.12f, 1f to 1f)
                                scaleX = s; scaleY = s
                                alpha = keyframes(p, 0f to 0f, 0.6f to 1f, 1f to 1f)
                            }
                            .background(Color.White, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        HopTilePicture(picture)
                    }
                }
            }
        }
    }
}
