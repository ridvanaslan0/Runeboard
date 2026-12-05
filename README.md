# Liquid Pill Keyboard

**Developed by Rıdvan**

A native Android keyboard (IME) written in Kotlin, with see-through keys over a blurred background.
Android 8.0 or newer. No internet permission and no third-party runtime libraries.

[Türkçe](#türkçe)

## Features

- QWERTY with number row, numbers, symbols and number pad; English or Türkçe
- Key shapes (pill, rounded, square), clear or glass style, light and dark themes
- Blurred built-in or personal background with four blur levels
- Emoji with categories, skin tones, a most-used tab, and ASCII emoticons
- Clipboard history, held in memory only
- Key pop-ups, sound, vibration, bold or regular system font
- Optional auto-capitalization and adjustable height and bottom gap

## Install

1. Download the APK from the **Releases** page.
2. Open it on your phone and allow installs from that source.
3. Open the app, tap **Enable in Android settings** and turn the keyboard on.
4. Tap **Choose as current keyboard**.

## Build

With Android SDK 35 and JDK 17: `./gradlew testDebugUnitTest assembleDebug`
Output: `app/build/outputs/apk/debug/app-debug.apk`

## Publishing a release

On GitHub: **Releases > Draft a new release**, create a tag such as `v1.0.0` and publish.
The *Build APK* workflow then builds the APK and attaches it. Wait for it to finish.

Without a signing key the APK is a debug build, and each build is signed differently, so users
must uninstall before updating. To keep one signature, create a keystore and add these repository
secrets (Settings > Secrets and variables > Actions): `KEYSTORE_BASE64` (the keystore file,
base64 encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Never commit the keystore.

## Privacy

The app has no internet permission. It does not save typed text. On the device it stores appearance
settings, emoji usage counts, skin-tone choices and, if you pick one, a small copy of your background
photo. Clipboard history stays in memory and is hidden on the lock screen.

## Known limits

- No autocorrect, suggestions or swipe typing
- Glass is simulated; the app behind the keyboard is not blurred
- Emoji your phone's font cannot draw are hidden

## License

[MIT](LICENSE) © 2026 Rıdvan. See [third-party notices](THIRD_PARTY_NOTICES.md).
This project is not affiliated with Apple or Google.

## Türkçe

**Geliştirici: Rıdvan**

Kotlin ile yazılmış, saydam tuşlu bir Android klavyesi (Android 8.0+). İnternet izni yoktur.

**Kurulum:** **Releases** sayfasından APK'yı indirip telefona kur. Uygulamayı aç,
**Enable in Android settings** ile klavyeyi etkinleştir, ardından **Choose as current keyboard** ile seç.
