# Details

Back to the [README](../README.md).

## Screens

Captured by CI from the debug build running on an Android emulator. Visually checked for layout and text.

| | |
|---|---|
| ![Main screen with a picture loaded](screenshots/image-loaded.png) | ![Name field filled](screenshots/name-typed.png) |
| ![Circle shape selected](screenshots/edit-circle.png) | ![Settings with accent color and update check](screenshots/settings.png) |

## Building

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Java 21 and the Android SDK are required. CI also runs an emulator test (`scripts/emulator-test.sh`), which drives the real app on an Android emulator: picks an image, types a name, pins the icon through the launcher's own dialog, reopens it from the home screen and updates it.

## Privacy

- No accounts, no analytics, no backend. Pictures you pick never leave the phone.
- The app's only network request is the update check: each time it is opened from scratch, it asks api.github.com for this app's public releases list. There is no switch to turn it off. Nothing about you or your pictures is sent. An update only downloads after you accept the update prompt.
- Feedback opens a GitHub issue page or the private form in your browser with the message and device details you can see in the preview; nothing is sent until you submit it there.
- The pinned icons are 1x1 widgets whose images live in the app's private storage; remove them like any widget.

## Known limits

- The pinned icon is a 1x1 widget, not a true shortcut: Android offers no API to put a custom picture on the home screen as a real icon. Launchers that block widget pinning are not supported.
- The add-to-home dialog is drawn by the launcher, not the app, so its look varies by phone. On launchers that pin silently there is no preview dialog.
- The widget preview shown in that dialog is only sent on Android 15 (API 35) and up; older versions fall back to the launcher's default preview.
- Pins from older versions are redrawn once after each app update.

## Pin sizing measurements

One UI Home scales the whole widget cell into its host, so the icon is 0.89 of the cell width on the 4-column grid and 0.99 on the 5-column grid, where Samsung shrinks its own icons less than the cells. Square and Rounded stay at 0.89 on both (on 5 columns also 9dp top clearance and a 4dp label gap), so they land about 8% under stock there instead of having their top corners cut (both were cut at 0.99 on a real phone). Curved shapes are not affected. Higher factors (0.92, 0.93) drew outside the 5% size tolerance against stock icons on newer One UI phones. The 7dp top clearance (2dp for shapes with curved corners) keeps the launcher's rounded host corners from cutting square pins. The icon never shrinks to clear the corner arcs, which made pins about half size on stock launchers.
