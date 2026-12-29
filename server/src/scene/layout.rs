//! Lays the text out and draws one frame of it. Port of scene/Scenes.kt (layout and sceneFrame).
use super::actor::{Actor, Xf};
use super::animations::Animation;
use super::geom::{Dot, Line, Pt};
use super::glyphs::{Rig, rig_for};
use super::stick::{FIGURE_SIDE, FIGURE_WEIGHT, FIGURE_WIDTH, stick_figure, stick_rig};
use super::text::{MAX_MOVE_SHARE, MOVE_MS, shot_at, turns, words_of, starts_of};
use crate::spec::{Act, Spec};

pub const STROKE_WIDTH: f32 = 0.22;
const LETTER_STEP: f32 = STROKE_WIDTH + 0.20;
const WORD_GAP: f32 = 0.45;
const LINE_STEP: f32 = 2.3;
/// Text fills less than the canvas, so limbs, jumps and swells have room.
const MAX_FILL: f32 = 0.7;
const CURSOR_WEIGHT: f32 = 0.5;

/// One frame in canvas pixels. `cap` is the height of a capital.
pub struct SceneFrame {
    pub lines: Vec<Line>,
    pub dots: Vec<Dot>,
    pub cap: f32,
}

#[derive(Clone)]
struct Placed {
    rigs: Vec<Rig>,
    lefts: Vec<f32>,
    row: usize,
}

struct TextLayout {
    cap: f32,
    origin_x: f32,
    origin_y: f32,
    words: Vec<Placed>,
    starts: Vec<usize>,
}

fn word_width(rigs: &[Rig]) -> f32 {
    rigs.iter().map(|r| r.width).sum::<f32>() + LETTER_STEP * (rigs.len() as f32 - 1.0)
}

fn wrap(words: &[Vec<Rig>], widest: f32) -> Vec<Placed> {
    let mut rows: Vec<Vec<Vec<Rig>>> = vec![Vec::new()];
    let mut used = 0.0f32;
    for rigs in words {
        let width = word_width(rigs);
        let row_empty = rows.last().map(|r| r.is_empty()).unwrap_or(true);
        let extra = if row_empty { width } else { LETTER_STEP + WORD_GAP + width };
        if !row_empty && used + extra > widest {
            rows.push(vec![rigs.clone()]);
            used = width;
        } else {
            if let Some(row) = rows.last_mut() {
                row.push(rigs.clone());
            }
            used += extra;
        }
    }
    let mut placed = Vec::new();
    for (row, row_words) in rows.iter().enumerate() {
        let total = row_words.iter().map(|w| word_width(w)).sum::<f32>()
            + (LETTER_STEP + WORD_GAP) * (row_words.len() as f32 - 1.0);
        let mut x = -total / 2.0;
        for rigs in row_words {
            let lefts = rigs
                .iter()
                .map(|rig| {
                    let left = x;
                    x += rig.width + LETTER_STEP;
                    left
                })
                .collect();
            x += WORD_GAP;
            placed.push(Placed { rigs: rigs.clone(), lefts, row });
        }
    }
    placed
}

fn layout(spec: &Spec, width: f32, height: f32) -> TextLayout {
    let plain = words_of(&spec.text);
    let lengths: Vec<usize> = plain.iter().map(|w| w.chars().count()).collect();
    let starts = starts_of(&lengths);
    let words: Vec<Vec<Rig>> = plain
        .iter()
        .enumerate()
        .map(|(w, word)| {
            word.chars()
                .enumerate()
                .map(|(i, letter)| {
                    let index = starts[w] + i;
                    match spec.figures.iter().find(|f| f.letter_index == index) {
                        None => rig_for(letter).cloned().unwrap_or(Rig { width: 0.5, strokes: vec![], head: None, weight: 1.0 }),
                        // A replaced character keeps a place wide enough for the stick-man.
                        Some(f) if f.animation.is_none() => Rig { width: FIGURE_WIDTH, strokes: vec![], head: None, weight: 1.0 },
                        Some(_) => stick_rig(),
                    }
                })
                .collect()
        })
        .collect();

    // The largest size up to the chosen one at which everything fits.
    let mut cap = (spec.style.size_fraction as f32) * height * 1.5;
    let placed = loop {
        let widest = MAX_FILL * width / cap;
        let placed = wrap(&words, widest);
        let rows = placed.last().map(|p| p.row + 1).unwrap_or(1);
        let fits = words.iter().all(|w| word_width(w) <= widest)
            && ((rows - 1) as f32 * LINE_STEP + 1.0) * cap <= MAX_FILL * height;
        if fits || cap <= 2.0 {
            break placed;
        }
        cap *= 0.9;
    };
    cap *= spec.style.zoom as f32;
    let rows = placed.last().map(|p| p.row + 1).unwrap_or(1);
    let origin_x = spec.style.position_x as f32 * width;
    let origin_y = spec.style.position_y as f32 * height - ((rows - 1) as f32 * LINE_STEP + 1.0) * cap / 2.0;
    TextLayout { cap, origin_x, origin_y, words: placed, starts }
}

/// The frame to draw at `time_ms` on a canvas of `width` by `height` pixels.
pub fn scene_frame(spec: &Spec, time_ms: i64, width: u32, height: u32) -> SceneFrame {
    let shot = shot_at(spec, time_ms);
    shot_frame(&shot.spec, time_ms - shot.start_ms, width, height)
}

struct Moving {
    position: usize,
    word: usize,
    index: usize,
    left: f32,
    top: f32,
    actor: Actor,
}

/// How far the letters in motion push the letter at (x, y) aside.
fn pushed(moving: &[Moving], position: usize, x: f32, y: f32) -> f32 {
    let mut dx = 0.0f32;
    for m in moving {
        if m.position == position {
            continue;
        }
        let after = x > m.left;
        if y == m.top {
            dx += if after { m.actor.room_right } else { -m.actor.room_left };
        }
        dx += (if after { 1.0 } else { -1.0 }) * m.actor.view_width * m.actor.clear;
    }
    dx
}

fn shot_frame(spec: &Spec, time: i64, width: u32, height: u32) -> SceneFrame {
    let (wf, hf) = (width as f32, height as f32);
    let text = layout(spec, wf, hf);
    let cap = text.cap;
    let total_chars = spec.text.chars().count();
    let mut shown = total_chars;
    let mut typing = false;
    let acts = turns(spec);
    let t = time as f32;
    let dur = spec.duration_ms as f32;

    // How much of the text is on screen, and which letters are moving how far.
    let moving_turns: Vec<(Act, f32)> = if spec.typewriter {
        // Each letter starts as the typing reaches it and moves while the typing carries on.
        let move_ms = (MOVE_MS as f32).min(dur * MAX_MOVE_SHARE);
        let typed = (t / (dur - move_ms)).clamp(0.0, 1.0);
        shown = (typed * total_chars as f32).ceil() as usize;
        typing = typed < 1.0;
        acts.iter()
            .filter(|a| a.letter_index < shown)
            .map(|act| {
                let start = (dur - move_ms) * act.letter_index as f32 / total_chars as f32;
                (act.clone(), ((t - start) / move_ms).clamp(0.0, 1.0))
            })
            .collect()
    } else {
        // One letter at a time, each in an equal share of the clip.
        let slot = dur / acts.len().max(1) as f32;
        let max_index = (acts.len() as i64 - 1).max(0);
        let active = ((t / slot) as i64).clamp(0, max_index) as usize;
        let part = ((t - active as f32 * slot) / slot).clamp(0.0, 1.0);
        acts.get(active).map(|a| vec![(a.clone(), part)]).unwrap_or_default()
    };

    let moving: Vec<Moving> = moving_turns
        .iter()
        .filter_map(|(act, progress)| {
            let animation = Animation::of(act.animation_id.as_deref().unwrap_or(""))?;
            let w = text.starts.iter().rposition(|&s| s <= act.letter_index).unwrap_or(0);
            let index = act.letter_index - text.starts[w];
            let star = &text.words[w];
            let left = star.lefts[index];
            let top = star.row as f32 * LINE_STEP;
            let view_centre = Pt::new(
                (wf / 2.0 - text.origin_x) / cap - left,
                (hf / 2.0 - text.origin_y) / cap - top,
            );
            let mut actor = Actor::new(star.rigs[index].clone(), view_centre, wf / cap, hf / cap);
            animation.play(&mut actor, *progress);
            Some(Moving { position: act.letter_index, word: w, index, left, top, actor })
        })
        .collect();

    let pixel = |x: f32, y: f32| Pt::new(text.origin_x + x * cap, text.origin_y + y * cap);
    let mut lines: Vec<Line> = Vec::new();
    let mut dots: Vec<Dot> = Vec::new();

    for (j, word) in text.words.iter().enumerate() {
        for (i, rig) in word.rigs.iter().enumerate() {
            let position = text.starts[j] + i;
            if position >= shown || moving.iter().any(|m| m.position == position) {
                continue;
            }
            let x = word.lefts[i];
            let y = word.row as f32 * LINE_STEP;
            let nudge = moving
                .iter()
                .find(|m| m.word == j && m.index + 1 == i)
                .map(|m| m.actor.next)
                .unwrap_or_default();
            let dx = pushed(&moving, position, x, y) + nudge.dx;
            let figure = spec.figures.iter().find(|f| f.letter_index == position);
            if let Some(f) = figure.filter(|f| f.animation.is_none()) {
                let centre = Pt::new(x + rig.width / 2.0 + dx, y + 0.5 + nudge.dy);
                let (limbs, head) = stick_figure(&f.move_id, time, centre, FIGURE_SIDE, false);
                for limb in limbs {
                    lines.push(Line { points: limb.iter().map(|p| pixel(p.x, p.y)).collect(), weight: FIGURE_WEIGHT });
                }
                dots.push(Dot { centre: pixel(head.centre.x, head.centre.y), radius: head.radius * cap });
                continue;
            }
            let mut still = Actor::new(rig.clone(), Pt::new(0.0, 0.0), 0.0, 0.0);
            let transform = still.transform(Xf {
                dx,
                dy: nudge.dy,
                degrees: nudge.degrees,
                ..Default::default()
            });
            still.draw(1.0, transform);
            for line in &still.lines {
                lines.push(Line {
                    points: line.points.iter().map(|p| pixel(x + p.x, y + p.y)).collect(),
                    weight: line.weight,
                });
            }
            for d in &still.dots {
                dots.push(Dot { centre: pixel(x + d.centre.x, y + d.centre.y), radius: d.radius * cap });
            }
        }
    }
    if typing {
        lines.push(cursor(&text, shown));
    }
    // Letters in motion go on top.
    for m in &moving {
        let left = m.left + pushed(&moving, m.position, m.left, m.top);
        for line in &m.actor.lines {
            lines.push(Line {
                points: line.points.iter().map(|p| pixel(left + p.x, m.top + p.y)).collect(),
                weight: line.weight,
            });
        }
        for d in &m.actor.dots {
            dots.push(Dot { centre: pixel(left + d.centre.x, m.top + d.centre.y), radius: d.radius * cap });
        }
    }
    SceneFrame { lines, dots, cap }
}

/// The typewriter's bar, just after the last character shown.
fn cursor(text: &TextLayout, shown: usize) -> Line {
    let mut x = text.words.first().and_then(|w| w.lefts.first()).copied().unwrap_or(0.0) - LETTER_STEP / 2.0;
    let mut y = 0.0f32;
    for (j, word) in text.words.iter().enumerate() {
        for (i, rig) in word.rigs.iter().enumerate() {
            if text.starts[j] + i < shown {
                x = word.lefts[i] + rig.width + LETTER_STEP / 2.0;
                y = word.row as f32 * LINE_STEP;
            }
        }
    }
    let at_x = text.origin_x + x * text.cap;
    let top = text.origin_y + y * text.cap;
    Line { points: vec![Pt::new(at_x, top), Pt::new(at_x, top + text.cap)], weight: CURSOR_WEIGHT }
}
