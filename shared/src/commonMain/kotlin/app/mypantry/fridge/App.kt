package app.mypantry.fridge

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationEventHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.mypantry.fridge.ui.iconTextSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import app.mypantry.fridge.domain.PantryView
import app.mypantry.fridge.domain.ThemeChoice
import app.mypantry.fridge.domain.autoTheme
import app.mypantry.fridge.domain.eatSoonCount
import app.mypantry.fridge.domain.moodFor
import app.mypantry.fridge.domain.roomZone
import app.mypantry.fridge.ui.FallingEffects
import app.mypantry.fridge.ui.LineIcons
import app.mypantry.fridge.ui.Mascot
import androidx.compose.ui.text.font.FontWeight
import app.mypantry.fridge.ui.rememberReducedMotion
import app.mypantry.fridge.ui.themeColorScheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.ui.SettingsScreen
import app.mypantry.fridge.ui.BackupReminderCard
import app.mypantry.fridge.ui.SauceOfferCard
import app.mypantry.fridge.ui.room.RoomScreen
import androidx.compose.foundation.layout.Column
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import app.mypantry.fridge.data.AppContainer
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.ui.EatSoonScreen
import app.mypantry.fridge.ui.EditSheet
import app.mypantry.fridge.ui.IdeasScreen
import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.NullableItemFormSaver
import app.mypantry.fridge.ui.PantryScreen
import app.mypantry.fridge.ui.PantryViewModel
import app.mypantry.fridge.ui.toForm
import app.mypantry.fridge.ui.AddFlow
import app.mypantry.fridge.ui.BackupBusyOverlay
import app.mypantry.fridge.ui.BackupSection
import app.mypantry.fridge.ui.BackupUi
import app.mypantry.fridge.ui.ImportReviewScreen
import app.mypantry.fridge.ui.CheerBanner
import app.mypantry.fridge.ui.UndoBar
import app.mypantry.fridge.ui.LocalPoofingId
import androidx.compose.runtime.CompositionLocalProvider

/** Sent with every network request (images now, Open Food Facts lookups in M6). */

private val tabs = listOf(LineIcons.Basket to "Pantry", LineIcons.Clock to "Eat soon", LineIcons.Bulb to "Ideas")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(container: AppContainer) {
    setSingletonImageLoaderFactory { ctx ->
        // Generic User-Agent (no personal details), as Open Food Facts asks of apps.
        ImageLoader.Builder(ctx).components {
            add(KtorNetworkFetcherFactory(httpClient = { app.mypantry.fridge.data.pantryHttpClient() }))
        }.build()
    }
    val vm = viewModel { PantryViewModel(container) }
    val entries by vm.entries.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val pantryView by vm.pantryView.collectAsStateWithLifecycle()
    val themeChoice by vm.themeChoice.collectAsStateWithLifecycle()
    val fallingFx by vm.fallingFx.collectAsStateWithLifecycle()
    val photoSuggestOn by vm.photoSuggestOn.collectAsStateWithLifecycle()
    val poofingId by vm.poofingId.collectAsStateWithLifecycle()
    val cheer by vm.cheer.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    val backupReminder by vm.backupReminder.collectAsStateWithLifecycle()
    val sauceOffer by vm.sauceOffer.collectAsStateWithLifecycle()
    val streak by vm.streak.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    val backup by vm.backup.collectAsStateWithLifecycle()
    // The save picker got a file / came back without one ("Export first" in Clear all follows these).
    var exportStarts by rememberSaveable { mutableIntStateOf(0) }
    var exportCancels by rememberSaveable { mutableIntStateOf(0) }
    val exportsDone by vm.exportsDone.collectAsStateWithLifecycle()
    val pickers = app.mypantry.fridge.ui.rememberBackupPickers(
        onExportTo = { exportStarts++; vm.exportTo(it) }, onImportFrom = vm::importFrom, onExportCancelled = { exportCancels++ },
    )
    val platformContext = coil3.compose.LocalPlatformContext.current
    val saveResult by vm.saveResult.collectAsStateWithLifecycle()
    val savedCount by vm.savedCount.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showBin by rememberSaveable { mutableStateOf(false) } // "Recently deleted", inside Settings
    val closeSettingsPage = { if (showBin) showBin = false else showSettings = false }
    // System back closes Settings (or its Recently deleted page first). Only composed while Settings is open, so a platform
    // without a back dispatcher can't fail on launch.
    if (showSettings) {
        NavigationEventHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { closeSettingsPage() },
        )
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var roomFull by rememberSaveable { mutableStateOf(false) }
    // Kitchen room on the Pantry tab: no search, list or floating "+ Add" (the room has its own).
    val roomMode = !showSettings && tab == 0 && pantryView == PantryView.Room
    val immersive = roomMode && roomFull // full-screen room: no top bar or tabs
    if (immersive) {
        NavigationEventHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { roomFull = false },
        )
    }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable(stateSaver = NullableItemFormSaver) { mutableStateOf<ItemForm?>(null) }
    val today by vm.today.collectAsStateWithLifecycle()
    val onEdit = { e: PantryEntry -> editing = e.toForm() }
    // "Used up?" comes from the view model, decided on the stored amount (not the one on screen).
    val usedUpAsk by vm.usedUpAsk.collectAsStateWithLifecycle()
    val onDelta = { e: PantryEntry, d: Double -> vm.adjustQty(e.stock.id, d) }
    val startAdding = { vm.resetSaveResult(); vm.resetLookup(); vm.resetReceipt(); vm.resetPhotoSuggestions(); adding = true }
    val autoNow = autoTheme(today)
    val choice = themeChoice
    if (choice == null) { // settings not read yet: plain background, no theme flash
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(autoNow.bg)))
        return
    }
    val theme = choice.resolve(today)
    val soon = entries.eatSoonCount(today)
    val mood = moodFor(soon, cheer = cheer != null)
    val reducedMotion = rememberReducedMotion()
    // Decorative motion (falling effects and M5 animations) follows both reduced-motion and the effects switch.
    val motion = !reducedMotion && (fallingFx ?: true)
    val rowActions = app.mypantry.fridge.ui.RowActions(
        motion, onUseUp = { vm.useUp(it.stock.id, animate = motion) }, onDelete = { vm.deleteToBin(it.stock.id) },
    )

    val scheme = androidx.compose.runtime.remember(theme) { themeColorScheme(theme) }
    MaterialTheme(colorScheme = scheme) {
      Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                if (!immersive) TopAppBar(
                    // One line: shrinks to fit beside the mascot, + and gear (large font, narrow screens); those keep their size.
                    title = {
                        Text(
                            if (showSettings && showBin) "Recently deleted" else if (showSettings) "Settings" else tabs[tab].second,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                                minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                            ),
                        )
                    },
                    navigationIcon = {
                        if (showSettings) TextButton(onClick = { closeSettingsPage() }) { Text("‹ Back") }
                        else Box(Modifier.padding(start = 8.dp).size(52.dp)) { Mascot(theme, mood, 52.dp) }
                    },
                    actions = {
                        // The round + (Add items) on the Pantry and Eat soon tabs, before the gear: reached early by TalkBack.
                        if (!showSettings && tab != 2) app.mypantry.fridge.ui.AddButton(onClick = startAdding)
                        if (!showSettings) {
                            // 48 dp tap target; TalkBack reads "Settings" (the icon's own label).
                            androidx.compose.material3.IconButton(onClick = { showSettings = true }, modifier = Modifier.size(48.dp)) {
                                androidx.compose.material3.Icon(LineIcons.Cog, contentDescription = "Settings")
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (!showSettings && !immersive) NavigationBar {
                    tabs.forEachIndexed { i, (icon, label) ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            // The pale pill behind the selected icon is the bar's own indicator; the label names the tab.
                            icon = { androidx.compose.material3.Icon(icon, contentDescription = null) },
                            label = { Text(label, fontWeight = if (tab == i) FontWeight.Medium else FontWeight.Normal) },
                        )
                    }
                }
            },
            snackbarHost = { undo?.let { u -> UndoBar(u, motion, onUndo = { vm.undo(u.id) }, onHide = { vm.hideUndo(u.id) }, onHold = { vm.holdUndo(u.id) }, onRelease = { vm.releaseUndo(u.id) }) } },
        ) { padding ->
            Box(Modifier.padding(padding)) {
              CompositionLocalProvider(LocalPoofingId provides poofingId) {
                when {
                    showSettings && showBin -> {
                        val bin by vm.bin.collectAsStateWithLifecycle()
                        val nowMillis = androidx.compose.runtime.remember(bin, today) { kotlin.time.Clock.System.now().toEpochMilliseconds() }
                        app.mypantry.fridge.ui.BinScreen(bin, nowMillis, onRestore = vm::restoreFromBin, onDeleteForever = vm::deleteForever)
                    }
                    showSettings -> SettingsScreen(
                        pantryView ?: PantryView.Scroll, vm::setPantryView,
                        choice, autoNow, vm::setTheme, fallingFx ?: true, vm::setFallingFx,
                        photoSuggest = photoSuggestOn, onPhotoSuggest = vm::setPhotoSuggestOn,
                        backup = {
                            BackupSection(
                                backup, pickers.available,
                                onExport = { pickers.export(vm.backupFileName()) },
                                onImport = pickers.import, onDismiss = vm::dismissBackup, motion = motion,
                                onExportWithoutPhotos = vm::exportWithoutPhotos,
                            )
                            app.mypantry.fridge.ui.ClearAllDataSection(
                                enabled = backup !is BackupUi.Busy, backup = backup, exportStarts = exportStarts, exportCancels = exportCancels, exportsDone = exportsDone,
                                onExportFirst = { pickers.export(vm.backupFileName()) },
                                onClear = {
                                    // Product pictures cached from Open Food Facts go too (memory and disk).
                                    vm.clearAllData { coil3.SingletonImageLoader.get(platformContext).let { it.memoryCache?.clear(); it.diskCache?.clear() } }
                                    editing = null; query = ""; tab = 0; roomFull = false; showBin = false; showSettings = false // back to the empty pantry
                                },
                            )
                        },
                        onOpenBin = { showBin = true },
                    )
                    roomMode -> Column {
                        if (sauceOffer.isNotEmpty() && !roomFull) {
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                SauceOfferCard(sauceOffer, onMove = vm::moveToSauces, onDismiss = vm::dismissSauceOffer)
                            }
                        } else if (backupReminder && !roomFull) {
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                BackupReminderCard(onBackUp = { showSettings = true }, onDismiss = vm::dismissBackupReminder)
                            }
                        }
                        val coachSeen by vm.roomCoachSeen.collectAsStateWithLifecycle()
                        val wipes by vm.wipes.collectAsStateWithLifecycle()
                        // After "Clear all data" the room starts again as on first run (doors, sheets, coach card).
                        androidx.compose.runtime.key(wipes) {
                            RoomScreen(
                                entries, today, fullScreen = roomFull, onToggleFullScreen = { roomFull = !roomFull },
                                onEdit = onEdit, onDelta = onDelta, onAdd = startAdding,
                                onMove = { batches, z, x, y -> vm.moveItems(batches.map { it.stock.id }, z, x, y) }, onPutAway = vm::putAway,
                                coachSeen = coachSeen, onCoachDone = vm::dismissRoomCoach, onReset = vm::resetRoom,
                                // No poof on room tiles: "Use up" goes at once (with Undo).
                                actions = app.mypantry.fridge.ui.RowActions(
                                    motion = false, onUseUp = { vm.useUp(it.stock.id, animate = false) }, onDelete = { vm.deleteToBin(it.stock.id) },
                                ),
                            )
                        }
                    }
                    tab == 0 -> PantryScreen(
                        entries, pantryView, today, query, { query = it }, onEdit, onDelta,
                        showBackupReminder = backupReminder, onBackUp = { showSettings = true },
                        onDismissReminder = vm::dismissBackupReminder, actions = rowActions,
                        sauceOffer = sauceOffer, onMoveSauces = vm::moveToSauces, onDismissSauces = vm::dismissSauceOffer,
                    )
                    tab == 1 -> EatSoonScreen(entries, today, onEdit, onDelta, rowActions)
                    else -> {
                        // Collected only while this tab shows, so the matching only runs when needed.
                        val ideas by vm.ideas.collectAsStateWithLifecycle()
                        val cuisine by vm.ideasCuisine.collectAsStateWithLifecycle()
                        IdeasScreen(theme, mood, soon, entries, ideas, streak.current(today), savedCount, motion, cuisine, vm::setIdeasCuisine)
                    }
                }
              }
            }
        }
        // Decorative overlay above the UI; draws only, so taps go through.
        if (fallingFx == true && !reducedMotion) FallingEffects(theme)
        if (adding) {
            val lookup by vm.lookup.collectAsStateWithLifecycle()
            val receipt by vm.receipt.collectAsStateWithLifecycle()
            val receiptPhotos by vm.receiptPhotos.collectAsStateWithLifecycle()
            val receiptCheck by vm.receiptCheck.collectAsStateWithLifecycle()
            val photoSuggestions by vm.photoSuggestions.collectAsStateWithLifecycle()
            AddFlow(
                categories, saving, motion, saveResult,
                lookup = lookup, onScan = vm::lookUp, onLookupUsed = vm::consumeLookup, onCancelLookup = vm::resetLookup,
                readText = vm::readPhotoText,
                receipt = receipt, onReadReceipt = vm::readReceipt, onReceiptUsed = vm::consumeReceipt,
                receiptPhotos = receiptPhotos,
                onCancelReceipt = vm::resetReceipt, onRemoveReceiptPhoto = vm::removeReceiptPhoto, onReceiptPhotoAdded = vm::receiptPhotoAdded,
                onConfirm = vm::saveAll,
                onClose = { adding = false; vm.resetSaveResult(); vm.resetLookup(); vm.resetReceipt(); vm.resetPhotoSuggestions(); vm.releaseCheer() },
                photos = photoSuggestions, photoSuggestOn = photoSuggestOn,
                onWantPhotos = vm::wantPhotos, onDismissPhoto = vm::dismissPhoto,
                receiptCheck = receiptCheck, onLeaveReview = vm::leaveReview,
            )
        }
        when (val b = backup) {
            is BackupUi.Review -> ImportReviewScreen(b, onConfirm = vm::confirmImport, onCancel = vm::dismissBackup)
            is BackupUi.Busy -> BackupBusyOverlay(b.text)
            else -> Unit
        }
        CheerBanner(cheer, motion, onDone = vm::clearCheer)
        usedUpAsk?.let { ask ->
            app.mypantry.fridge.ui.UsedUpDialog(
                ask.name,
                onRemove = { vm.closeUsedUpAsk(); vm.deleteToBin(ask.stockId) },
                onKeep = vm::closeUsedUpAsk,
                onCancel = { vm.closeUsedUpAsk(); vm.setQty(ask.stockId, ask.before) },
            )
        }
      }
        editing?.let { form ->
            EditSheet(
                initial = form, categories = categories, saving = saving,
                onDismiss = { editing = null },
                onSave = { if (vm.save(it)) editing = null },
                onUseUp = { vm.useUp(it, animate = motion && pantryView != PantryView.Room); editing = null },
                onDelete = { vm.deleteToBin(it); editing = null },
                readText = vm::readPhotoText,
                // Kitchen room only: where it is now and "Move to…" (moves at once, with Undo).
                place = if (pantryView == PantryView.Room) form.stockId?.let { id -> entries.firstOrNull { it.stock.id == id }?.roomZone() } else null,
                onMoveTo = form.stockId?.let { id -> { z: app.mypantry.fridge.domain.Zone -> vm.moveItem(id, z) } },
            )
        }
    }
}
