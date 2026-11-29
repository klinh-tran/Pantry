package app.mypantry.fridge.ui

import androidx.compose.runtime.Composable

/** True when the user asked the system for less motion (Android: "Remove animations"). */
@Composable
expect fun rememberReducedMotion(): Boolean

/** True while a screen reader is on (Android: TalkBack or another touch-exploration service). */
@Composable
expect fun rememberScreenReaderOn(): Boolean
