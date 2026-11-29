package app.mypantry.fridge.data

import app.mypantry.fridge.data.backup.PhotoStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Receipt and self-checkout photos: kept only until their words are read. They live in their own
 * folder ([store], files/receipts on Android), never with item photos, and [store] only deletes
 * inside that folder, so item photos and pictures in the user's gallery are never touched.
 *
 * Every way out deletes them: reading (before the lines reach Review, also on an error or a
 * cancel), Remove, Back / Cancel / closing the Add flow ([discardAll]), the screen going away
 * ([discardAll] from the view model's onCleared), and a killed app ([sweep] on the next start).
 * Nothing about them is kept in saved state, so a restored screen never points at an old file.
 */
class ReceiptImages(private val store: PhotoStore) {
    private val _waiting = MutableStateFlow<List<String>>(emptyList())
    /** Photos taken or picked and not yet read, in reading order. */
    val waiting: StateFlow<List<String>> = _waiting.asStateFlow()

    fun added(path: String) = _waiting.update { if (path in it) it else it + path }

    /** "Remove" on one photo. */
    fun remove(path: String) {
        _waiting.update { it - path }
        delete(path)
    }

    /** Back, Cancel, the Add flow closing or opening, the screen going away: every waiting photo goes. */
    fun discardAll() {
        val all = _waiting.value
        _waiting.update { it - all.toSet() }
        all.forEach(::delete)
    }

    /**
     * Reads every waiting photo with [read], then deletes them all and only then returns the texts
     * (null = no words; a text or its layout), so by the time Review shows the lines the files are gone. They're deleted
     * too when [read] throws or the reading is cancelled; that error or cancel is passed on.
     */
    suspend fun <T : Any> readAndDelete(read: suspend (String) -> T?): List<T?> {
        val paths = _waiting.value
        _waiting.update { it - paths.toSet() } // the reader owns them now
        try {
            return paths.map { read(it) }
        } finally {
            withContext(NonCancellable) { paths.forEach(::delete) }
        }
    }

    /**
     * App start: whatever is left (the app was killed before reading or leaving) goes, however new.
     * Files written at or after [startedAtMillis] are this run's own and are left to the rules above.
     * Returns how many were deleted.
     */
    fun sweep(startedAtMillis: Long = Long.MAX_VALUE): Int {
        val waitingNow = _waiting.value.toSet()
        val old = store.all().filter { it.path !in waitingNow && it.modifiedMillis < startedAtMillis }
        old.forEach { delete(it.path) }
        return old.size
    }

    /** Files still in the receipts folder (Clear all counts what it couldn't delete). */
    fun leftOnDisk(): Int = store.all().size

    private fun delete(path: String) { runCatching { store.delete(path) } }

    companion object {
        /** Platforms with no receipt photos yet (iOS for now). */
        val NoStore: PhotoStore = object : PhotoStore {
            override fun read(path: String): ByteArray? = null
            override fun save(bytes: ByteArray, extension: String): String = throw UnsupportedOperationException("no receipt store")
            override fun delete(path: String) {}
        }
    }
}
