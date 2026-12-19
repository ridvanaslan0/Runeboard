# Runeboard

**Developed by Rıdvan**

Runeboard is a native Android keyboard (IME) written in Kotlin, with see-through keys over a
blurred background and a black, white and red rune-tile logo.
Android 8.0 or newer. No internet permission and no third-party runtime libraries.

[English](#features) · [Türkçe](#türkçe)

## Features

- **83 languages and 58 native boards**: Latin, Cyrillic, Greek, Armenian, Georgian, Hebrew,
  Arabic-script, Devanagari, Bengali, Gurmukhi, Gujarati, Tamil, Telugu, Kannada, Malayalam,
  Odia, Sinhala, Thai, Lao, Khmer, Burmese, Tibetan, Ethiopic, Hangul, kana and pinyin
- QWERTY, AZERTY, QWERTZ, Colemak, Dvorak, Turkish Q, Turkish F and the national boards for
  Arabic, Persian, Urdu, Pashto, Sindhi, Sorani, Uyghur, Russian, Ukrainian, Bulgarian,
  Belarusian, Macedonian, Serbian, Mongolian, Kazakh, Kyrgyz, Tajik, Greek, Hebrew, Armenian,
  Georgian, Hindi, Bengali, Assamese, Gujarati, Tamil, Telugu, Kannada, Malayalam, Odia,
  Punjabi, Sinhala, Thai, Lao, Khmer, Burmese, Tibetan, Amharic, Korean, Japanese and Chinese
- Shift layers for scripts that put extra letters or signs on a second layer, multi-character
  keys (Arabic lam-alef, Tamil ligatures), native digits and full stops, and rows that grow to
  five lines without changing the keyboard height
- Hangul is composed from Dubeolsik jamo, including vowel and final-consonant clusters, and
  Japanese ゛/゜ combine with the preceding kana
- **83 offline dictionaries, one for every language**: FrequencyWords 2018 top-25k lists for
  the original 60 languages, plus OPUS Wikimedia and other openly licensed corpora for Amharic,
  Assamese, Azerbaijani, Belarusian, Tibetan, Sorani, Gujarati, Khmer, Kannada, Kyrgyz, Lao,
  Mongolian, Marathi, Burmese, Nepali, Odia, Punjabi, Pashto, Sindhi, Swahili, Tajik, Uyghur
  and Uzbek
- Pick the language in a searchable list; each language remembers its own layout and opens on
  its native board. On first start the language follows the phone's system language
- Offline word suggestions, autocorrect, personal dictionary, local word learning and
  next-word prediction. Glide (swipe) typing works in every language and ranks candidates only
  from the selected language's dictionary; RTL boards are read right to left
- Glide strips vowel signs, viramas and diacritics that are not keys, folds Hangul jamo, kana
  voicing, Ethiopic vowel orders and shifted letters onto the key the finger can reach, and
  matches pinyin paths to hanzi and kana paths to kanji through bundled reading indexes
- Autocorrect stays selective for scripts where the simple spelling model would guess badly;
  glide typing is available everywhere
- Accented letters by holding a base key (ç, ñ, ä, é, ł, ă …)
- One bar above the keys: suggestions while you type, menu buttons when you pause, with a soft crossfade
- Personal dictionary, double-space period, key shapes (capsule, rounded, square), clear or glass
  style, light and dark themes, blurred built-in or personal background with four blur levels
- A black, white and red rune-tile identity: a grid-square logo and launcher icon, rounded
  tile keys, grouped settings cards with switches and pickers, and a red-highlighted first
  suggestion
- Emoji with categories, skin tones and a most-used tab, plus ASCII emoticons
- **GIFs and stickers**: 18 animated GIFs and 24 stickers drawn for Runeboard, with category tabs
  and the same black, white and red look. Tapping inserts the image with Android's
  `commitContent` API from a non-exported provider over bundled assets; when a field takes only
  text, the image URI is copied to the clipboard with a localized message instead
- **In-panel search** for emoji, GIFs, stickers and clipboard: the search row opens a compact
  keyboard built from the current board, and results update as you type. Emoji keywords are
  bundled from Unicode CLDR annotations for 78 locales plus English, so search runs in the
  keyboard's selected language (case-, diacritic- and vowel-sign-insensitive; English keywords
  as fallback); GIF and
  sticker search uses tags plus the localized emoji keywords, and clipboard search filters the
  in-memory history
- Clipboard history, held in memory only, searchable from its own panel
- Key pop-ups, sound, vibration, bold or regular system font
- Optional number row, auto-capitalization, and adjustable height and bottom gap off

## Install

1. Download the APK from the **Releases** page.
2. Open it on your phone and allow installs from that source.
3. Open the app, tap **Enable in Android settings** and turn the keyboard on.
4. Tap **Choose as current keyboard**.

## Build

With Android SDK 35 and JDK 21: `./gradlew testDebugUnitTest assembleDebug`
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
photo. Clipboard history stays in memory and is hidden on the lock screen. Learned words and
next-word pairs stay on the device; nothing is learned or corrected in password, email or web-address
fields, and the settings screen can delete all learned data. Every dictionary, GIF, sticker and
emoji keyword table is bundled in the APK; nothing is downloaded at runtime. Media URIs are
served only by an internal, non-exported provider and granted per insertion; clipboard history
stays in memory.

## Known limits

- Chinese ships the Gboard-style pinyin QWERTY board and types pinyin letters; glide typing
  matches pinyin paths to hanzi, but typing pinyin does not convert to hanzi candidates yet
- Japanese ships direct kana with sound marks; glide typing matches kana readings to kanji,
  but kana-to-kanji conversion is not bundled yet
- Amharic ships the base syllabary and common vowel forms; automatic vowel-order composition is
  not implemented yet
- Khmer, Burmese and Tibetan include their main letters but not every subscript or rare vowel on
  the first layer
- Glide typing uses a compact path decoder, not a neural model; very fast or unusual paths can miss
- No automatic language switching yet; pick the language in settings
- No autocorrect suggestions from a bundled N-gram corpus; next-word pairs come from your own typing
- Glass is simulated; the app behind the keyboard is not blurred
- Emoji your phone's font cannot draw are hidden
- GIFs and stickers are a small curated set drawn locally, not a search engine; there is no
  online GIF catalog
- Emoji search keywords cover the 78 CLDR locales plus English; Sorani, Esperanto and Tibetan
  fall back to English keywords

## License

[MIT](LICENSE) © 2026 Rıdvan. See [third-party notices](THIRD_PARTY_NOTICES.md).
This project is not affiliated with Apple or Google.

## Türkçe

**Geliştirici: Rıdvan**

Kotlin ile yazılmış, saydam tuşlu bir Android klavyesi (Android 8.0+). Siyah, beyaz ve kırmızı
rune-döşe logosuyla Runeboard. İnternet izni yoktur.

- **83 dil, 58 yerel klavye düzeni**: Latin, Kiril, Yunan, Ermeni, Gürcü, İbrani, Arap,
  Devanagari, Bengal, Gurmuki, Gucerat, Tamil, Telugu, Kannada, Malayalam, Oriya, Sinhala,
  Tayca, Lao, Khmer, Birmanca, Tibetçe, Etiyopya, Hangıl, kana ve pinyin
- QWERTY, AZERTY, QWERTZ, Colemak, Dvorak, Türkçe Q, Türkçe F ve Arapça, Farsça, Urduca,
  Peştuca, Sindhi, Sorani, Uygurca, Rusça, Ukraynaca, Bulgarca, Belarusça, Makedonca, Sırpça,
  Moğolca, Kazakça, Kırgızca, Tacikçe, Yunanca, İbranice, Ermenice, Gürcüce, Hintçe, Bengalce,
  Assamca, Guceratça, Tamilce, Teluguca, Kannada, Malayalamca, Oriyaca, Pencapça, Sinhala,
  Tayca, Lao, Khmerce, Birmanca, Tibetçe, Amharca, Korece, Japonca ve Çince için ulusal düzenler
- Ek harfleri ikinci katmana koyan yazılar için Shift katmanı, çok karakterli tuşlar (Arapça
  lam-elif, Tamil bitişik harfleri), yerel rakamlar ve noktalar, klavye yüksekliğini bozmadan
  beş satıra çıkan düzenler
- Korece Dubeolsik jamo'dan hece olarak birleştirilir; Japonca ゛/゜ işaretleri önceki kana ile
  birleşir
- **83 çevrimdışı sözlük, her dil için bir tane**: eski 60 dil için FrequencyWords 2018
  ilk 25 bin listeleri; Amharca, Assamca, Azerice, Belarusça, Tibetçe, Soranice, Guceratça,
  Khmerce, Kannada, Kırgızca, Lao, Moğolca, Marathice, Birmanca, Nepalce, Oriyaca, Pencapça,
  Peştuca, Sindhi, Svahili, Tacikçe, Uygurca ve Özbekçe için OPUS Wikimedia ve diğer açık
  lisanslı derlemler
- Dil, aranabilir listeden seçilir; her dil kendi düzenini hatırlar ve yerel düzeniyle açılır.
  İlk açılışta dil telefonun sistem diliyle eşleşir
- Çevrimdışı kelime önerileri, otomatik düzeltme, kişisel sözlük, cihazda öğrenme ve sonraki
  kelime tahmini. Glide her dilde çalışır ve yalnızca seçili dilin sözlüğünden aday üretir;
  sağdan sola yazılan düzenler ters yönde okunur
- Glide, tuş olmayan ünlü işaretlerini, virama ve harekeleri atar; Hangıl jamo'larını, kana
  ses işaretlerini, Etiyopya ünlü sıralarını ve Shift katmanındaki harfleri parmağın
  ulaşabildiği temel tuşa indirir; pinyin yollarını hanzi'ye, kana yollarını kanji'ye
  paketlenmiş okuma dizinleriyle eşler
- Otomatik düzeltme, basit yazım modelinin kötü tahmin edeceği yazılarda seçili kalır; glide
  her yerde kullanılabilir
- Harfleri basılı tutarak aksanlı biçimler (ç, ñ, ä, é, ł, ă …)
- Tek panel: yazarken öneriler, durunca menü; yumuşak geçiş
- Kişisel sözlük, çift boşlukta nokta, tuş biçimleri (kapsül, yuvarlak, kare), şeffaf veya cam
  görünüm, açık/koyu tema, dört bulanıklık düzeyiyle arka plan
- Siyah, beyaz ve kırmızı rune-döşe kimliği: ızgara döşeli logo ve başlatıcı simgesi,
  yuvarlatılmış kare tuşlar, gruplu ayar kartları ve kırmızı vurgulu ilk öneri
- Kategorili emoji, ten tonları ve en çok kullanılanlar, ayrıca ASCII ifadeler
- **GIF ve çıkartmalar**: Runeboard için çizilmiş 18 hareketli GIF ve 24 çıkartma, kategori
  sekmeleriyle aynı siyah-beyaz-kırmızı görünümde. Dokununca görsel, APK'ya gömülü varlıkları
  sunan dışa kapalı bir sağlayıcıdan Android'in `commitContent` API'siyle eklenir; alan yalnızca
  metin kabul ediyorsa görsel bağlantısı panoya kopyalanır ve yerelleştirilmiş bir mesaj gösterilir
- **Panel içi arama**: emoji, GIF, çıkartma ve pano panellerindeki arama satırı, etkin düzenden
  türetilen kompakt bir klavye açar ve sonuçlar yazdıkça süzülür. Emoji anahtar sözcükleri 78
  yerel ayar ve İngilizce için Unicode CLDR açıklamalarından pakete gömülüdür; arama klavyenin
  seçili dilinde yapılır (büyük/küçük harf, aksan ve ünlü işaretlerine duyarsız; yedek olarak
  sözcükler). GIF ve çıkartma araması kendi etiketleriyle yerelleştirilmiş emoji anahtar
  sözcüklerini, pano araması ise bellekteki geçmişi süzer
- Panoya kopyalananlar yalnızca bellekte tutulur ve kendi panelinden aranabilir
- Tuş balonu, ses, titreşim, kalın veya normal sistem yazı tipi
- İsteğe bağlı sayı satırı, otomatik büyük harf, ayarlanabilir yükseklik ve alt boşluk

**Bilinen sınırlar:** Çince pinyin QWERTY düzenini ve pinyin harflerini yazar; glide pinyin
yollarını hanzi ile eşler, ancak yazılan pinyin henüz hanzi adaylarına dönüştürülmez. Japonca
doğrudan kana yazar; glide kana okumalarını kanji ile eşler, ancak kana-kanji dönüşümü henüz
yoktur. Amharca temel hece tablosunu ve yaygın ünlü biçimlerini içerir; otomatik ünlü sırası
birleştirmesi henüz yoktur. Khmer, Birmanca ve Tibetçe ana harfleri içerir, her alt simge veya
nadir ünlü ilk katmanda değildir. Kaydırma, sinir ağı değil kompakt bir yol çözücü kullanır.
Otomatik dil geçişi yoktur; dil ayarlardan seçilir. Cam görünümü simülasyondur; arkadaki
uygulama bulanıklaştırılmaz. GIF ve çıkartmalar çevrimdışı, küçük ve özenle çizilmiş bir
koleksiyondur; çevrimiçi GIF kataloğu yoktur. Emoji arama anahtar sözcükleri 78 CLDR yerel ayarını ve
İngilizceyi kapsar; Soranice, Esperanto ve Tibetçe İngilizce anahtar sözcüklere düşer.

**Kurulum:** **Releases** sayfasından APK'yı indirip telefona kur. Uygulamayı aç,
**Enable in Android settings** ile klavyeyi etkinleştir, ardından **Choose as current keyboard** ile seç.
