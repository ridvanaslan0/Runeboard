# Third-party notices

## Emoji list (`app/src/main/resources/emoji.txt`)

Derived from the English emoji data shipped with GTK 4, which is generated from
[Emojibase](https://github.com/milesj/emojibase) and Unicode data, with later additions
from the Unicode Emoji 17.0 and 18.0 lists. No emoji images or fonts are included.

### Emojibase (MIT License)

Copyright (c) Miles Johnson
Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

### Unicode data

```
UNICODE LICENSE V3

COPYRIGHT AND PERMISSION NOTICE

Copyright © 1991-2023 Unicode, Inc.

NOTICE TO USER: Carefully read the following legal agreement. BY DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING DATA FILES, AND/OR SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE TERMS AND CONDITIONS OF THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a copy of data files and any associated documentation (the "Data Files") or software and any associated documentation (the "Software") to deal in the Data Files or Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, and/or sell copies of the Data Files or Software, and to permit persons to whom the Data Files or Software are furnished to do so, provided that either (a) this copyright and permission notice appear with all copies of the Data Files or Software, or (b) this copyright and permission notice appear in associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF THIRD PARTY RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL INDIRECT OR CONSEQUENTIAL DAMAGES, OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE DATA FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall not be used in advertising or otherwise to promote the sale, use or other dealings in these Data Files or Software without prior written authorization of the copyright holder.
```

## Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`)

Apache License 2.0, see [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).

## Keyboard layout references (`core/LayoutBoards.kt`)

The key arrangements are functional keyboard layouts assembled from public layout
descriptions and the projects below. Only key positions and characters were used; no source
code, fonts or images from these projects are included in the APK, and the application code
remains under the MIT License.

- [Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard) by Julien Rimailho and
  contributors (GPL-3.0): used to cross-check Arabic, Armenian, Cyrillic, Greek, Hebrew,
  Georgian and several Indic and Southeast Asian arrangements.
- [Indic-Keyboard](https://github.com/indic-keyboard/Indic-Keyboard) (Apache-2.0): Devanagari
  InScript key placement and the Tamil99 base arrangement. License text in
  [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).
- [simple-keyboard-layouts](https://github.com/simple-keyboard/simple-keyboard-layouts) by
  Francisco Hodge and contributors (MIT License): Latin, Thai and Indic letter rows.
- [Unicode CLDR](https://cldr.unicode.org/) (Unicode License V3): locale punctuation, native
  digits and character inventories. License text above.
- [TneVi](https://github.com/tnelsond/tnevi) (CC0-1.0): Khmer phone layout derived from the
  Gboard Khmer board.

### simple-keyboard-layouts (MIT License)

Copyright (c) 2019 Francisco Hodge and project contributors.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software
and associated documentation files (the "Software"), to deal in the Software without
restriction, including without limitation the rights to use, copy, modify, merge, publish,
distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or
substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Word frequency lists (`app/src/main/assets/dict_*.txt`)

### FrequencyWords

Derived from [FrequencyWords](https://github.com/hermitdave/FrequencyWords) by Hermit Dave,
using the 2018 OpenSubtitles word lists (`*_50k.txt`, plus `ur_full.txt` for Urdu, whose 2018
list is not split at 50k). The corpus is
[OpenSubtitles 2018](https://opus.nlpl.eu/OpenSubtitles2018.php).

The FrequencyWords content is licensed under
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The 60 files bundled with
Runeboard from this source (af, ar, bg, bn, br, bs, ca, cs, da, de, el, en, eo, es,
et, eu, fa, fi, fr, gl, he, hi, hr, hu, hy, id, is, it, ja, ka, kk, ko, lt, lv, mk, ml, ms, nl,
no, pl, pt, pt-BR, ro, ru, si, sk, sl, sq, sr, sv, ta, te, th, tl, tr, uk, ur, vi, zh-CN and
zh-TW) are adapted material: only the 25,000 most frequent entries per language are kept (some
source lists are shorter, for example Kazakh, Armenian, Breton and Urdu), words are lowercased
and limited to letters, Arabic-script diacritics, tatweel and zero-width joiners are removed,
and a small list of vulgar words was removed.

### OPUS corpora

The other 23 word lists are adapted from monolingual corpora published by
[OPUS](https://opus.nlpl.eu/) (the open parallel corpus). The corpora used per language are:

- **am** Amharic: wikimedia, GNOME, bible-uedin, GoURMET
- **as** Assamese: wikimedia, GNOME, pmindia, Tatoeba
- **az** Azerbaijani: wikimedia, GNOME, OpenSubtitles
- **be** Belarusian: wikimedia, GNOME, OpenSubtitles
- **bo** Tibetan: wikimedia, NLLB, GNOME, QED, plus a 378-syllable CC0-1.0 Tibetan list
- **ckb** Sorani Kurdish: wikimedia, tico-19, Tatoeba
- **gu** Gujarati: wikimedia, GNOME, pmindia, QED
- **km** Khmer: adapted from the [Khmer LineBreaking Dictionary](https://github.com/silnrsi/khmerlbdict) compiled by SIL NRSI (MIT License; see below)
- **kn** Kannada: wikimedia, pmindia, GNOME, OpenSubtitles
- **ky** Kyrgyz: wikimedia, GNOME
- **lo** Lao: wikimedia, GNOME
- **mn** Mongolian: wikimedia, GNOME, QED
- **mr** Marathi: wikimedia, GNOME, pmindia, Tatoeba, TED2020
- **my** Burmese: wikimedia, GNOME, TED2020
- **ne** Nepali: wikimedia, GNOME, XLEnt, bible-uedin
- **or** Odia: wikimedia, GNOME, pmindia, CCMatrix
- **pa** Punjabi: wikimedia, pmindia, GNOME
- **ps** Pashto: wikimedia, GNOME, MultiParaCrawl
- **sd** Sindhi: wikimedia, OpenSubtitles, XLEnt, Tanzil
- **sw** Swahili: wikimedia, GNOME, OpenSubtitles
- **tg** Tajik: wikimedia, GNOME, KDE4, WikiMatrix
- **ug** Uyghur: wikimedia, GNOME, WikiMatrix, Tanzil, Tatoeba
- **uz** Uzbek: wikimedia, CCMatrix, GNOME, KDE4, Mozilla-I10n, tldr-pages, Tanzil

The OPUS corpora are made available under their own licenses; the principal source, Wikimedia,
is CC BY-SA 4.0. For the bundled files, words were lowercased, stripped of punctuation and
digits, kept only when their letters belong to the language's native script, and truncated to
25,000 entries. Languages written without spaces (Tibetan, Lao, Khmer, Burmese) use one- to
three-unit n-grams from the syllable or word-segmented corpora to recover words. Common English
and Russian function words that appear in mixed-language corpora were filtered out. These
adapted files are distributed under CC BY-SA 4.0 as well, except the Khmer list, which is
adapted from the MIT-licensed SIL word list below.

### Khmer LineBreaking Dictionary (MIT License)

Copyright (c) 2015 SIL NRSI. The Khmer frequency list is combined from the project's
`seafreq.txt`, `KHOV.txt`, `KHSV.txt`, `DFD.txt`, `HC.txt` and `TD.txt`, filtered to Khmer
letters and truncated to 25,000 entries. Permission is hereby granted, free of charge, to any
person obtaining a copy of this software and associated documentation files (the "Software"),
to deal in the Software without restriction, including without limitation the rights to use,
copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and
to permit persons to whom the Software is furnished to do so, subject to the following
conditions:

The above copyright notice and this permission notice shall be included in all copies or
substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

The combined notice for OpenSubtitles content: OpenSubtitles data is used under the terms
stated by OPUS and FrequencyWords; the adapted word lists are distributed under CC BY-SA 4.0.

All dictionary files are data files loaded from the APK; the application source code remains
under the MIT License. Changes to the source lists: filtering, normalization and truncation as
described above.

## Glide reading indexes (`glide_zh_cn.txt`, `glide_zh_tw.txt`, `glide_ja.txt`)

These files map words from the bundled Chinese and Japanese dictionaries to the readings a
glide path crosses: pinyin for hanzi (Chinese) and hiragana for kanji and kana (Japanese).
They are derived from the CC BY-SA 4.0 dictionary files above and distributed under the same
license.

- Chinese readings were generated with [pypinyin](https://github.com/mozillazg/python-pinyin)
  (MIT License), tone-less with `ü` written as `v`, and Traditional Chinese words were converted
  with [OpenCC](https://github.com/BYVoid/OpenCC) `t2s` (Apache License 2.0).
- Japanese readings were generated with [SudachiPy](https://github.com/WorksApplications/SudachiPy)
  and [SudachiDict](https://github.com/WorksApplications/SudachiDict) (Apache License 2.0), using
  the `reading_form()` of each token and folding katakana to hiragana.

## Emoji search keywords (`app/src/main/assets/emoji_search/`)

These per-language keyword tables let emoji, GIF and sticker search run offline in the
keyboard's selected language. They are derived from the Unicode CLDR annotation data
(`cldr-annotations-full`, published in the Unicode CLDR JSON repository), which is distributed
under the Unicode License V3 reproduced above. The generator is `tools/gen_emoji_search.py`.

There is one file for each of the 83 keyboard languages, with one line per emoji in
`emoji.txt` order. Keywords are fold-normalized: lowercased, transcribed to NFD, stripped of
combining marks and punctuation, and split into words. 79 CLDR annotation bundles are used (78
non-English locales plus English); locales are mapped as `zh_cn→zh`, `zh_tw→zh-Hant`,
`pt_br→pt`, `tl→fil` and otherwise by their CLDR locale name. Sorani Kurdish `ckb`, Esperanto
`eo` and Tibetan `bo` have no usable CLDR annotation bundle and use the English table.
Individual emoji without an annotation in a language also fall back to the English keywords.
These keyword tables are bundled in the APK and are never downloaded at runtime.

## GIF and sticker artwork (`app/src/main/assets/gifs/`, `app/src/main/assets/stickers/`)

The 18 animated GIFs and 24 stickers are original artwork generated locally by
`tools/gen_media.py` using Pillow; no downloaded art, fonts or third-party images are included.
The same script emits the item catalog in `core/MediaData.kt`. The panel icons and the
black/white/red launcher mark are original vector drawables authored for Runeboard. This
bundled set remains the offline fallback when GIPHY is not configured or unreachable.

## GIPHY API and attribution marks

The optional online GIF and sticker panels use the GIPHY API (`https://api.giphy.com`).
GIPHY and the GIPHY logo are trademarks of GIPHY, Inc. The panels display the official
"Powered by GIPHY" attribution marks from GIPHY's Attribution Marks kit, unmodified:
`app/src/main/res/drawable-nodpi/ic_powered_by_giphy_light.png` is
`Static Logos/Small/Light Backgrounds/PoweredBy_200px-White_HorizLogo.png` and
`ic_powered_by_giphy_dark.png` is
`Static Logos/Small/Dark Backgrounds/PoweredBy_200px-Black_HorizLogo.png`.
The marks are used solely to attribute GIPHY as required by GIPHY's API Terms of Service and
attribution guidelines; they are not covered by this project's MIT License. Runeboard is not
affiliated with or endorsed by GIPHY. Search results and media returned by the API belong to
their respective owners and are fetched at runtime only when the user opens the GIF/sticker
panel or searches; no GIPHY content, result list or API key is bundled in the APK. The app
calls the trending and search endpoints through an optional proxy (`proxy/`) that keeps the
API key on the server, and deliberately does not send GIPHY's optional analytics pingbacks.

## Build-time tools

The generation scripts under `tools/` run on Python 3. Pillow is used by `gen_media.py` to draw
the GIF and sticker art (HPND License); `gen_emoji_search.py` fetches Unicode CLDR annotations
at generation time only (Unicode License V3 above). JVM unit tests use `org.json:json`
(JSON License) to parse sample API responses on the host; it is a `testImplementation`
dependency and is not shipped in the APK (Android provides `org.json` at runtime). None of
these tools is shipped in the APK, and the app itself has no runtime dependency on them.

## Glide typing (`engine/Swipe.kt`)

The path decoder is an independent Kotlin implementation written for this project. It uses
no third-party gesture-recognition library or model, and the dictionaries above to rank
candidate words that the finger crossed.

## SymSpell (MIT License)

The spelling correction index in `engine/WordList.kt` follows the SymSpell algorithm by
Wolf Garbe (https://github.com/wolfgarbe/SymSpell). It is an independent Kotlin implementation
with a compact hash-based delete index; no SymSpell source code is included.

Copyright (c) 2018 Wolf Garbe

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
