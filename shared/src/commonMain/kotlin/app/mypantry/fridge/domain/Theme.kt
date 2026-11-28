package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/** Falling-effect sprite kinds (artwork in ui/Mascot.kt). */
enum class FxKind { Flake, Envelope, Lantern, Mooncake, Candy, Burst, Egg, Carrot, Flower }

enum class FxMode { None, Down, Burst }

/** A festival theme: mascot, colours and falling effect. Colours are ARGB longs so domain stays UI-free. */
enum class AppTheme(
    val stored: String,
    val title: String,
    val sub: String,
    val accent: Long,
    val bg: Long,
    val tint: Long,
    val navFg: Long,
    val particles: List<Long>,
    val mode: FxMode,
    val kinds: List<FxKind>,
) {
    Classic("default", "Classic", "The everyday fridge", 0xFFC2335F, 0xFFFFF8F0, 0xFFFFE3EA, 0xFF8F1F45,
        listOf(0xFFF2B8C6), FxMode.None, emptyList()),
    Christmas("christmas", "Christmas", "Tree and snowflakes", 0xFFB3261E, 0xFFF4F9F4, 0xFFDCEFE0, 0xFF1D5A32,
        listOf(0xFF8FB2DE, 0xFF9DBEE6, 0xFF7FA6D8), FxMode.Down, listOf(FxKind.Flake)),
    Tet("tet", "Tết", "Vietnamese New Year", 0xFFC4161C, 0xFFFFF6E5, 0xFFFFE3A8, 0xFF8A1013,
        listOf(0xFFF59DB8, 0xFFF5C84C), FxMode.Down, listOf(FxKind.Envelope)),
    MidAutumn("midautumn", "Mid-Autumn", "Star lanterns, mooncakes", 0xFFA44C08, 0xFFFFF4DD, 0xFFFFE0A8, 0xFF7A3A00,
        listOf(0xFFE8453C, 0xFFF2B705, 0xFFE8892B), FxMode.Down,
        listOf(FxKind.Lantern, FxKind.Mooncake, FxKind.Lantern, FxKind.Mooncake)),
    Halloween("halloween", "Halloween", "Falling candy", 0xFF7A3FB5, 0xFFFFF1E3, 0xFFEADCF7, 0xFF4A2378,
        listOf(0xFFF08A24, 0xFF9B6BD0, 0xFF6CBF5A), FxMode.Down, listOf(FxKind.Candy)),
    Bonfire("bonfire", "Bonfire Night", "Fireworks", 0xFFB8410F, 0xFFFFF3EA, 0xFFFFDCC8, 0xFF7A2A08,
        listOf(0xFFF5A524, 0xFFE8552B, 0xFF4D8FE0, 0xFFD6458A), FxMode.Burst, listOf(FxKind.Burst)),
    Easter("easter", "Easter", "Eggs and spring", 0xFFA8326F, 0xFFFBF6FF, 0xFFF0E3FA, 0xFF6B1F4A,
        listOf(0xFFF7A8C8, 0xFF8ECDF0, 0xFFFFD166, 0xFFA8E0CB), FxMode.Down,
        listOf(FxKind.Egg, FxKind.Carrot, FxKind.Flower, FxKind.Egg));

    val hasFx get() = mode != FxMode.None && kinds.isNotEmpty()
}

/** "Theme" setting: Auto (by date) or a fixed [AppTheme]. Stored under [key]. */
sealed interface ThemeChoice {
    val stored: String
    data object Auto : ThemeChoice { override val stored = "auto" }
    data class Fixed(val theme: AppTheme) : ThemeChoice { override val stored get() = theme.stored }

    fun resolve(today: LocalDate): AppTheme = when (this) {
        Auto -> autoTheme(today)
        is Fixed -> theme
    }

    companion object {
        const val key = "theme"

        /** Missing or unknown values fall back to Auto. */
        fun fromStored(value: String?): ThemeChoice =
            AppTheme.entries.firstOrNull { it.stored == value }?.let { Fixed(it) } ?: Auto
    }
}

/** "Falling effects" on/off, stored under [KEY]. Default on. */
object FallingFx {
    const val KEY = "fallingFx"
    fun fromStored(value: String?): Boolean = value != "off"
    fun toStored(on: Boolean) = if (on) "on" else "off"
}

/** Days each moving festival's theme shows before and after the day itself. */
const val TET_BEFORE = 14
const val TET_AFTER = 6
const val EASTER_BEFORE = 14
const val EASTER_AFTER = 1 // Easter Monday
const val MID_AUTUMN_BEFORE = 21 // lanterns and mooncakes are out weeks before
const val MID_AUTUMN_AFTER = 1

/**
 * UK and Vietnam festivals. Fixed dates: Christmas 20 Nov–5 Jan, Halloween 15–31 Oct, Bonfire
 * Night 1–8 Nov. Easter is worked out for any year; Tết and Mid-Autumn use real lunar dates for
 * [Festivals.lunarYears] and approximate ranges outside them.
 */
fun autoTheme(date: LocalDate): AppTheme {
    val md = date.month.number * 100 + date.day
    val y = date.year
    with(Festivals) {
        val tet = tet(y)
        val midAutumn = midAutumn(y)
        return when {
            md >= 1120 || md <= 105 -> AppTheme.Christmas
            if (tet != null) date.within(tet, TET_BEFORE, TET_AFTER) else md in 120..220 -> AppTheme.Tet
            date.within(easter(y), EASTER_BEFORE, EASTER_AFTER) -> AppTheme.Easter
            if (midAutumn != null) date.within(midAutumn, MID_AUTUMN_BEFORE, MID_AUTUMN_AFTER) else md in 901..925 -> AppTheme.MidAutumn
            md in 1015..1031 -> AppTheme.Halloween
            md in 1101..1108 -> AppTheme.Bonfire
            else -> AppTheme.Classic
        }
    }
}

enum class Mood { Calm, Happy, Worried }

/** Worried when 3+ things want eating soon. */
fun moodFor(soonCount: Int, cheer: Boolean = false): Mood = when {
    cheer -> Mood.Happy
    soonCount >= 3 -> Mood.Worried
    else -> Mood.Calm
}
