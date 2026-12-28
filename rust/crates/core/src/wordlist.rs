//! An in-memory word list with frequencies for suggestions and spelling correction.
//!
//! Correction follows the SymSpell idea (Wolf Garbe, MIT): words are indexed by their
//! "deletes" (the word with up to two letters removed), so candidates within a small edit
//! distance are found without scanning the whole list. Delete strings are stored as packed
//! 64-bit hashes to keep the index at a few megabytes. Every candidate is checked with a
//! real Damerau-Levenshtein distance, so a hash collision costs an extra check, never a
//! wrong correction.

use std::collections::{HashMap, HashSet};

use crate::distance::damerau;
use crate::normalize::{normalize, Script};
use crate::swipe::cost;

/// Queries and index entries share the same edit distance limit.
pub const MAX_EDIT: usize = 2;

/// Only the start of a word is indexed; long words get no suffix corrections.
const PREFIX: usize = 12;

/// Hash bits chosen so packed entries stay positive in a sorted list.
const HASH_BITS: u32 = 39;
const HASH_MASK: u64 = (1u64 << HASH_BITS) - 1;
const ID_BITS: u32 = 25;
const ID_MASK: u64 = (1u64 << ID_BITS) - 1;

/// Number of distance checks per lookup; keeps a pathological query cheap.
const CHECK_BUDGET: usize = 8000;

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Hit {
    pub word: String,
    pub distance: usize,
    pub frequency: i32,
}

pub struct WordList {
    words: Vec<String>,
    freqs: Vec<i32>,
    keys: Vec<String>,
    script: Script,
    index: Vec<u64>,
    common: Vec<String>,
}

fn hash(s: &str) -> u64 {
    let mut h: u64 = 0xcbf29ce484222325; // FNV-1a offset basis
    for b in s.bytes() {
        h ^= u64::from(b);
        h = h.wrapping_mul(0x100000001b3);
    }
    h & HASH_MASK
}

fn deletes(prefix: &str, depth: usize, into: &mut HashSet<String>) {
    into.insert(prefix.to_string());
    let mut level: Vec<String> = vec![prefix.to_string()];
    for _ in 0..depth {
        let mut next: HashSet<String> = HashSet::with_capacity(level.len() * 4);
        for s in &level {
            let chars: Vec<char> = s.chars().collect();
            if chars.len() <= 1 {
                continue;
            }
            for i in 0..chars.len() {
                let mut v = String::with_capacity(s.len());
                v.extend(chars[..i].iter());
                v.extend(chars[i + 1..].iter());
                next.insert(v);
            }
        }
        into.extend(next.iter().cloned());
        level = next.into_iter().collect();
    }
}

fn build_index(words: &[String]) -> Vec<u64> {
    let mut data: Vec<u64> = Vec::with_capacity(words.len() * 16);
    let mut variants: HashSet<String> = HashSet::with_capacity(96);
    for (id, word) in words.iter().enumerate() {
        let prefix: String = word.chars().take(PREFIX).collect();
        variants.clear();
        deletes(&prefix, MAX_EDIT, &mut variants);
        for v in &variants {
            data.push((hash(v) << ID_BITS) | (id as u64 & ID_MASK));
        }
    }
    data.sort_unstable();
    data
}

impl WordList {
    /// `entries` may contain duplicates; the highest frequency wins.
    pub fn of(entries: impl IntoIterator<Item = (String, i32)>, script: Script) -> Self {
        Self::with_readings(entries, script, &HashMap::new())
    }

    /// `readings` gives a glide key for a word whose spelling cannot be swiped directly.
    pub fn with_readings(
        entries: impl IntoIterator<Item = (String, i32)>,
        script: Script,
        readings: &HashMap<String, String>,
    ) -> Self {
        let mut best: HashMap<String, i32> = HashMap::new();
        for (word, freq) in entries {
            if word.is_empty() || freq <= 0 {
                continue;
            }
            best.entry(word)
                .and_modify(|f| {
                    if freq > *f {
                        *f = freq;
                    }
                })
                .or_insert(freq);
        }
        let mut pairs: Vec<(String, i32)> = best.into_iter().collect();
        pairs.sort_unstable_by(|a, b| a.0.cmp(&b.0));
        let words: Vec<String> = pairs.iter().map(|p| p.0.clone()).collect();
        let freqs: Vec<i32> = pairs.iter().map(|p| p.1).collect();
        let keys: Vec<String> = words
            .iter()
            .map(|w| {
                let key = normalize(readings.get(w).map_or(w.as_str(), |r| r.as_str()), script);
                if key == *w {
                    w.clone()
                } else {
                    key
                }
            })
            .collect();

        let mut order: Vec<usize> = (0..words.len()).collect();
        order.sort_unstable_by(|&a, &b| freqs[b].cmp(&freqs[a]));
        let common: Vec<String> = order
            .into_iter()
            .map(|i| words[i].clone())
            .filter(|w| w.chars().count() >= 2)
            .take(48)
            .collect();

        let index = build_index(&words);
        Self {
            words,
            freqs,
            keys,
            script,
            index,
            common,
        }
    }

    pub fn empty() -> Self {
        Self {
            words: Vec::new(),
            freqs: Vec::new(),
            keys: Vec::new(),
            script: Script::Latin,
            index: Vec::new(),
            common: Vec::new(),
        }
    }

    pub fn len(&self) -> usize {
        self.words.len()
    }

    /// The script this list was built for.
    pub fn script(&self) -> Script {
        self.script
    }

    /// Display spellings, sorted.
    pub fn words(&self) -> &[String] {
        &self.words
    }

    /// Swipe spellings, one per word in `words`.
    pub fn keys(&self) -> &[String] {
        &self.keys
    }

    /// Frequencies, one per word in `words`.
    pub fn freqs(&self) -> &[i32] {
        &self.freqs
    }

    pub fn is_empty(&self) -> bool {
        self.words.is_empty()
    }

    fn index_of(&self, word: &str) -> Option<usize> {
        self.words.binary_search_by(|w| w.as_str().cmp(word)).ok()
    }

    pub fn is_word(&self, word: &str) -> bool {
        self.index_of(word).is_some()
    }

    pub fn frequency(&self, word: &str) -> i32 {
        self.index_of(word).map_or(0, |i| self.freqs[i])
    }

    /// The most frequent words, used as fallback next-word suggestions.
    pub fn common(&self, limit: usize) -> Vec<String> {
        self.common.iter().take(limit).cloned().collect()
    }

    /// Words that begin with `prefix`, most frequent first; the exact word is skipped.
    pub fn completions(&self, prefix: &str, limit: usize) -> Vec<String> {
        if prefix.is_empty() || limit == 0 {
            return Vec::new();
        }
        let lo = self
            .words
            .partition_point(|w| w.as_str() < prefix);
        let mut best: Vec<(&String, i32)> = Vec::with_capacity(limit);
        for i in lo..self.words.len() {
            let word = &self.words[i];
            if !word.starts_with(prefix) {
                break;
            }
            if word.len() > prefix.len() {
                let entry = (word, self.freqs[i]);
                let pos = best
                    .iter()
                    .position(|b| b.1 < entry.1)
                    .unwrap_or(best.len());
                if pos < limit {
                    best.insert(pos, entry);
                    if best.len() > limit {
                        best.pop();
                    }
                }
            }
        }
        best.into_iter().map(|b| b.0.clone()).collect()
    }

    /// Candidate corrections no further than `max_distance` edits away.
    /// `min_frequency` filters rare list entries that are usually noise.
    pub fn corrections(
        &self,
        typed: &str,
        limit: usize,
        min_frequency: i32,
        max_distance: usize,
    ) -> Vec<Hit> {
        if typed.is_empty() || limit == 0 || self.index.is_empty() {
            return Vec::new();
        }
        let depth = max_distance.clamp(1, MAX_EDIT);
        let prefix: String = typed.chars().take(PREFIX).collect();
        let mut variants: HashSet<String> = HashSet::with_capacity(96);
        deletes(&prefix, depth, &mut variants);

        let typed_chars: Vec<char> = typed.chars().collect();
        let word_chars: Vec<Vec<char>> = self.words.iter().map(|w| w.chars().collect()).collect();
        let mut best: HashMap<usize, usize> = HashMap::new();
        let mut budget = CHECK_BUDGET;

        for variant in &variants {
            let h = hash(variant) << ID_BITS;
            let mut i = self.index.partition_point(|e| *e < h);
            while i < self.index.len() && (self.index[i] >> ID_BITS) == (h >> ID_BITS) {
                let id = (self.index[i] & ID_MASK) as usize;
                if best.contains_key(&id) {
                    i += 1;
                    continue;
                }
                let chars = &word_chars[id];
                if chars.len().abs_diff(typed_chars.len()) <= depth && self.words[id] != typed {
                    if budget == 0 {
                        i = self.index.len();
                        break;
                    }
                    budget -= 1;
                    let d = damerau(&typed_chars, chars, depth);
                    if (1..=depth).contains(&d) {
                        best.insert(id, d);
                    }
                }
                i += 1;
            }
            if budget == 0 {
                break;
            }
        }

        let mut hits: Vec<Hit> = best
            .into_iter()
            .filter(|(id, _)| self.freqs[*id] >= min_frequency)
            .map(|(id, distance)| Hit {
                word: self.words[id].clone(),
                distance,
                frequency: self.freqs[id],
            })
            .collect();
        hits.sort_by(|a, b| {
            a.distance
                .cmp(&b.distance)
                .then(b.frequency.cmp(&a.frequency))
        });
        hits.truncate(limit);
        hits
    }

    /// Words that the `pattern` from a glide over the keys spells, best first.
    pub fn swipe(&self, pattern: &str, limit: usize, extra_fold: &HashMap<char, char>) -> Vec<String> {
        if limit == 0 || self.words.is_empty() {
            return Vec::new();
        }
        let query = normalize(pattern, self.script);
        if query.chars().count() < 2 {
            return Vec::new();
        }
        let first = query.chars().next().map(|c| {
            crate::fold::fold(*extra_fold.get(&c).unwrap_or(&c))
        });
        let mut best: Vec<(usize, usize)> = Vec::new();
        for (i, key) in self.keys.iter().enumerate() {
            if key.chars().count() < 2 {
                continue;
            }
            let key_first = key.chars().next().map(|c| {
                crate::fold::fold(*extra_fold.get(&c).unwrap_or(&c))
            });
            if key_first != first {
                continue;
            }
            if let Some(c) = cost(&query, key, extra_fold) {
                best.push((c, i));
            }
        }
        best.sort_by(|a, b| a.0.cmp(&b.0).then(self.freqs[b.1].cmp(&self.freqs[a.1])));
        best.into_iter()
            .take(limit)
            .map(|(_, i)| self.words[i].clone())
            .collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn list() -> WordList {
        let words: &[(&str, i32)] = &[
            ("hello", 5000),
            ("help", 3000),
            ("helm", 800),
            ("cat", 4000),
            ("coat", 1500),
            ("coffee", 2500),
            ("cöat", 100),
        ];
        WordList::of(words.iter().map(|(w, f)| (w.to_string(), *f)), Script::Latin)
    }

    #[test]
    fn corrects_a_typo() {
        let l = list();
        let hits = l.corrections("helo", 3, 25, 2);
        assert_eq!(hits.first().map(|h| h.word.as_str()), Some("hello"));
    }

    #[test]
    fn completes_by_frequency() {
        let l = list();
        assert_eq!(l.completions("hel", 2), vec!["hello", "help"]);
        assert!(l.completions("hello", 2).is_empty());
    }

    #[test]
    fn swipe_prefers_exact_letters() {
        let l = list();
        let none = HashMap::new();
        assert_eq!(l.swipe("cat", 3, &none).first().map(|s| s.as_str()), Some("cat"));
        assert!(l.swipe("cofe", 3, &none).contains(&"coffee".to_string()));
    }
}
