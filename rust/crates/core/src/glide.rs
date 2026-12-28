//! Glide decoding: a finger trail over the board becomes ranked words.
//!
//! The board and the trail are mapped into a normalised frame, a geometric scorer turns each
//! trail step into key scores, and a lexicon-constrained beam search walks the dictionary
//! trie. A beam holds a word prefix that can still become a real word, so garbage is dropped
//! before it is scored. Nothing here touches Android or the network.

use std::collections::{HashMap, HashSet};

use crate::normalize::{normalize, Script};
use crate::wordlist::WordList;

/// Trajectory length the scorer reads.
pub const POINTS: usize = 64;
/// Key slot limit; a board has no more letter keys than this.
pub const MAX_KEYS: usize = 64;

const SIGMA: f32 = 0.026;
const CUTOFF: f32 = 0.3;
const STAY_PENALTY: f32 = 0.28;
const STAY_WEIGHT: f32 = 0.0;
const FREQ_WEIGHT: f32 = 0.12;
const BEAM: usize = 64;

/// A letter key as the view lays it out: its label and its centre in view pixels.
pub struct TouchKey {
    pub label: String,
    pub x: f32,
    pub y: f32,
}

/// A key in the normalized frame the scorer reads coordinates in.
#[derive(Clone, Copy)]
struct FrameKey {
    token: char,
    x: f32,
    y: f32,
}

/// The board and the trail in a frame where x and y run from 0 to 1.
struct Frame {
    keys: Vec<FrameKey>,
    min_x: f32,
    min_y: f32,
    span_x: f32,
    span_y: f32,
}

impl Frame {
    /// Builds the frame from the board; `None` when fewer than two letter keys reach it.
    fn of(raw: &[TouchKey], script: Script) -> Option<Frame> {
        if raw.is_empty() {
            return None;
        }
        let mut min_x = f32::MAX;
        let mut min_y = f32::MAX;
        let mut max_x = f32::MIN;
        let mut max_y = f32::MIN;
        for key in raw {
            min_x = min_x.min(key.x);
            min_y = min_y.min(key.y);
            max_x = max_x.max(key.x);
            max_y = max_y.max(key.y);
        }
        let span_x = (max_x - min_x).max(1.0);
        let span_y = (max_y - min_y).max(1.0);
        let mut keys: Vec<FrameKey> = Vec::with_capacity(raw.len());
        let mut seen: HashSet<char> = HashSet::with_capacity(raw.len());
        for key in raw {
            let token = normalize(&key.label, script);
            let mut chars = token.chars();
            let (Some(c), None) = (chars.next(), chars.next()) else {
                continue;
            };
            if !seen.insert(c) {
                continue;
            }
            keys.push(FrameKey {
                token: c,
                x: 0.05 + 0.9 * (key.x - min_x) / span_x,
                y: 0.167 + 0.666 * (key.y - min_y) / span_y,
            });
            if keys.len() >= MAX_KEYS {
                break;
            }
        }
        if keys.len() < 2 {
            return None;
        }
        Some(Frame {
            keys,
            min_x,
            min_y,
            span_x,
            span_y,
        })
    }

    fn project(&self, x: f32, y: f32) -> (f32, f32) {
        let u = if self.span_x <= 0.0 {
            0.5
        } else {
            0.05 + 0.9 * (x - self.min_x) / self.span_x
        };
        let v = if self.span_y <= 0.0 {
            0.5
        } else {
            0.167 + 0.666 * (y - self.min_y) / self.span_y
        };
        (u, v)
    }

    /// Resamples a raw trail of (x, y, time) triples to [POINTS] points in frame coordinates.
    fn normalize(&self, points: &[f32]) -> Vec<f32> {
        let count = points.len() / 3;
        let mut out = vec![0.0f32; POINTS * 2];
        if count == 0 {
            return out;
        }
        let mut px = vec![0.0f32; count];
        let mut py = vec![0.0f32; count];
        let mut key = vec![0.0f32; count];
        let first_time = points[2];
        for i in 0..count {
            let (u, v) = self.project(points[i * 3], points[i * 3 + 1]);
            px[i] = u;
            py[i] = v;
            key[i] = points[i * 3 + 2] - first_time;
        }

        // Uniform 60 Hz resample when the trail carries usable timestamps.
        if key[count - 1] >= 8.0 {
            let hz = 1000.0 / 60.0;
            let n = ((key[count - 1] / hz).round() as usize + 1).clamp(2, 256);
            let mut rx = vec![0.0f32; n];
            let mut ry = vec![0.0f32; n];
            for i in 0..n {
                let time = key[count - 1] * i as f32 / (n - 1) as f32;
                let mut lo = 0usize;
                let mut hi = count - 1;
                while lo < hi {
                    let mid = (lo + hi) / 2;
                    if key[mid] < time {
                        lo = mid + 1;
                    } else {
                        hi = mid;
                    }
                }
                let j = lo.clamp(1, count - 1);
                let span = key[j] - key[j - 1];
                let f = if span <= 0.0 {
                    0.0
                } else {
                    ((time - key[j - 1]) / span).clamp(0.0, 1.0)
                };
                rx[i] = px[j - 1] + (px[j] - px[j - 1]) * f;
                ry[i] = py[j - 1] + (py[j] - py[j - 1]) * f;
            }
            return index_resample(&rx, &ry, &mut out);
        }

        // No usable time: resample by distance along the path instead.
        let mut travelled = 0.0f32;
        for i in 1..count {
            key[i] = travelled;
            let dx = px[i] - px[i - 1];
            let dy = py[i] - py[i - 1];
            travelled += (dx * dx + dy * dy).sqrt();
        }
        index_resample(&px, &py, &mut out)
    }
}

/// Cuts a series to [POINTS] samples by position along the path.
fn index_resample(xs: &[f32], ys: &[f32], out: &mut [f32]) -> Vec<f32> {
    let last = xs.len().saturating_sub(1);
    if last < 1 {
        for i in 0..POINTS {
            out[i * 2] = xs[0];
            out[i * 2 + 1] = ys[0];
        }
        return out.to_vec();
    }
    for i in 0..POINTS {
        let pos = last as f32 * i as f32 / (POINTS - 1) as f32;
        let lo = (pos as usize).min(last);
        let hi = (lo + 1).min(last);
        let f = pos - lo as f32;
        out[i * 2] = xs[lo] + (xs[hi] - xs[lo]) * f;
        out[i * 2 + 1] = ys[lo] + (ys[hi] - ys[lo]) * f;
    }
    out.to_vec()
}

/// Per-step key scores: 0 under the finger, falling with distance.
fn emissions(path: &[f32], keys: &[FrameKey]) -> Vec<Vec<f32>> {
    let steps = POINTS / 2;
    let scale = 1.0 / (2.0 * SIGMA * SIGMA);
    let cap = CUTOFF * CUTOFF * scale;
    let mut out = vec![vec![0.0f32; keys.len()]; steps];
    for t in 0..steps {
        let x = (path[t * 4] + path[t * 4 + 2]) / 2.0;
        let y = (path[t * 4 + 1] + path[t * 4 + 3]) / 2.0;
        for (k, key) in keys.iter().enumerate() {
            let dx = x - key.x;
            let dy = y - key.y;
            out[t][k] = -((dx * dx + dy * dy) * scale).min(cap);
        }
    }
    out
}

/// A character trie over the dictionary spellings a board can reach.
pub struct SwipeTrie {
    words: Vec<String>,
    freqs: Vec<i32>,
    edges: Vec<Vec<(char, usize)>>,
    terminal: Vec<i32>,
}

impl SwipeTrie {
    pub fn build(words: &[String], spellings: &[String], freqs: &[i32]) -> Self {
        let mut edges: Vec<Vec<(char, usize)>> = vec![Vec::new()];
        let mut terminal: Vec<i32> = vec![-1];
        for (id, spelling) in spellings.iter().enumerate() {
            if spelling.is_empty() || freqs[id] <= 0 {
                continue;
            }
            let mut node = 0usize;
            for c in spelling.chars() {
                let found = edges[node].iter().find(|(ch, _)| *ch == c).map(|e| e.1);
                node = match found {
                    Some(child) => child,
                    None => {
                        let child = edges.len();
                        edges.push(Vec::new());
                        terminal.push(-1);
                        edges[node].push((c, child));
                        child
                    }
                };
            }
            let current = terminal[node];
            if current < 0 || freqs[id] > freqs[current as usize] {
                terminal[node] = id as i32;
            }
        }
        Self {
            words: words.to_vec(),
            freqs: freqs.to_vec(),
            edges,
            terminal,
        }
    }

    fn is_leaf(&self, node: usize) -> bool {
        self.edges[node].is_empty()
    }
}

struct Hyp {
    node: usize,
    last: char,
    score: f32,
}

/// Lexicon-constrained beam search. Returns the best words, best first.
fn beam_search(
    emissions: &[Vec<f32>],
    trie: &SwipeTrie,
    keys: &[FrameKey],
    limit: usize,
    context: &HashMap<String, f32>,
) -> Vec<String> {
    if limit == 0 || emissions.is_empty() || keys.is_empty() {
        return Vec::new();
    }
    let mut slots: HashMap<char, usize> = HashMap::with_capacity(keys.len());
    for (i, key) in keys.iter().enumerate() {
        slots.insert(key.token, i);
    }
    let steps = emissions.len();
    let mut done: HashMap<usize, f32> = HashMap::new();
    let mut beams: Vec<Hyp> = vec![Hyp {
        node: 0,
        last: '\u{0}',
        score: 0.0,
    }];

    for (t, step) in emissions.iter().enumerate() {
        if step.len() < keys.len() {
            break;
        }
        let mut merged: HashMap<(usize, char), usize> = HashMap::with_capacity(beams.len() * 6);
        let mut next: Vec<Hyp> = Vec::with_capacity(beams.len() * 6);
        for h in &beams {
            let slot = if h.last == '\u{0}' {
                None
            } else {
                slots.get(&h.last).copied()
            };
            // Stay on the same letter: this piece of trail belongs to no new letter.
            let stay_score = h.score
                - STAY_PENALTY
                + slot.map_or(0.0, |s| STAY_WEIGHT * step[s]);
            let idx = merge(&mut merged, &mut next, h.node, h.last);
            if stay_score > next[idx].score {
                next[idx].score = stay_score;
            }
            // Advance along a trie edge. A leaf that is not a word is a dead end.
            for (c, child) in trie.edges[h.node].iter().copied() {
                let Some(slot) = slots.get(&c).copied() else {
                    continue;
                };
                if trie.terminal[child] < 0 && trie.is_leaf(child) {
                    continue;
                }
                let score = h.score + step[slot];
                let idx = merge(&mut merged, &mut next, child, c);
                if score > next[idx].score {
                    next[idx].score = score;
                }
            }
        }
        if next.is_empty() {
            break;
        }
        next.sort_by(|a, b| b.score.total_cmp(&a.score));
        next.truncate(BEAM);
        for h in &next {
            let word = trie.terminal[h.node];
            if word < 0 {
                continue;
            }
            // The rest of the trail after the word ends is unexplained as well.
            let rest = -STAY_PENALTY * (steps - 1 - t) as f32;
            let score = h.score + rest;
            let id = word as usize;
            match done.get(&id) {
                Some(previous) if *previous >= score => {}
                _ => {
                    done.insert(id, score);
                }
            }
        }
        beams = next;
    }

    if done.is_empty() {
        return Vec::new();
    }
    let mut scored: Vec<(&str, f32)> = done
        .into_iter()
        .map(|(id, path)| {
            let word = trie.words[id].as_str();
            let mut score = path + FREQ_WEIGHT * (trie.freqs[id] as f32 + 1.0).ln();
            if let Some(extra) = context.get(word) {
                score += *extra;
            }
            (word, score)
        })
        .collect();
    scored.sort_by(|a, b| b.1.total_cmp(&a.1));
    let mut out: Vec<String> = Vec::with_capacity(limit);
    let mut seen: HashSet<String> = HashSet::with_capacity(limit * 2);
    for (word, _) in scored {
        if !seen.insert(word.to_lowercase()) {
            continue;
        }
        out.push(word.to_string());
        if out.len() >= limit {
            break;
        }
    }
    out
}

fn merge<'a>(
    index: &mut HashMap<(usize, char), usize>,
    next: &mut Vec<Hyp>,
    node: usize,
    last: char,
) -> usize {
    if let Some(i) = index.get(&(node, last)) {
        return *i;
    }
    let i = next.len();
    next.push(Hyp {
        node,
        last,
        score: f32::NEG_INFINITY,
    });
    index.insert((node, last), i);
    i
}

/// Decodes a trail against a word list. `context` adds score to a word. Path scores are
/// sums of per-step costs, so a context bonus has to be large to change the order.
pub fn decode(
    list: &WordList,
    trie: &SwipeTrie,
    keys: &[TouchKey],
    points: &[f32],
    limit: usize,
    context: &HashMap<String, f32>,
) -> Vec<String> {
    let _ = list;
    let Some(frame) = Frame::of(keys, list.script()) else {
        return Vec::new();
    };
    let path = frame.normalize(points);
    let steps = emissions(&path, &frame.keys);
    beam_search(&steps, trie, &frame.keys, limit, context)
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A 3x3 letter board: q w e / a s d / z x c.
    fn board() -> Vec<TouchKey> {
        let rows = [["q", "w", "e"], ["a", "s", "d"], ["z", "x", "c"]];
        let mut keys = Vec::new();
        for (r, row) in rows.iter().enumerate() {
            for (c, label) in row.iter().enumerate() {
                keys.push(TouchKey {
                    label: label.to_string(),
                    x: 100.0 + 200.0 * c as f32,
                    y: 100.0 + 200.0 * r as f32,
                });
            }
        }
        keys
    }

    fn trie() -> SwipeTrie {
        let words: Vec<String> = ["was", "sad", "sea", "case"]
            .iter()
            .map(|w| w.to_string())
            .collect();
        let freqs = vec![900, 500, 700, 300];
        let spellings = words.clone();
        SwipeTrie::build(&words, &spellings, &freqs)
    }

    /// A trail through the centres of the given keys, with timestamps.
    fn trail(keys: &[TouchKey], letters: &str) -> Vec<f32> {
        let mut out = Vec::new();
        for (i, ch) in letters.chars().enumerate() {
            let key = keys
                .iter()
                .find(|k| k.label.starts_with(ch))
                .expect("key exists");
            for step in 0..4 {
                out.push(key.x + step as f32 * 0.5);
                out.push(key.y);
                out.push(i as f32 * 10.0 + step as f32);
            }
        }
        out
    }

    #[test]
    fn a_trail_over_three_keys_spells_the_word() {
        let keys = board();
        let frame = Frame::of(&keys, Script::Latin).expect("frame");
        let path = frame.normalize(&trail(&keys, "was"));
        assert_eq!(path.len(), POINTS * 2);
        let words = beam_search(
            &emissions(&path, &frame.keys),
            &trie(),
            &frame.keys,
            3,
            &HashMap::new(),
        );
        assert_eq!(words.first().map(|w| w.as_str()), Some("was"));
    }

    #[test]
    fn a_straight_trail_keeps_the_crossed_order() {
        let keys = board();
        let frame = Frame::of(&keys, Script::Latin).expect("frame");
        let path = frame.normalize(&trail(&keys, "sea"));
        let words = beam_search(
            &emissions(&path, &frame.keys),
            &trie(),
            &frame.keys,
            3,
            &HashMap::new(),
        );
        assert!(words.contains(&"sea".to_string()));
    }

    #[test]
    fn context_score_can_lift_a_word() {
        let keys = board();
        let frame = Frame::of(&keys, Script::Latin).expect("frame");
        let path = frame.normalize(&trail(&keys, "sad"));
        let plain = beam_search(
            &emissions(&path, &frame.keys),
            &trie(),
            &frame.keys,
            3,
            &HashMap::new(),
        );
        assert_eq!(plain.first().map(|w| w.as_str()), Some("sad"));
        let runner_up = plain.last().expect("more than one word").clone();
        let context = HashMap::from([(runner_up.clone(), 1.0e6)]);
        let lifted = beam_search(
            &emissions(&path, &frame.keys),
            &trie(),
            &frame.keys,
            3,
            &context,
        );
        assert_eq!(lifted.first(), Some(&runner_up));
    }
}
