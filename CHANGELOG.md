# Changelog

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
