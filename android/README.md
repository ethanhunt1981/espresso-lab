# Espresso Lab for Android

This is a native Kotlin Android app that reuses the espresso simulation model
and Supabase community schema from the web project. It uses platform Android
Views and `HttpURLConnection`; no Android runtime library dependencies are
added.

## Build a debug APK

Open this `android/` directory in Android Studio and run **Build > Build
Bundle(s) / APK(s) > Build APK(s)**. The generated APK is at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

On Windows, the same build can be started from this directory with
`gradlew.bat assembleDebug`.

For command-line builds, set `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) to an
installed Android SDK, or create the ignored `local.properties` file with an
`sdk.dir` entry. Android Studio can use its configured SDK location.

The project is configured for Android SDK 37, targets SDK 36, and supports
Android 8.0 (API 26) and newer.

## Build a release APK

Release builds run R8 (code shrinking) and resource shrinking:

```text
gradlew.bat assembleRelease
```

The result is `app/build/outputs/apk/release/app-release.apk` — about **220 KB**
against roughly 1.4 MB for the debug build. The difference is almost entirely
the Kotlin standard library, which R8 removes when it is not used.

Two things to know:

- The release build type is currently signed with the **debug keystore** so it
  can be installed for local testing. Swap in a real signing key before
  publishing.
- `lint { checkReleaseBuilds = false }` is set because the lint artifacts are
  not available offline. Remove that line once they can be downloaded, so
  fatal-severity issues fail the release build again.

## Brüh-Szene assets

The brewing scene is a six-frame photo sequence in
`app/src/main/res/drawable-nodpi/shot_frame_0..5.webp` (1000×562, WebP, about
26 KB each). Everything that moves on top of it — the espresso stream, droplets,
splash, steam and the warm light — is drawn at runtime in `ShotAnimationView`.

Source images and the crop parameters are documented in
[`art-concept/README.md`](art-concept/README.md).

The app contains the same public Supabase publishable key as `../js/config.js`.
It is not a service-role secret; database access is controlled by Supabase RLS.
