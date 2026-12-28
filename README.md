# Runeboard

**Developed by Rıdvan**

Runeboard is a native Android keyboard (IME) written in Kotlin with a Rust typing engine,
with see-through keys over a
blurred background and a black, white and red rune-tile logo.
Android 8.0 or newer. No third-party runtime libraries; the internet permission is used only
for optional GIPHY GIF and sticker search.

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
  from the selected language's dictionary; RTL boards are read right to left. Glide decodes
  with a beam search over a word trie and a shape cost for the path; turn off "Shape engine
  (new)" in Settings > Typing to use the older decoder
- Glide strips vowel signs, viramas and diacritics that are not keys, folds Hangul jamo, kana
  voicing, Ethiopic vowel orders and shifted letters onto the key the finger can reach, and
  matches pinyin paths to hanzi and kana paths to kanji through bundled reading indexes
- Autocorrect stays selective for scripts where the simple spelling model would guess badly;
  glide typing is available everywhere
- Accented letters by holding a base key (ç, ñ, ä, é, ł, ă …)
- Hold the full stop for a card of more punctuation (`& % + " - : ' @ ; / ( ) # !` and the
  language's comma and full stop). The card follows the finger, the mark under it gets a
  filled dot, and the lift types it; a lift on the full stop types the full stop
- Copied text shows in the toolbar as one wide key: tap it to type it, the cross puts it away
- One bar above the keys: suggestions while you type, menu buttons when you pause, with a soft crossfade
- Personal dictionary, double-space period, key shapes (capsule, rounded, square), clear or glass
  style, light and dark themes, blurred built-in or personal background with four blur levels
- A black, white and red rune-tile identity: a grid-square logo and launcher icon, rounded
  tile keys, grouped settings cards with switches and pickers, and a red-highlighted first
  suggestion
- Emoji with categories, skin tones and a most-used tab, plus ASCII emoticons
- **GIFs and stickers, online and bundled**: built with a GIPHY proxy URL (or a local API
  key), the GIF and sticker panels show GIPHY trending and live search from both the GIF and sticker endpoints, with the
  official "Powered by GIPHY" mark wherever online results are shown. Requests are debounced,
  cached for a few minutes, rated `pg` and sent in the keyboard's selected language where GIPHY
  supports it, otherwise in English. Without a key, offline, or if GIPHY cannot be reached, the
  panels fall back to the bundled 18 animated GIFs and 24 stickers drawn for Runeboard with
  category tabs and local search; a failed request starts a short cooldown until the panel or
  search is reopened. Tapping a tile inserts the image with Android's `commitContent` API from
  a non-exported provider over either bundled assets or cached GIPHY files; when a field takes
  only text, the image URI is copied to the clipboard with a localized message instead
- **In-panel search** for emoji, GIFs, stickers and clipboard: the search row opens the full-size
  keyboard of the current language, which types into the search field. Enter shows the results
  in place of the keys, and tapping the search field returns to typing. Emoji keywords are
  bundled from Unicode CLDR annotations for 78 locales plus English, so search runs in the
  keyboard's selected language (case-, diacritic- and vowel-sign-insensitive; English keywords
  as fallback). Online GIF and sticker search queries GIPHY; the bundled fallback (and the
  offline-only build) searches tags plus localized emoji keywords, and clipboard search filters
  the in-memory history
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

Online GIPHY GIF/sticker panels use a small proxy (`proxy/README.md`) so the GIPHY API key
stays off the public APK. Deploy the Cloudflare Worker once with the key as its secret, then
provide the Worker URL as `GIPHY_PROXY_URL` in `local.properties` (gitignored), as an
environment variable, or with `-PGIPHY_PROXY_URL=...`. When a proxy URL is set the app
sends no key and the key is not compiled into the APK. For local development without a
proxy, `GIPHY_API_KEY` still works, but a build with a proxy URL ignores it. Never commit
the key. Without either the app builds with the bundled GIF/sticker panels only and makes
no network requests.

## Publishing a release

On GitHub: **Releases > Draft a new release**, create a tag such as `v1.0.0` and publish.
The *Build APK* workflow then builds the APK and attaches it. Wait for it to finish.

Without a signing key the APK is a debug build, and each build is signed differently, so users
must uninstall before updating. To keep one signature, create a keystore and add these repository
secrets (Settings > Secrets and variables > Actions): `KEYSTORE_BASE64` (the keystore file,
base64 encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Add `GIPHY_PROXY_URL` there
too for online GIF/sticker builds (do not add the GIPHY key; it belongs in the Worker
secret). Never commit the keystore or the API key.

## Themes and customization

On the first launch after install, the welcome wizard shows six animated pages in the
system language (welcome and theme, typing, key look, colours and transparency, font and
sound, ready). "Customize theme" on the ready page opens the theme creator: a live
keyboard preview on top and six icon tabs below it: Background (theme, background
photo or colours, blur, theme import), Keys (shape, style, height, transparency and the
key, function key, text and accent colours), Font (family, imported font, weight,
italic), Sound (off, system click or sound file, vibration), Effects (top corners,
toolbar customization, bottom gap, number row, offline speech, microphone permission)
and Typing (autocorrect, auto-capitalization, suggestions, glide typing, double-space
period). Every change applies at once and refreshes the preview. The close and check
buttons both finish the wizard and open settings.

In the clipboard panel every entry has a pin button. Pinned entries sit on top, survive
"Clear" and are not pushed out by new clips; tap the pin again to unpin. Clipboard
history stays in memory only, so pins last until the keyboard service restarts.

The appearance card in settings covers colours (key, function key, key text, accent and
background, each with a hex code and quick swatches), key transparency, shape, top
corners (oval or square, for the toolbar bar and the top of the keyboard), glass or
clear style, key height, font family (system, serif, monospace, casual, cursive, or a
font file imported from the phone as TTF or OTF, up to 8 MB), weight, italic, background
and the key sound (off, system click or an imported audio file up to 1 MB). An imported
font is copied into the app's files folder and shows up in the font list as "Imported
font"; it stays on the device only and is not part of a theme file.

The whole look can be exported to a theme file and imported again, so themes can be shared:

```json
{
  "runeboardTheme": 1,
  "name": "Midnight",
  "colors": { "keyTop": "#232327", "accent": "#14B8A6" },
  "keyAlpha": 220,
  "shape": "rounded",
  "clearKeys": true,
  "bold": true,
  "italic": false,
  "font": "sans-serif",
  "sound": "system"
}
```

`colors` holds only the tokens changed from the built-in light or dark palette:
`backgroundTop`, `backgroundBottom`, `keyTop`, `keyBottom`, `specialTop`, `specialBottom`,
`pressed`, `border`, `highlight`, `text`, `accent`, `onAccent`, `surface`, `surfaceMuted`,
`muted`, `shadow`, `success`, `warning` and `danger`. `shape` is `capsule`, `rounded` or
`square`; `font` is `sans-serif`, `serif`, `monospace`, `casual` or `cursive`; `sound` is
`off`, `system` or `custom`; `corners` is `oval` or `square`; `keyAlpha` runs from 0 (invisible keys) to 255 (designed
opacity). A sound file itself is not inside the theme file; importing a theme that asks
for `custom` without a saved sound falls back to the system click. Theme files without
`runeboardTheme` or with a newer version number are rejected.

## Voice typing, handwriting and editing

The toolbar has three more buttons besides the panels. **Voice typing** (microphone) uses
Android's speech recogniser; grant the microphone permission once from settings ("Allow
microphone for voice typing"). The heard words appear in a glass bar above the space bar
and the final text is typed into the editor. "Offline speech recognition" passes the
prefer-offline hint, so the phone uses its downloaded offline language pack if it has
one. **Handwriting** opens a drawing pad; printed letters and digits are recognised on
the device by comparing the strokes with glyphs rendered from the phone's own font and
typed after a short pause. **Advanced text editing** opens a panel with cursor keys,
delete word, select all, copy, cut, paste, share, undo and redo; undo/redo cover edits
made by the keyboard in the current field and clear when the field changes.

## Own stickers and key sounds

"My sticker packs" in settings creates named sticker packs: add pictures from the
gallery (re-saved as PNG, at most 512 px, up to 120 per pack, 20 packs), remove whole
packs, and tap a pack in the keyboard's sticker panel to send its stickers. Packs are
kept in the app's private files folder and appear as extra tabs next to the built-in
sticker categories or the GIPHY trending tab; a "+" tab opens settings to create one.

The app ships ten short key sounds (Pop, Tock, Blip, Tick, Drop, Soft tap, Chime,
Typewriter, Wood, Bubble) in `res/raw`; they are picked under Key sound or on the Sound
tab of the theme creator, next to the system click and your own audio file.

## Privacy

Typing stays on the device. Voice typing sends microphone audio only to the phone's
configured speech recognition service, and only while the microphone button is on;
handwriting recognition runs fully inside the app. The app holds the RECORD_AUDIO
permission only for voice typing. The internet permission is used only when online GIPHY panels
are configured (a `GIPHY_PROXY_URL` build or, for local development, a built-in key) and
you open the GIF or sticker panel or search in it: the search term, the selected GIPHY
language code, page size and a `pg` rating go over HTTPS to the Runeboard proxy, which adds
the GIPHY key on the server and forwards the request to `api.giphy.com`. The app never
sends the GIPHY key. The chosen images are downloaded from GIPHY's media hosts. When a
search is empty the trending list is requested. No typed text in other panels or fields,
clipboard history, learned words or dictionaries are sent, and without a proxy URL or key
no connection is opened. GIPHY's optional analytics pingbacks are not sent.

The Translate panel sends only the text in its own box, plus the chosen language pair,
over HTTPS to the free MyMemory API (`api.mymemory.translated.net`). MyMemory needs no
account or key and limits anonymous use to about 5000 characters a day. It is the only
network request the keyboard makes on its own, with no GIPHY configuration. Its requests
use no typed text from the editor and nothing is stored on the device except the last
language pair.

On the device the app stores appearance settings, emoji usage counts, skin-tone choices and,
if you pick one, a small copy of your background photo. Clipboard history stays in memory and
is hidden on the lock screen. Learned words and next-word pairs stay on the device; nothing is
learned or corrected in password, email or web-address fields, and the settings screen can
delete all learned data. Dictionaries, bundled GIFs, stickers and emoji keyword tables are in
the APK. Downloaded GIPHY previews and send files are cached in the app's private cache
directory (bounded by size and cleared by Android when storage is needed) and are readable by
other apps only through the internal, non-exported provider with a per-insertion URI grant.
Media URIs are never exported; clipboard history stays in memory.

## Known limits

- Chinese ships the Gboard-style pinyin QWERTY board and types pinyin letters; glide typing
  matches pinyin paths to hanzi, but typing pinyin does not convert to hanzi candidates yet
- Japanese ships direct kana with sound marks; glide typing matches kana readings to kanji,
  but kana-to-kanji conversion is not bundled yet
- Amharic ships the base syllabary and common vowel forms; automatic vowel-order composition is
  not implemented yet
- Khmer, Burmese and Tibetan include their main letters but not every subscript or rare vowel on
  the first layer
- Glide typing uses a compact path decoder with beam search, not a neural model; very fast or
  unusual paths can miss
- No automatic language switching yet; pick the language in settings
- No autocorrect suggestions from a bundled N-gram corpus; next-word pairs come from your own typing
- Glass is simulated; the app behind the keyboard is not blurred
- Emoji your phone's font cannot draw are hidden
- Online GIF/sticker results come from GIPHY and need a build with `GIPHY_PROXY_URL` (or a
  local `GIPHY_API_KEY`) and an internet connection. The panels show up to 24 trending or search results (no pagination),
  rated `pg`, and GIPHY's key limits apply. When a request fails the bundled set is shown and
  the app waits until the panel or search is reopened before retrying; without a key only the
  small bundled set drawn locally is available
- Emoji search keywords cover the 78 CLDR locales plus English; Sorani, Esperanto and Tibetan
  fall back to English keywords

## License

[MIT](LICENSE) © 2026 Rıdvan. See [third-party notices](THIRD_PARTY_NOTICES.md).
GIPHY and the GIPHY attribution marks belong to GIPHY; Runeboard is not affiliated with or
endorsed by GIPHY. This project is not affiliated with Apple or Google.

## Türkçe

**Geliştirici: Rıdvan**

Kotlin ve Rust motoruyla yazılmış, saydam tuşlu bir Android klavyesi (Android 8.0+). Siyah, beyaz ve kırmızı
rune-döşe logosuyla Runeboard. Üçüncü taraf çalışma zamanı kütüphanesi yoktur; internet izni
yalnızca isteğe bağlı GIPHY GIF ve çıkartma araması için kullanılır.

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
- Noktaya basılı tutunca daha çok işaret kartı açılır (`& % + " - : ' @ ; / ( ) # !` ve dilin
  virgülü ile noktası). Kart parmağı izler, altındaki işaret dolgulu daire alır ve parmağı
  kaldırınca o işaret yazılır; noktanın üstünde kaldırınca nokta yazılır
- Panoya kopyalanan metin araç çubuğunda tek geniş tuş olarak görünür: dokununca yazılır,
  çarpı onu kapatır
- Tek panel: yazarken öneriler, durunca menü; yumuşak geçiş
- Kişisel sözlük, çift boşlukta nokta, tuş biçimleri (kapsül, yuvarlak, kare), şeffaf veya cam
  görünüm, açık/koyu tema, dört bulanıklık düzeyiyle arka plan
- Siyah, beyaz ve kırmızı rune-döşe kimliği: ızgara döşeli logo ve başlatıcı simgesi,
  yuvarlatılmış kare tuşlar, gruplu ayar kartları ve kırmızı vurgulu ilk öneri
- Kategorili emoji, ten tonları ve en çok kullanılanlar, ayrıca ASCII ifadeler
- **GIF ve çıkartmalar, çevrimiçi ve paketli**: GIPHY proxy'siyle etkinleştirildiğinde GIF ve
  çıkartma panelleri GIPHY'nin GIF ve çıkartma uçlarından popüler sonuçları ve canlı aramayı
  gösterir; çevrimiçi sonuçların göründüğü her yerde resmi "Powered by GIPHY" işareti bulunur.
  İstekler geciktirilerek gönderilir, birkaç dakika önbellekte tutulur, `pg` derecelendirmesiyle
  sınırlanır ve GIPHY'nin desteklediği dillerde klavyenin seçili dilinde, diğerlerinde İngilizce
  yapılır. Anahtar yoksa, çevrimdışıyken veya GIPHY'ye ulaşılamazsa paneller Runeboard için
  çizilmiş 18 hareketli GIF ve 24 çıkartmaya, kategori sekmelerine ve yerel aramaya döner;
  başarısız istek panel veya arama yeniden açılana kadar kısa bir bekleme başlatır. Bir döşemeye
  dokununca görsel, APK varlıklarını ya da önbellekteki GIPHY dosyalarını sunan dışa kapalı
  sağlayıcıdan Android'in `commitContent` API'siyle eklenir; alan yalnızca metin kabul ediyorsa
  görsel bağlantısı panoya kopyalanır ve yerelleştirilmiş bir mesaj gösterilir
- **Panel içi arama**: emoji, GIF, çıkartma ve pano panellerindeki arama satırı, etkin düzenden
  türetilen kompakt bir klavye açar ve sonuçlar yazdıkça güncellenir. Emoji anahtar sözcükleri
  78 yerel ayar ve İngilizce için Unicode CLDR açıklamalarından pakete gömülüdür; arama
  klavyenin seçili dilinde yapılır (büyük/küçük harf, aksan ve ünlü işaretlerine duyarsız; yedek
  olarak İngilizce sözcükler). Çevrimiçi GIF ve çıkartma araması GIPHY'ye sorgu gönderir; paketli
  yedek (ve anahtarsız derleme) kendi etiketleriyle yerelleştirilmiş emoji anahtar sözcüklerini,
  pano araması ise bellekteki geçmişi süzer
- Panoya kopyalananlar yalnızca bellekte tutulur ve kendi panelinden aranabilir
- Tuş balonu, ses, titreşim, kalın veya normal sistem yazı tipi
- İsteğe bağlı sayı satırı, otomatik büyük harf, ayarlanabilir yükseklik ve alt boşluk

**Bilinen sınırlar:** Çince pinyin QWERTY düzenini ve pinyin harflerini yazar; glide pinyin
yollarını hanzi ile eşler, ancak yazılan pinyin henüz hanzi adaylarına dönüştürülmez. Japonca
doğrudan kana yazar; glide kana okumalarını kanji ile eşler, ancak kana-kanji dönüşümü henüz
yoktur. Amharca temel hece tablosunu ve yaygın ünlü biçimlerini içerir; otomatik ünlü sırası
birleştirmesi henüz yoktur. Khmer, Birmanca ve Tibetçe ana harfleri içerir, her alt simge veya
nadir ünlü ilk katmanda değildir. Kaydırma, sinir ağı değil kiriş araması yapan kompakt bir yol çözücü kullanır (Ayarlar > Yazma
> "Şekil motoru (yeni)" kapatılırsa eski çözücü kullanılır).
Otomatik dil geçişi yoktur; dil ayarlardan seçilir. Cam görünümü simülasyondur; arkadaki
uygulama bulanıklaştırılmaz. Çevrimiçi GIF/çıkartma sonuçları GIPHY'den gelir ve
`GIPHY_PROXY_URL` (veya yerel geliştirme için `GIPHY_API_KEY`) ile derlenmiş bir uygulama ve
internet bağlantısı gerektirir. Paneller `pg` derecelendirmesiyle
en fazla 24 popüler veya arama sonucu gösterir (sayfalama yoktur) ve GIPHY anahtar sınırları
geçerlidir. İstek başarısız olursa paketli koleksiyon gösterilir ve yeniden denemeden önce
panel veya aramanın yeniden açılması beklenir; anahtar yoksa yalnızca küçük, yerel çizilmiş
koleksiyon kullanılabilir. Emoji arama anahtar sözcükleri 78 CLDR yerel ayarını ve İngilizceyi
kapsar; Soranice, Esperanto ve Tibetçe İngilizce anahtar sözcüklere düşer.

**Gizlilik ve derleme:** Yazma verileri cihazda kalır. İnternet izni yalnızca çevrimiçi GIPHY
panelleri etkinse ve GIF/çıkartma paneli veya araması açılınca kullanılır: arama terimi, seçili
GIPHY dil kodu, sayfa boyutu ve `pg` derecelendirmesiyle HTTPS üzerinden Runeboard proxy'sine
istek gidir; proxy GIPHY anahtarını sunucuda ekleyip isteği `api.giphy.com`'a iletir ve seçilen
görseller GIPHY medya sunucularından indirilir. Uygulama GIPHY anahtarını hiç göndermez. Diğer
panellerde yazılanlar, pano geçmişi, öğrenilen kelimeler veya sözlükler gönderilmez; proxy
adresi veya anahtar yoksa hiç bağlantı açılmaz. GIPHY'nin isteğe bağlı analiz pingback'leri
gönderilmez. Herkese açık APK için anahtarı `proxy/` klasöründeki Cloudflare Worker'ın
`GIPHY_API_KEY` gizli değişkenine koyun (adımlar `proxy/README.md` içinde) ve Worker adresini
`local.properties` (`GIPHY_PROXY_URL=...`, git tarafından yok sayılır), ortam değişkeni veya
`-PGIPHY_PROXY_URL=...` ile derlemeye verin. Anahtarı depoya asla eklemeyin. İndirilen GIPHY
önizleme ve gönderim dosyaları uygulamanın özel önbellek dizininde sınırlı boyutta tutulur.

**Kurulum:** **Releases** sayfasından APK'yı indirip telefona kur. Uygulamayı aç,
**Enable in Android settings** ile klavyeyi etkinleştir, ardından **Choose as current keyboard** ile seç.
