//! JNI bridge: the Android keyboard calls the Rust engine through this file.
//!
//! The Kotlin side keeps one handle per loaded dictionary. Every call is cheap and reads
//! only the handle, so the Java objects never hold engine state themselves.



use jni::objects::{JClass, JString};
use jni::sys::{jint, jlong, jstring};
use jni::JNIEnv;
use runeboard_core::{Engine, Script};

/// Separates the words in a reply; a word never contains it.
const SEP: char = '\u{1}';

fn script_of(name: &str) -> Script {
    match name {
        "hangul" => Script::Hangul,
        "kana" => Script::Kana,
        "ethiopic" => Script::Ethiopic,
        _ => Script::Latin,
    }
}

fn join(words: Vec<String>) -> String {
    words.join(&SEP.to_string())
}

fn engine<'a>(handle: jlong) -> Option<&'a Engine> {
    if handle == 0 {
        None
    } else {
        Some(unsafe { &*(handle as *const Engine) })
    }
}

fn text(env: &mut JNIEnv, value: &JString) -> String {
    env.get_string(value).map(Into::into).unwrap_or_default()
}

fn reply(env: &mut JNIEnv, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

/// Builds the engine from the two asset texts and returns its handle, or 0 on failure.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeLoad(
    mut env: JNIEnv,
    _class: JClass,
    dict: JString,
    glide: JString,
    script: JString,
) -> jlong {
    let dict = text(&mut env, &dict);
    let glide = text(&mut env, &glide);
    let script = script_of(&text(&mut env, &script));
    let engine = Engine::new(&dict, &glide, script);
    if engine.is_empty() {
        return 0;
    }
    Box::into_raw(Box::new(engine)) as jlong
}

/// Words for the suggestion strip, separated by `\u0001`.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeSuggest(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    typed: JString,
    previous: JString,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return reply(&mut env, "");
    };
    let typed = text(&mut env, &typed);
    let previous = text(&mut env, &previous);
    let words = engine.suggest(&typed, &previous);
    reply(&mut env, &join(words))
}

/// Words a glide spells, separated by `\u0001`. `folds` is a flat list of char pairs.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeSwipe(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    pattern: JString,
    folds: JString,
    limit: jint,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return reply(&mut env, "");
    };
    let pattern = text(&mut env, &pattern);
    let folds = text(&mut env, &folds);
    let limit = if limit <= 0 { 5 } else { limit as usize };
    let words = engine.swipe(&pattern, &folds, limit);
    reply(&mut env, &join(words))
}

/// The correction Space applies, or null to keep the typed word.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeCorrect(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    typed: JString,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return std::ptr::null_mut();
    };
    let typed = text(&mut env, &typed);
    match engine.correct(&typed) {
        Some(word) => reply(&mut env, &word),
        None => std::ptr::null_mut(),
    }
}

/// Words in the dictionary behind `handle`.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeSize(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jint {
    engine(handle).map_or(0, |e| e.len() as jint)
}

/// Drops the dictionary. The handle is invalid after this call.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeFree(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe { drop(Box::from_raw(handle as *mut Engine)) };
    }
}


/// Frequency of `word` in the dictionary, or 0 when it is not a word.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeFrequency(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    word: JString,
) -> jint {
    let Some(engine) = engine(handle) else {
        return 0;
    };
    let word = text(&mut env, &word);
    engine.frequency(&word)
}

/// Words that begin with `prefix`, separated by `\u0001`.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeCompletions(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    prefix: JString,
    limit: jint,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return reply(&mut env, "");
    };
    let prefix = text(&mut env, &prefix);
    let limit = limit.max(0) as usize;
    reply(&mut env, &join(engine.completions(&prefix, limit)))
}

/// The most frequent words, separated by `\u0001`.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeCommon(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    limit: jint,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return reply(&mut env, "");
    };
    let limit = limit.max(0) as usize;
    reply(&mut env, &join(engine.common(limit)))
}

/// Corrections as `word\u0002distance\u0002frequency`, entries separated by `\u0001`.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeCorrections(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    typed: JString,
    limit: jint,
    min_frequency: jint,
    max_distance: jint,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return reply(&mut env, "");
    };
    let typed = text(&mut env, &typed);
    let limit = limit.max(0) as usize;
    let hits = engine.corrections(&typed, limit, min_frequency, max_distance.max(1) as usize);
    let mut out = String::new();
    for hit in hits {
        if !out.is_empty() {
            out.push(SEP);
        }
        out.push_str(&hit.word);
        out.push('\u{2}');
        out.push_str(&hit.distance.to_string());
        out.push('\u{2}');
        out.push_str(&hit.frequency.to_string());
    }
    reply(&mut env, &out)
}

fn floats(env: &mut JNIEnv, array: &jni::objects::JFloatArray) -> Vec<f32> {
    let Ok(len) = env.get_array_length(array) else {
        return Vec::new();
    };
    let mut buf = vec![0.0f32; len.max(0) as usize];
    if len > 0 {
        let _ = env.get_float_array_region(array, 0, &mut buf);
    }
    buf
}

/// Decodes a finger trail. `labels` are the board letters separated by `\u0001`, `xs` and
/// `ys` their centres, `points` the trail as (x, y, time) triples, `context` the words that
/// tend to follow the previous one.
#[no_mangle]
pub extern "system" fn Java_com_runeboard_keyboard_engine_RustEngine_nativeDecodeGlide(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    labels: JString,
    xs: jni::objects::JFloatArray,
    ys: jni::objects::JFloatArray,
    points: jni::objects::JFloatArray,
    context: JString,
    limit: jint,
) -> jstring {
    let Some(engine) = engine(handle) else {
        return reply(&mut env, "");
    };
    let labels = text(&mut env, &labels);
    let xs = floats(&mut env, &xs);
    let ys = floats(&mut env, &ys);
    let points = floats(&mut env, &points);
    let context = text(&mut env, &context);
    let limit = limit.max(0) as usize;
    let names: Vec<&str> = labels.split(SEP).collect();
    let mut keys: Vec<runeboard_core::TouchKey> = Vec::with_capacity(names.len());
    for (i, name) in names.iter().enumerate() {
        let (Some(&x), Some(&y)) = (xs.get(i), ys.get(i)) else {
            break;
        };
        keys.push(runeboard_core::TouchKey {
            label: (*name).to_string(),
            x,
            y,
        });
    }
    let context: Vec<String> = context
        .split(SEP)
        .filter(|w| !w.is_empty())
        .map(|w| w.to_string())
        .collect();
    let words = engine.decode_glide(&keys, &points, &context, limit);
    reply(&mut env, &join(words))
}
