# Changelog

## 2.1.0

The settings screen is now four separate pages under the bottom bar: Keyboard (set-up and
the try-out fields), Typing (language, layout, typing behaviour, sticker packs), Look
(appearance, colours, sounds and the live preview) and About. Before, every part sat in
one long scroll; now a tab shows one part and nothing scrolls between them.

The Material look now follows Google's Material 3: one flat background colour, filled
cards with 12dp corners and no rim, fully rounded buttons, a 52x32dp switch track, 28dp
dialog corners, and a full-width navigation bar where the active tab sits in a wide pill
behind its icon. The liquid glass look is unchanged.

Three local slop checkers ran on the app source: unslop-anything (99 files, no findings),
impeccable (empty JSON result) and design-antislop's slopcheck (221 files, clean). Their
findings are fixed: the wizard registers Android 13's back dispatcher and keeps the old
path for older phones, and a sound stream that fails to close is logged instead of
swallowed. The last notes were emoji inside GIF search keywords, which is content data,
so those two lines carry an ignore marker.

## 2.0.0

The typing core now runs in Rust. The word lists, suggestions, correction, frequencies and
glide decoding moved from Kotlin to a Rust crate (`rust/crates/core`), built for arm64-v8a,
armeabi-v7a and x86_64 by `rust/build-android.sh`. A small JNI layer (`rust/crates/jni`,
bound in `engine/RustEngine.kt`) passes words and scores as text buffers. The Kotlin engine
stays as a fallback: if the native library cannot load, the keyboard uses the old code and
keeps typing. The dictionary trie is built on the first swipe, so a user who never swipes
pays nothing. All 26 Rust tests and the Kotlin JVM tests pass. The APK is about 20 MB
because it carries three native libraries.

Keys can be borderless. Settings > Appearance > Key style now offers Glass, Clear and
Borderless. A borderless key draws no tile, rim or shadow: the letter sits straight on the
background, a press shows a soft mark, and the Enter key keeps its accent colour. The
label is drawn a little larger because it uses the whole key cell. The welcome wizard
offers the same three styles.

The settings screen has a bottom bar with four tabs: Keyboard, Typing, Look and About. A
tap scrolls to that part of the page, and a manual scroll moves the highlight by itself. A
new About card shows the version and what the engine does with the text.

The settings screen has two looks: Liquid glass and Material, chosen in Settings >
Appearance > Settings style. Liquid glass draws see-through rounded cards with a thin rim
and a floating bottom bar; Material draws flat raised tiles with small corners and a
full-width bar. The screen rebuilds at once when the choice changes.

Swipe typing has a new engine, switched on under Settings > Typing > Shape engine (new).
The view now sends the timed finger trail and the key positions; a normalizer maps them
into a fixed 64-point frame, so any layout and script works. A scorer turns the trail into
per-step key scores, a beam search walks a character trie of the language dictionary, and
candidates are ranked by path score, word frequency and the previous word. If the scorer
fails, the geometric scorer runs, and if that fails the old crossed-letter matcher runs,
so a swipe is never lost. The engine code lives in engine/swipe and has no Android or
network dependency. Measured on generated test trails in SwipeBenchmarkTest: the old
matcher reads 97% top-1 and 99% top-3, the new engine 82% top-1 and 97% top-3 at 1.8 ms
per decode on the desktop JVM. Real thumb swipes are not measured yet.

The FUTO Swipe models were reviewed and not bundled: the encoder is an ExecuTorch model
whose layout_mask input is a Boolean tensor, and the Android Java runtime has no Boolean
tensor builder, so it would need a native wrapper. The C++ swipe-library is GPL and the
weights need a "powered by FUTO Swipe" notice.

The punctuation card now marks the mark under the finger with a filled accent dot and
inverted ink, like Gboard, so the chosen mark is clear. It grows and fades in while the
full stop is held, and goes away when the finger lifts: the mark under the finger is
typed, or the full stop itself when the finger never left its key. A lift off the card
closes it without typing.

The copied-text chip now draws an opaque plate in the key shape. Before, the plate was
never painted at all, so the toolbar icons showed behind the text.

Each key kind has its own key sound, like Gboard: letters and other keys, the space bar,
backspace and Enter. Settings and the theme creator's Sound tab show four rows, and the
last three can follow the key sound (the default) or use off, the system click, one of the
ten presets or an own sound file. KeySound now loads one SoundPool sample per kind.

The welcome wizard's font and sound page lists every key sound, including an own sound
file, with the import button next to it.

A hold on the full stop key opens a card of more punctuation (& % + " - : ' @ ; / ( ) # !
and the language's comma and full stop), like Gboard; a tap types the mark and a tap
outside closes the card.

The small key left of the space bar is named RuneKey in the settings and the wizard.

The small key left of the space bar is now chosen in Settings > Typing and on the typing
page of the welcome wizard: emoji (the default), comma, full stop, clipboard, voice
typing, handwriting, advanced editing, translate, ASCII emoticons, GIF, stickers,
keyboard layout, number pad or keyboard settings.

The copied-text chip is centred on the top bar and drawn with the key shape picked in
settings (capsule, rounded or square), as wide as its text.

The ten built-in key sounds now play. The sound choice was stored in a range that stopped
at the system click, so every preset was saved as "own sound file" and stayed silent; it
now keeps all preset values. The chosen sound is also decoded once and kept, and a key
pressed before the sound is ready plays it as soon as it loads instead of dropping it.

After a copy the top bar shows the copied text for a few seconds, like Gboard: a
clipboard icon, the text and a cross. A tap types the text at the cursor, the cross puts
it away, and typing in the field or six seconds without a touch removes it by itself.

Sticker tiles in the sticker panel now follow the shape of the picture: a wide sticker
gets a short tile and a tall one a taller tile (between 46dp and 120dp), so a large
picture added to an own sticker pack sits inside its border with no empty strip.

Appearance settings now customize nearly everything: key colour, function key colour,
key text colour, accent colour and background colour each open a colour picker with a
hex code field and quick swatches; key transparency is a slider up to 90% see-through;
key labels can use the system, serif, monospace, casual or cursive font with an italic
switch; and the key sound can be off, the system click, or an imported audio file
(MP3, OGG, WAV and what Android plays, up to 1 MB) saved in the app's files folder.

"Customize toolbar" in appearance opens a list of the toolbar buttons: switch any button
on or off and move it up or down with the arrows. The settings gear always stays last,
and the last visible button cannot be switched off. "Reset customization" brings back
the built-in order.

Memory and battery: the sticker picture cache now really keeps 8 MB (it was limited to
24 KB, so every scroll decoded again), sticker search keywords are built once per
catalogue instead of on every typed letter, and the background picture frees its
full-size photo after blurring. When Android is low on memory the keyboard drops
cached sticker pictures and GIPHY lists first, then the backdrop, emoji keywords and
dictionaries. When the keyboard window hides, voice input, translation and pending
searches stop. Preview keyboards in settings and the theme creator no longer load
dictionaries, and the voice pulse dot stays steady when system animations are off.

Own sticker packs: "My sticker packs" in settings lets you create named packs (up to
20), add pictures from the gallery as stickers (saved as PNG, at most 512 px, up to
120 per pack) and delete a pack with its stickers. Each pack appears as its own tab in
the keyboard's sticker panel, beside the built-in categories or the GIPHY trending tab,
and a "+" tab opens settings to make a new one. Stickers are sent to apps through the
app's read-only media provider; they never leave the phone except when inserted.

Ten built-in key sounds now ship with the app, next to the system click and the imported
sound file: Pop, Tock, Blip, Tick, Drop, Soft tap, Chime, Typewriter, Wood and Bubble
(short WAV files in res/raw, made for Runeboard). Pick one under Key sound in settings
or on the Sound tab of the theme creator.

New toolbar buttons: voice typing (microphone), handwriting and advanced text editing.

Voice typing uses Android's own speech recogniser: a glass bar above the space bar shows
the heard words while the microphone button pulses, and the final sentence is typed into
the editor. The app asks for the microphone permission once from Settings ("Allow
microphone for voice typing"); without it the keyboard only shows a reminder. "Offline
speech recognition" asks the recogniser to use the phone's downloaded offline language
pack when one exists.

Handwriting opens a drawing pad above the keyboard: write a printed letter or digit with
a finger, pause briefly and it is typed. The small recogniser runs fully on the device
(no model file, no internet) by comparing the ink with letters rendered from the phone's
font. It is a simple matcher, so joined cursive or unusual letter shapes may be missed.

Advanced text editing is a panel of editing keys: cursor left/right, delete word, select
all, copy, cut, paste, share, undo, redo and Backspace. Undo and redo cover the edits the
keyboard itself made in the current field and the history is cleared when the field or
app changes. Pinned clipboard clips stay in the list when they are unpinned.

First launch after install opens the welcome wizard first: six animated pages (welcome
with theme choice and theme import, typing help, key look, accent colour and
transparency, font and sound, ready) in the system language. The ready page has a
"Customize theme" button that opens the theme creator: a title bar with a close and a
check mark, a live keyboard preview with a sample text field on top, six icon tabs
(Background, Keys, Font, Sound, Effects, Typing) and a panel of every look and typing
option underneath. Background: theme, colours/photo/plain, photo picker, blur,
background colour and theme import. Keys: shape, glass or clear style, height,
transparency slider, key, function key, text and accent colours. Font: family,
imported font, weight, italic. Sound: off/system/imported file, sound importer and
vibration. Effects: top corners, toolbar customization, bottom gap, number row, offline
speech and microphone permission. Typing: autocorrect, auto-capitalization,
suggestions, glide typing and double-space period. Changes apply at once and rebuild the
preview; tabs fade and slide their panel in and the chosen icon bounces. Back from the
theme creator returns to the ready page. The check mark and the close button both end the
wizard and open settings, and it does not show again.

Clipboard entries have a pin button. Pinned clips move to the top, stay there when
"Clear" is pressed and are not pushed out by newer clips; tapping the pin again unpins
them. The clipboard history is still kept in memory only, so pins last for the current
keyboard session.

"Top corners" in appearance switches the toolbar bar and the top of the keyboard between
the oval look and square corners. The choice is saved in theme files as `corners`.

Fonts can also be imported: "Import font file (TTF, OTF)" copies a font from the phone
(up to 8 MB) into the app and selects it; it then appears in the font list as "Imported
font" and works with the weight and italic switches. Files that are not readable fonts
are refused. The imported font stays on the device and is not written into theme files.

The whole look is a theme file. "Export theme file" saves the current colours, key
transparency, shape, key style, font and sound choice as JSON with a version number;
anyone can import that file with "Import theme file" to use the same look. Bad files and
theme files from newer versions are rejected. "Reset customization" returns to the
built-in look. Accent colour changes also pick a readable ink for the accent keys.

The toolbar has a new Translate mode, like Gboard. It shows a language row (source,
swap, target) above the normal keys; typing goes straight into the editor. Each letter
appears at once and, after a short pause, the text typed in this session is swapped for
its translation in the field; typing again shows the new source text and updates the
translation, and Backspace edits the source text. Enter keeps the translation and starts
a new line. Language changes and swapping re-translate the current text. The language
row opens a chooser grid of 20 languages, and the last pair is remembered. Text goes to
the free MyMemory API over HTTPS (no key; about 5000 characters a day for anonymous use);
long text is split into 450-byte pieces to fit the 500-byte limit. If the caret moves
to text this mode did not write, it starts a new piece at the caret instead of deleting
anything else.

A hold on the space bar that selects all text now brings up a glass bar above the space
bar with Copy, Cut and Share. Copy puts the selection on the clipboard, Cut copies it and
removes it from the field, and Share opens the Android share sheet with the text. Tapping
anywhere else, or pressing a key, puts the bar away. If the field is empty, only the
select-all glow plays.

Swiping left on the backspace key deletes whole words, like Gboard. A short touch still
deletes one character and a plain hold still repeats it. Once the finger slides left, each
36dp of travel removes one word (with the spaces after it) and gives a light tick. In-panel
search cleans the query word by word the same way.

Holding the space bar now moves the caret: the space bar lights up and a glass bubble with
two chevrons and a glowing dot slides in above it. Dragging left or right moves the caret
one character per step, with a light tick and a pulse on the dot for every character. A
hold released without a drag selects all text in the field, with a stronger tick and a ring
of light. Joined emoji move as one character.

In-panel search for emoji, GIFs, stickers and clipboard no longer shrinks the keyboard. The
search row now shows the full-size keyboard of the selected language, and its keys type
into the search field. Enter runs the search and shows the results in place of the keys;
tapping the search field returns to typing. The query is no longer searched while typing.

## 1.9.1

Public builds no longer put the GIPHY API key inside the APK. A small Cloudflare Worker in
`proxy/` holds the key as a server-side secret and forwards trending and search requests to
GIPHY; the app calls that Worker when `GIPHY_PROXY_URL` is set at build time and sends no
key. When a proxy URL is set, a local `GIPHY_API_KEY` is ignored and not compiled into the
APK; it stays as a local-development option. The CI workflow now reads `GIPHY_PROXY_URL`
instead of `GIPHY_API_KEY`. README, Turkish README, third-party notices and the manifest
comment describe the proxy data flow, and unit tests cover the key-free proxy URLs.

## 1.9.0

The GIF and sticker panels can now use GIPHY. When the build includes a GIPHY API key, the
panels show trending GIFs or stickers from GIPHY's `/v1/gifs` and `/v1/stickers` endpoints,
and the panel search row searches both catalogues live (debounced, cached for a few minutes,
rated `pg`, and in the keyboard's selected language where GIPHY supports it, otherwise
English). Online results always carry the official "Powered by GIPHY" attribution mark; the
mark is bundled from GIPHY's attribution kit and switches between its light- and
dark-background variants with the keyboard theme.

Tapping a GIPHY result downloads the chosen rendition (under 2 MB when available, capped at
8 MB) into the app's private cache and inserts it through `commitContent` using the same
non-exported, grant-only provider as the bundled media (now also serving `giphy/` files and
`image/webp`/`image/png`); text-only fields still fall back to copying the URI to the clipboard.
`GifView` now reads cached files as well as APK assets, decodes animated GIF/WebP through
`ImageDecoder` on Android 9+, uses `Movie`/`BitmapFactory` on Android 8.x, and letterboxes
non-square images instead of stretching them.

The app now declares the `INTERNET` permission, used only for these GIPHY requests. Without
a key it never opens a connection and the bundled 18 GIFs, 24 stickers, category tabs and
local search behave as in 1.8.0. If a request fails, the panel falls back to the bundled set
with a localized notice and enters a short cooldown, retrying only after the panel or search
is reopened; individual preview/send failures show a localized message or an empty tile
without breaking the panel. Source builds read the key from `GIPHY_API_KEY` in
`local.properties` (gitignored), the environment or `-P`; CI reads the `GIPHY_API_KEY` secret.

Display copy, privacy text, README (English and Turkish), third-party notices and the
manifest now describe the internet permission, the GIPHY data flow and attribution. GIPHY's
optional analytics pingbacks are not sent. Unit tests cover language mapping, URL building,
query limits, JSON parsing, rendition choice and cache-safe file names.

## 1.8.0

GIF and sticker sections join the emoji and ASCII panels. They hold 18 animated GIFs and 24
stickers drawn for Runeboard by `tools/gen_media.py` and bundled in the APK. Tapping a tile
inserts the image with `InputConnection.commitContent` through a non-exported, grant-only
content provider over the bundled assets; when a text-only field will not take rich content,
the image URI is copied to the clipboard and a localized message asks you to paste it. No
internet permission was added.

A search row now sits at the top of the emoji, GIF, sticker and clipboard panels. Typing opens
a compact keyboard built from the active board (with Space and backspace) and filters the
panel as you type; tapping a result inserts it, long-pressing an emoji still opens the tone
chooser, and the clear button or back arrow returns to browsing. Emoji keywords come from
Unicode CLDR annotations bundled for 78 locales plus English
(`app/src/main/assets/emoji_search`, generated by `tools/gen_emoji_search.py`), so search runs
in the keyboard's selected language instead of
always searching English. GIF and sticker search combines each item's tags with the localized
keywords of its related emoji, clipboard search filters the in-memory history, and matching is
case-, diacritic- and vowel-sign-insensitive across scripts. Right-to-left boards mirror their
compact keys; languages without CLDR annotations (Sorani, Esperanto, Tibetan) fall back to
English keywords.

## 1.7.0

Runeboard is the new name and identity everywhere: the app label, the package
(`com.runeboard.keyboard`), the keyboard service and the project files. The pill logo gave way
to a black, white and red rune-tile mark (bundled as a matching adaptive launcher icon), and
the keyboard, settings screen and dialogs share its palette: pitch-black and silver themes,
rounded-square tile keys, red highlighted suggestions and selected controls, grouped cards
with switches and pickers, and crimson-accented buttons and status chips. Behaviour and
permissions are unchanged.

## 1.6.0

Glide typing now works in all 83 languages, including the 23 that previously only had a board.
Each of those languages gets an offline word list built from OPUS corpora (Wikimedia for every
one, with GNOME, PM India, Tatoeba, QED, NLLB, CCMatrix and similar openly licensed sources
filling the smaller languages) or, for Khmer, from SIL's MIT-licensed Khmer LineBreaking
Dictionary. Every dictionary stays limited to its own language and script,
and still needs no network permission at runtime.

The glide decoder now understands the scripts it meets. Combining vowel signs, viramas,
Arabic and Hebrew diacritics, Tibetan tsheg and apostrophes are removed before matching, while
the displayed spelling stays unchanged. Hangul syllables are decomposed into Dubeolsik jamo,
including compound vowels and finals; kana are folded to hiragana with voicing and small forms;
Ethiopic syllables fold to their base consonant; and shifted letters fold onto the base key a
finger actually crosses. Chinese and Japanese ship reading indexes so a pinyin path finds hanzi
and a kana path finds kanji. Multi-character letter keys such as the Arabic lam-alef are now
part of a glide path. Autocorrect remains selective, but glide typing is on for every language.

## 1.5.0

Every Gboard layout family now has a native board: 58 boards across 83 languages. The
existing Latin, Cyrillic, Greek, Hebrew and Arabic-script boards are joined by Pashto,
Sindhi, Sorani, Uyghur, Armenian (two boards), Georgian, Devanagari, Bengali, Assamese,
Gurmukhi, Gujarati, Tamil, Telugu, Kannada, Malayalam, Odia, Sinhala, Thai, Lao, Khmer,
Burmese, Tibetan, Amharic, Hangul, Japanese kana and Chinese pinyin. Scripts that need more
letters use a shift layer or a fifth row; native digits and full stops follow the language,
and the number and symbol pages now use the language's own comma and period. Hangul is
composed from Dubeolsik jamo, including vowel and final-consonant clusters, and Japanese
kana combine with dakuten and handakuten. The language picker is searchable, each language
remembers its own board, and first start still follows the phone's language.

60 offline dictionaries are bundled. The remaining 23 languages get a native board without a
word list, so glide typing and autocorrect stay off for them. Suggestions, glide typing and
autocorrect only rank words from the selected language's dictionary. No new permissions.

## 1.4.0

Language-specific boards and native-script languages. Turkish now opens on Turkish Q with
ç ğ ı ö ş ü as real keys, German, Czech and Hungarian use QWERTZ, and Arabic, Persian, Urdu,
Russian, Ukrainian, Greek and Hebrew each have their own layout. Layout choice is stored per
language, so switching language also switches the keys; RTL boards mirror their letter rows.
Glide typing reads RTL paths in reading order and ranks only the selected language's
dictionary, so a Turkish swipe produces Turkish words and an Arabic swipe Arabic words.
Seven new offline dictionaries (Arabic, Persian, Urdu, Russian, Ukrainian, Greek, Hebrew)
bring the total to 23 languages. The keyboard still follows the system language on first
start and needs no network permission. The settings screen and keyboard labels now follow
the phone's language too, with Turkish and English translations, and every language opens
on its native board.

## 1.3.0

The first start now follows the system language: the app picks the matching bundled
dictionary (for example Turkish on a Turkish phone, French on a French phone) instead of
always starting in English. The keyboard bar has a new keyboard-layout button that opens a
large QWERTY / AZERTY / Turkish F picker, so the layout can be changed without leaving the
keyboard. The Settings picker remains, and "F" is now labelled "Turkish F". No new
permissions.

## 1.2.0

16 offline languages with a bundled top-25k dictionary each: English, Turkish, Spanish,
German, French, Italian, Portuguese, Dutch, Polish, Swedish, Danish, Norwegian, Finnish,
Czech, Romanian and Hungarian. QWERTY, AZERTY and Turkish F layouts can be chosen in
settings, and accented letters stay reachable by holding a base key. Glide typing draws a
word with a soft trail and inserts the best matching word; it is off in password fields.
Language and layout pickers, plus a swipe on/off switch, are in settings. Dictionaries are
bundled in the APK; the app still has no internet permission.

## 1.1.0

Offline typing intelligence. Word suggestions and autocorrect with bundled English and
Turkish dictionaries, learned personal words and next-word pairs, a personal dictionary,
and double-space period. Suggestions and menu buttons share one bar above the keys and
crossfade as you start and stop typing. Learning never happens in password fields.
No new permissions.

## 1.0.4

Faster key pop-up. Smooth slide between emoticon categories.

## 1.0.3

The key pop-up always shows the Turkish letter while a letter is held.

## 1.0.2

Faster key pop-up animation. Turkish letters (ç ğ ı ö ş ü) now show in the pop-up when held.

## 1.0.1

Fix for a black strip under the keyboard on Android 15.

## 1.0.0

By Rıdvan. First public version: keyboard, number row, emoji and ASCII panels, clipboard, backgrounds,
key shapes and styles, and settings screen.
