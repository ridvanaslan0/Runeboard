//! The engine the keyboard holds while it runs: one dictionary plus its readings.
//!
//! `dict` files are `word<TAB>frequency` lines. `glide` files are `word<TAB>reading` lines
//! for scripts whose spelling cannot be swiped directly. Both are read once, off the main
//! thread, and the result answers suggestions, glide words and the Space correction.

use std::collections::HashMap;
use std::sync::OnceLock;

use crate::glide::{self, SwipeTrie, TouchKey};
use crate::normalize::Script;
use crate::suggest::{correct_now, suggest};
use crate::wordlist::{Hit, WordList};

/// Words per line is not fixed, so the parser only needs the last tab.
pub fn parse_dict(text: &str) -> Vec<(String, i32)> {
    let mut out: Vec<(String, i32)> = Vec::with_capacity(26_000);
    for line in text.lines() {
        let Some(tab) = line.rfind('\t') else {
            continue;
        };
        let Ok(frequency) = line[tab + 1..].trim().parse::<i32>() else {
            continue;
        };
        let word = line[..tab].trim();
        if word.is_empty() {
            continue;
        }
        out.push((word.to_string(), frequency));
    }
    out
}

pub fn parse_glide(text: &str) -> HashMap<String, String> {
    let mut out = HashMap::new();
    for line in text.lines() {
        let Some(tab) = line.find('\t') else {
            continue;
        };
        let word = &line[..tab];
        let reading = line[tab + 1..].trim();
        if !word.is_empty() && !reading.is_empty() {
            out.insert(word.to_string(), reading.to_string());
        }
    }
    out
}

/// `folds` is a flat list of pairs: every two chars map the first onto the second. The
/// keyboard sends the letters its board only reaches through a base key (Hindi ख -> क).
pub fn parse_folds(text: &str) -> HashMap<char, char> {
    let chars: Vec<char> = text.chars().collect();
    let mut out = HashMap::with_capacity(chars.len() / 2);
    for pair in chars.chunks_exact(2) {
        out.insert(pair[0], pair[1]);
    }
    out
}

pub struct Engine {
    list: WordList,
    script: Script,
    /// Built on the first glide, so a keyboard that never glides pays nothing.
    trie: OnceLock<SwipeTrie>,
}

impl Engine {
    pub fn new(dict: &str, glide: &str, script: Script) -> Self {
        let readings = parse_glide(glide);
        Self {
            list: WordList::with_readings(parse_dict(dict), script, &readings),
            script,
            trie: OnceLock::new(),
        }
    }

    pub fn len(&self) -> usize {
        self.list.len()
    }

    pub fn is_empty(&self) -> bool {
        self.list.is_empty()
    }

    /// Words for the strip above the keys, best first. At most three.
    pub fn suggest(&self, typed: &str, previous: &str) -> Vec<String> {
        suggest(&self.list, typed, previous, self.script)
    }

    /// Words a glide over `pattern` spells, best first.
    pub fn swipe(&self, pattern: &str, folds: &str, limit: usize) -> Vec<String> {
        let extra = parse_folds(folds);
        self.list.swipe(pattern, limit, &extra)
    }

    /// Words a finger trail spells, best first. `context` holds words learned to follow the
    /// previous one; they start with a small bonus so a likely word wins a close call.
    pub fn decode_glide(
        &self,
        keys: &[TouchKey],
        points: &[f32],
        context: &[String],
        limit: usize,
    ) -> Vec<String> {
        let trie = self
            .trie
            .get_or_init(|| SwipeTrie::build(self.list.words(), self.list.keys(), self.list.freqs()));
        let mut bonus: HashMap<String, f32> = HashMap::with_capacity(context.len());
        for (i, word) in context.iter().enumerate() {
            bonus.insert(word.clone(), 0.9 - 0.03 * i as f32);
        }
        glide::decode(&self.list, trie, keys, points, limit, &bonus)
    }

    pub fn frequency(&self, word: &str) -> i32 {
        self.list.frequency(word)
    }

    /// The most frequent words, used as fallback next-word suggestions.
    pub fn common(&self, limit: usize) -> Vec<String> {
        self.list.common(limit)
    }

    /// Words that begin with `prefix`, most frequent first; the exact word is skipped.
    pub fn completions(&self, prefix: &str, limit: usize) -> Vec<String> {
        self.list.completions(prefix, limit)
    }

    /// Candidate corrections, closest and most frequent first.
    pub fn corrections(
        &self,
        typed: &str,
        limit: usize,
        min_frequency: i32,
        max_distance: usize,
    ) -> Vec<Hit> {
        self.list.corrections(typed, limit, min_frequency, max_distance)
    }

    /// The correction Space applies, or `None` to keep the typed word.
    pub fn correct(&self, typed: &str) -> Option<String> {
        correct_now(&self.list, typed, self.script)
    }

    pub fn is_word(&self, word: &str) -> bool {
        self.list.is_word(word)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    const DICT: &str =
        "hello	5000
help	3000
helm	800
cat	4000
coat	1500
héllo	2000
";
    const GLIDE: &str = "héllo\thello\n";

    fn engine() -> Engine {
        Engine::new(DICT, "", Script::Latin)
    }

    #[test]
    fn parses_dict_lines_and_skips_bad_ones() {
        let entries = parse_dict("a\t12\nbad line\n\t9\nb\tx\nc\t3\n");
        assert_eq!(
            entries,
            vec![("a".to_string(), 12), ("c".to_string(), 3)]
        );
    }

    #[test]
    fn a_typo_is_suggested_first() {
        assert_eq!(engine().suggest("helo", "").first().map(|s| s.as_str()), Some("hello"));
    }

    #[test]
    fn space_corrects_an_unknown_word_only() {
        let e = engine();
        assert_eq!(e.correct("helo").as_deref(), Some("hello"));
        assert_eq!(e.correct("help"), None);
    }

    #[test]
    fn glide_finds_the_crossed_word() {
        assert_eq!(engine().swipe("helo", "", 3).first().map(|s| s.as_str()), Some("hello"));
    }

    #[test]
    fn folds_map_shift_letters_onto_base_keys() {
        let folds = parse_folds("खक");
        assert_eq!(folds.get(&'ख'), Some(&'क'));
        assert_eq!(folds.len(), 1);
    }

    #[test]
    fn readings_make_marked_spellings_reachable() {
        let e = Engine::new(DICT, GLIDE, Script::Latin);
        assert!(e.is_word("héllo"));
        assert!(e.swipe("helo", "", 3).contains(&"héllo".to_string()));
    }
}
