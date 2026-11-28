package app.mypantry.fridge

import androidx.compose.ui.window.ComposeUIViewController
import app.mypantry.fridge.data.AppContainer
import app.mypantry.fridge.data.db.IosDriverFactory

private val container by lazy { AppContainer(IosDriverFactory()).also { it.categories.seedIfEmpty() } }

fun MainViewController() = ComposeUIViewController { App(container) }
