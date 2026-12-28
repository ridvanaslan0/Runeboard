//! Runeboard typing engine, rewritten in Rust.
//!
//! Everything here is pure and offline: folding, swipe normalisation, edit distance,
//! a SymSpell-style word list, the suggestion order the keyboard shows and the engine the
//! Android keyboard holds through JNI.

pub mod distance;
pub mod engine;
pub mod fold;
pub mod glide;
pub mod normalize;
pub mod suggest;
pub mod swipe;
pub mod wordlist;

pub use engine::Engine;
pub use glide::TouchKey;
pub use normalize::Script;
pub use wordlist::{Hit, WordList};
