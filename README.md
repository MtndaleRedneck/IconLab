<p align="center"><img src="docs/readme-icon.png?v=2" alt="Icon Lab icon" width="96"></p>

# Icon Lab

Icon Lab shows how a picture will look as an app icon on your home screen, in every launcher shape at its real size, and then puts it there.

## How it works

**Pick.** Choose an image from your phone or share one to Icon Lab from any app.

**Shape.** Compare the squircle, circle, square and other cuts side by side at the size your launcher draws its own icons.

**Name.** Give the icon a name, or leave it empty. The name field starts empty every time the app opens.

**Add.** Add to home screen puts a badge-free 1x1 widget on your home screen. The launcher shows its own confirmation dialog with a preview of the icon.

**Update.** Tap an icon you already added to open it in Icon Lab, change the picture, shape or name, and press Update icon.

Android 8.0 (API 26) and up. You need a launcher that supports pinning widgets.

## Install

Build it from source, see below. Signed builds are not published in this repository.

## Build

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Java 17 and the Android SDK (API 35) are required. CI also runs an emulator test (`scripts/emulator-test.sh`).

## License

