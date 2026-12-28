//! The suggestion order the keyboard shows above the keys.

use crate::normalize::{normalize, Script};
use crate::wordlist::WordList;

/// Words offered for the word at the cursor, best first. At most three.
///
/// Nothing typed yet: the most common words, skipping the word before the cursor.
/// Otherwise: corrections for a rare or unknown spelling, then completions.
pub fn suggest(list: &WordList, typed_raw: &str, previous_raw: &str, script: Script) -> Vec<String> {
    let typed = normalize(typed_raw, script);
    let previous = normalize(previous_raw, script);
    let mut out: Vec<String> = Vec::with_capacity(3);

    if typed.is_empty() {
        for word in list.common(12) {
            if out.len() >= 3 {
                break;
            }
            if word != previous && !out.contains(&word) {
                out.push(word);
            }
        }
        return out;
    }

    // Rare dictionary entries (names, noise) are treated like unknown words, so a clearly
    // more common spelling still gets offered. Frequent words are left alone.
    let intentional = list.frequency(&typed) >= 1000;
    if !intentional {
        for hit in list.corrections(&typed, 3, 25, 2) {
            if out.len() >= 3 {
                break;
            }
            if !out.contains(&hit.word) {
                out.push(hit.word);
            }
        }
    }
    for word in list.completions(&typed, 4) {
        if out.len() >= 3 {
            break;
        }
        if !out.contains(&word) {
            out.push(word);
        }
    }
    out.retain(|w| *w != typed);
    out.truncate(3);
    out
}

/// The correction to apply when Space is pressed, or `None` to keep what was typed.
pub fn correct_now(list: &WordList, typed_raw: &str, script: Script) -> Option<String> {
    let typed = normalize(typed_raw, script);
    if typed.chars().count() < 3 || typed.contains('\'') {
        return None;
    }
    // Leave acronyms and words typed with Caps Lock alone.
    let letters: Vec<char> = typed_raw.chars().filter(|c| c.is_alphabetic()).collect();
    if letters.len() >= 2 && letters.iter().all(|c| c.is_uppercase()) {
        return None;
    }
    if list.frequency(&typed) >= 1000 {
        return None;
    }
    let distance = if typed.chars().count() >= 5 { 2 } else { 1 };
    let min_frequency = if distance == 1 { 150 } else { 700 };
    let hit = list
        .corrections(&typed, 1, min_frequency, distance)
        .into_iter()
        .next()?;
    if hit.distance == 2 && hit.frequency < 2000 {
        return None;
    }
    Some(hit.word)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn list() -> WordList {
        let words: &[(&str, i32)] = &[
            ("hello", 5000),
            ("help", 3000),
            ("the", 9000),
            ("and", 8000),
            ("this", 7000),
        ];
        WordList::of(words.iter().map(|(w, f)| (w.to_string(), *f)), Script::Latin)
    }

    #[test]
    fn empty_input_predicts_next_words() {
        let l = list();
        assert_eq!(suggest(&l, "", "the", Script::Latin), vec!["and", "this", "hello"]);
    }

    #[test]
    fn a_typo_is_corrected_first() {
        let l = list();
        assert_eq!(suggest(&l, "helo", "", Script::Latin).first().map(|s| s.as_str()), Some("hello"));
    }

    #[test]
    fn a_common_word_is_never_rewritten() {
        let l = list();
        assert_eq!(correct_now(&l, "help", Script::Latin), None);
        assert_eq!(correct_now(&l, "helo", Script::Latin).as_deref(), Some("hello"));
    }
}
