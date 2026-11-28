package app.mypantry.fridge.domain

/** True with `./gradlew :shared:testAndroidHostTest -PfullFuzz`: fuzz tests run their full size. */
internal expect val fullFuzz: Boolean
