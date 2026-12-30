//! The animation spec: what a job draws. Field names match the app's AnimationSpec (camelCase in JSON).
use crate::scene::animations::Animation;
use crate::scene::text::{can_draw, words_of};
use serde::{Deserialize, Serialize};

pub use crate::scene::text::MAX_CLIP_MS;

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
}

impl Default for Style {
    fn default() -> Self {
        Style {
            size_fraction: 0.12,
            color: "#000000".into(),
            background: "#FFFFFF".into(),
            position_x: 0.5,
            position_y: 0.5,
            zoom: 1.0,
        }
    }
}

/// What is behind the text. Without this field the style's `background` colour is used.
#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum Background {
    /// A solid colour, "#RRGGBB".
    Color { value: String },
    /// Transparent: the output is a WebM with an alpha channel, to lay over other video.
    None,
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Act {
    pub letter_index: usize,
    /// Either this id or animation_index is sent; the handler turns an index into an id.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub animation_id: Option<String>,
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

/// One piece of text shown during a time range of a timeline. Outside every range the layer is empty.
#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Segment {
    pub from_ms: i64,
    pub to_ms: i64,
    pub text: String,
    #[serde(default)]
    pub acts: Vec<Act>,
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Spec {
    /// Required unless a timeline is given.
    #[serde(default)]
    pub text: String,
    #[serde(default)]
    pub acts: Vec<Act>,
    /// Length of the clip. Optional with a timeline (the last segment ends it).
    #[serde(default)]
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
    #[serde(default)]
    pub timeline: Vec<Segment>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub background: Option<Background>,
    /// Output size: "square" (default), "portrait" or "landscape".
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub size: Option<String>,
    /// "mp4", "gif" or "webm". Defaults to "webm" for a transparent background, which needs it, and "mp4" otherwise.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub format: Option<String>,
}

/// The stick-man's moves, by the ids the catalogue lists.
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

/// Checks a text, its acts and its style. `label` names the text in error messages.
fn check_text(text: &mut String, acts: &[Act], label: &str) -> Result<(), String> {
    *text = words_of(text).join(" ");
    let length = text.chars().count();
    if length == 0 {
        return Err(format!("{label} is empty"));
    }
    if !can_draw(text) {
        return Err(format!("{label} has characters the server cannot draw (see GET /catalogue)"));
    }
    for act in acts {
        if act.letter_index >= length {
            return Err(format!("letterIndex {} is outside the {label}", act.letter_index));
        }
        if text.chars().nth(act.letter_index).is_some_and(char::is_whitespace) {
            return Err(format!(
                "letterIndex {} in the {label} points at a space; choose a letter position",
                act.letter_index
            ));
        }
        let id = act.animation_id.as_deref().unwrap_or("");
        if Animation::of(id).is_none() {
            return Err(format!("unknown animationId {id:?} (see GET /catalogue)"));
        }
    }
    Ok(())
}

/// Checks a spec against the app's limits and tidies its text. Returns an error message the caller can send back.
pub fn check(spec: &mut Spec) -> Result<(), String> {
    if let Some(Background::Color { value }) = &spec.background {
        parse_color(value)?;
    }
    if spec.background.is_none() {
        parse_color(&spec.style.background)?;
    }
    if let Some(Background::None) = spec.background {
        if matches!(spec.format.as_deref(), Some("mp4") | Some("gif")) {
            return Err("a transparent background needs format webm".into());
        }
        spec.format = Some("webm".into());
    }
    if spec.timeline.is_empty() {
        check_text(&mut spec.text, &spec.acts, "text")?;
        if spec.duration_ms < 1 || spec.duration_ms > MAX_CLIP_MS {
            return Err(format!("durationMs must be 1 to {MAX_CLIP_MS}"));
        }
    } else {
        check_timeline(spec)?;
    }
    parse_color(&spec.style.color)?;
    if !(0.01..=1.0).contains(&spec.style.size_fraction) {
        return Err("sizeFraction must be 0.01 to 1".into());
    }
    if !(0.0..=1.0).contains(&spec.style.position_x) || !(0.0..=1.0).contains(&spec.style.position_y) {
        return Err("positionX and positionY must be 0 to 1".into());
    }
    if !(ZOOM_RANGE.0..=ZOOM_RANGE.1).contains(&spec.style.zoom) {
        return Err(format!("zoom must be {} to {}", ZOOM_RANGE.0, ZOOM_RANGE.1));
    }
    let length = spec.text.chars().count();
    if !spec.scenes.is_empty() {
        let scene_words: usize = spec.scenes.iter().map(|s| s.words).sum();
        if scene_words != words_of(&spec.text).len() {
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
        if spec.text.chars().nth(figure.letter_index).is_some_and(char::is_whitespace) {
            return Err(format!("figure letterIndex {} points at a space; choose a letter position", figure.letter_index));
        }
        check_move_or_animation(&figure.move_id, figure.animation.as_deref())?;
    }
    match spec.size.as_deref().unwrap_or("square") {
        "square" | "portrait" | "landscape" => {}
        other => return Err(format!("unknown size {other}: use square, portrait or landscape")),
    }
    match spec.format.as_deref().unwrap_or("mp4") {
        "mp4" | "gif" | "webm" => {}
        other => return Err(format!("unknown format {other}: use mp4, gif or webm")),
    }
    Ok(())
}

/// Each segment must be a valid text in its own time range, and the ranges must not overlap.
fn check_timeline(spec: &mut Spec) -> Result<(), String> {
    spec.timeline.sort_by_key(|s| s.from_ms);
    let mut previous_end = 0;
    for (i, segment) in spec.timeline.iter_mut().enumerate() {
        if segment.from_ms < 0 || segment.to_ms <= segment.from_ms {
            return Err(format!("timeline entry {i} needs 0 <= fromMs < toMs"));
        }
        if segment.from_ms < previous_end {
            return Err(format!("timeline entry {i} overlaps the one before it"));
        }
        previous_end = segment.to_ms;
        check_text(&mut segment.text, &segment.acts, &format!("timeline entry {i} text"))?;
    }
    let end = previous_end;
    if spec.duration_ms == 0 {
        spec.duration_ms = end;
    }
    if spec.duration_ms < 1 || spec.duration_ms > MAX_CLIP_MS {
        return Err(format!("durationMs must be 1 to {MAX_CLIP_MS}"));
    }
    if end > spec.duration_ms {
        return Err("a timeline entry ends after the clip ends".into());
    }
    Ok(())
}

/// The text layer for one timeline entry, as a spec of its own that starts at 0.
pub fn segment_spec(spec: &Spec, segment: &Segment) -> Spec {
    Spec {
        text: segment.text.clone(),
        acts: segment.acts.clone(),
        duration_ms: segment.to_ms - segment.from_ms,
        timeline: Vec::new(),
        background: None,
        stickers: Vec::new(),
        scenes: Vec::new(),
        figures: Vec::new(),
        typewriter: false,
        ..spec.clone()
    }
}

fn check_move_or_animation(move_id: &str, animation: Option<&str>) -> Result<(), String> {
    match animation {
        Some(id) if Animation::of(id).is_none() => Err(format!("unknown animation {id} (see GET /catalogue)")),
        Some(_) => Ok(()),
        None if StickMove::of(move_id).is_some() => Ok(()),
        None => Err(format!("unknown stick-man move {move_id} (see GET /catalogue)")),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn act(index: usize) -> Act {
        Act { letter_index: index, animation_id: Some("jump".into()) }
    }

    fn spec_from(json: serde_json::Value) -> Spec {
        serde_json::from_value(json).unwrap()
    }

    #[test]
    fn a_transparent_background_defaults_to_webm() {
        let mut spec = spec_from(serde_json::json!({ "text": "Hi", "durationMs": 1000, "background": { "type": "none" } }));
        check(&mut spec).unwrap();
        assert_eq!(spec.format.as_deref(), Some("webm"));
    }

    #[test]
    fn a_transparent_mp4_is_refused() {
        let mut spec = spec_from(serde_json::json!(
            { "text": "Hi", "durationMs": 1000, "background": { "type": "none" }, "format": "mp4" }
        ));
        assert!(check(&mut spec).is_err());
    }

    #[test]
    fn picture_and_video_backgrounds_are_refused() {
        for kind in ["image", "video"] {
            let body = serde_json::json!({ "text": "Hi", "durationMs": 1000, "background": { "type": kind, "id": "x" } });
            assert!(serde_json::from_value::<Spec>(body).is_err());
        }
    }

    #[test]
    fn a_figure_must_stand_on_a_character() {
        for (index, allowed) in [(2, false), (1, true)] {
            let mut spec = spec_from(serde_json::json!(
                { "text": "Go up", "durationMs": 1000, "figures": [{ "letterIndex": index, "move": "clap" }] }
            ));
            assert_eq!(check(&mut spec).is_ok(), allowed);
        }
    }

    #[test]
    fn an_act_on_a_space_is_refused() {
        let mut text = "one two".to_string();
        assert!(check_text(&mut text, &[act(3)], "text").is_err());
        assert!(check_text(&mut text, &[act(2)], "text").is_ok());
    }
}
