package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.db.Category
import app.mypantry.fridge.domain.DateEntry
import app.mypantry.fridge.domain.formatQty
import app.mypantry.fridge.domain.text
import app.mypantry.fridge.domain.UseByEdit
import app.mypantry.fridge.domain.dateLine
import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.suggestCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheet(
    initial: ItemForm, categories: List<Category>, saving: Boolean,
    onDismiss: () -> Unit, onSave: (ItemForm) -> Unit, onUseUp: (Long) -> Unit,
    saveLabel: String = "Save", title: String? = null,
    /** Shown above the form, e.g. why a scan opened it ("Not on Open Food Facts yet…"). */
    note: String? = null,
    /** Reads the words on a photo; null = no text reading on this device. */
    readText: (suspend (String) -> app.mypantry.fridge.domain.TextLayout?)? = null,
    /** True when [initial] arrives with a fresh photo to read (Add flow → Photo of an item). */
    readInitialPhoto: Boolean = false,
    /** Kitchen room: where the item is now and "Move to…" (moves at once, with Undo); null = not shown. */
    place: app.mypantry.fridge.domain.Zone? = null,
    onMoveTo: ((app.mypantry.fridge.domain.Zone) -> Unit)? = null,
    /** "Delete" for an item you have: to Recently deleted (with Undo); null = not shown. */
    onDelete: ((Long) -> Unit)? = null,
    /** Opens straight on the camera ("Take photo" on a scanned review line); the new photo then shows. */
    openCamera: Boolean = false,
) {
    var camera by rememberSaveable { mutableStateOf(openCamera) }
    var f by rememberSaveable(initial, stateSaver = ItemFormSaver) { mutableStateOf(initial) }
    // New items follow the suggestion from the name (else "Other") until the user picks;
    // categories may arrive after the sheet opens. Nothing is saved until they tap the button.
    // New items also get a "Usually best within" use-by while none is entered (marked Suggested, always editable).
    val form = f.withSuggestedCategory(categories).let { if (it.categoryId == null) it.copy(categoryId = categories.otherId()) else it }
        .withSuggestedUseBy(categories)
    val categoryId = form.categoryId
    val category = categories.firstOrNull { it.id == categoryId }
    val suggested = form.categoryGuessed && form.suggestedCategoryName() != null

    // After a new photo, read its label and suggest the empty fields. [readFor] is the photo already
    // read, so rotating doesn't read it again; an existing item's own photo isn't re-read.
    var readFor by rememberSaveable { mutableStateOf(if (readInitialPhoto) null else initial.photoPath) }
    var reading by remember { mutableStateOf(false) }
    var readNote by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(f.photoPath) {
        val path = f.photoPath
        val read = readText
        if (path == null || read == null || path == readFor) return@LaunchedEffect
        reading = true
        val text = try { read(path) } finally { reading = false }
        if (f.photoPath != path) return@LaunchedEffect
        val s = text?.let(app.mypantry.fridge.domain.PackText::suggest) // by layout; flat text when there are no positions
        if (s != null) f = f.withPhotoSuggestion(s)
        readNote = if (s != null) "Filled in from the label. Check the fields marked Suggested; your photo is attached."
        else "Couldn't read the label. Type the details; your photo is attached."
        readFor = path
    }
    val shownNote = if (reading) "Reading the label on your photo…" else readNote ?: note

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title ?: if (f.stockId == null) "Add item" else "Edit item", style = MaterialTheme.typography.titleLarge)
            shownNote?.let {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                ) { Text(it, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(12.dp)) }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemImage(f.imageUrl, f.photoPath, category?.emoji ?: f.emoji, size = 72.dp, showOwnPhoto = f.showOwnPhoto, categoryName = category?.name, itemName = f.name)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Photo", fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            f.imageUrl != null && f.photoPath != null -> "Choose which picture shows"
                            f.imageUrl != null -> "Product image from Open Food Facts"
                            f.photoPath != null && f.stockId == null -> "Your photo becomes its picture when you save"
                            f.photoPath != null -> "Your photo"
                            else -> "Your photo shows when there's no product image"
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        OutlinedButton(onClick = { camera = true }) { Text(if (f.photoPath == null) "Take photo" else "Retake") }
                        if (f.photoPath != null) TextButton(onClick = { f = f.copy(photoPath = null, showOwnPhoto = false) }) { Text("Remove") }
                    }
                }
            }
            if (f.imageUrl != null && f.photoPath != null) {
                // Photo source: Open Food Facts image (default) or your own photo.
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "Product image", true to "My photo").forEach { (own, label) ->
                        FilterChip(
                            selected = f.showOwnPhoto == own, onClick = { f = f.copy(showOwnPhoto = own) },
                            label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            OutlinedTextField(
                f.name, { f = f.copy(name = it.take(FieldLimits.TEXT), suggested = f.suggested - SUGGESTED_NAME) },
                label = { Text(suggestedLabel("Name", SUGGESTED_NAME in f.suggested)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                f.brand, { f = f.copy(brand = it.take(FieldLimits.TEXT), suggested = f.suggested - SUGGESTED_BRAND) },
                label = { Text(suggestedLabel("Brand", SUGGESTED_BRAND in f.suggested)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                f.variant, { f = f.copy(variant = it.take(FieldLimits.TEXT), suggested = f.suggested - SUGGESTED_VARIANT) },
                label = { Text(suggestedLabel("Variant / flavour", SUGGESTED_VARIANT in f.suggested)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                f.barcode.orEmpty(), { v -> f = f.copy(barcode = v.filter { it.isDigit() }.take(FieldLimits.BARCODE).ifEmpty { null }) },
                label = { Text("Barcode (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )

            var open by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                    category?.let { CategoryBadge(it.name, it.emoji, 24.dp); androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp)) }
                    Text((category?.name ?: "Choose category") + if (suggested) "  · Suggested" else "")
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    categories.forEach { c ->
                        DropdownMenuItem(text = { Text(c.name) }, leadingIcon = { CategoryBadge(c.name, c.emoji) }, onClick = { f = f.copy(categoryId = c.id, categoryGuessed = false); open = false })
                    }
                }
            }

            var qtyMessage by remember { mutableStateOf<FieldMessage?>(null) }
            AdaptiveRow("Quantity") {
                QtyField(
                    f.qty, "quantity", original = initial.qty, newLine = f.stockId == null,
                    onChange = { q -> f = f.copy(qty = q) }, onMessage = { qtyMessage = it },
                )
            }
            FieldMessageText(qtyMessage)
            val addedOn = f.addedOn ?: today()
            val useBy = form.useBy
            val useBySuggested = SUGGESTED_USE_BY in form.suggested && form.useByTyped == null
            AdaptiveRow(suggestedLabel("Use within", useBySuggested)) {
                UseWithinSwitch(f.useByAsDate) { asDate -> f = f.showUseByAsDate(asDate) }
            }
            if (f.useByAsDate) {
                // Shows the current use-by as a date; only typing changes what is saved.
                val digits = f.useByTyped ?: useBy.effective(addedOn)?.let(DateEntry::digitsOf).orEmpty()
                val message = when (val c = DateEntry.check(digits, today())) {
                    is DateEntry.Check.Invalid -> FieldMessage(c.message, true)
                    is DateEntry.Check.Past -> FieldMessage(DateEntry.PAST, false)
                    else -> null
                }
                UseByDateField(digits, message) { typed -> f = f.typeUseByDate(typed, today()) }
            } else {
                AdaptiveRow("Days") {
                    val shown = useBy.daysShown(addedOn)
                    Stepper(
                        shown?.toString() ?: "—", "use-by days",
                        onMinus = { f = f.stepUseByDays(-1, addedOn, base = useBy) },
                        onPlus = { f = f.stepUseByDays(+1, addedOn, base = useBy) },
                        minusEnabled = useBy.days != null || useBy.date != null,
                    )
                }
                if (useBy.date != null && useBy.date < addedOn) {
                    FieldMessageText(FieldMessage("That date is before it was added, so days start at 0.", false))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val date = useBy.effective(addedOn)
                Text(
                    useBy.dateLine(addedOn), // "Use by <date>" only for a typed date; days are an estimate
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (date != null || f.useByTyped?.isNotEmpty() == true) TextButton(onClick = { f = f.clearUseBy() }) { Text("Clear") }
            }
            // "Usually best within": pre-filled on new items; an item you already have is never changed unless you tap "Use this".
            val hint = form.useWithinSuggestion(categories, place)
            if (hint != null && (useBySuggested || (form.stockId != null && form.hasNoUseBy))) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(hint.text(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (!useBySuggested) TextButton(onClick = { f = f.withUseThis(categories, place) }) { Text("Use this") }
                }
            }

            if (place != null && onMoveTo != null && f.stockId != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "In the kitchen: ${place.title}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                    )
                    app.mypantry.fridge.ui.room.MoveToButton(place, f.name, onMoveTo)
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                f.stockId?.let { id -> TextButton(onClick = { onUseUp(id) }) { Text("Use up") } }
                f.stockId?.let { id -> onDelete?.let { del -> TextButton(onClick = { del(id) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } } }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(onClick = { onSave(form) }, enabled = form.canSave && !saving) { Text(saveLabel) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (camera) {
        Dialog(onDismissRequest = { camera = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    CameraScreen(
                        CameraMode.Photo, motion = false, lookingUp = false, onBarcode = {},
                        onPhoto = { path -> f = f.copy(photoPath = path, showOwnPhoto = f.showOwnPhoto || openCamera); camera = false },
                        onCancel = { camera = false },
                    )
                }
            }
        }
    }
}

/** "Brand · Suggested" while the value is still the photo's suggestion. */
fun suggestedLabel(label: String, suggested: Boolean) = if (suggested) "$label · Suggested" else label


