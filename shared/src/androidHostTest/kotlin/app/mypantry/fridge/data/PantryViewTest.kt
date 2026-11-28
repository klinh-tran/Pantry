package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.AppTheme
import app.mypantry.fridge.domain.FallingFx
import app.mypantry.fridge.domain.PantryView
import app.mypantry.fridge.domain.ThemeChoice
import kotlin.test.assertFailsWith
import app.mypantry.fridge.domain.dotIndexAt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class PantryViewTest {
    private fun settings(): SettingsRepo {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        PantryDatabase.Schema.create(driver)
        return SettingsRepo(createDatabase(driver))
    }

    @Test fun defaultsToScrollAndUnknownFallsBack() {
        assertEquals(PantryView.Scroll, PantryView.fromStored(null))
        assertEquals(PantryView.Scroll, PantryView.fromStored("sideways"))
        assertEquals(PantryView.Pages, PantryView.fromStored("pages"))
    }

    @Test fun storedInSettingTableAndObserved() = runBlocking {
        val s = settings()
        val observed = s.observe(PantryView.key).map { PantryView.fromStored(it) }
        assertEquals(PantryView.Scroll, observed.first())
        s.put(PantryView.key, PantryView.Pages.stored)
        assertEquals("pages", s.get(PantryView.key))
        assertEquals(PantryView.Pages, observed.first())
        s.put(PantryView.key, PantryView.Scroll.stored)
        assertEquals(PantryView.Scroll, observed.first())
    }

    @Test fun dotScrubIndexClampsAndSplitsEvenly() {
        val w = 220f // 10 dots x 22
        assertEquals(0, dotIndexAt(-30f, w, 10))
        assertEquals(0, dotIndexAt(0f, w, 10))
        assertEquals(0, dotIndexAt(21.9f, w, 10))
        assertEquals(1, dotIndexAt(22f, w, 10))
        assertEquals(9, dotIndexAt(219f, w, 10))
        assertEquals(9, dotIndexAt(500f, w, 10))
        assertEquals(0, dotIndexAt(50f, w, 0))
        assertEquals(0, dotIndexAt(50f, 0f, 10))
    }

    @Test fun themeAndFallingFxStoredInSettingTable() = runBlocking {
        val s = settings()
        val theme = s.observe(ThemeChoice.key).map { ThemeChoice.fromStored(it) }
        val fx = s.observe(FallingFx.KEY).map { FallingFx.fromStored(it) }
        assertEquals(ThemeChoice.Auto, theme.first())
        assertEquals(true, fx.first())
        s.put(ThemeChoice.key, ThemeChoice.Fixed(AppTheme.Halloween).stored)
        s.put(FallingFx.KEY, FallingFx.toStored(false))
        assertEquals(ThemeChoice.Fixed(AppTheme.Halloween), theme.first())
        assertEquals(false, fx.first())
        s.put(ThemeChoice.key, ThemeChoice.Auto.stored)
        assertEquals(ThemeChoice.Auto, theme.first())
    }

    @Test fun settingsRepoRejectsBadInput() {
        val s = settings()
        assertFailsWith<IllegalArgumentException> { s.put(" ", "x") }
        assertFailsWith<IllegalArgumentException> { s.put("k", "x".repeat(501)) }
    }
}
