package app.mypantry.fridge.data

import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo

/** How big an item photo may be. Smaller photos keep backups small and lists fast. */
object PhotoShrink {
    /** Longest side, in pixels. */
    const val MAX_SIDE = 1600
    const val JPEG_QUALITY = 85
    /** A photo within [MAX_SIDE] is still re-encoded when its file is bigger than this. */
    const val MAX_BYTES = 1_000_000L
    /** Setting: "1" once every existing photo has been checked (the one-time shrink of older photos). */
    const val DONE_KEY = "photosShrunk"

    fun needsShrink(width: Int, height: Int, bytes: Long): Boolean =
        width > 0 && height > 0 && (maxOf(width, height) > MAX_SIDE || bytes > MAX_BYTES)

    /** Size to decode to: the long side at most [max], aspect kept, never enlarged, never 0. */
    fun targetSize(width: Int, height: Int, max: Int = MAX_SIDE): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Image has no size" }
        val long = maxOf(width, height)
        if (long <= max) return width to height
        val scale = max.toDouble() / long
        return (width * scale).toInt().coerceIn(1, max) to (height * scale).toInt().coerceIn(1, max)
    }
}

/** Makes smaller copies of photo files (Android: decode, scale, JPEG; none elsewhere yet). */
interface PhotoShrinker {
    /** True when the photo at [path] is bigger than the app keeps. False if it can't be read (it's left alone). */
    fun needsShrink(path: String): Boolean

    /**
     * Writes a smaller JPEG copy of [path] (right way up, no metadata) as a new file in the photos
     * folder, checks that it reads back, and returns its path. Null on any failure. Never changes [path].
     */
    fun shrunkCopy(path: String): String?

    object None : PhotoShrinker {
        override fun needsShrink(path: String) = false
        override fun shrunkCopy(path: String): String? = null
    }
}

/**
 * The one-time shrink of photos saved before shrinking existed (and of photos from a restored
 * backup). Safe if the app is killed at any point:
 * - the original stays until a copy is written and checked;
 * - every line using the original is moved to the copy in one transaction;
 * - only then is the original deleted.
 * Killed before the move: the original is still used and the copy is an unused file (tidied after a
 * day). Killed after it: the original is unused (tidied too). The pass then runs again on the next
 * launch, and photos already small are skipped.
 */
class PhotoShrinkPass(
    private val stock: StockRepo,
    private val settings: SettingsRepo,
    private val photos: PhotoStore,
    private val shrinker: PhotoShrinker,
) {
    data class Result(val shrunk: Int, val failed: Int)

    fun isDone(): Boolean = settings.get(PhotoShrink.DONE_KEY) == "1"
    fun markDone() = settings.put(PhotoShrink.DONE_KEY, "1")
    /** Asks for another pass (after a backup is restored). */
    fun markToDo() = settings.put(PhotoShrink.DONE_KEY, "0")

    /** Photos in use that are too big. */
    fun candidates(): List<String> = stock.photoPaths().sorted().filter { runCatching { shrinker.needsShrink(it) }.getOrDefault(false) }

    fun copy(path: String): String? = runCatching { shrinker.shrunkCopy(path) }.getOrNull()

    /**
     * Moves every line from [original] to [copy], then deletes [original]. If nothing uses
     * [original] any more (used up or changed meanwhile), deletes [copy] instead. True when moved.
     */
    fun swap(original: String, copy: String): Boolean {
        val moved = stock.replacePhoto(original, copy)
        runCatching { photos.delete(if (moved) original else copy) }
        return moved
    }

    /** The whole pass in one go (blocking). The app spreads it out so other saves aren't held up. */
    fun run(force: Boolean = false): Result? {
        if (!force && isDone()) return null
        var shrunk = 0
        var failed = 0
        for (path in candidates()) {
            val copy = copy(path)
            if (copy == null) { failed++; continue }
            if (swap(path, copy)) shrunk++
        }
        markDone()
        return Result(shrunk, failed)
    }
}
