# Aird Chat for Android

The Android app for [Aird](https://github.com/blinkerbit/aird), the small office you run on your own machine. It signs in to your Aird server and brings its chat, Enhanced Secure Chat, calls, files, lists and polls to your phone. Sharing a file to "Save to Aird" from another app saves it on your server.

You need an Aird server to sign in to. The [Aird README](https://github.com/blinkerbit/aird#run-it) shows how to run one.

## Build

Use Android Studio, or the command line with the JDK that ships with Android Studio:

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. It runs on Android 8.0 (API 26) or newer.

## Issues

Problems with the app belong here. Problems with the server, the web app or the API belong in [blinkerbit/aird](https://github.com/blinkerbit/aird/issues).
