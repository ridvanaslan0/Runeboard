//! Reduces a spelling to the keys a glide can actually cross.
//!
//! Combining vowel signs and viramas, Arabic diacritics, Tibetan tsheg, apostrophes and
//! punctuation go away. Hangul syllables decompose into jamo, kana voicing and small forms
//! fold, and Ethiopic syllables reduce to their base consonant. The display spelling never
//! changes.

use crate::fold::{fold, lower};
use unicode_general_category::{get_general_category, GeneralCategory};

#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Script {
    #[default]
    Latin,
    Hangul,
    Kana,
    Ethiopic,
}

const HANGUL_L: [char; 19] = [
    'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ',
    'ㅍ', 'ㅎ',
];

const HANGUL_V: [&str; 21] = [
    "ㅏ", "ㅐ", "ㅑ", "ㅒ", "ㅓ", "ㅔ", "ㅕ", "ㅖ", "ㅗ", "ㅘ", "ㅙ", "ㅚ", "ㅛ", "ㅜ", "ㅝ", "ㅞ",
    "ㅟ", "ㅠ", "ㅡ", "ㅢ", "ㅣ",
];

const HANGUL_T: [&str; 28] = [
    "", "ㄱ", "ㄲ", "ㄳ", "ㄴ", "ㄵ", "ㄶ", "ㄷ", "ㄹ", "ㄺ", "ㄻ", "ㄼ", "ㄽ", "ㄾ", "ㄿ", "ㅀ",
    "ㅁ", "ㅂ", "ㅄ", "ㅅ", "ㅆ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ",
];

fn is_mark(c: char) -> bool {
    matches!(
        get_general_category(c),
        GeneralCategory::NonspacingMark
            | GeneralCategory::SpacingMark
            | GeneralCategory::EnclosingMark
    )
}

pub fn normalize(text: &str, script: Script) -> String {
    let mut out = String::with_capacity(text.len() + 4);
    for raw in text.chars() {
        match raw {
            '\u{200c}' | '\u{200d}' | '\u{0640}' | '\u{00ad}' | '\u{feff}' => continue,
            '\'' | '\u{2018}' | '\u{2019}' | '\u{02bb}' | '\u{02bc}' | '\u{055a}' => continue,
            _ => {}
        }
        if is_mark(raw) {
            continue;
        }
        match script {
            Script::Hangul => {
                if append_hangul(&mut out, raw) {
                    continue;
                }
            }
            Script::Kana => match kana(raw) {
                None => continue,
                Some(k) if k != raw => {
                    out.push(fold(lower(k)));
                    continue;
                }
                Some(_) => {}
            },
            Script::Ethiopic => {
                let base = ethiopic_base(raw);
                if base != raw {
                    out.push(fold(lower(base)));
                    continue;
                }
            }
            Script::Latin => {}
        }
        if !raw.is_alphabetic() {
            continue;
        }
        out.push(fold(lower(raw)));
    }
    out
}

/// Appends Hangul syllables and jamo as the basic jamo a Dubeolsik glide crosses.
fn append_hangul(out: &mut String, c: char) -> bool {
    let code = c as u32;
    if (0xAC00..=0xD7A3).contains(&code) {
        let index = (code - 0xAC00) as usize;
        append_jamo(out, HANGUL_L[index / 588]);
        for v in HANGUL_V[(index % 588) / 28].chars() {
            append_jamo(out, v);
        }
        for t in HANGUL_T[index % 28].chars() {
            append_jamo(out, t);
        }
        return true;
    }
    if (0x3131..=0x318E).contains(&code) {
        append_jamo(out, c);
        return true;
    }
    let compat = match code {
        0x1100..=0x1112 => Some(HANGUL_L[(code - 0x1100) as usize]),
        0x1161..=0x1175 => HANGUL_V[(code - 0x1161) as usize].chars().next(),
        0x11A8..=0x11C2 => HANGUL_T[(code - 0x11A7) as usize].chars().next(),
        _ => None,
    };
    match compat {
        Some(ch) => {
            append_jamo(out, ch);
            true
        }
        None => false,
    }
}

fn append_jamo(out: &mut String, c: char) {
    match c {
        // Doubled consonants are on the shift layer; the swipe crosses their base key.
        'ㄲ' => out.push('ㄱ'),
        'ㄸ' => out.push('ㄷ'),
        'ㅃ' => out.push('ㅂ'),
        'ㅆ' => out.push('ㅅ'),
        'ㅉ' => out.push('ㅈ'),
        // Compound vowels and finals decompose into the jamo that are on the board.
        'ㅘ' => out.push_str("ㅗㅏ"),
        'ㅙ' => out.push_str("ㅗㅐ"),
        'ㅚ' => out.push_str("ㅗㅣ"),
        'ㅝ' => out.push_str("ㅜㅓ"),
        'ㅞ' => out.push_str("ㅜㅔ"),
        'ㅟ' => out.push_str("ㅜㅣ"),
        'ㅢ' => out.push_str("ㅡㅣ"),
        'ㄳ' => out.push_str("ㄱㅅ"),
        'ㄵ' => out.push_str("ㄴㅈ"),
        'ㄶ' => out.push_str("ㄴㅎ"),
        'ㄺ' => out.push_str("ㄹㄱ"),
        'ㄻ' => out.push_str("ㄹㅁ"),
        'ㄼ' => out.push_str("ㄹㅂ"),
        'ㄽ' => out.push_str("ㄹㅅ"),
        'ㄾ' => out.push_str("ㄹㅌ"),
        'ㄿ' => out.push_str("ㄹㅍ"),
        'ㅀ' => out.push_str("ㄹㅎ"),
        'ㅄ' => out.push_str("ㅂㅅ"),
        // ㅒ and ㅖ live on the shift layer, so they fold onto the base vowels.
        // The plain y-vowels (ㅑ ㅕ ㅛ ㅠ) are real base keys and stay distinct.
        'ㅒ' => out.push('ㅐ'),
        'ㅖ' => out.push('ㅔ'),
        other => out.push(other),
    }
}

/// Hiragana, with katakana, small kana and voicing folded to the keys on the board.
fn kana(c: char) -> Option<char> {
    let code = c as u32;
    let ch = if (0x30A1..=0x30F6).contains(&code) {
        char::from_u32(code - 0x60).unwrap_or(c)
    } else {
        c
    };
    let folded = match ch {
        'ぁ' => 'あ',
        'ぃ' => 'い',
        'ぅ' => 'う',
        'ぇ' => 'え',
        'ぉ' => 'お',
        'っ' => 'つ',
        'ゃ' => 'や',
        'ゅ' => 'ゆ',
        'ょ' => 'よ',
        'ゎ' => 'わ',
        'ゕ' => 'か',
        'ゖ' => 'け',
        'が' => 'か',
        'ぎ' => 'き',
        'ぐ' => 'く',
        'げ' => 'け',
        'ご' => 'こ',
        'ざ' => 'さ',
        'じ' => 'し',
        'ず' => 'す',
        'ぜ' => 'せ',
        'ぞ' => 'そ',
        'だ' => 'た',
        'ぢ' => 'ち',
        'づ' => 'つ',
        'で' => 'て',
        'ど' => 'と',
        'ば' | 'ぱ' => 'は',
        'び' | 'ぴ' => 'ひ',
        'ぶ' | 'ぷ' => 'ふ',
        'べ' | 'ぺ' => 'へ',
        'ぼ' | 'ぽ' => 'ほ',
        'ゔ' => 'う',
        'ゐ' => 'い',
        'ゑ' => 'え',
        'を' => 'お',
        // Long-vowel, iteration and sound marks are not keys the path can carry.
        'ー' | 'ゝ' | 'ゞ' | '゛' | '゜' => return None,
        other => other,
    };
    Some(folded)
}

/// Ethiopic syllables are grouped in vowel orders of eight; order 0 is the base key.
fn ethiopic_base(c: char) -> char {
    let code = c as u32;
    if !(0x1200..=0x137F).contains(&code) {
        return c;
    }
    let base = char::from_u32(0x1200 + ((code - 0x1200) / 8) * 8).unwrap_or(c);
    match base {
        'ቈ' | 'ቐ' | 'ቘ' => 'ቀ',
        'ቨ' => 'በ',
        'ቸ' => 'ጨ',
        'ኈ' => 'ኀ',
        'ኘ' => 'ነ',
        'ኰ' => 'ከ',
        'ኸ' | 'ዀ' => 'ኀ',
        'ዸ' => 'ደ',
        'ጐ' | 'ጘ' => 'ገ',
        'ፘ' => 'ረ',
        other => other,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn latin_keeps_letters_and_drops_punctuation() {
        assert_eq!(normalize("Nothing leaves, this phone.", Script::Latin), "nothingleavesthisphone");
        assert_eq!(normalize("été", Script::Latin), "ete");
        assert_eq!(normalize("don't", Script::Latin), "dont");
    }

    #[test]
    fn hindi_vowel_signs_are_not_keys() {
        assert_eq!(normalize("किताब", Script::Latin), "कतब");
    }

    #[test]
    fn hangul_decomposes_into_jamo() {
        assert_eq!(normalize("한", Script::Hangul), "ㅎㅏㄴ");
    }

    #[test]
    fn kana_folds_voicing() {
        assert_eq!(normalize("ガッコウ", Script::Kana), "かつこう");
    }
}
