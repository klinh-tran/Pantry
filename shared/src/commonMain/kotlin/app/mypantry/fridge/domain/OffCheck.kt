package app.mypantry.fridge.domain

/**
 * What an Open Food Facts record says about where it's from, used only to add a short "check this"
 * note to a scanned line. Never blocks anything; the barcode itself always matched the pack.
 *
 * [lang] is the record's main language code ("de"), [countries] its countries_tags ("en:germany"),
 * [englishName] true when the name came from an English field (product_name_en, or the main name of
 * an English record).
 */
data class OffFacts(val lang: String, val countries: List<String>, val englishName: Boolean) {
    val ukListed get() = countries.any { it in UK_TAGS }

    companion object {
        private val UK_TAGS = setOf(
            "en:united-kingdom", "en:uk", "en:england", "en:scotland", "en:wales", "en:northern-ireland", "en:great-britain",
        )
    }
}

object OffCheck {
    /** Languages written with Latin letters whose small words we know; only these can give the strong note. */
    private val EUROPEAN = setOf("de", "fr", "es", "it", "nl", "pt", "da", "sv", "no", "nb", "pl", "cs", "fi", "hu", "ro", "ca")

    private val LANGUAGE_NAMES = mapOf(
        "de" to "German", "fr" to "French", "es" to "Spanish", "it" to "Italian", "nl" to "Dutch", "pt" to "Portuguese",
        "da" to "Danish", "sv" to "Swedish", "no" to "Norwegian", "nb" to "Norwegian", "pl" to "Polish", "cs" to "Czech",
        "fi" to "Finnish", "hu" to "Hungarian", "ro" to "Romanian", "ca" to "Catalan", "el" to "Greek", "tr" to "Turkish",
        "ru" to "Russian", "uk" to "Ukrainian", "bg" to "Bulgarian", "hr" to "Croatian", "sk" to "Slovak", "sl" to "Slovenian",
        "lt" to "Lithuanian", "lv" to "Latvian", "et" to "Estonian", "vi" to "Vietnamese", "ko" to "Korean", "zh" to "Chinese",
        "ja" to "Japanese", "th" to "Thai", "id" to "Indonesian", "ms" to "Malay", "tl" to "Filipino", "hi" to "Hindi",
        "bn" to "Bengali", "ur" to "Urdu", "pa" to "Punjabi", "ta" to "Tamil", "ar" to "Arabic", "he" to "Hebrew", "fa" to "Persian",
    )

    /**
     * Small joining words of European languages ("und", "mit", "avec", "con", "di"). Shop names like
     * "Pasta di Semola" have them too, so they count only when the record isn't listed for the UK.
     */
    private val FOREIGN_WORDS = setOf(
        "und", "mit", "ohne", "der", "die", "das", "fur", "aus", "nach", "vom", "zum", // German
        "et", "avec", "aux", "au", "sans", "du", "des", "le", "les", // French
        "y", "con", "sin", "del", "los", "las", "el", // Spanish
        "di", "della", "dello", "alla", "allo", "senza", // Italian
        "met", "van", "het", "zonder", // Dutch
        "com", "sem", // Portuguese
        "och", "med", "uten", "og", // Nordic
    )

    fun languageName(code: String): String? = LANGUAGE_NAMES[code.lowercase().trim()]

    fun hasForeignWords(name: String, atLeast: Int = 1): Boolean = FoodWords.tokens(name).count { it in FOREIGN_WORDS } >= atLeast

    /**
     * The note for a looked-up [name], or null. Listed for the UK, or named in English: none.
     * Otherwise, in order:
     *  - strong: a European language, sold only elsewhere, and the name has that kind of small word
     *    ("Check this: … Name or photo may be wrong.");
     *  - neutral: another language ("Listed in Vietnamese. Check the name.");
     *  - neutral: the name has foreign small words, two of them on an English record
     *    ("The name may not be English. Check the name.").
     */
    fun note(name: String, facts: OffFacts): String? {
        if (facts.ukListed || facts.englishName) return null
        val lang = facts.lang.lowercase().trim()
        val langWrong = lang.isNotEmpty() && lang != "en"
        val elsewhere = facts.countries.isNotEmpty() // and not the UK (checked above)
        // An English record needs two such words: "Chilli con carne" and "Potatoes au gratin" are English dishes.
        val words = hasForeignWords(name, atLeast = if (langWrong) 1 else 2)
        val language = languageName(lang)
        return when {
            langWrong && lang in EUROPEAN && elsewhere && words -> {
                val where = countryName(facts.countries.first())
                "Check this: Open Food Facts lists this in ${language ?: "another language"}" +
                    (if (where != null) ", for $where" else "") + ". Name or photo may be wrong."
            }
            langWrong -> if (language != null) "Listed in $language. Check the name." else "Listed in another language. Check the name."
            words -> "The name may not be English. Check the name."
            else -> null
        }
    }

    /** "en:united-states" → "United States"; null for an odd tag. */
    internal fun countryName(tag: String): String? {
        val body = tag.substringAfter(':', "").ifEmpty { return null }
        if (!body.all { it.isLetter() || it == '-' }) return null
        return body.split('-').filter { it.isNotEmpty() }.joinToString(" ") { it.replaceFirstChar(Char::uppercase) }.ifEmpty { null }
    }

    // --- Kept with the cached answer (BarcodeLookup.categoryHint), so a second scan shows the same note. ---

    private const val MARK = " #off "

    /** [hint] with the facts appended after a marker. */
    fun withFacts(hint: String, facts: OffFacts): String {
        val tags = facts.countries.take(6).filter { t -> t.all { it.isLetterOrDigit() || it == ':' || it == '-' } }
        return hint + MARK + "lang=" + facts.lang.filter(Char::isLetter).take(8) + " en=" + (if (facts.englishName) 1 else 0) +
            " c=" + tags.joinToString(",")
    }

    /** The hint without the marker, and the facts (null for a row cached before facts were kept). */
    fun splitFacts(stored: String): Pair<String, OffFacts?> {
        val at = stored.indexOf(MARK)
        if (at < 0) return stored to null
        val parts = stored.substring(at + MARK.length).split(' ').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val facts = OffFacts(
            lang = parts["lang"].orEmpty(),
            countries = parts["c"].orEmpty().split(',').filter { it.isNotEmpty() },
            englishName = parts["en"] == "1",
        )
        return stored.substring(0, at) to facts
    }
}
