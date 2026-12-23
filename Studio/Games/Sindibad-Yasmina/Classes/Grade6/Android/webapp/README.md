# Grade 6 for Android, web edition

This edition runs the exact game in [`Web/`](../../Web/) inside Android's
system WebView. It does not implement a second map, UI, lesson engine,
save format or sound system. The game, service worker, fonts, icons and
About assets are bundled for offline use. Android provides the fullscreen
window, system Back and a viewer for the About PDF. External GitHub links
open in the system browser. This edition does not have internet permission.

Run from the Android directory with the Android 37 SDK and Node 22.18+:

```sh
./gradlew :webapp:testDebugUnitTest :webapp:assembleDebug
```

The debug APK is `webapp/build/outputs/apk/debug/webapp-debug.apk`.
Every build copies the current browser files without edits. If you change
a web source file, regenerate its JS and offline shell using the usual web
build before packaging again.

This APK has its own app ID (`org.sindibad.android.web`) and a **Web** suffix
in the launcher. It installs alongside the [Kotlin app](../README.md).
It uses the web game's local saves in the app, separate from both the Kotlin
app and the phone browser. No existing progress is imported or deleted.
Requires Android 9+ and an up-to-date Android System WebView. Android and
Safari may differ in support for browser features such as read-aloud voices.

On iPhone and iPad, the [home-screen web app](../../iOS/README.md) already
runs the browser game directly.
