# Custom App Launcher

A lightweight Jetpack Compose Android launcher that lets you turn any installed app into your default Home screen (`CATEGORY_HOME`), while giving you quick access back to the app picker whenever you need it.

## Features

* **One-tap default app selection:** Tap any app to save it as your Home destination and launch it immediately. Subsequent Home button presses jump straight into that app.
* **Long-press one-off launch:** Long-press any app in the picker to open it once without replacing your saved default app.
* **Clear default option:** Tap **Clear Default** at the top of the picker to return Home button behavior to the picker itself.
* **Fast search & sorting:** Real-time case-insensitive search bar with a clear button, pinning the currently selected default app at the top followed by alphabetical ordering.
* **Work Profile & live updates:** Uses `LauncherApps` off the main thread with cached icons and automatically refreshes when apps are installed, updated, or removed (including Work Profile apps).
* **Reliable picker access (no lock-out):**
  * Persistent low-priority notification (**Tap to open app picker**), with an in-app warning banner if notifications are disabled.
  * Launcher app shortcut (**Open App Picker**) via long-pressing the app icon.
  * Android System Settings entry (**Additional settings in the app**) via `ACTION_APPLICATION_PREFERENCES`.
* **System integration:** Quick **Change Home Launcher** button opening Android's default home app settings, plus Material 3 light/dark & dynamic color theming.

## Building, Testing, and Signing

### Prerequisites
* JDK 17 or 21
* Android SDK Platform 35 and Build-Tools 35.0.0 (`ANDROID_HOME` configured)

### Common Commands
```bash
# Build debug APK, run JVM unit tests, and run Android Lint
./gradlew assembleDebug testDebugUnitTest lintDebug

# Build signed (or unsigned) release APK with R8 & resource shrinking
./gradlew assembleRelease
```

### Release Signing
Copy [keystore.properties.example](keystore.properties.example) to `keystore.properties` (git-ignored) and fill in your keystore path, alias, and passwords — or export `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` in your environment.

### Setup on Device
1. Install the APK (`adb install app/build/outputs/apk/release/app-release.apk`).
2. Open **Custom App Launcher** (or press Home) and set it as your default Home app.
3. Grant notification permission when prompted, then tap an app to make it your default Home target.

## License

This project is licensed under the MIT License — see [LICENSE](LICENSE) for details.
