//! The stick-man: its moves, the canvas stick-man that plays letter animations, and the one used inside text.
//! Port of scene/Stickers.kt.
use super::actor::Actor;
use super::animations::Animation;
use super::geom::{Dot, Line, Pt, polar};
use super::glyphs::Rig;
use crate::spec::{Sticker, StickMove};
use std::f32::consts::PI;

pub const STICKER_LOOP_MS: i64 = 1200;
/// A letter animation on the canvas: how long it plays, and how often it starts again.
pub const STICKER_PLAY_MS: i64 = 2000;
pub const STICKER_REPEAT_MS: i64 = 3000;

const STROKE: f32 = 0.06;
const HEAD: f32 = 0.12;
const ARM: f32 = 0.17;
const LEG: f32 = 0.19;

/// A stick-man standing in for a character: its slot width and height in cap heights, and its stroke weight.
pub const FIGURE_WIDTH: f32 = 0.8;
pub const FIGURE_SIDE: f32 = 1.06;
pub const FIGURE_WEIGHT: f32 = 0.6;

/// One sticker at one moment, in pixels.
pub struct StickerFrame {
    pub lines: Vec<Line>,
    pub dots: Vec<Dot>,
    pub stroke: f32,
}

fn side_of(sticker: &Sticker, width: u32, height: u32) -> f32 {
    sticker.size as f32 * width.min(height) as f32
}

pub fn sticker_frame(sticker: &Sticker, time_ms: i64, width: u32, height: u32) -> StickerFrame {
    let side = side_of(sticker, width, height);
    let centre = Pt::new(sticker.x as f32 * width as f32, sticker.y as f32 * height as f32);
    if let Some(animation) = sticker.animation.as_deref().and_then(Animation::of) {
        return animated(sticker, animation, time_ms, centre, side, width, height);
    }
    let (limbs, head) = stick_figure(&sticker.move_id, time_ms, centre, side, sticker.flipped);
    StickerFrame {
        lines: limbs.into_iter().map(|points| Line { points, weight: 1.0 }).collect(),
        dots: vec![head],
        stroke: side * STROKE,
    }
}

/// The canvas stick-man playing a letter animation, then resting until it starts again.
fn animated(
    sticker: &Sticker,
    animation: Animation,
    time_ms: i64,
    centre: Pt,
    side: f32,
    width: u32,
    height: u32,
) -> StickerFrame {
    let rig = stick_rig();
    let cap = side / FIGURE_SIDE;
    let mirror = if sticker.flipped { -1.0 } else { 1.0 };
    let view_centre = Pt::new(
        (width as f32 / 2.0 - centre.x) * mirror / cap + rig.width / 2.0,
        (height as f32 / 2.0 - centre.y) / cap + 0.5,
    );
    let mut actor = Actor::new(rig.clone(), view_centre, width as f32 / cap, height as f32 / cap);
    let progress = (time_ms % STICKER_REPEAT_MS) as f32 / STICKER_PLAY_MS as f32;
    animation.play(&mut actor, progress);
    let pixel = |p: Pt| Pt::new(centre.x + (p.x - rig.width / 2.0) * mirror * cap, centre.y + (p.y - 0.5) * cap);
    StickerFrame {
        lines: actor
            .lines
            .iter()
            .map(|l| Line { points: l.points.iter().map(|p| pixel(*p)).collect(), weight: l.weight })
            .collect(),
        dots: actor
            .dots
            .iter()
            .map(|d| Dot { centre: pixel(d.centre), radius: d.radius * cap })
            .collect(),
        // The body's weight then gives the same stroke as the other moves.
        stroke: side * STROKE / FIGURE_WEIGHT,
    }
}

/// The stick-man standing still, as a character the letter animations can move.
pub fn stick_rig() -> Rig {
    let (lines, head) = stick_man(None, 0.0, 0.0);
    let placed = |p: Pt| Pt::new(FIGURE_WIDTH / 2.0 + p.x * FIGURE_SIDE, 0.5 + p.y * FIGURE_SIDE);
    Rig {
        width: FIGURE_WIDTH,
        strokes: lines.iter().map(|l| l.iter().map(|p| placed(*p)).collect()).collect(),
        head: Some(Dot { centre: placed(head), radius: HEAD * FIGURE_SIDE }),
        weight: FIGURE_WEIGHT,
    }
}

/// The limbs and head of a stick-man filling a square of `side` around `centre`.
pub fn stick_figure(move_id: &str, time_ms: i64, centre: Pt, side: f32, flipped: bool) -> (Vec<Vec<Pt>>, Dot) {
    let phase = (time_ms % STICKER_LOOP_MS) as f32 / STICKER_LOOP_MS as f32;
    let wave = (2.0 * PI * phase).sin();
    // Twice a loop, and starting at its peak.
    let beat = (4.0 * PI * phase).cos();
    let mv = StickMove::of(move_id).unwrap_or(StickMove::Wave);
    let (lines, head) = stick_man(Some(mv), wave, beat);
    let mirror = if flipped { -1.0 } else { 1.0 };
    let placed = |p: Pt| Pt::new(centre.x + p.x * mirror * side, centre.y + p.y * side);
    (
        lines.iter().map(|l| l.iter().map(|p| placed(*p)).collect()).collect(),
        Dot { centre: placed(head), radius: HEAD * side },
    )
}

/// The angles of a limb's two halves; 0 points right and 90 down.
#[derive(Clone, Copy)]
struct Limb {
    upper: f32,
    lower: f32,
}

impl Limb {
    fn from(self, joint: Pt, length: f32) -> Vec<Pt> {
        let middle = polar(joint, self.upper, length);
        vec![joint, middle, polar(middle, self.lower, length)]
    }
}

/// Limb lines and the head's centre, in a box from -0.5 to 0.5 with the figure facing right.
fn stick_man(mv: Option<StickMove>, wave: f32, beat: f32) -> (Vec<Vec<Pt>>, Pt) {
    let mut dx = 0.0f32;
    let mut dy = 0.0f32;
    let mut sway = 0.0f32;
    let mut hip_y = 0.12f32;
    let mut left_arm = Limb { upper: 120.0, lower: 100.0 };
    let mut right_arm = Limb { upper: 60.0, lower: 80.0 };
    let mut left_leg = Limb { upper: 105.0, lower: 95.0 };
    let mut right_leg = Limb { upper: 75.0, lower: 85.0 };
    match mv {
        None => {}
        Some(StickMove::Wave) => right_arm = Limb { upper: -30.0, lower: -90.0 + 35.0 * beat },
        Some(StickMove::Dance) => {
            dx = 0.06 * wave;
            dy = -0.04 * wave.abs();
            left_arm = Limb { upper: 200.0 + 30.0 * wave, lower: 260.0 + 30.0 * wave };
            right_arm = Limb { upper: -20.0 + 30.0 * wave, lower: -80.0 + 30.0 * wave };
            left_leg = Limb { upper: 105.0 + 10.0 * wave, lower: 95.0 };
            right_leg = Limb { upper: 75.0 + 10.0 * wave, lower: 85.0 };
        }
        Some(StickMove::Run) => {
            dy = -0.03 * wave.abs();
            left_leg = Limb { upper: 90.0 + 40.0 * wave, lower: 120.0 + 40.0 * wave + 20.0 * wave.abs() };
            right_leg = Limb { upper: 90.0 - 40.0 * wave, lower: 120.0 - 40.0 * wave + 20.0 * wave.abs() };
            left_arm = Limb { upper: 90.0 - 45.0 * wave, lower: 30.0 - 45.0 * wave };
            right_arm = Limb { upper: 90.0 + 45.0 * wave, lower: 30.0 + 45.0 * wave };
        }
        Some(StickMove::Jump) => {
            let air = 0f32.max(wave);
            let crouch = 0f32.max(-wave);
            dy = -0.2 * air + 0.05 * crouch;
            left_arm = Limb { upper: 120.0 + 100.0 * air, lower: 100.0 + 150.0 * air };
            right_arm = Limb { upper: 60.0 - 100.0 * air, lower: 80.0 - 150.0 * air };
            left_leg = Limb { upper: 105.0 + 30.0 * crouch, lower: 95.0 - 30.0 * crouch };
            right_leg = Limb { upper: 75.0 - 30.0 * crouch, lower: 85.0 + 30.0 * crouch };
        }
        Some(StickMove::Point) => right_arm = Limb { upper: -5.0 + 8.0 * wave, lower: -5.0 + 8.0 * wave },
        Some(StickMove::Clap) => {
            let open = (1.0 + beat) / 2.0;
            left_arm = Limb { upper: 130.0, lower: -50.0 - 60.0 * open };
            right_arm = Limb { upper: 50.0, lower: 230.0 + 60.0 * open };
        }
        Some(StickMove::Sit) => {
            sway = 0.03 * wave;
            hip_y = 0.18;
            left_leg = Limb { upper: 5.0, lower: 90.0 + 15.0 * wave };
            right_leg = Limb { upper: -5.0, lower: 90.0 - 15.0 * wave };
        }
    }
    let neck = Pt::new(dx + sway, -0.19 + dy);
    let shoulder = Pt::new(neck.x, neck.y + 0.04);
    let hip = Pt::new(dx, hip_y + dy);
    let lines = vec![
        vec![neck, hip],
        left_arm.from(shoulder, ARM),
        right_arm.from(shoulder, ARM),
        left_leg.from(hip, LEG),
        right_leg.from(hip, LEG),
    ];
    (lines, Pt::new(neck.x, neck.y - HEAD))
}
