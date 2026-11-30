package app.mypantry.fridge.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** The most a quantity can be typed or stepped up to. A bigger one from an old backup is kept, and can only come down. */
const val MAX_QTY = 999.0

/** Typing a quantity: digits only, whole numbers. */
object QtyEntry {
    /** Longest text the field accepts (enough to show and retype a big value from an old backup). */
    const val MAX_CHARS = 6

    /** What the user typed, kept to digits. */
    fun clean(typed: String): String = typed.filter(Char::isDigit).take(MAX_CHARS)

    /** A keystroke: digits are taken (up to [MAX_CHARS]); a point, minus or letter is ignored, so "2.5" never becomes 25. */
    fun accept(old: String, typed: String): String = if (typed.all(Char::isDigit)) typed.take(MAX_CHARS) else old

    sealed interface Result {
        /** Use this value now. [zeroHint] = it is 0 on a saved item (it stays in the pantry). */
        data class Ok(val qty: Double, val zeroHint: Boolean = false) : Result
        /** Nothing typed yet: keep the previous value (it comes back when the field is left). */
        data object Empty : Result
        /** 0 on a line that isn't saved yet: keep the previous value. */
        data object ZeroOnNewLine : Result
        /** A new value above [MAX_QTY]: keep the previous value. */
        data object TooBig : Result
    }

    /**
     * [typed] for a line whose quantity was [original] when the form opened. [newLine] = not saved
     * yet (Add, Review): those need at least 1. A saved item may be 0 (Use up finishes it).
     */
    fun check(typed: String, original: Double, newLine: Boolean): Result {
        val digits = clean(typed)
        if (digits.isEmpty()) return Result.Empty
        val n = digits.toLong().toDouble()
        return when {
            n == 0.0 && newLine -> Result.ZeroOnNewLine
            n > MAX_QTY && (newLine || n != original) -> Result.TooBig // only a saved line keeps an old big value
            else -> Result.Ok(n, zeroHint = n == 0.0)
        }
    }

    /** −: one less, never below [min]. */
    fun minus(qty: Double, min: Double): Double = if (qty <= min) qty else (qty - 1).coerceAtLeast(min)

    /** +: one more, up to [MAX_QTY]; a bigger value from an old backup stays as it is. */
    fun plus(qty: Double): Double = if (qty >= MAX_QTY) qty else (qty + 1).coerceAtMost(MAX_QTY)

    const val ZERO_HINT = "0 keeps it in your pantry. To finish it, tap Use up."
    const val ZERO_NEW_LINE_HINT = "To leave it out, remove the line."
    const val TOO_BIG = "999 at most"
}

/** Typing a use-by date as DD/MM/YYYY: the field holds up to 8 digits, the slashes are only drawn. */
object DateEntry {
    const val DIGITS = 8

    /** How far a typed date may be from today, either way (the backup check needs a sane year too). */
    const val MAX_YEARS = 10

    fun clean(typed: String): String = typed.filter(Char::isDigit).take(DIGITS)

    /** A keystroke: digits are taken (up to [DIGITS]); anything else (a typed slash, a point) is ignored. */
    fun accept(old: String, typed: String): String = if (typed.all(Char::isDigit)) typed.take(DIGITS) else old

    /** "02122026" → "02/12/2026"; partial input shows slashes as soon as the next part starts ("021" → "02/1"). */
    fun format(digits: String): String = buildString {
        digits.forEachIndexed { i, c ->
            if (i == 2 || i == 4) append('/')
            append(c)
        }
    }

    /** Cursor position in the digits → position in [format]'s text. */
    fun toShown(offset: Int, length: Int): Int {
        val o = offset.coerceIn(0, length)
        val shown = o + (if (o > 2) 1 else 0) + (if (o > 4) 1 else 0)
        return shown.coerceAtMost(format("0".repeat(length)).length)
    }

    /** Position in [format]'s text → cursor position in the digits. */
    fun toDigits(offset: Int, length: Int): Int {
        val d = offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)
        return d.coerceIn(0, length)
    }

    /** The digits for [date] ("02122026"). */
    fun digitsOf(date: LocalDate): String =
        date.day.toString().padStart(2, '0') + date.month.ordinal.plus(1).toString().padStart(2, '0') +
            date.year.toString().padStart(4, '0')

    /** The date in 8 [digits] (DDMMYYYY), or null if they aren't a real date. */
    fun parse(digits: String): LocalDate? = clean(digits).takeIf { it.length == DIGITS }?.let { d ->
        runCatching { LocalDate(d.substring(4).toInt(), d.substring(2, 4).toInt(), d.substring(0, 2).toInt()) }.getOrNull()
    }

    sealed interface Check {
        /** Empty field: no use-by. */
        data object Empty : Check
        data class Ok(val date: LocalDate) : Check
        /** Allowed, with a warning. */
        data class Past(val date: LocalDate) : Check
        /** Not a full or real date, or too far either way: can't be saved like this. */
        data class Invalid(val message: String) : Check
    }

    fun check(typed: String, today: LocalDate): Check {
        val d = clean(typed)
        if (d.isEmpty()) return Check.Empty
        if (d.length < DIGITS) return Check.Invalid(INCOMPLETE)
        val date = parse(d) ?: return Check.Invalid(NOT_REAL)
        return when {
            date > today.plus(MAX_YEARS, DateTimeUnit.YEAR) -> Check.Invalid(TOO_FAR)
            date < today.plus(-MAX_YEARS, DateTimeUnit.YEAR) -> Check.Invalid(TOO_OLD)
            date < today -> Check.Past(date)
            else -> Check.Ok(date)
        }
    }

    const val INCOMPLETE = "Type the whole date: DD/MM/YYYY"
    const val NOT_REAL = "Not a real date"
    const val TOO_FAR = "Too far ahead (10 years at most)"
    const val TOO_OLD = "Too long ago (10 years at most)"
    const val PAST = "This date has passed. You can still save it."
}
