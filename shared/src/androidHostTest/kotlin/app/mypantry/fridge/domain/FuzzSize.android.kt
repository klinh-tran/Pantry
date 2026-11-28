package app.mypantry.fridge.domain

internal actual val fullFuzz: Boolean = System.getProperty("pantry.fullFuzz") == "true"
