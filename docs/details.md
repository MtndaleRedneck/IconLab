# Details

Back to the [README](../README.md).

## Screens

Captured by CI from the debug build running on an Android emulator. Visually checked for layout and text.

| | |
|---|---|
| ![Main screen with a picture loaded](screenshots/image-loaded.png) | ![Name field filled](screenshots/name-typed.png) |
| ![Circle shape selected](screenshots/edit-circle.png) | |

## Design

One screen, dark, one accent. Follows the shared Design Language: gray backgrounds, the accent is the only loud thing, ombre buttons.

## System
- Colors: bg #1B1B1E, card #26262D, raised #2E2E36, outline #3A3A43, text #F5F5F7, muted #A0A0AA, accent sage #6F9C7E, ombre top = accent lightened 20% per channel (#8CB098), label on accent #0C0C0E.
- Type: system font. Title 30/36 ExtraBold, Heading 17/24 Bold, Body 15/22 Medium, Caption 13/18 Medium muted, Label 11/16 SemiBold.
- Primary button: vertical gradient (ombre), 32dp pill, 60dp tall, 20sp bold label, 6dp shadow at rest and 2dp pressed, pressed shrinks to 0.94 with a 15% black overlay.

## Screen
1. Image card: tap to choose a picture, shape picker inside the card, no title.
2. Name card: optional name, empty every time the app opens.
3. One button: "Add to home screen", or "Update icon" when a pinned icon was opened from the home screen.
- The launcher draws its own add-to-home dialog. The app only supplies the widget preview shown in it.
- Tapping a pinned icon opens the app on that icon so the picture, shape or name can change.

## Cards and tiles
- Cards: 20dp corners, 16dp padding, fill easing from card2 (top) to card (bottom), 4dp shadow, no outline.
- Shape tiles: selected = accent ombre with dark label, unselected = tile top #363640 easing to card2.
- Label on accent: #0C0C0E.

## Building

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Java 17 and the Android SDK (API 35) are required. CI also runs an emulator test (`scripts/emulator-test.sh`), which drives the real app on an Android emulator: picks an image, types a name, pins the icon through the launcher's own dialog, reopens it from the home screen and updates it.

## Privacy

- No accounts, no analytics, no backend, no network requests of its own. Pictures you pick never leave the phone.
- The pinned icons are 1x1 widgets whose images live in the app's private storage; remove them like any widget.

## Known limits

- The pinned icon is a 1x1 widget, not a true shortcut: Android offers no API to put a custom picture on the home screen as a real icon. Launchers that block widget pinning are not supported.
- The add-to-home dialog is drawn by the launcher, not the app, so its look varies by phone. On launchers that pin silently there is no preview dialog.
- The widget preview shown in that dialog is only sent on Android 15 (API 35) and up; older versions fall back to the launcher's default preview.
