# Runeboard 2.1.0

The settings screen now has separate pages, and the Material look follows Google's
Material 3.

## Separate pages

The bottom bar opens one page at a time. There is no long scroll between parts:

- **Keyboard**: set-up steps, status and the try-out fields
- **Typing**: language, layout, typing behaviour and sticker packs
- **Look**: appearance, colours, sounds and the live keyboard preview
- **About**: version and what the engine does with your text

## Material 3

Settings > Appearance > Settings style > **Material** now follows Google's Material 3:

- One flat background colour
- Filled cards with 12dp corners and no rim
- Fully rounded buttons
- A 52x32dp switch
- 28dp dialog corners
- A full-width navigation bar, where the active tab sits in a wide pill behind the icon

The liquid glass look stays as it was.

## Fixes

- The welcome wizard now uses Android 13's back dispatcher, and keeps the old back
  path for Android 12 and older.
- A sound stream that fails to close is now logged instead of ignored.

## Notes

- Android 8.0 or newer.
- Typing stays offline.
- Without a signing key the APK is a debug build: uninstall the old app before installing
  this one.
- I checked the code, the tests and the three checkers. I did not run the app on a phone,
  so look at the new pages and the Material 3 bar on your device.
