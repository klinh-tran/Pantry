package app.mypantry.fridge.ui

import androidx.compose.runtime.saveable.Saver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mypantry.fridge.data.AppContainer
import app.mypantry.fridge.db.Category
import app.mypantry.fridge.domain.MessageTimer
import app.mypantry.fridge.domain.suggestedHome
import app.mypantry.fridge.domain.UseWithin
import app.mypantry.fridge.domain.useWithin
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.FallingFx
import app.mypantry.fridge.domain.PhotoQuery
import app.mypantry.fridge.domain.PhotoSuggestSetting
import app.mypantry.fridge.domain.PackPhoto
import app.mypantry.fridge.data.lookup.PhotoSearchOutcome
import app.mypantry.fridge.data.lookup.PhotoSearchQueue
import kotlinx.coroutines.flow.update
import app.mypantry.fridge.domain.PantryView
import app.mypantry.fridge.domain.ThemeChoice
import app.mypantry.fridge.domain.Streak
import app.mypantry.fridge.domain.UseByEdit
import app.mypantry.fridge.data.backup.BackupContents
import app.mypantry.fridge.data.backup.BackupException
import app.mypantry.fridge.data.repo.UsedUp
import app.mypantry.fridge.data.repo.MoveResult
import app.mypantry.fridge.data.repo.PlacesSnapshot
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.ROOM_COACH_KEY
import app.mypantry.fridge.domain.BackupReminder
import app.mypantry.fridge.data.backup.PhotosTooBigException
import app.mypantry.fridge.data.backup.ImportMode
import app.mypantry.fridge.data.backup.ImportSummary
import app.mypantry.fridge.data.backup.ParseResult
import kotlin.coroutines.cancellation.CancellationException
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.suggestCategory
import app.mypantry.fridge.domain.SaveResult
import app.mypantry.fridge.data.repo.NewStock
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import app.mypantry.fridge.data.lookup.LookupResult
import app.mypantry.fridge.domain.Barcodes
import app.mypantry.fridge.domain.PhotoSuggestion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import app.mypantry.fridge.domain.Idea
import app.mypantry.fridge.domain.IdeaCuisine
import app.mypantry.fridge.domain.ideasFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** What the Add/Edit form edits. stockId == null means "new item". */
data class ItemForm(
    val stockId: Long? = null,
    val productId: Long? = null,
    val name: String = "",
    val brand: String = "",
    val variant: String = "",
    val categoryId: Long? = null,
    val qty: Double = 1.0,
    val useByDays: Long? = null,
    val photoPath: String? = null,
    val imageUrl: String? = null,
    val emoji: String = "",
    /** True while the category is the automatic suggestion (re-suggested as the name changes); a manual pick clears it. */
    val categoryGuessed: Boolean = false,
    /** When the stock line was added (null for a new item: today). */
    val addedOn: LocalDate? = null,
    /** Only set when the stored date is before [addedOn]; see [UseByEdit]. Never set together with [useByDays]. */
    val useByDate: LocalDate? = null,
    /** The product's barcode (from a scan, or typed); editable. */
    val barcode: String? = null,
    /** Fields filled from a photo's label ([SUGGESTED_NAME]…), shown as "Suggested" until edited. */
    val suggested: Set<String> = emptySet(),
    /** Receipt line as printed ("Read as"), or null when the line didn't come from a receipt. */
    val receiptRaw: String? = null,
    /** [receiptFingerprint] when suggested, to notice a correction. */
    val receiptGuess: String? = null,
    /** [RECEIPT_PLAIN], [RECEIPT_CHECK] or [RECEIPT_LEARNED]. */
    val receiptNote: Int = RECEIPT_PLAIN,
    /**
     * Category name from the other words on the photo label, receipt line or Open Food Facts entry,
     * used while the name itself doesn't suggest one (instead of Other).
     */
    val categoryHint: String? = null,
    /** Photo source: true = the user's photo, false = the Open Food Facts image (default). Only offered when there are both. */
    val showOwnPhoto: Boolean = false,
    /** Use within shown as a date (Days/Date switch). Only how it's shown: what is saved changes when the user edits it. */
    val useByAsDate: Boolean = false,
    /** The date digits the user typed ("02122026"), or null while untouched (the field shows the current use-by). */
    val useByTyped: String? = null,
    /** The typed date isn't a full, real date within 10 years: Save waits until it's fixed or cleared. */
    val useByTypedInvalid: Boolean = false,
    /** Where a scanned line came from: [LOOKUP_NONE] (typed, receipt…), [LOOKUP_OFF] or [LOOKUP_MINE]. */
    val lookupSource: Int = LOOKUP_NONE,
    /** Open Food Facts "check the name" note for a scanned line (apart from the receipt "Check this"), or null. */
    val lookupNote: String? = null,
) {
    val canSave get() = name.isNotBlank() && categoryId != null && !useByTypedInvalid
    /**
     * The use-by as it would be saved: a date being typed counts once it is a full, valid date (an
     * empty date field = none); otherwise the stored days or date. Unfinished typing changes nothing.
     */
    val useBy: UseByEdit get() = typedUseBy ?: UseByEdit(useByDays, if (useByDays != null) null else useByDate)

    private val typedUseBy: UseByEdit? get() = when {
        !useByAsDate || useByTyped == null || useByTypedInvalid -> null
        useByTyped.isEmpty() -> UseByEdit(null, null)
        else -> app.mypantry.fridge.domain.DateEntry.parse(useByTyped)?.let { UseByEdit(null, it) }
    }
    fun withUseBy(u: UseByEdit) = copy(useByDays = u.days, useByDate = u.date)
}

/** Keeps an open form across rotation, folding and process death. */
val ItemFormSaver: Saver<ItemForm, List<Any?>> = Saver(
    save = {
        listOf(
            it.stockId, it.productId, it.name, it.brand, it.variant, it.categoryId, it.qty, it.useByDays, it.photoPath, it.imageUrl, it.emoji,
            it.categoryGuessed, it.addedOn?.toEpochDays(), it.useByDate?.toEpochDays(), it.barcode,
            it.suggested.sorted().joinToString(","), it.receiptRaw, it.receiptGuess, it.receiptNote, it.categoryHint, it.showOwnPhoto,
            it.useByAsDate, it.useByTyped, it.useByTypedInvalid, it.lookupSource, it.lookupNote,
        )
    },
    restore = {
        ItemForm(
            it[0] as Long?, it[1] as Long?, it[2] as String, it[3] as String, it[4] as String, it[5] as Long?,
            it[6] as Double, it[7] as Long?, it[8] as String?, it[9] as String?, it[10] as String,
            it.getOrNull(11) as Boolean? ?: false, // older saved state has no flag
            (it.getOrNull(12) as Long?)?.let { d -> LocalDate.fromEpochDays(d) },
            (it.getOrNull(13) as Long?)?.let { d -> LocalDate.fromEpochDays(d) },
            it.getOrNull(14) as String?,
            (it.getOrNull(15) as String?)?.split(',')?.filter { s -> s.isNotEmpty() }?.toSet() ?: emptySet(),
            it.getOrNull(16) as String?, it.getOrNull(17) as String?, it.getOrNull(18) as Int? ?: RECEIPT_PLAIN, it.getOrNull(19) as String?, it.getOrNull(20) as Boolean? ?: false,
            it.getOrNull(21) as Boolean? ?: false, it.getOrNull(22) as String?, it.getOrNull(23) as Boolean? ?: false,
            it.getOrNull(24) as Int? ?: LOOKUP_NONE, it.getOrNull(25) as String?,
        )
    },
)

/** A list of forms (the Add review lines), kept across rotation and process death. */
val ItemFormListSaver: Saver<List<ItemForm>, Any> = Saver(
    save = { list -> ArrayList(list.map { with(ItemFormSaver) { save(it) } }) },
    restore = { saved -> (saved as List<*>).mapNotNull { ItemFormSaver.restore(it as List<Any?>) } },
)

/** A short celebration banner; [id] makes repeats distinct so each one shows again. */
data class Cheer(val id: Long, val message: String, val streak: Int? = null, val held: Boolean = false)

/** Same, where null means no form is open. */
val NullableItemFormSaver: Saver<ItemForm?, List<Any?>> = Saver(
    save = { f -> f?.let { with(ItemFormSaver) { save(it) } } },
    restore = { ItemFormSaver.restore(it) },
)

fun PantryEntry.toForm(): ItemForm {
    val u = UseByEdit.of(stock.addedOn, stock.useByDays, stock.useByDate)
    return ItemForm(
        stockId = stock.id, productId = product.id, name = product.name, brand = product.brand,
        variant = product.variant, categoryId = product.categoryId, qty = stock.qty,
        useByDays = u.days, photoPath = stock.userPhotoPath, imageUrl = product.officialImageUrl,
        emoji = categoryEmoji, addedOn = stock.addedOn, useByDate = u.date, useByAsDate = u.date != null, barcode = product.barcode,
        showOwnPhoto = stock.showOwnPhoto,
    )
}

/** [ItemForm.lookupSource]: not scanned, found on Open Food Facts, or your own saved product. */
const val LOOKUP_NONE = 0
const val LOOKUP_OFF = 1
const val LOOKUP_MINE = 2

const val SUGGESTED_NAME = "name"
const val SUGGESTED_BRAND = "brand"
const val SUGGESTED_VARIANT = "variant"

/**
 * Fills only the fields that are still empty from a photo's label, and marks them "Suggested".
 * Nothing the user typed is overwritten, and nothing is saved here.
 */
fun ItemForm.withPhotoSuggestion(s: PhotoSuggestion): ItemForm {
    var out = this
    val marks = suggested.toMutableSet()
    if (name.isBlank() && s.name.isNotBlank()) { out = out.copy(name = s.name); marks += SUGGESTED_NAME }
    if (brand.isBlank() && s.brand.isNotBlank()) { out = out.copy(brand = s.brand); marks += SUGGESTED_BRAND }
    if (variant.isBlank() && s.variant.isNotBlank()) { out = out.copy(variant = s.variant); marks += SUGGESTED_VARIANT }
    return out.copy(suggested = marks, categoryHint = s.categoryName ?: categoryHint)
}

fun List<Category>.idForName(name: String?): Long? = name?.let { n -> firstOrNull { it.name.equals(n, ignoreCase = true) }?.id }
fun List<Category>.otherId(): Long? = idForName(CategoryNames.OTHER) ?: lastOrNull()?.id

/** The category suggested for this form: from the name, else from the label's other words ([ItemForm.categoryHint]). */
fun ItemForm.suggestedCategoryName(): String? = suggestCategory(name) ?: categoryHint

/**
 * New items only: while the category hasn't been picked by hand, follow the suggestion from the
 * name, then from the other label words, falling back to Other. Existing items and manual picks are left alone.
 */
fun ItemForm.withSuggestedCategory(categories: List<Category>): ItemForm {
    val auto = stockId == null && (categoryId == null || categoryGuessed)
    if (!auto) return this
    return copy(categoryId = categories.idForName(suggestedCategoryName()) ?: categories.otherId(), categoryGuessed = true)
}

/** [ItemForm.suggested] mark: the use-by days are the "Usually best within" suggestion (re-suggested as the name changes). */
const val SUGGESTED_USE_BY = "useBy"
/** [ItemForm.suggested] mark: the user set, changed or cleared the use-by, so it is never suggested again. */
const val USE_BY_CHOSEN = "useByChosen"

/**
 * The "Usually best within" suggestion for what the form describes now (its category and name), or
 * null. Room mode: none when the item is in the freezer ([zone]) or would be auto-placed there
 * (its suggested home), since freezer food is frozen food.
 */
fun ItemForm.useWithinSuggestion(categories: List<Category>, zone: Zone? = null): UseWithin? {
    val category = categories.firstOrNull { it.id == categoryId }?.name
    if (zone == Zone.Freezer || suggestedHome(category, name, variant) == Zone.Freezer) return null
    return useWithin(category, name, variant)
}

/** No use-by date or days of its own. */
val ItemForm.hasNoUseBy: Boolean get() = useByDays == null && useByDate == null

/**
 * New items and review lines only: while the use-by is empty (or still the suggestion), fill in
 * the suggested days, marked "Suggested", following the name and category. Anything entered wins
 * and is never replaced, and an existing item is never changed here (its form offers "Use this").
 */
fun ItemForm.withSuggestedUseBy(categories: List<Category>): ItemForm {
    if (stockId != null || USE_BY_CHOSEN in suggested) return this
    val isSuggestion = SUGGESTED_USE_BY in suggested
    if (!hasNoUseBy && !isSuggestion) return this // a date that came with it (or was typed) wins
    val s = useWithinSuggestion(categories)
    return when {
        s != null -> copy(useByDays = s.days.toLong(), useByDate = null, suggested = suggested + SUGGESTED_USE_BY)
        isSuggestion -> copy(useByDays = null, useByDate = null, suggested = suggested - SUGGESTED_USE_BY) // no longer fits
        else -> this
    }
}

/** The user set, changed or cleared the use-by: theirs from now on. */
fun ItemForm.withChosenUseBy(u: UseByEdit): ItemForm = withUseBy(u).copy(suggested = suggested - SUGGESTED_USE_BY + USE_BY_CHOSEN)

/**
 * The Days/Date switch. Only changes how the use-by is shown: the other form shows the converted
 * value, and nothing that gets saved changes until the user types a date or uses the stepper.
 * Back to Days, a full valid typed date is kept; an empty, unfinished or invalid one is dropped,
 * so the use-by is what it was before (an estimate stays days).
 */
fun ItemForm.showUseByAsDate(asDate: Boolean): ItemForm {
    if (asDate == useByAsDate) return this
    if (asDate) return copy(useByAsDate = true, useByTyped = null, useByTypedInvalid = false)
    val typedDate = useBy.date.takeIf { useByTyped?.isNotEmpty() == true && !useByTypedInvalid }
    val kept = if (typedDate != null) withChosenUseBy(UseByEdit(null, typedDate)) else this
    return kept.copy(useByAsDate = false, useByTyped = null, useByTypedInvalid = false)
}

/**
 * The user typed in the date field. Only the text and whether it is a valid date are kept here; it
 * counts in [ItemForm.useBy] once it is a full, valid date (or the field is empty), so every keystroke
 * on the way (each one an unfinished date) leaves the stored use-by alone.
 */
fun ItemForm.typeUseByDate(typed: String, today: LocalDate): ItemForm {
    val digits = app.mypantry.fridge.domain.DateEntry.clean(typed)
    val invalid = app.mypantry.fridge.domain.DateEntry.check(digits, today) is app.mypantry.fridge.domain.DateEntry.Check.Invalid
    return copy(useByAsDate = true, useByTyped = digits, useByTypedInvalid = invalid)
}

/**
 * The Days stepper ([delta] +1 / −1) from [base] (what the sheet shows, the suggestion included):
 * saves days from then on (a typed date becomes days once stepped).
 */
fun ItemForm.stepUseByDays(delta: Int, addedOn: LocalDate, base: UseByEdit = useBy): ItemForm =
    withChosenUseBy(if (delta > 0) base.later(addedOn) else base.earlier(addedOn)).copy(useByTyped = null, useByTypedInvalid = false)

/** "Clear": no use-by at all. */
fun ItemForm.clearUseBy(): ItemForm = withChosenUseBy(UseByEdit(null, null)).copy(useByTyped = null, useByTypedInvalid = false)

/** "Use this" on an item that has no use-by: the suggested days, counted from when it was added. */
fun ItemForm.withUseThis(categories: List<Category>, zone: Zone? = null): ItemForm =
    useWithinSuggestion(categories, zone)?.let { withChosenUseBy(UseByEdit(it.days.toLong(), null)) } ?: this

fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

const val POOF_MS = 380L

/** A barcode lookup for the Add flow. [Ready] is handed over once ([id]) and then cleared. */
sealed interface LookupUi {
    data object Idle : LookupUi
    data class Looking(val barcode: String) : LookupUi
    /**
     * [found] true: goes straight to a review line. false: the manual form opens with what we have
     * (at least the barcode) and [message] at the top. [categoryName] is only a suggestion.
     */
    data class Ready(val id: Long, val form: ItemForm, val found: Boolean, val message: String?, val categoryName: String?) : LookupUi
}

/** Reading receipt photos for the Add flow; [Ready] is handed over once ([id]). */
sealed interface ReceiptUi {
    data object Idle : ReceiptUi
    data class Reading(val photos: Int) : ReceiptUi
    /** [forms] become review lines; [message] says why there are none. */
    data class Ready(val id: Long, val forms: List<ItemForm>, val message: String?) : ReceiptUi
}

/** What Review says when reading the receipt photos failed (they're deleted all the same). */
const val RECEIPT_READ_FAILED = "Couldn't read those photos. They've been deleted. Try taking them again."

/** Photos taken but never saved are removed after this long (a form may still be open meanwhile). */
const val UNUSED_PHOTO_AGE_MS = 24L * 60 * 60 * 1000

/** How long "Undo" is offered after "Use up". */
const val UNDO_MS = MessageTimer.SHOW_MS

/** "Used up?" for [stockId] ([name]), which had [before] before the minus took it to 0 (Cancel puts that back). */
data class UsedUpAsk(val stockId: Long, val name: String, val before: Double)

/** The undo snackbar; without [canUndo] it is just a message (same place, same time). */
data class UndoUi(val id: Long, val text: String, val canUndo: Boolean = true)

/** "Moved Milk to Cupboard (in +3 more)." */
fun movedText(name: String?, zone: Zone, hiddenWithItem: Int): String =
    "Moved ${name?.takeIf { it.isNotBlank() } ?: "1 item"} to ${zone.title}" +
        (if (hiddenWithItem > 0) " (in +$hiddenWithItem more)" else "") + "."

/** Undo refused: something it would put back was moved again after it. Nothing was changed. */
const val UNDO_STALE_TEXT = "Can't undo: things were moved again since."

/** A move that couldn't be saved: nothing changed and the tile is back where it was. */
fun moveFailedText(name: String?): String = "Couldn't move ${name?.takeIf { it.isNotBlank() } ?: "it"}. Try again."

/** Backup screen state. The checked backup is kept here, so Confirm never re-reads the file. */
sealed interface BackupUi {
    data object Idle : BackupUi
    data class Busy(val text: String) : BackupUi
    data class Message(val text: String, val error: Boolean) : BackupUi
    /** Photos are more than one backup can hold: offer to save the same file without them. */
    data class PhotosTooBig(val text: String, val sink: ByteSink) : BackupUi
    data class Review(
        val contents: BackupContents, val merge: ImportSummary, val currentItems: Int, val currentProducts: Int,
    ) : BackupUi
}

/** After OK, a swipe, Cancel or leaving the review: back to nothing shown, except while working. */
fun BackupUi.afterDismiss(): BackupUi = if (this is BackupUi.Busy) this else BackupUi.Idle

private fun nowIso(): String = Clock.System.now().toString()
private fun friendly(e: Throwable) = (e as? BackupException)?.message ?: "Something went wrong. Nothing was changed."

class PantryViewModel(private val c: AppContainer) : ViewModel() {
    val entries: StateFlow<List<PantryEntry>> =
        c.stock.observeEntries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val categories: StateFlow<List<Category>> =
        c.categories.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Meal ideas, worked out on a background thread whenever stock changes (null until the first
     * result). Straight from the database flow, so it never flashes "no ideas" before stock loads.
     * Only runs while the Ideas tab collects it.
     */
    /** Today, moving on just after midnight while the app is on screen (use-by chips, Eat soon, theme, Ideas). */
    val today: StateFlow<LocalDate> = app.mypantry.fridge.domain.todayTicks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), today())

    /** The Ideas tab's cuisine filter (All / Vietnamese / Everyday UK), remembered in settings. */
    val ideasCuisine: StateFlow<IdeaCuisine> = c.settings.observe(IdeaCuisine.KEY).map { IdeaCuisine.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IdeaCuisine.All)

    fun setIdeasCuisine(cuisine: IdeaCuisine) = io { c.settings.put(IdeaCuisine.KEY, cuisine.stored) }

    /** The Vietnamese dish list (composeResources/files/dishes.json), read once when Ideas first needs it; null if unreadable. */
    private val dishBook = viewModelScope.async(Dispatchers.Default, start = kotlinx.coroutines.CoroutineStart.LAZY) {
        try {
            app.mypantry.fridge.domain.DishBooks.parse(app.mypantry.fridge.resources.Res.readBytes("files/dishes.json").decodeToString())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null // Everyday UK ideas still show
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val ideas: StateFlow<List<Idea>?> = combine(c.stock.observeEntries(), today, ideasCuisine) { e, d, k -> Triple(e, d, k) }
        .mapLatest { (e, d, k) -> ideasFor(e, d, dishBook.await(), k) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** One writer at a time, in tap order. */
    // Database and file work: one writer at a time, on the IO pool (reads in the repos use IO too).
    private val writer = Dispatchers.IO.limitedParallelism(1)
    private fun io(block: () -> Unit) { viewModelScope.launch(writer) { block() } }

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /**
     * The stepper. When the minus takes the stored amount from above 0 to 0, "Used up?" is asked
     * ([usedUpAsk]); decided on the amount in the database, so quick double taps can't skip it.
     */
    fun adjustQty(stockId: Long, delta: Double) {
        val name = entries.value.firstOrNull { it.stock.id == stockId }?.product?.name.orEmpty()
        viewModelScope.launch {
            val change = withContext(writer) { c.stock.adjustQtyReporting(stockId, delta).also { if (it != null) noteChanges() } }
            if (delta < 0 && change != null && change.reachedZero) _usedUpAsk.value = UsedUpAsk(stockId, name, change.before)
        }
    }

    private val _usedUpAsk = MutableStateFlow<UsedUpAsk?>(null)
    /** "Used up?" waiting for an answer, or null. */
    val usedUpAsk: StateFlow<UsedUpAsk?> = _usedUpAsk.asStateFlow()
    /** The question was answered (Remove, Keep at 0 or Cancel). */
    fun closeUsedUpAsk() { _usedUpAsk.value = null }

    /** Sets an exact amount ("Used up?" → Cancel puts back what it was before the minus). */
    fun setQty(stockId: Long, qty: Double) = io { c.stock.setQty(stockId, qty); noteChanges() }

    /** "Delete" (swipe, or "Used up?" → Remove): to Recently deleted, with "Undo" for [UNDO_MS]. */
    fun deleteToBin(stockId: Long) {
        val name = entries.value.firstOrNull { it.stock.id == stockId }?.product?.name
        viewModelScope.launch {
            val moved = withContext(writer) {
                c.stock.moveToBin(stockId, Clock.System.now().toEpochMilliseconds()).also { if (it) noteChanges() }
            }
            if (moved) offer(if (name.isNullOrBlank()) "Moved 1 item to Recently deleted." else "Moved $name to Recently deleted.", UndoAction.Binned(stockId))
        }
    }
    private val _poofingId = MutableStateFlow<Long?>(null)
    /** The card currently playing its poof; it is deleted when the animation ends. */
    val poofingId: StateFlow<Long?> = _poofingId.asStateFlow()

    private val _cheer = MutableStateFlow<Cheer?>(null)
    val cheer: StateFlow<Cheer?> = _cheer.asStateFlow()
    private var cheerSeq = 0L
    fun clearCheer(id: Long) { if (_cheer.value?.id == id) _cheer.value = null }
    private fun cheer(message: String, streak: Int? = null) { _cheer.value = Cheer(++cheerSeq, message, streak) }

    val savedCount: StateFlow<Long> = c.settings.observe(Streak.SAVED_KEY).map { Streak.savedFromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val streak: StateFlow<Streak> = c.settings.observe(Streak.KEY).map { Streak.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Streak())

    /**
     * Poof (if [animate]) then delete and bump the streak. The wait lives here, not in the UI,
     * so rotating or folding mid-poof can't cancel the delete. "Undo" is offered for [UNDO_MS];
     * the photo file is deleted only once that has passed.
     */
    fun useUp(stockId: Long, animate: Boolean) {
        if (_poofingId.value == stockId) return
        viewModelScope.launch {
            if (animate) { _poofingId.value = stockId; delay(POOF_MS) }
            val name = entries.value.firstOrNull { it.stock.id == stockId }?.product?.name
            val used = withContext(writer) { c.stock.useUpWithUndo(stockId, today(), c.settings).also { if (it != null) noteChanges() } }
            if (_poofingId.value == stockId) _poofingId.value = null
            if (used != null) {
                offerUndo(used, name)
                cheer("Yum! Saved from the bin.", used.streak.days)
            }
        }
    }

    // ---------- Backup reminder ----------

    /** Whether the Pantry screen shows "Time for a backup?" (see [BackupReminder]). */
    val backupReminder: StateFlow<Boolean> = combine(
        c.settings.observe(BackupReminder.LAST_EXPORT_KEY), c.settings.observe(BackupReminder.SINCE_KEY),
        c.settings.observe(BackupReminder.CHANGES_KEY), c.settings.observe(BackupReminder.DISMISSED_KEY), today,
    ) { last, since, changes, dismissed, day -> BackupReminder.read(last, since, changes, dismissed) to day }
        .combine(c.stock.observeEntries()) { (state, day), e -> BackupReminder.shouldShow(state, day, hasItems = e.isNotEmpty()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Counts [n] saved changes towards the reminder. Call on the writer, after the change committed. */
    private fun noteChanges(n: Int = 1) {
        if (n <= 0) return
        runCatching {
            c.db.transaction {
                val s = c.settings
                if (s.get(BackupReminder.LAST_EXPORT_KEY) == null && s.get(BackupReminder.SINCE_KEY) == null) {
                    s.put(BackupReminder.SINCE_KEY, today().toString())
                }
                s.put(BackupReminder.CHANGES_KEY, BackupReminder.bumped(s.get(BackupReminder.CHANGES_KEY), n))
            }
        }
    }

    /** A backup was saved: the reminder starts again from today. Call on the writer. */
    private fun noteExport() {
        runCatching {
            c.db.transaction {
                c.settings.put(BackupReminder.LAST_EXPORT_KEY, today().toString())
                c.settings.put(BackupReminder.CHANGES_KEY, "0")
                c.settings.remove(BackupReminder.SINCE_KEY)
                c.settings.remove(BackupReminder.DISMISSED_KEY)
            }
        }
    }

    /** "Not now": quiet for another [BackupReminder.DAYS] days or [BackupReminder.CHANGES] changes. */
    fun dismissBackupReminder() = io {
        val changes = c.settings.get(BackupReminder.CHANGES_KEY)?.toIntOrNull() ?: 0
        c.settings.put(BackupReminder.DISMISSED_KEY, BackupReminder.dismissedValue(today(), changes))
    }

    // ---------- Sauces: the one-time "Move them?" ----------

    /** Items that look like sauces in other built-in categories, until Move or Not now (empty = no card). */
    val sauceOffer: StateFlow<List<app.mypantry.fridge.domain.SauceCandidate>> = combine(
        c.settings.observe(app.mypantry.fridge.domain.SauceOffer.KEY), c.stock.observeEntries(), c.categories.observeAll(),
    ) { done, e, cats ->
        if (done != null || cats.none { it.name.equals(app.mypantry.fridge.domain.CategoryNames.SAUCES, ignoreCase = true) }) emptyList()
        else app.mypantry.fridge.domain.SauceOffer.candidates(e)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Nothing to offer once Sauces exists: it's done, so later items (filed by hand) never bring the card up.
        viewModelScope.launch(writer) {
            combine(c.settings.observe(app.mypantry.fridge.domain.SauceOffer.KEY), c.stock.observeEntries(), c.categories.observeAll()) { d, e, cats -> Triple(d, e, cats) }
                .collect { (done, e, cats) ->
                    if (done == null && cats.any { it.name.equals(app.mypantry.fridge.domain.CategoryNames.SAUCES, ignoreCase = true) } &&
                        app.mypantry.fridge.domain.SauceOffer.candidates(e).isEmpty()
                    ) runCatching { c.settings.put(app.mypantry.fridge.domain.SauceOffer.KEY, "1") }
                }
        }
    }

    /** "Not now" (or the sheet closed without moving): the offer never comes back. */
    fun dismissSauceOffer() = io { c.settings.put(app.mypantry.fridge.domain.SauceOffer.KEY, "1") }

    /** Moves the ticked products to Sauces in one transaction; one Undo puts them all back. */
    fun moveToSauces(productIds: Set<Long>) {
        viewModelScope.launch {
            val result = withContext(writer) {
                runCatching {
                    val sauces = c.categories.all().firstOrNull { it.name.equals(app.mypantry.fridge.domain.CategoryNames.SAUCES, ignoreCase = true) }
                        ?: return@runCatching null
                    val before = c.products.moveToCategory(productIds, sauces.id)
                    c.settings.put(app.mypantry.fridge.domain.SauceOffer.KEY, "1")
                    if (before.isNotEmpty()) noteChanges(before.size)
                    sauces.id to before
                }
            }
            val (saucesId, before) = result.getOrNull() ?: run {
                if (result.isFailure) cheer("Couldn't move them. Try again.")
                return@launch
            }
            if (before.isEmpty()) return@launch
            offer(app.mypantry.fridge.domain.SauceOffer.moved(before.size), UndoAction.Categories(before, saucesId))
        }
    }

    // ---------- Undo ----------

    /** What an undo puts back. */
    private sealed interface UndoAction {
        class UseUp(val used: UsedUp) : UndoAction
        class Places(val snapshot: PlacesSnapshot) : UndoAction
        /** "Delete": the line went to Recently deleted; undo restores it (to its old place in the room). */
        class Binned(val stockId: Long) : UndoAction
        /** Moved to Sauces: back to their old categories (those still in Sauces). */
        class Categories(val previous: Map<Long, Long>, val movedTo: Long) : UndoAction
        data object None : UndoAction // a message only
    }

    /** The latest undoable action ("Use up", "Delete", a move, "Put away"), until its timer ends. Main thread only. */
    private class PendingUndo(
        val ui: UndoUi, val action: UndoAction, val shownAt: Long,
        var timer: Job? = null, var heldSince: Long? = null, var releasedAt: Long? = null,
    )
    private val clockStart = kotlin.time.TimeSource.Monotonic.markNow()
    private fun nowMs(): Long = clockStart.elapsedNow().inWholeMilliseconds

    /** (Re)starts [p]'s timer for its [MessageTimer] deadline: 5 s, paused while held, 2 s after release, 10 s at most. */
    private fun schedule(p: PendingUndo) {
        p.timer?.cancel()
        val due = MessageTimer.deadline(p.shownAt, p.heldSince, p.releasedAt)
        p.timer = viewModelScope.launch { delay((due - nowMs()).coerceAtLeast(0)); finishUndo(p) }
    }
    @kotlin.concurrent.Volatile private var pendingUndo: PendingUndo? = null
    private var undoSeq = 0L
    private val _undo = MutableStateFlow<UndoUi?>(null)
    /** The snackbar ("Used up Milk. Undo"), or null. */
    val undo: StateFlow<UndoUi?> = _undo.asStateFlow()

    private fun offerUndo(used: UsedUp, name: String?) =
        offer(if (name.isNullOrBlank()) "Used up 1 item." else "Used up $name.", UndoAction.UseUp(used))

    private fun offer(text: String, action: UndoAction) {
        pendingUndo?.let { finishUndo(it) } // one at a time: the previous one can't be undone any more
        val p = PendingUndo(UndoUi(++undoSeq, text, canUndo = action != UndoAction.None), action, shownAt = nowMs())
        pendingUndo = p
        _undo.value = p.ui
        schedule(p)
    }

    /** The undo window is over: now the photo file can go (if no other line uses it). */
    private fun finishUndo(p: PendingUndo) {
        if (_undo.value?.id == p.ui.id) _undo.value = null // the bar goes, always
        if (pendingUndo !== p) return
        pendingUndo = null
        p.timer?.cancel()
        val a = p.action
        if (a is UndoAction.UseUp) {
            val photo = a.used.line.userPhotoPath
            io { deletePhotoIfUnused(current(photo)) }
        }
    }

    /**
     * The snackbar was swiped away: the same as its time running out (it can't be undone any more,
     * nothing else happens). Ignored if [id] isn't the one showing.
     */
    fun hideUndo(id: Long) {
        val p = pendingUndo
        if (p != null && p.ui.id == id) finishUndo(p) else if (_undo.value?.id == id) _undo.value = null
    }

    /** A finger is on the snackbar: its timer waits (but never past [MessageTimer.MAX_MS]). */
    fun holdUndo(id: Long) {
        val p = pendingUndo?.takeIf { it.ui.id == id } ?: return
        p.heldSince = nowMs(); schedule(p)
    }

    /** The finger lifted (and the bar came back): it goes [MessageTimer.AFTER_RELEASE_MS] later. */
    fun releaseUndo(id: Long) {
        val p = pendingUndo?.takeIf { it.ui.id == id } ?: return
        p.heldSince = null; p.releasedAt = nowMs(); schedule(p)
    }

    /** The snackbar's "Undo". */
    fun undo(id: Long) {
        when (pendingUndo?.takeIf { it.ui.id == id }?.action) {
            is UndoAction.UseUp -> undoUseUp(id)
            is UndoAction.Places -> undoPlaces(id)
            is UndoAction.Binned -> undoBinned(id)
            is UndoAction.Categories -> undoCategories(id)
            else -> Unit
        }
    }

    /** "Moved N items to Sauces" undone, in one step. */
    private fun undoCategories(id: Long) {
        val p = pendingUndo?.takeIf { it.ui.id == id } ?: return
        val a = p.action as? UndoAction.Categories ?: return
        pendingUndo = null
        p.timer?.cancel()
        _undo.value = null
        io {
            runCatching { if (c.products.restoreCategories(a.previous, a.movedTo) > 0) noteChanges() }
                .onFailure { cheer("Couldn't undo. Try again.") }
        }
    }

    /** "Delete" undone: back from Recently deleted, to the place it had in the room. */
    private fun undoBinned(id: Long) {
        val p = pendingUndo?.takeIf { it.ui.id == id } ?: return
        val a = p.action as? UndoAction.Binned ?: return
        pendingUndo = null
        p.timer?.cancel()
        _undo.value = null
        restoreAndTell(a.stockId)
    }

    /**
     * Back from the bin (Undo or Restore). If it can't go back to its old spot (the shelf filled up
     * meanwhile), the snackbar says where it went instead.
     */
    private fun restoreAndTell(stockId: Long) {
        viewModelScope.launch {
            val r = withContext(writer) { c.stock.restoreReporting(stockId)?.also { noteChanges() } } ?: return@launch
            val name = r.name
            val zone = r.zone ?: return@launch
            val spot = r.spot ?: return@launch
            app.mypantry.fridge.domain.restoredText(name, zone, spot)?.let { offer(it, UndoAction.None) }
        }
    }

    private fun undoPlaces(id: Long) {
        val p = pendingUndo?.takeIf { it.ui.id == id } ?: return
        val a = p.action as? UndoAction.Places ?: return
        pendingUndo = null
        p.timer?.cancel()
        _undo.value = null
        // On the writer, so it runs after any move still being saved; refused if that move touched the same things.
        viewModelScope.launch(writer) {
            try {
                if (c.stock.restorePlaces(a.snapshot, c.products)) noteChanges()
                else cheer(UNDO_STALE_TEXT)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                cheer("Couldn't put it back. Drag it there again.")
            }
        }
    }

    // ---------- Kitchen room ----------

    /**
     * Moves an item in the room: dropped at ([x], [y]) design px, or with no point ("Move to…")
     * to the end of [zone]. Offers Undo; nothing happens if it's already there.
     */
    fun moveItem(stockId: Long, zone: Zone, x: Float? = null, y: Float? = null) = moveItems(listOf(stockId), zone, x, y)

    /** A Room tile's batches (one food) moved together: one transaction, one Undo. */
    fun moveItems(stockIds: List<Long>, zone: Zone, x: Float? = null, y: Float? = null) {
        if (stockIds.isEmpty()) return
        val name = entries.value.firstOrNull { it.stock.id in stockIds }?.product?.name
        viewModelScope.launch {
            val r = withContext(writer) {
                runCatching { c.stock.moveBatchesToSpot(stockIds, zone, c.products, x, y) }
                    .also { if (it.getOrNull() is MoveResult.Moved) noteChanges() }
            }
            r.onSuccess { if (it is MoveResult.Moved) offer(movedText(name, zone, it.hiddenWithItem), UndoAction.Places(it.snapshot)) }
                .onFailure { if (it is CancellationException) throw it else cheer(moveFailedText(name)) }
        }
    }

    /** "Put away": everything to its home, one Undo for all of it; if nothing moves, just says so. */
    fun putAway() {
        viewModelScope.launch {
            val r = withContext(writer) { runCatching { c.stock.putAway() }.also { if (it.getOrNull() != null) noteChanges() } }
            r.onSuccess { done ->
                if (done == null) offer("Everything is already in its place.", UndoAction.None)
                else offer(if (done.moved == 1) "Put away 1 item." else "Put away ${done.moved} items.", UndoAction.Places(done.snapshot))
            }.onFailure { cheer("Couldn't put things away. Nothing was changed.") }
        }
    }

    /** "Reset room" (after the user confirmed): suggested homes for all, remembered homes forgotten, one Undo. */
    fun resetRoom() {
        viewModelScope.launch {
            val r = withContext(writer) { runCatching { c.stock.resetRoom() }.also { if (it.getOrNull() != null) noteChanges() } }
            r.onSuccess { done ->
                if (done == null) offer("Everything is already in its suggested place.", UndoAction.None)
                else offer("Room reset.", UndoAction.Places(done.snapshot))
            }.onFailure { cheer("Couldn't reset the room. Nothing was changed.") }
        }
    }

    /** Whether the "Your kitchen" card has been dismissed; null while loading (then it isn't shown). */
    val roomCoachSeen: StateFlow<Boolean?> = c.settings.observe(ROOM_COACH_KEY).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun dismissRoomCoach() = io { c.settings.put(ROOM_COACH_KEY, "1") }

    /** Puts the used-up item back with its quantity, photo, dates and brand/flavour, and the streak as it was. */
    fun undoUseUp(id: Long) {
        val p = pendingUndo?.takeIf { it.ui.id == id } ?: return
        val used = (p.action as? UndoAction.UseUp)?.used ?: return
        pendingUndo = null
        p.timer?.cancel()
        _undo.value = null
        viewModelScope.launch(writer) {
            try {
                c.stock.undoUseUp(used, c.settings, photoPath = current(used.line.userPhotoPath))
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                deletePhotoIfUnused(current(used.line.userPhotoPath))
                cheer("Couldn't put it back. Add it again with the + button.")
            }
        }
    }

    private val _saveResult = MutableStateFlow<SaveResult>(SaveResult.Idle)
    /** Result of the last Add confirm; the Add flow reacts to it and resets it when it opens/closes. */
    val saveResult: StateFlow<SaveResult> = _saveResult.asStateFlow()
    fun resetSaveResult() { if (_saveResult.value != SaveResult.Saving) _saveResult.value = SaveResult.Idle }

    /**
     * Saves all reviewed lines in one transaction. Call from the Confirm tap only (never from an
     * effect), so a rotation during the hop animation can't save twice. Returns false if invalid or busy.
     * On success the "Added" cheer is held until [releaseCheer], so it stays up through the hop animation.
     */
    fun saveAll(lines: List<ItemForm>): Boolean {
        val ok = lines.filter { it.name.isNotBlank() }
        if (ok.isEmpty() || ok.any { !it.canSave || it.qty <= 0 || it.qty > app.mypantry.fridge.domain.MAX_QTY } || _saving.value) return false
        _saving.value = true
        _saveResult.value = SaveResult.Saving
        viewModelScope.launch(writer) {
            try {
                val r = c.stock.tryAddAll(
                    ok.map {
                        NewStock(it.name, it.categoryId!!, it.brand, it.variant, it.qty, it.useBy.days, it.photoPath, it.barcode, it.imageUrl, it.aliasToLearn(), it.showOwnPhoto, useByDate = it.useBy.date,
                            claimBarcode = it.lookupSource != LOOKUP_NONE)
                    },
                    today(), c.products,
                )
                if (r is SaveResult.Saved) {
                    noteChanges(r.count)
                    val added = if (r.count == 1) "Added 1 item. Tap it to change the use-by." else "Added ${r.count} items. Tap one to change the use-by."
                    _cheer.value = Cheer(
                        ++cheerSeq,
                        skippedLinesText(lines.size - ok.size, done = true)?.let { "$added $it" } ?: added,
                        held = true,
                    )
                }
                _saveResult.value = r
            } finally {
                _saving.value = false
                if (_saveResult.value == SaveResult.Saving) _saveResult.value = SaveResult.Idle
            }
        }
        return true
    }

    /** Lets a held cheer start its countdown (the Add flow has closed). */
    fun releaseCheer() { _cheer.value?.let { if (it.held) _cheer.value = it.copy(held = false) } }

    private val _backup = MutableStateFlow<BackupUi>(BackupUi.Idle)
    val backup: StateFlow<BackupUi> = _backup.asStateFlow()
    private fun backupBusy() = _backup.value is BackupUi.Busy

    fun backupFileName() = "pantry-backup-${today()}.zip"

    /**
     * Streams the zip (snapshot read in the writer, so it's consistent) to where the user chose.
     * Too many photos: nothing is written and "Export without photos" is offered for the same file.
     */
    private val _exportsDone = MutableStateFlow(0)
    /** Goes up each time an export finishes (saved, failed or photos too big), after [backup] shows its result. */
    val exportsDone: StateFlow<Int> = _exportsDone.asStateFlow()

    fun exportTo(sink: ByteSink, withPhotos: Boolean = true) {
        if (backupBusy()) return
        _backup.value = BackupUi.Busy(if (withPhotos) "Saving backup…" else "Saving backup without photos…")
        viewModelScope.launch(writer) {
            _backup.value = try {
                c.backup.export({ sink.open() }, nowIso(), withPhotos)
                noteExport()
                BackupUi.Message(
                    if (withPhotos) "Backup saved. Keep it somewhere safe, like Google Drive."
                    else "Backup saved without photos. Items will show their product picture or emoji when restored.",
                    error = false,
                )
            } catch (e: CancellationException) { throw e } catch (e: PhotosTooBigException) {
                BackupUi.PhotosTooBig(e.message.orEmpty(), sink)
            } catch (e: Exception) {
                sink.discard()
                BackupUi.Message("Couldn't save the backup. ${friendly(e)}", error = true)
            }
            _exportsDone.value += 1
        }
    }

    /** "Export without photos" after [BackupUi.PhotosTooBig]: the same file, data only. */
    fun exportWithoutPhotos() {
        val tooBig = _backup.value as? BackupUi.PhotosTooBig ?: return
        _backup.value = BackupUi.Idle
        exportTo(tooBig.sink, withPhotos = false)
    }

    /** Reads and checks the picked file; a good one opens the review screen. Never crashes on a bad file. */
    fun importFrom(source: ByteSource) {
        if (backupBusy()) return
        _backup.value = BackupUi.Busy("Checking backup…")
        viewModelScope.launch(writer) {
            _backup.value = try {
                when (val r = c.backup.parse(source.open())) {
                    is ParseResult.Failed -> BackupUi.Message(r.message, error = true)
                    is ParseResult.Ok -> BackupUi.Review(
                        r.contents, c.backup.preview(r.contents, ImportMode.Merge),
                        currentItems = c.stock.liveCount().toInt(), currentProducts = c.products.search("").size,
                    )
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                BackupUi.Message(friendly(e), error = true)
            }
        }
    }

    fun confirmImport(mode: ImportMode) {
        val review = _backup.value as? BackupUi.Review ?: return
        _backup.value = BackupUi.Busy(if (mode == ImportMode.Replace) "Saving a safety copy, then replacing…" else "Adding…")
        viewModelScope.launch(writer) {
            _backup.value = try {
                val (s, safety) = c.backup.import(review.contents, mode, nowIso())
                if (s.photosAdded > 0) shrinkOldPhotos(force = true) // photos from older backups may be big
                noteChanges()
                BackupUi.Message(app.mypantry.fridge.data.backup.importResultText(mode, s, safety), error = false)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                BackupUi.Message(friendly(e), error = true)
            }
        }
    }

    fun dismissBackup() {
        val now = _backup.value
        if (now is BackupUi.Busy) return
        if (now is BackupUi.PhotosTooBig) io { now.sink.discard() } // nothing was saved: remove the empty file
        _backup.value = now.afterDismiss()
    }

    /** null until the stored value has been read, so the Pantry tab never flashes the wrong layout. */
    val pantryView: StateFlow<PantryView?> = c.settings.observe(PantryView.key).map { PantryView.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPantryView(v: PantryView) = io { c.settings.put(PantryView.key, v.stored) }

    /** null until read, so a fixed theme never flashes the Auto one on launch. */
    val themeChoice: StateFlow<ThemeChoice?> = c.settings.observe(ThemeChoice.key).map { ThemeChoice.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setTheme(choice: ThemeChoice) = io { c.settings.put(ThemeChoice.key, choice.stored) }

    val fallingFx: StateFlow<Boolean?> = c.settings.observe(FallingFx.KEY).map { FallingFx.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setFallingFx(on: Boolean) = io { c.settings.put(FallingFx.KEY, FallingFx.toStored(on)) }

    /**
     * New: find-or-create the product, add stock. Edit: re-point this stock line to the product
     * matching the edited name/brand/variant, so other batches of the old product are untouched.
     */
    /** Returns false (and does nothing) if the form is invalid or a save is already running. */
    fun save(form: ItemForm): Boolean {
        if (!form.canSave || _saving.value) return false
        _saving.value = true
        val categoryId = form.categoryId!!
        viewModelScope.launch(writer) {
            val f = form.copy(photoPath = current(form.photoPath))
            var oldPhoto: String? = null
            try {
                c.db.transaction {
                    val pid = c.products.findOrCreate(f.name, categoryId, f.brand, f.variant)
                    val u = f.useBy // days, or a date only when days can't express it: never both
                    if (f.stockId == null) {
                        c.products.setBarcode(pid, f.barcode, strict = true)
                        c.products.fillImage(pid, f.imageUrl)
                        c.stock.add(pid, today(), qty = f.qty, useByDays = u.days, useByDate = u.date, userPhotoPath = f.photoPath, showOwnPhoto = f.showOwnPhoto, typed = true)
                    } else {
                        val s = c.stock.byId(f.stockId) ?: return@transaction
                        oldPhoto = s.userPhotoPath.takeIf { it != f.photoPath }
                        c.stock.saveEdit(
                            s.copy(productId = pid, qty = f.qty.coerceAtLeast(0.0), useByDays = u.days, useByDate = u.date, userPhotoPath = f.photoPath, showOwnPhoto = f.showOwnPhoto),
                            oldPid = s.productId, barcode = f.barcode, products = c.products,
                        )
                    }
                }
                deletePhotoIfUnused(oldPhoto) // only after the change is committed
                noteChanges()
            } catch (e: IllegalArgumentException) {
                cheer("Couldn't save: ${e.message}") // repository check; nothing was changed
            } finally {
                _saving.value = false
            }
        }
        return true
    }

    // ---------- Photos ----------

    /** Call on the writer, after the database change has committed. A photo that "Undo" may still need is kept. */
    private fun deletePhotoIfUnused(path: String?) {
        if (path == null || path == undoPhoto) return
        if (!c.stock.photoInUse(path)) runCatching { c.photos.delete(path) }
    }

    /** The photo of the item that can still be undone (read on the writer, set on main: a stale read only keeps a file). */
    private val undoPhoto: String? get() = (pendingUndo?.action as? UndoAction.UseUp)?.used?.line?.userPhotoPath

    /**
     * Photos the shrink pass moved this session (original -> smaller copy). A form opened before the
     * move still holds the original's path; saving it is translated, so no line points at a deleted file.
     * Writer only.
     */
    private val movedPhotos = mutableMapOf<String, String>()
    private fun current(path: String?): String? = path?.let { movedPhotos[it] ?: it }

    /**
     * Shrinks big photos saved before shrinking existed (once; again after a restore). The slow part
     * (decode, scale, encode) runs off the writer; each swap is one short step on it, so taps aren't held up.
     */
    private var shrinkJob: Job? = null

    private fun shrinkOldPhotos(force: Boolean = false) {
        shrinkJob?.cancel()
        shrinkJob = viewModelScope.launch {
            runCatching {
                val pass = c.photoShrink
                if (!force && withContext(writer) { pass.isDone() }) return@launch
                val todo = withContext(writer) { pass.candidates() }
                for (path in todo) {
                    val copy = withContext(Dispatchers.IO) { pass.copy(path) } ?: continue
                    withContext(writer) { if (pass.swap(path, copy)) movedPhotos[path] = copy }
                }
                withContext(writer) { pass.markDone() }
            }
        }
    }

    // ---------- Clear all data ----------

    /**
     * Settings → Clear all data (after typing DELETE): items, the bin, products, aliases, settings,
     * streak, lookup cache and every photo file. Anything waiting to be undone is dropped first.
     */
    private val _wipes = MutableStateFlow(0)
    /** Goes up after each "Clear all data", so screens holding their own state (the room's doors) start afresh. */
    val wipes: StateFlow<Int> = _wipes.asStateFlow()

    fun clearAllData(clearImageCache: () -> Unit = {}) {
        receiptChecks.forget()
        pendingUndo?.timer?.cancel()
        pendingUndo = null
        _undo.value = null
        _cheer.value = null
        _usedUpAsk.value = null
        shrinkJob?.cancel() // no smaller photo copy may land after the wipe
        viewModelScope.launch(writer) {
            val left = runCatching { c.wipe.clearAll() }.getOrNull()
            _wipes.value += 1
            runCatching(clearImageCache) // product pictures cached from Open Food Facts
            cheer(if (left != null) app.mypantry.fridge.data.clearAllResultText(left) else "Couldn't clear everything. Please try again.")
        }
    }

    // ---------- Recently deleted ----------

    /** The bin, newest first. */
    val bin: StateFlow<List<PantryEntry>> =
        c.stock.observeBin().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Restore: back in the pantry as it was. */
    fun restoreFromBin(stockId: Long) = restoreAndTell(stockId)

    /** Delete forever (after the bin screen's confirm); its photo file goes too if no other line uses it. */
    fun deleteForever(stockId: Long) = io {
        val photo = c.stock.deleteForever(stockId) ?: return@io
        deletePhotoIfUnused(current(photo))
    }

    init {
        // Receipt photos left by a killed app (or a closed screen) go at once, whatever their age.
        val startedAt = Clock.System.now().toEpochMilliseconds()
        io { runCatching { c.receiptImages.sweep(startedAt) } }
        // Bin lines older than 14 days go when the app opens (there is no background worker), photos too.
        io {
            runCatching {
                c.stock.purgeBin(Clock.System.now().toEpochMilliseconds()).forEach { deletePhotoIfUnused(current(it)) }
            }
        }
        // Room mode: items from before schema 4 (or an interrupted run) get their suggested home.
        // One transaction; it only touches items still unplaced, so it's safe on every launch.
        io { runCatching { c.stock.placeUnplaced() } }
        // Photo files no line uses (a retake, a cancelled form) are tidied on launch. Recent ones
        // are kept: a form that hasn't been saved yet may still be using them.
        io {
            runCatching {
                val used = c.stock.photoPaths()
                // After "Clear all data", every unused file goes, however new (no form survives a wipe).
                val all = c.settings.get(app.mypantry.fridge.data.TIDY_ALL_PHOTOS_KEY) != null
                val cutoff = if (all) Long.MAX_VALUE else Clock.System.now().toEpochMilliseconds() - UNUSED_PHOTO_AGE_MS
                c.photos.all().filter { it.path !in used && it.modifiedMillis < cutoff }.forEach { runCatching { c.photos.delete(it.path) } }
                if (all) c.settings.remove(app.mypantry.fridge.data.TIDY_ALL_PHOTOS_KEY)
            }
        }
        shrinkOldPhotos()
    }

    // ---------- Barcode lookup ----------

    private val _lookup = MutableStateFlow<LookupUi>(LookupUi.Idle)
    val lookup: StateFlow<LookupUi> = _lookup.asStateFlow()
    private var lookupJob: Job? = null
    private var lookupSeq = 0L

    /**
     * A scanned barcode: your own product with that barcode first (no network), then Open Food
     * Facts (cached, one request). Nothing is saved: the result becomes a review line or the manual form.
     */
    fun lookUp(raw: String) {
        if (_lookup.value is LookupUi.Looking) return
        val code = Barcodes.normalise(raw)
        if (code == null) {
            _lookup.value = LookupUi.Ready(++lookupSeq, ItemForm(), false, "That doesn't look like a product barcode. Type the details instead.", null)
            return
        }
        _lookup.value = LookupUi.Looking(code)
        lookupJob = viewModelScope.launch {
            val answer = app.mypantry.fridge.data.lookup.answerBarcode(
                code,
                mine = { k -> kotlinx.coroutines.withContext(writer) { runCatching { c.products.byBarcode(k) }.getOrNull() } },
                off = { k -> kotlinx.coroutines.withContext(Dispatchers.IO) { c.lookup.lookup(k) } },
            )
            val mine = (answer as? app.mypantry.fridge.data.lookup.BarcodeAnswer.Mine)?.product
            val ui = if (mine != null) {
                LookupUi.Ready(
                    ++lookupSeq,
                    ItemForm(name = mine.name, brand = mine.brand, variant = mine.variant, categoryId = mine.categoryId, imageUrl = mine.officialImageUrl, barcode = code, lookupSource = LOOKUP_MINE),
                    found = true, message = null, categoryName = null,
                )
            } else when (val r = (answer as app.mypantry.fridge.data.lookup.BarcodeAnswer.Off).result) {
                is LookupResult.Found -> with(r.product) {
                    LookupUi.Ready(
                        ++lookupSeq, ItemForm(name = name, brand = brand, variant = variant, imageUrl = imageUrl, barcode = code, lookupSource = LOOKUP_OFF, lookupNote = note),
                        found = true, message = null, categoryName = suggestCategory(name) ?: suggestCategory(categoryHint),
                    )
                }
                is LookupResult.NotFound -> LookupUi.Ready(
                    ++lookupSeq, ItemForm(barcode = code), false,
                    "Not on Open Food Facts yet. Type the details; the barcode is kept.", null,
                )
                is LookupResult.Failed -> LookupUi.Ready(
                    ++lookupSeq, ItemForm(barcode = code), false,
                    if (r.offline) "Couldn't reach Open Food Facts (are you offline?). Type the details; the barcode is kept."
                    else "Open Food Facts didn't answer properly. Type the details; the barcode is kept.",
                    null,
                )
            }
            if (_lookup.value == LookupUi.Looking(code)) _lookup.value = ui // dropped if cancelled meanwhile
        }
    }

    /** The Add flow has used this result. */
    fun consumeLookup(id: Long) { if ((_lookup.value as? LookupUi.Ready)?.id == id) _lookup.value = LookupUi.Idle }

    /** Words on a photo, read on the device (off the main thread). Null when there are none. */
    suspend fun readPhotoText(path: String): app.mypantry.fridge.domain.TextLayout? =
        kotlinx.coroutines.withContext(Dispatchers.Default) { c.textReader.readLayout(path) }

    // ---------- Receipts ----------

    private val _receipt = MutableStateFlow<ReceiptUi>(ReceiptUi.Idle)
    val receipt: StateFlow<ReceiptUi> = _receipt.asStateFlow()

    /** The read receipt's total, count and line prices for Review's banner: memory only, gone when Review is left. */
    private val receiptChecks = ReceiptCheckKeeper()
    val receiptCheck: StateFlow<ReceiptCheck?> = receiptChecks.check

    /** Review was left (Back, Confirm, closed): the receipt's prices and total go. */
    fun leaveReview() = receiptChecks.forget()
    private var receiptJob: Job? = null
    private var receiptSeq = 0L

    /** Receipt photos taken or picked and not yet read (reading order). Never in saved state. */
    val receiptPhotos: StateFlow<List<String>> = c.receiptImages.waiting

    /**
     * Reads the waiting receipt photos on the device, top to bottom, merges them and suggests lines
     * (your earlier corrections first). The photos are deleted before the lines are handed over, so
     * only the words stay, in memory. A reading error deletes them too and says so. Nothing is saved.
     */
    fun readReceipt() {
        val count = c.receiptImages.waiting.value.size
        if (count == 0 || _receipt.value is ReceiptUi.Reading) return
        _receipt.value = ReceiptUi.Reading(count)
        c.receiptExtras?.forget() // a new reading: nothing from the last one is kept
        receiptChecks.forget()
        receiptJob = viewModelScope.launch {
            val result = try {
                // Words with their positions, read row by row; files gone when this returns.
                val texts = c.receiptImages.readAndDelete { p -> withContext(Dispatchers.Default) { c.textReader.readLayout(p) } }
                val page = app.mypantry.fridge.domain.ReceiptText.mergePages(
                    texts.map { t -> t?.let { app.mypantry.fridge.domain.ReceiptText.readPage(it) } ?: app.mypantry.fridge.domain.ReceiptPage(emptyList()) },
                )
                val items = page.items
                val forms = kotlinx.coroutines.withContext(writer) {
                    receiptForms(items, { key -> c.products.productForAlias(key)?.let(c.products::byId) }, c.categories.all())
                }
                val message = when {
                    texts.all { it == null } -> "Couldn't read any words. Try again flat, close up and in good light."
                    forms.isEmpty() -> "Couldn't find any items, only totals or shop details. Try a closer photo of the item lines."
                    else -> null
                }
                receiptChecks.set(if (forms.isEmpty()) null else receiptCheckOf(page))
                forms to message
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList<ItemForm>() to RECEIPT_READ_FAILED // the photos are already deleted
            }
            if (_receipt.value is ReceiptUi.Reading) _receipt.value = ReceiptUi.Ready(++receiptSeq, result.first, result.second)
        }
    }

    fun consumeReceipt(id: Long) { if ((_receipt.value as? ReceiptUi.Ready)?.id == id) _receipt.value = ReceiptUi.Idle }

    /** A receipt photo was taken or picked (already in the receipts folder). */
    fun receiptPhotoAdded(path: String) = c.receiptImages.added(path)

    /** "Remove" under one receipt photo: deleted at once. */
    fun removeReceiptPhoto(path: String) = io { c.receiptImages.remove(path) }

    /**
     * Back, Cancel, or the Add flow opening or closing: any reading stops and every receipt photo
     * still waiting is deleted. (A reading in progress deletes its own photos as it stops.)
     */
    fun resetReceipt() {
        receiptJob?.cancel(); receiptJob = null; _receipt.value = ReceiptUi.Idle
        c.receiptExtras?.forget()
        receiptChecks.forget()
        io { c.receiptImages.discardAll() }
    }

    /** The screen is gone for good: no receipt photo outlives it. */
    override fun onCleared() {
        receiptJob?.cancel()
        c.receiptExtras?.forget()
        receiptChecks.forget()
        runCatching { c.receiptImages.discardAll() }
        super.onCleared()
    }

    /** Deletes photo files no item uses (cancelled item captures). Never receipt photos: see [ReceiptImages]. */
    fun discardPhotos(paths: List<String>) {
        if (paths.isEmpty()) return
        io { paths.forEach(::deletePhotoIfUnused) }
    }

    /** Cancel, or the Add flow opened/closed: a late answer is dropped. */
    fun resetLookup() { lookupJob?.cancel(); lookupJob = null; _lookup.value = LookupUi.Idle }

    // ---- Receipt photo suggestions (Open Food Facts search, optional, never applied by itself) ----

    /** Settings switch, on unless turned off. */
    val photoSuggestOn: StateFlow<Boolean> = c.settings.observe(PhotoSuggestSetting.KEY).map { PhotoSuggestSetting.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setPhotoSuggestOn(on: Boolean) {
        io { c.settings.put(PhotoSuggestSetting.KEY, PhotoSuggestSetting.toStored(on)) }
        if (!on) resetPhotoSuggestions()
    }

    private val _photoSuggestions = MutableStateFlow(PhotoSuggestUi())
    /** Photos found so far for this Add flow (by [PhotoQuery.key]) and the ones dismissed. */
    val photoSuggestions: StateFlow<PhotoSuggestUi> = _photoSuggestions

    // Main thread only: the worker runs on viewModelScope (Main) and the network call suspends.
    private var photoJob: Job? = null
    private var photoInbox: kotlinx.coroutines.channels.Channel<PhotoQuery>? = null
    private var photoQueue: PhotoSearchQueue? = null
    private var photoAsks = app.mypantry.fridge.data.lookup.PhotoAsks()

    /**
     * The review's receipt lines that could have a photo (no picture yet, a brand): queued for one
     * search each, in order, at most [PhotoSuggest.MAX_PER_RECEIPT] per Add flow. Lines no longer
     * wanted when their turn comes (edited, removed, given a photo) are skipped. Nothing waits on it.
     */
    fun wantPhotos(queries: List<PhotoQuery>) {
        if (!photoSuggestOn.value) return
        val fresh = photoAsks.want(queries)
        if (fresh.isEmpty()) return // no network client is made for an Add flow with no branded receipt lines
        val queue = photoQueue ?: PhotoSearchQueue(c.network, now = { photoClock.elapsedNow().inWholeMilliseconds }, sleep = { delay(it) }, lastStartBox = photoLastSearch)
            .also { photoQueue = it }
        if (queue.stopped) return
        val inbox = photoInbox ?: kotlinx.coroutines.channels.Channel<PhotoQuery>(kotlinx.coroutines.channels.Channel.UNLIMITED).also { photoInbox = it }
        fresh.forEach { inbox.trySend(it) }
        if (photoJob == null) photoJob = viewModelScope.launch {
            for (q in inbox) {
                if (!photoAsks.stillWanted(q)) continue // edited away meanwhile
                when (val r = queue.search(q)) {
                    is PhotoSearchOutcome.Done -> r.suggestion?.let { found -> _photoSuggestions.update { it.copy(found = it.found + (q.key to found)) } }
                    PhotoSearchOutcome.Stopped -> break // offline or failing: quietly no more for this Add flow
                }
            }
        }
    }

    private val photoClock = kotlin.time.TimeSource.Monotonic.markNow()
    /** Survives [resetPhotoSuggestions]: reopening the Add flow can't search sooner than 6 s after the last one. */
    private val photoLastSearch = app.mypantry.fridge.data.lookup.LastSearch()

    /** "Dismiss" on a suggestion: not offered again for that name in this Add flow. */
    fun dismissPhoto(key: String) = _photoSuggestions.update { it.copy(dismissed = it.dismissed + key) }

    /** The Add flow opened or closed (or the switch went off): stop looking, forget everything. */
    fun resetPhotoSuggestions() {
        photoJob?.cancel(); photoJob = null
        photoInbox?.close(); photoInbox = null
        photoQueue = null
        photoAsks = app.mypantry.fridge.data.lookup.PhotoAsks()
        _photoSuggestions.value = PhotoSuggestUi()
    }
}

/** Receipt photo suggestions found ([found], by [PhotoQuery.key]) and dismissed in this Add flow. */
data class PhotoSuggestUi(val found: Map<String, PackPhoto> = emptyMap(), val dismissed: Set<String> = emptySet())
