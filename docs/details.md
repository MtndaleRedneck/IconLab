# Details

Back to the [README](../README.md).

## Screens

Captured by CI from the debug build running on an Android emulator. Visually checked for layout and text.

| | |
|---|---|
| ![Main screen with a picture loaded](screenshots/image-loaded.png) | ![Name field filled](screenshots/name-typed.png) |
| ![Circle shape selected](screenshots/edit-circle.png) | |

## Building

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Java 21 and the Android SDK are required. CI also runs an emulator test (`scripts/emulator-test.sh`), which drives the real app on an Android emulator: picks an image, types a name, pins the icon through the launcher's own dialog, reopens it from the home screen and updates it.

## Privacy

- No accounts, no analytics, no backend, no network requests of its own. Pictures you pick never leave the phone.
- The pinned icons are 1x1 widgets whose images live in the app's private storage; remove them like any widget.

## Known limits

- The pinned icon is a 1x1 widget, not a true shortcut: Android offers no API to put a custom picture on the home screen as a real icon. Launchers that block widget pinning are not supported.
- The add-to-home dialog is drawn by the launcher, not the app, so its look varies by phone. On launchers that pin silently there is no preview dialog.
- The widget preview shown in that dialog is only sent on Android 15 (API 35) and up; older versions fall back to the launcher's default preview.
