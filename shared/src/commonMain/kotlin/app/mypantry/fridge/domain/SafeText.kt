package app.mypantry.fridge.domain

/**
 * Removes characters that can hide or reorder text on screen: control characters (C0, DEL, C1)
 * become a space so words don't join; bidi marks, embeddings, overrides and isolates
 * (U+061C, U+200E/F, U+202A–U+202E, U+2066–U+2069) are dropped. Joiners (U+200C/D) stay
 * because emoji and many scripts need them.
 */
object SafeText {
    fun isBidiControl(c: Char): Boolean {
        val n = c.code
        return n == 0x061C || n == 0x200E || n == 0x200F || n in 0x202A..0x202E || n in 0x2066..0x2069
    }

    fun isControl(c: Char): Boolean = c.code < 0x20 || c.code in 0x7F..0x9F

    /** One-line text (names, brands, units). */
    fun line(s: String): String = clean(s, keepNewlines = false)

    /** Notes: keeps line breaks and tabs, cleans the rest. */
    fun multiline(s: String): String = clean(s, keepNewlines = true)

    private fun clean(s: String, keepNewlines: Boolean): String {
        if (s.none { isControl(it) || isBidiControl(it) }) return s
        val out = StringBuilder(s.length)
        for (c in s) when {
            isBidiControl(c) -> Unit
            keepNewlines && (c == '\n' || c == '\t') -> out.append(c)
            isControl(c) -> out.append(' ')
            else -> out.append(c)
        }
        return out.toString()
    }
}
