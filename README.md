# Icon Lab

Preview an app icon in every launcher shape at its real size, then add it to the home screen as a 1x1 widget with the shape and name you want.

- Pick or share an image, choose a shape, add a name.
- Adds a badge-free 1x1 widget to the home screen.
- Replace the picture of an icon you already pinned.

Android 8.0 (API 26) and up. The widget path needs a launcher that supports pinning widgets.

## Build

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Java 17 and the Android SDK (API 35) are required. CI also runs an emulator test (`scripts/emulator-test.sh`).

## License

GPL-3.0, see `LICENSE`. The bundled Manrope font is under the SIL Open Font License, see `NOTICE`.
