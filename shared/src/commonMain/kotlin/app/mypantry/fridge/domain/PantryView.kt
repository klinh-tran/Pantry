package app.mypantry.fridge.domain

/** "Pantry view" setting, stored in the Setting table under [key]. */
enum class PantryView(val stored: String) {
    Scroll("scroll"), Pages("pages"), Room("room");

    companion object {
        const val key = "pantryView"

        /** Unknown or missing values fall back to Scroll. */
        fun fromStored(value: String?): PantryView = entries.firstOrNull { it.stored == value } ?: Scroll
    }
}

/** Which of [count] equal-width dots is under [x] in a strip [width] wide; clamped to the ends. */
fun dotIndexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 0 || width <= 0f) return 0
    return ((x / width) * count).toInt().coerceIn(0, count - 1)
}
