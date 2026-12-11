# Dynamic Island for Android

An open-source Android overlay inspired by the Dynamic Island interaction pattern. This is an independent project and is not affiliated with Apple.

## Features in this first build

- Floating black pill overlay using Android's overlay permission.
- Battery and charging status.
- Optional notification previews through Android Notification Access.
- Permission onboarding with separate explanations and controls.
- Foreground service to keep the overlay running while the user has enabled it.
- GitHub Actions workflow that builds and uploads a debug APK on each push.

## Requirements

- Android 8.0 (API 26) or newer.
- Android Studio with JDK 17 for local development.
- Overlay permission to display above other apps.
- Optional Notification Access for notification previews.

## Build

Open this repository in Android Studio, or use Gradle 8.9 with JDK 17:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the APK automatically. Open the repository's **Actions** tab, select the latest successful **Android APK** run, and download the `dynamic-island-debug-apk` artifact.

## Permissions and privacy

- **Display over other apps** is used only to draw the floating pill.
- **Notification access** is optional. Notification titles and short text previews are processed on-device and are not sent to a server.
- **Notifications** permission allows Android to display the persistent foreground-service notification.
- No account, analytics SDK, remote API, or location permission is included.

Android manufacturers may restrict background services or overlays. Users can stop the overlay at any time from the app or Android settings.

## Current limitations

This is a working starter release, not a feature-for-feature clone of Apple's implementation. Music-session controls, call state, navigation integrations, volume events, advanced animation, and extensive customization are not implemented yet. Their availability depends on Android APIs and per-app support; they will be added incrementally and tested on real devices.

## License

MIT. See [LICENSE](LICENSE).
