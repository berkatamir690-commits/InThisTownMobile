# In This Town Mobile (Android)

A standalone Android adaptation of the In This Town short-video generator. It does not connect to the Linux PC and has no server/API dependency. Story generation, scene drawing, video encoding and gallery saving run on the phone. Narration uses the Android system TextToSpeech engine.

## Current features

- Random original mystery/story templates and character names.
- Story-dependent 7- or 9-scene layouts.
- Blocky characters, houses, streets, trees, skyline, story cards and simple character movement.
- Portrait 540x960 H.264 MP4 at 18 fps, maximum 30 seconds.
- Android TextToSpeech narration, encoded into AAC and muxed into the MP4.
- Saves videos to `Movies/In This Town` using MediaStore.
- No internet permission and no paid service required after the Android speech voice is installed.

## Build the APK

This repository is an Android Studio project. A prebuilt APK is not included because the build environment used to prepare this project does not have the Android SDK installed.

1. Install Android Studio on a computer.
2. Open this `InThisTownMobile` folder in Android Studio.
3. Allow Gradle sync and install Android SDK Platform 35 if prompted.
4. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Android Studio will show the APK location, usually `app/build/outputs/apk/debug/app-debug.apk`.
6. Copy the APK to your phone and install it. You may need to allow installation from that file manager.

## Use

1. Open **In This Town**.
2. Wait for the Android speech engine to initialize.
3. Tap **Generate a video**.
4. Keep the app open while it renders.
5. Find the MP4 in Gallery or `Movies/In This Town`.

## Phone compatibility and limitations

- Minimum Android version: Android 8.0 (API 26).
- Designed for entry-level Android phones; generation can take a few minutes.
- Uses Android's installed system voice. Voice quality and offline availability depend on the speech engine and voice data installed on the device. Download an English voice in Android Text-to-Speech settings first if needed.
- Visuals are lightweight procedural 2.5D scenes, not full 3D Roblox animation or AI-generated footage.
- Output is 540x960 to reduce memory use and rendering time on lower-end phones.
- Some Android devices expose different hardware video encoder formats. If a device's AVC encoder does not accept YUV420 semi-planar input, rendering will report an encoder error; this may require a device-specific encoder compatibility adjustment.
- This first mobile build creates videos locally; it does not automatically publish to TikTok or YouTube.

## Build without installing Android Studio locally (cloud option)

The included GitHub Actions workflow can build the APK on GitHub's hosted runner. Create a GitHub repository, upload the contents of this project to its `main` branch, then open the repository's **Actions** tab. Run **Build Android APK** (or wait for the automatic build after pushing). When it finishes, download the `in-this-town-mobile-debug-apk` artifact and extract `app-debug.apk`.
