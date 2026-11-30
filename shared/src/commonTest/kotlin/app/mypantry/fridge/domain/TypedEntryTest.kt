package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Typed quantity and typed use-by date: the rules behind the fields (made-up values only). */
class TypedEntryTest {
    private val today = LocalDate(2026, 11, 30)

    @Test fun qtyDigitsOnlyAndFallbacks() {
        assertEquals("12", QtyEntry.clean("1a2"))
        assertEquals(QtyEntry.Result.Empty, QtyEntry.check("", 3.0, newLine = false))
        assertEquals(QtyEntry.Result.Empty, QtyEntry.check("abc", 3.0, newLine = false))
        assertEquals(QtyEntry.Result.Ok(12.0), QtyEntry.check("12a", 3.0, newLine = false))
        assertEquals(QtyEntry.Result.Ok(7.0), QtyEntry.check("007", 3.0, newLine = false))
        assertEquals(QtyEntry.Result.Ok(999.0), QtyEntry.check("999", 3.0, newLine = true))
        assertEquals(QtyEntry.Result.TooBig, QtyEntry.check("1000", 3.0, newLine = false))
        assertEquals("2", QtyEntry.accept("2", "2.")) // a point is ignored
        assertEquals("2", QtyEntry.accept("2", "-2"))
        assertEquals("25", QtyEntry.accept("2", "25"))
        assertEquals("02/1", DateEntry.format(DateEntry.accept("021", "021/")))
    }

    @Test fun zeroKeepsSavedItemsAndIsRefusedOnNewLines() {
        assertEquals(QtyEntry.Result.Ok(0.0, zeroHint = true), QtyEntry.check("0", 3.0, newLine = false))
        assertEquals(QtyEntry.Result.ZeroOnNewLine, QtyEntry.check("0", 3.0, newLine = true))
        assertEquals(QtyEntry.Result.ZeroOnNewLine, QtyEntry.check("000", 3.0, newLine = true))
    }

    @Test fun oldBigQuantityCanStayButNotBeRaised() {
        // 1500 from an old backup: retyping it is fine, any other number over 999 is refused.
        assertEquals(QtyEntry.Result.Ok(1500.0), QtyEntry.check("1500", 1500.0, newLine = false))
        assertEquals(QtyEntry.Result.TooBig, QtyEntry.check("1501", 1500.0, newLine = false))
        assertEquals(QtyEntry.Result.TooBig, QtyEntry.check("1200", 1500.0, newLine = false))
        assertEquals(QtyEntry.Result.Ok(20.0), QtyEntry.check("20", 1500.0, newLine = false))
        // A new line never keeps a big value (a summed receipt line is capped, typing over 999 is refused).
        assertEquals(QtyEntry.Result.TooBig, QtyEntry.check("1500", 1500.0, newLine = true))
        assertEquals(1500.0, QtyEntry.plus(1500.0)) // + does nothing
        assertEquals(1499.0, QtyEntry.minus(1500.0, 0.0))
    }

    @Test fun stepsStayInRange() {
        assertEquals(999.0, QtyEntry.plus(998.0))
        assertEquals(999.0, QtyEntry.plus(999.0))
        assertEquals(0.0, QtyEntry.minus(0.0, 0.0))
        assertEquals(1.0, QtyEntry.minus(1.0, 1.0))
        assertEquals(1.0, QtyEntry.minus(2.0, 1.0))
        assertEquals(1.0, QtyEntry.minus(1.5, 1.0)) // a fraction from a backup
    }

    @Test fun dateIsFormattedAsTyped() {
        assertEquals("0", DateEntry.format("0"))
        assertEquals("02", DateEntry.format("02"))
        assertEquals("02/1", DateEntry.format("021"))
        assertEquals("02/12", DateEntry.format("0212"))
        assertEquals("02/12/2", DateEntry.format("02122"))
        assertEquals("02/12/2026", DateEntry.format("02122026"))
        assertEquals("02122026", DateEntry.clean("02/12/2026999"))
        assertEquals("02122026", DateEntry.digitsOf(LocalDate(2026, 12, 2)))
    }

    @Test fun cursorMapsBothWays() {
        for (n in 0..8) {
            val shown = DateEntry.format("1".repeat(n)).length
            for (o in 0..n) {
                val t = DateEntry.toShown(o, n)
                assertEquals(true, t in 0..shown, "n=$n o=$o")
                assertEquals(o, DateEntry.toDigits(t, n), "n=$n o=$o")
            }
            for (t in 0..shown) assertEquals(true, DateEntry.toDigits(t, n) in 0..n)
        }
        assertEquals(2, DateEntry.toShown(2, 3)) // after "02": before the slash
        assertEquals(4, DateEntry.toShown(3, 3)) // after "021": past the slash
    }

    @Test fun realDatesOnly() {
        assertEquals(DateEntry.Check.Empty, DateEntry.check("", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.INCOMPLETE), DateEntry.check("0212", today))
        assertEquals(DateEntry.Check.Ok(LocalDate(2028, 2, 29)), DateEntry.check("29022028", today)) // leap year
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("29022027", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("31022027", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("31042027", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("00012027", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("01132027", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("32012027", today))
        // 2100 isn't a leap year: also too far ahead from a 2096 "today".
        assertEquals(DateEntry.Check.Invalid(DateEntry.NOT_REAL), DateEntry.check("29022100", LocalDate(2096, 1, 1)))
        assertEquals(DateEntry.Check.Ok(LocalDate(2096, 2, 29)), DateEntry.check("29022096", LocalDate(2096, 1, 1)))
    }

    @Test fun tenYearsAtMostAndPastWarns() {
        assertEquals(DateEntry.Check.Ok(today), DateEntry.check("30112026", today))
        assertEquals(DateEntry.Check.Ok(LocalDate(2036, 11, 30)), DateEntry.check("30112036", today))
        assertEquals(DateEntry.Check.Invalid(DateEntry.TOO_FAR), DateEntry.check("01122036", today))
        assertEquals(DateEntry.Check.Past(LocalDate(2026, 11, 29)), DateEntry.check("29112026", today))
        assertIs<DateEntry.Check.Invalid>(DateEntry.check("01011900", today))
        // From a leap day, 10 years on is 28 Feb.
        assertEquals(DateEntry.Check.Ok(LocalDate(2038, 2, 28)), DateEntry.check("28022038", LocalDate(2028, 2, 29)))
        assertEquals(DateEntry.Check.Invalid(DateEntry.TOO_FAR), DateEntry.check("01032038", LocalDate(2028, 2, 29)))
    }
}
