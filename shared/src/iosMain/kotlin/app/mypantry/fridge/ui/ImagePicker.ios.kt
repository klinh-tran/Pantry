package app.mypantry.fridge.ui

import androidx.compose.runtime.Composable

/** No photo picker on iOS yet (M8). */
@Composable
actual fun rememberImagePicker(onPicked: (String) -> Unit, onError: (String) -> Unit): (() -> Unit)? = null
