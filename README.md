# Shorts Blocker for Android

An Android app that backs out of YouTube Shorts the moment they open. When the YouTube app lands on a Shorts screen, the app sends the system Back action and you are returned to where you were.

It does this with an Accessibility Service scoped to `com.google.android.youtube`, and the app declares no network permission, so nothing it sees can leave the phone. There are no analytics SDKs, API keys or backend. Blocking can be paused from the app without turning the service off, and an optional parental PIN protects changes to that state.

It is not affiliated with YouTube or Google.

## Setup

You need Android 7.0 (API 24) or newer and the official YouTube app.

1. Install a debug or release build.
2. Open **Shorts Blocker** and follow the setup guide.
3. In Android Settings, turn on the **Shorts Blocker** accessibility service.
4. Return to the app and check that the status shows active.

Accessibility access is needed because Android exposes another app's view hierarchy only to an enabled accessibility service. The service asks for nothing else: no notifications, storage, location, contacts, camera, microphone or network.

## Build

Open the project in a current Android Studio with SDK Platform 36, then:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

For a signed release, set `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` in your local `~/.gradle/gradle.properties` or in CI secrets. Without all four, `assembleRelease` produces an unsigned artifact. Signing material is never committed.

## Privacy

- No network permission, so app data cannot be sent anywhere.
- The service reads events only from the YouTube package and performs one Back action when it recognises a supported Shorts view.
- The PIN is salted, derived with PBKDF2-HMAC-SHA256, encrypted with an Android Keystore AES-GCM key, and excluded from Android backup and device transfer.

## Limits

Detection relies on YouTube's internal view identifiers, so a YouTube update can break it until the identifiers are updated here. Pull requests that stay small and add no permissions or trackers are welcome.

## License

[MIT](LICENSE)
