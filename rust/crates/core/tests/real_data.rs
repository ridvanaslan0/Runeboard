// Test the engine on the real dictionary the app ships.

use runeboard_core::{Engine, Script, TouchKey};

fn dict(name: &str) -> String {
    let path = format!("{}/../../../app/src/main/assets/{}", env!("CARGO_MANIFEST_DIR"), name);
    std::fs::read_to_string(&path).unwrap_or_else(|e| panic!("cannot read {path}: {e}"))
}

fn qwerty() -> Vec<TouchKey> {
    let rows = ["qwertyuiop", "asdfghjkl", "zxcvbnm"];
    let mut keys = Vec::new();
    for (r, row) in rows.iter().enumerate() {
        for (c, label) in row.chars().enumerate() {
            keys.push(TouchKey {
                label: label.to_string(),
                x: 100.0 + 200.0 * c as f32 + 100.0 * r as f32,
                y: 100.0 + 300.0 * r as f32,
            });
        }
    }
    keys
}

/// A trail that moves in straight lines between the given keys, sampled every few pixels.
fn trail(keys: &[TouchKey], word: &str) -> Vec<f32> {
    let mut out: Vec<f32> = Vec::new();
    let mut time = 0.0f32;
    let mut previous: Option<(f32, f32)> = None;
    for ch in word.chars() {
        let key = keys
            .iter()
            .find(|k| k.label.starts_with(ch))
            .expect("letter is on the board");
        let steps = 8;
        for step in 1..=steps {
            let f = step as f32 / steps as f32;
            let (px, py) = previous.unwrap_or((key.x, key.y));
            out.push(px + (key.x - px) * f);
            out.push(py + (key.y - py) * f);
            out.push(time);
            time += 6.0;
        }
        previous = Some((key.x, key.y));
    }
    out
}

#[test]
fn english_dictionary_loads_and_suggests() {
    let engine = Engine::new(&dict("dict_en.txt"), "", Script::Latin);
    assert!(engine.len() > 10_000, "only {} words", engine.len());

    // "help" is more frequent than "hello", so either may lead; both fit "helo".
    let words = engine.suggest("helo", "");
    assert!(words.contains(&"hello".to_string()), "{words:?}");

    assert_eq!(engine.correct("teh").as_deref(), Some("the"));
    assert_eq!(engine.correct("the"), None);

    let completions = engine.completions("keyb", 3);
    assert!(completions.contains(&"keyboard".to_string()), "{completions:?}");
}

#[test]
fn a_glide_over_the_real_dictionary_finds_the_word() {
    let engine = Engine::new(&dict("dict_en.txt"), "", Script::Latin);
    let keys = qwerty();
    // A trail drawn from key centre to key centre over "the" must rank "the" high.
    let points = trail(&keys, "the");
    let found = engine.decode_glide(&keys, &points, &Vec::new(), 5);
    assert!(found.contains(&"the".to_string()), "{found:?}");
}
