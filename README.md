# Phone Camera Server

Android app that streams the phone camera to a browser over the phone's own Wi-Fi hotspot. No internet or router is required.

## Build
GitHub Actions builds a debug APK for ARMv7 (armeabi-v7a). Open Actions, select Build Android APK, open the latest run, then download the PhoneCameraServer-debug-apk artifact.

## Use
1. Install the APK on the Android phone and allow camera access.
2. Turn on the phone hotspot and connect the laptop to it.
3. Open the app and tap Start camera server.
4. Open the displayed address in the laptop browser.
5. Use the page's Front / Back buttons to switch cameras.

The first version targets Android 7.0+ and ARMv7. Keep the app open while streaming. Video is not recorded or uploaded.
