//! Matching a glide path against a word.
//!
//! The path is the sequence of letter keys the finger crossed, so it can hold extra letters
//! from a diagonal move. The word only has to appear in it in order, from the first letter
//! to the last. A repeated letter in the word may be crossed once ("helo" -> hello).

use std::collections::HashMap;

use crate::fold::fold;
use crate::normalize::{normalize, Script};

const MAX_WORD: usize = 64;

pub use crate::normalize::normalize as normalize_text;

/// The letters a glide can cross for `text` in `script`.
pub fn letters(text: &str, script: Script) -> String {
    normalize(text, script)
}

/// `extra_fold` maps a letter that lives on a shift layer to the base key the finger
/// actually crosses. Hindi ख, for example, is reached with shift+क, so a swipe over the
/// क key still finds words spelled with ख.
///
/// Returns `None` when the word cannot be the one the path spells. A lower cost means the
/// word covers more of the crossed keys.
pub fn cost(pattern: &str, word: &str, extra_fold: &HashMap<char, char>) -> Option<usize> {
    if pattern.chars().count() < 2 || word.chars().count() < 2 {
        return None;
    }
    if word.chars().count() > MAX_WORD || word.chars().count() > pattern.chars().count() * 3 {
        return None;
    }

    let f = |c: char| fold(*extra_fold.get(&c).unwrap_or(&c));

    let words: Vec<char> = word.chars().map(f).collect();
    let path: Vec<char> = pattern.chars().map(f).collect();

    // The first and last keys are the ones the user means most precisely.
    if words.first() != path.first() || words.last() != path.last() {
        return None;
    }

    let mut next = 0usize;
    let mut matched = 0usize;
    for i in 0..words.len() {
        let ch = words[i];
        let mut q = next;
        while q < path.len() && path[q] != ch {
            q += 1;
        }
        if q == path.len() {
            if i > 0 && ch == words[i - 1] {
                continue;
            }
            return None;
        }
        next = q + 1;
        matched += 1;
    }

    // Extra crossed keys are normal: a straight glide between distant letters passes over
    // the keys in between. Rank by how much of the path the word covers.
    Some(path.len().saturating_sub(matched))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn none() -> HashMap<char, char> {
        HashMap::new()
    }

    #[test]
    fn first_and_last_keys_anchor_the_word() {
        assert_eq!(cost("helo", "hello", &none()), Some(0));
        assert_eq!(cost("cofe", "coffee", &none()), Some(0));
        assert!(cost("cat", "coat", &none()).is_none());
        assert_eq!(cost("cart", "cat", &none()), Some(1));
        assert!(cost("cat", "car", &none()).is_none());
    }

    #[test]
    fn accented_words_match_plain_keys() {
        assert_eq!(cost("ete", "été", &none()), Some(0));
        assert!(cost("σθμα", "στιγμα", &none()).is_none());
    }

    #[test]
    fn shift_layer_letters_fold_to_the_base_key() {
        let mut extra = HashMap::new();
        extra.insert('ख', 'क');
        assert_eq!(cost("कल", "खल", &extra), Some(0));
    }
}
