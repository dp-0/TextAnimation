//! The animation spec: what a job draws. Field names match the app's AnimationSpec (camelCase in JSON).
use crate::scene::animations::Animation;
use crate::scene::text::{can_draw, words_of, MAX_CHARS, MAX_CLIP_MS};
use serde::{Deserialize, Serialize};

pub const MAX_STICKERS: usize = 5;
pub const ZOOM_RANGE: (f64, f64) = (0.3, 2.5);
pub const STICKER_SIZE: (f64, f64) = (0.08, 0.8);

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase", default)]
pub struct Style {
    pub size_fraction: f64,
    pub color: String,
    pub background: String,
    pub position_x: f64,
    pub position_y: f64,
    pub zoom: f64,
    /// Not supported by the server yet; a spec that sets it is refused.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub background_image: Option<String>,
}

impl Default for Style {
    fn default() -> Self {
        Style {
            size_fraction: 0.12,
            color: "#000000".into(),
            background: "#FAFAFA".into(),
            position_x: 0.5,
            position_y: 0.5,
            zoom: 1.0,
            background_image: None,
        }
    }
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Act {
    pub letter_index: usize,
    pub animation_id: String,
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Scene {
    pub words: usize,
    pub weight: i64,
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Figure {
    pub letter_index: usize,
    #[serde(rename = "move")]
    pub move_id: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub animation: Option<String>,
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase", default)]
pub struct Sticker {
    #[serde(rename = "move")]
    pub move_id: String,
    pub x: f64,
    pub y: f64,
    pub size: f64,
    pub flipped: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub animation: Option<String>,
}

impl Default for Sticker {
    fn default() -> Self {
        Sticker { move_id: String::new(), x: 0.5, y: 0.78, size: 0.25, flipped: false, animation: None }
    }
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Spec {
    pub text: String,
    pub acts: Vec<Act>,
    pub duration_ms: i64,
    #[serde(default)]
    pub style: Style,
    #[serde(default)]
    pub scenes: Vec<Scene>,
    #[serde(default)]
    pub typewriter: bool,
    #[serde(default)]
    pub stickers: Vec<Sticker>,
    #[serde(default)]
    pub figures: Vec<Figure>,
    /// Export options, not part of the app's spec: "square" (default), "portrait" or "landscape".
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub size: Option<String>,
    /// Export options: "mp4" (default) or "gif".
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub format: Option<String>,
}

/// The stick-man's move ids, as the catalogue lists them.
pub const MOVE_IDS: [&str; 7] = ["wave", "dance", "run", "jump", "point", "clap", "sit"];

/// The stick-man's moves.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum StickMove {
    Wave,
    Dance,
    Run,
    Jump,
    Point,
    Clap,
    Sit,
}

impl StickMove {
    pub fn of(id: &str) -> Option<StickMove> {
        match id {
            "wave" => Some(StickMove::Wave),
            "dance" => Some(StickMove::Dance),
            "run" => Some(StickMove::Run),
            "jump" => Some(StickMove::Jump),
            "point" => Some(StickMove::Point),
            "clap" => Some(StickMove::Clap),
            "sit" => Some(StickMove::Sit),
            _ => None,
        }
    }
}

/// "#RRGGBB" to its three channels.
pub fn parse_color(hex: &str) -> Result<(u8, u8, u8), String> {
    let digits = hex.strip_prefix('#').filter(|d| d.len() == 6 && d.chars().all(|c| c.is_ascii_hexdigit()));
    let digits = digits.ok_or_else(|| format!("colour {hex} must look like #RRGGBB"))?;
    let channel = |i: usize| u8::from_str_radix(&digits[i..i + 2], 16).map_err(|e| e.to_string());
    Ok((channel(0)?, channel(2)?, channel(4)?))
}

/// Checks a spec against the app's limits and tidies its text. Returns an error message the caller can send back.
pub fn check(spec: &mut Spec) -> Result<(), String> {
    if spec.style.background_image.is_some() {
        return Err("background pictures are not supported by the server yet".into());
    }
    let words = words_of(&spec.text);
    spec.text = words.join(" ");
    let length = spec.text.chars().count();
    if length == 0 {
        return Err("text is empty".into());
    }
    if length > MAX_CHARS {
        return Err(format!("text must be at most {MAX_CHARS} characters"));
    }
    if !can_draw(&spec.text) {
        return Err("text has characters the server cannot draw (see GET /catalogue)".into());
    }
    if spec.duration_ms < 1 || spec.duration_ms > MAX_CLIP_MS {
        return Err(format!("durationMs must be 1 to {MAX_CLIP_MS}"));
    }
    parse_color(&spec.style.color)?;
    parse_color(&spec.style.background)?;
    if !(0.01..=1.0).contains(&spec.style.size_fraction) {
        return Err("sizeFraction must be 0.01 to 1".into());
    }
    if !(0.0..=1.0).contains(&spec.style.position_x) || !(0.0..=1.0).contains(&spec.style.position_y) {
        return Err("positionX and positionY must be 0 to 1".into());
    }
    if !(ZOOM_RANGE.0..=ZOOM_RANGE.1).contains(&spec.style.zoom) {
        return Err(format!("zoom must be {} to {}", ZOOM_RANGE.0, ZOOM_RANGE.1));
    }
    for act in &spec.acts {
        if act.letter_index >= length {
            return Err(format!("letterIndex {} is outside the text", act.letter_index));
        }
        if Animation::of(&act.animation_id).is_none() {
            return Err(format!("unknown animationId {} (see GET /catalogue)", act.animation_id));
        }
    }
    if !spec.scenes.is_empty() {
        let scene_words: usize = spec.scenes.iter().map(|s| s.words).sum();
        if scene_words != words.len() {
            return Err("the scenes must cover every word of the text once".into());
        }
        if spec.scenes.iter().any(|s| s.words == 0 || s.weight < 1) {
            return Err("each scene needs at least one word and a weight of 1 or more".into());
        }
    }
    if spec.stickers.len() > MAX_STICKERS {
        return Err(format!("at most {MAX_STICKERS} stickers"));
    }
    for sticker in &spec.stickers {
        if !(STICKER_SIZE.0..=STICKER_SIZE.1).contains(&sticker.size) {
            return Err("sticker size must be 0.08 to 0.8".into());
        }
        check_move_or_animation(&sticker.move_id, sticker.animation.as_deref())?;
    }
    for figure in &spec.figures {
        if figure.letter_index >= length {
            return Err(format!("figure letterIndex {} is outside the text", figure.letter_index));
        }
        check_move_or_animation(&figure.move_id, figure.animation.as_deref())?;
    }
    match spec.size.as_deref().unwrap_or("square") {
        "square" | "portrait" | "landscape" => {}
        other => return Err(format!("unknown size {other}: use square, portrait or landscape")),
    }
    match spec.format.as_deref().unwrap_or("mp4") {
        "mp4" | "gif" => {}
        other => return Err(format!("unknown format {other}: use mp4 or gif")),
    }
    Ok(())
}

fn check_move_or_animation(move_id: &str, animation: Option<&str>) -> Result<(), String> {
    match animation {
        Some(id) if Animation::of(id).is_none() => Err(format!("unknown animation {id} (see GET /catalogue)")),
        Some(_) => Ok(()),
        None if StickMove::of(move_id).is_some() => Ok(()),
        None => Err(format!("unknown stick-man move {move_id} (see GET /catalogue)")),
    }
}
