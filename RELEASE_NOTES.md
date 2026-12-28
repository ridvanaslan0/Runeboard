# Runeboard 2.0.0

The typing engine is now written in Rust, keys can be borderless, and the settings screen
has a new look and a bottom bar.

## New typing engine in Rust

- Word lists, suggestions, correction, word frequencies and glide (swipe) decoding run in a
  Rust core that ships for arm64-v8a, armeabi-v7a and x86_64.
- The Rust tests pass, and the Kotlin tests still pass.
- The Kotlin engine stays as a fallback: if the native library cannot load, the keyboard
  keeps working with the old code.
- The dictionary index is built on the first swipe, so a user who only taps keys pays
  nothing.

## Borderless keys

Settings > Appearance > Key style has a third choice: **Borderless**.

- No tile, no rim, no shadow: the letters sit straight on the background.
- A press shows a soft mark under the finger.
- The Enter key keeps its accent colour so it is easy to find.
- The welcome wizard offers the same three styles.

## New settings screen

- A bottom bar with four tabs: **Keyboard**, **Typing**, **Look** and **About**. A tap
  scrolls to that part; a manual scroll moves the highlight by itself.
- A new **About** card shows the version and what the engine does with your text.
- Pick the screen style: **Liquid glass** (see-through rounded cards, floating bottom bar)
  or **Material** (flat raised tiles, full-width bar). Settings > Appearance > Settings
  style.

## Size

The APK grows to about 20 MB because it now carries three native libraries.

## Notes

- Android 8.0 or newer.
- Without a signing key the APK is a debug build: uninstall the old app before installing
  this one.
- Typing stays offline. Nothing you type is saved.
