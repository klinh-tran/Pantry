# Pantry

A small, friendly fridge and grocery inventory app. It tracks what you have and what to eat soon, and stops you buying things you already own. Built with Kotlin Multiplatform and Compose Multiplatform. Android first; iOS is planned but not built yet.

Free to run: no accounts, no subscriptions, no backend, no analytics.

## Features

- **Pantry**: items grouped by category in supermarket order, shown as one scrolling list or as book-style pages. Each card has a picture, name, brand and flavour, a count with −/+ steppers and a use-by chip.
- **Kitchen room** (new in 2.0): a third Pantry view that draws your kitchen: a wall cupboard, a fridge-freezer, a counter, an under-counter cupboard and a shopping bag for new shopping. Tap a door to open it, then drag food onto any shelf. A green glow shows where something usually goes, and the app remembers where you keep each product. **Put away** sends everything to its place, **Reset room** goes back to the suggested places, and every move can be undone. Without dragging, use **Move to…** in the item sheet or the TalkBack actions. Pinch or use the button for full screen.
- **Eat soon**: everything sorted by use-by date, most urgent first.
- **Ideas**: meal ideas from what you have, using built-in recipes on the phone. No AI service.
- **Add items** by name, barcode scan, photo of the label or a receipt / self-checkout photo. Nothing is saved until you review and confirm it, and every field is editable.
- **Receipt photo suggestions**: for branded receipt lines, the app can offer a pack photo from Open Food Facts. Tap **Use photo** or dismiss it. Can be turned off in Settings (see Privacy).
- **Search** tells you "You have N! Don't buy" when you already have something.
- **Themes**: Classic fridge plus festival themes (Christmas, Tết, Mid-Autumn, Halloween, Bonfire Night, Easter), chosen automatically by date or by hand. Optional falling effects. Reduced-motion settings are respected.
- **Backup**: export your items (including Recently deleted), products, categories, settings and item photos to one .zip file, and import it again by merging or replacing. Saved receipt corrections stay on this phone and are not exported, and receipt photos are never included.
- **Recently deleted**: deleted items go to a bin for 14 days, where you can restore them or delete them for good. Each delete can also be undone straight away.

## Versions

- **v1.1.8** (branch `main`, tag `v1.1.8`): list and pages views.
- **v2.1.10** (branch `v2-room-mode`, tag `v2.1.10`): adds the Kitchen room view. Upgrading from v1.x keeps all your items; each one is put in its suggested place the first time the app opens. v1.x backups import into v2, but a v2 backup can't be imported by v1.x.
- **`release-v2`**: v2 set up for a signed, shrunk release build. The signing key and its passwords are never in this repository; they are read from your own untracked `local.properties` or environment variables. A debug build installs next to the release app as "Pantry (debug)", with its own separate data.

## Building

Requirements: Android Studio (recent stable) with the Android SDK. Gradle uses a JDK 21 toolchain. The JDK bundled with Android Studio (JBR) works. Make sure `JAVA_HOME` points to a JDK that exists, or build from inside Android Studio.

```sh
# Debug APK -> androidApp/build/outputs/apk/debug/
./gradlew :androidApp:assembleDebug

# Unit tests
./gradlew :shared:testAndroidHostTest

# Lint
./gradlew lint
```

On Windows, use `gradlew.bat` (or Git Bash). iOS (`iosApp/`) needs a Mac with Xcode. It hasn't been built yet.

## Privacy

- Your pantry stays on your phone, in the app's private storage. Nothing is backed up to the cloud. Use **Settings → Export backup** to keep a copy.
- When you scan a barcode, **only the barcode number** is sent to [Open Food Facts](https://openfoodfacts.org) to look up the product.
- **Receipt photo suggestions** (on by default; turn off under **Settings → Photo suggestions**): for branded lines on a receipt, the app searches Open Food Facts for a pack photo. Only the cleaned product words are sent, for example "pepsi max", with sizes, prices and offer words removed. Nothing else from the receipt is sent: no photos, shop, prices or dates. Each product is searched at most once per receipt, and no suggestion is used unless you tap **Use photo**.
- Product images are loaded from Open Food Facts. All requests use HTTPS and a generic app User-Agent.
- Barcode and text reading use **Google ML Kit**, which runs on the phone. Camera images and recognised text are processed on the device. ML Kit sends **usage and performance metrics to Google** (see the [ML Kit terms](https://developers.google.com/ml-kit/terms)).
- Receipt and checkout photos are deleted as soon as their text has been read, and also if you leave before reading. If the app is closed unexpectedly, any leftover photo is removed the next time it starts. They are never kept or backed up. Only the recognised words are used, in memory, while you review the lines. Corrections you make to a receipt line are remembered on this phone only, so the same line is recognised next time.
- Photos are stripped of metadata (location, camera details) before they are stored.

## Credits

- Product data from **[Open Food Facts](https://openfoodfacts.org)**, available under the [Open Database License (ODbL)](https://opendatacommons.org/licenses/odbl/1-0/). Product images are under [CC BY-SA](https://creativecommons.org/licenses/by-sa/3.0/). Thanks to all Open Food Facts contributors.
- Barcode scanning and text recognition: **Google ML Kit** ([ML Kit Terms of Service](https://developers.google.com/ml-kit/terms)).
- Google Play services libraries used by ML Kit: play-services-base, play-services-basement, play-services-tasks and odml:image ([Android Software Development Kit License](https://developer.android.com/studio/terms)).
- Open-source libraries: Kotlin, Compose Multiplatform, AndroidX, CameraX, SQLDelight, Ktor, OkHttp, Okio, Coil, kotlinx and other Apache-2.0 libraries (Apache License 2.0); SLF4J (MIT); parts of CameraX (BSD).
- The mascots and app icons are original artwork made for this project.
- Built with **[Claude Code](https://claude.com/claude-code)**.

## Licence

All rights reserved. Personal use only. See [LICENSE](LICENSE). Third-party libraries and data keep their own licences (see Credits).
