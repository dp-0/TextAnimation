//! The 27 letter animations. Port of scene/Animations.kt. Each takes progress 0..1; at 0 and 1 the letter is at rest.
use super::actor::{Actor, Nudge, Xf};
use super::geom::{Pt, THIN, polar};

const PI: f32 = 3.1415927;
const LEG: f32 = 0.6;

fn clamp(t: f32) -> f32 {
    t.clamp(0.0, 1.0)
}

fn smooth(t: f32) -> f32 {
    let c = clamp(t);
    c * c * (3.0 - 2.0 * c)
}

/// A single hump from 0 at `a` to 1 midway and back to 0 at `b`.
fn bump(p: f32, a: f32, b: f32) -> f32 {
    if p > a && p < b { (PI * (p - a) / (b - a)).sin() } else { 0.0 }
}

/// Rises from 0 to 1 between `a` and `b`, stays, and falls back between `c` and `d`.
fn hold(p: f32, a: f32, b: f32, c: f32, d: f32) -> f32 {
    smooth((p - a) / (b - a)) * smooth((d - p) / (d - c))
}

/// Eases between (time, value) keys.
fn track(p: f32, keys: &[(f32, f32)]) -> f32 {
    if p <= keys[0].0 {
        return keys[0].1;
    }
    for i in 1..keys.len() {
        let (t0, a) = keys[i - 1];
        let (t1, b) = keys[i];
        if p <= t1 {
            return a + (b - a) * smooth((p - t0) / (t1 - t0));
        }
    }
    keys[keys.len() - 1].1
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Animation {
    Jump, Swing, Spin, Zoom, Flip, Roll, Bounce, Stretch, Wide, Puff, Slim, Shake, Wave, Slither,
    Chomp, Split, Walk, Kick, Hello, Cheer, Fly, Helicopter, Sleep, Fall, Dive, Slide, Skip,
}

impl Animation {
    pub const ALL: [Animation; 27] = [
        Animation::Jump, Animation::Swing, Animation::Spin, Animation::Zoom, Animation::Flip,
        Animation::Roll, Animation::Bounce, Animation::Stretch, Animation::Wide, Animation::Puff,
        Animation::Slim, Animation::Shake, Animation::Wave, Animation::Slither, Animation::Chomp,
        Animation::Split, Animation::Walk, Animation::Kick, Animation::Hello, Animation::Cheer,
        Animation::Fly, Animation::Helicopter, Animation::Sleep, Animation::Fall, Animation::Dive,
        Animation::Slide, Animation::Skip,
    ];

    /// The id used in specs and the catalogue, and the word-list that names it in typed text.
    pub fn id(self) -> &'static str {
        use Animation::*;
        match self {
            Jump => "jump", Swing => "swing", Spin => "spin", Zoom => "zoom", Flip => "flip",
            Roll => "roll", Bounce => "bounce", Stretch => "stretch", Wide => "wide", Puff => "puff",
            Slim => "slim", Shake => "shake", Wave => "wave", Slither => "slither", Chomp => "chomp",
            Split => "split", Walk => "walk", Kick => "kick", Hello => "hello", Cheer => "cheer",
            Fly => "fly", Helicopter => "helicopter", Sleep => "sleep", Fall => "fall", Dive => "dive",
            Slide => "slide", Skip => "skip",
        }
    }

    pub fn of(id: &str) -> Option<Animation> {
        Animation::ALL.iter().copied().find(|a| a.id() == id)
    }

    /// The trigger words, as in the app's Animation enum. Used by the spec builder.
    #[allow(dead_code)]
    pub fn words(self) -> &'static str {
        use Animation::*;
        match self {
            Jump => "jump|jumps|jumping|hop", Swing => "swing|swings|swinging", Spin => "spin|spins|spinning|turn",
            Zoom => "big|zoom|huge", Flip => "flip|flips|flipping", Roll => "roll|rolls|rolling",
            Bounce => "bounce|bounces|bouncing", Stretch => "stretch|grow|tall", Wide => "wide|fat",
            Puff => "puff|loud|volume", Slim => "slim|thin", Shake => "shake|shaking|shiver",
            Wave => "ripple|wave|sea", Slither => "slither|snake", Chomp => "chomp|eat|bite",
            Split => "split|legs", Walk => "walk|walks|walking|run|running", Kick => "kick|kicks|kicked|kicking",
            Hello => "hello|hi|bye", Cheer => "cheer|yay|win", Fly => "fly|flies|flying|bird",
            Helicopter => "helicopter|lift", Sleep => "sleep|sleeping|nap|wait",
            Fall => "fall|falls|falling|die|kill|killed", Dive => "dive|dives|diving|swim",
            Slide => "slide|slides|sliding", Skip => "skip|skips|skipping",
        }
    }

    #[allow(dead_code)]
    /// True when `word`, with punctuation ignored, is one of this animation's trigger words.
    pub fn named_by(self, word: &str) -> bool {
        let plain: String = word.chars().filter(|c| c.is_alphabetic()).collect::<String>().to_lowercase();
        self.words().split('|').any(|w| w == plain)
    }

    /// Draws `actor` at `progress`, which runs 0..1.
    pub fn play(self, actor: &mut Actor, progress: f32) {
        let p = clamp(progress);
        use Animation::*;
        match self {
            Jump => jump(actor, p), Swing => swing(actor, p), Spin => spin(actor, p), Zoom => zoom(actor, p),
            Flip => flip(actor, p), Roll => roll(actor, p), Bounce => bounce(actor, p), Stretch => stretch(actor, p),
            Wide => wide(actor, p), Puff => puff(actor, p), Slim => slim(actor, p), Shake => shake(actor, p),
            Wave => wave(actor, p), Slither => slither(actor, p), Chomp => chomp(actor, p), Split => split(actor, p),
            Walk => walk(actor, p), Kick => kick(actor, p), Hello => hello(actor, p), Cheer => cheer(actor, p),
            Fly => fly(actor, p), Helicopter => helicopter(actor, p), Sleep => sleep(actor, p), Fall => fall(actor, p),
            Dive => dive(actor, p), Slide => slide(actor, p), Skip => skip(actor, p),
        }
    }
}

fn burst(a: &mut Actor, centre: Pt, angles: &[f32], from: f32) {
    a.burst(centre, angles, from);
}

fn jump(a: &mut Actor, p: f32) {
    let air = bump(p, 0.3, 0.75);
    let dy = -1.1 * air;
    let squash = 1.0 - 0.35 * bump(p, 0.1, 0.32) - 0.3 * bump(p, 0.73, 0.92);
    let t = a.transform(Xf { dy, scale_y: squash, py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
    if air > 0.25 {
        for x in [a.centre_x - 0.18, a.centre_x, a.centre_x + 0.18] {
            let foot = a.foot;
            a.line(&[Pt::new(x, foot + dy + 0.18), Pt::new(x, foot + dy + 0.40)], THIN);
        }
    }
}

fn swing(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let pivot = a.top - 0.5 * e;
    let degrees = 40.0 * (4.0 * PI * clamp((p - 0.15) / 0.7)).sin();
    let mv = a.transform(Xf { degrees, py: Some(pivot), ..Default::default() });
    let top_centre = mv(Pt::new(a.centre_x, a.top));
    a.draw(1.0, &mv);
    if e > 0.02 {
        a.line(&[Pt::new(a.centre_x, pivot), top_centre], THIN);
    }
    a.room(0.3 * e, 0.3 * e);
}

fn spin(a: &mut Actor, p: f32) {
    let t = a.transform(Xf { degrees: 720.0 * smooth((p - 0.1) / 0.8), ..Default::default() });
    a.draw(1.0, t);
}

fn zoom(a: &mut Actor, p: f32) {
    let k = hold(p, 0.08, 0.38, 0.65, 0.92);
    let big = 1f32.max((0.7 * a.view_width / a.width.max(0.7)).min(0.75 * a.view_height / a.height));
    let s = 1.0 + (big - 1.0) * k;
    let t = a.transform(Xf {
        dx: (a.view_centre.x - a.centre_x) * k,
        dy: (a.view_centre.y - a.centre_y) * k,
        degrees: 360.0 * smooth((p - 0.08) / 0.42),
        scale_x: s,
        scale_y: s,
        ..Default::default()
    });
    a.draw(1.0 + (s - 1.0) * 0.45, t);
    a.clear = k;
}

fn flip(a: &mut Actor, p: f32) {
    let u = clamp((p - 0.1) / 0.8);
    let t = a.transform(Xf {
        dy: -0.35 * (PI * u).sin(),
        scale_x: (4.0 * PI * smooth(u)).cos(),
        ..Default::default()
    });
    a.draw(1.0, t);
}

fn roll(a: &mut Actor, p: f32) {
    let u = clamp((p - 0.1) / 0.8);
    let k = (PI * u).sin();
    let degrees = if u < 0.5 { -360.0 * smooth(u * 2.0) } else { -360.0 + 360.0 * smooth(u * 2.0 - 1.0) };
    let t = a.transform(Xf { dx: -1.8 * k, dy: -1.3 * 1f32.min(k * 2.5), degrees, ..Default::default() });
    a.draw(1.0, t);
}

fn bounce(a: &mut Actor, p: f32) {
    let u = clamp((p - 0.1) / 0.8);
    let up = if u > 0.0 && u < 1.0 { (3.0 * PI * u).sin().abs() * (1.0 - u * 0.7) } else { 0.0 };
    let near = if u > 0.02 && u < 0.98 { 0f32.max(1.0 - up / 0.15) } else { 0.0 };
    let t = a.transform(Xf {
        dy: -1.2 * up,
        scale_x: 1.0 + 0.25 * near,
        scale_y: 1.0 - 0.3 * near,
        py: Some(a.foot),
        ..Default::default()
    });
    a.draw(1.0, t);
}

fn stretch(a: &mut Actor, p: f32) {
    let s = 1.0 + 1.2 * bump(p, 0.1, 0.65) - 0.35 * bump(p, 0.65, 0.8) + 0.12 * bump(p, 0.8, 0.95);
    let t = a.transform(Xf { scale_y: s, py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
}

fn wide(a: &mut Actor, p: f32) {
    let k = bump(p, 0.1, 0.9);
    let t = a.transform(Xf { scale_x: 1.0 + 1.6 * k, ..Default::default() });
    a.draw(1.0 + 0.5 * k, t);
    let room = (0.8 * a.width + 0.12) * k;
    a.room(room, room);
}

fn puff(a: &mut Actor, p: f32) {
    let k = bump(p, 0.1, 0.9);
    let s = 1.0 + 0.6 * k + 0.07 * (p * 40.0).sin() * k;
    let t = a.transform(Xf { scale_x: s, scale_y: s, ..Default::default() });
    a.draw(1.0 + 0.6 * k, t);
    let room = (0.3 * a.width + 0.2) * k;
    a.room(room, room);
}

fn slim(a: &mut Actor, p: f32) {
    let k = bump(p, 0.1, 0.9);
    let t = a.transform(Xf {
        scale_x: 1.0 - 0.75 * k,
        scale_y: 1.0 + 0.3 * k,
        py: Some(a.foot),
        ..Default::default()
    });
    a.draw(1.0 - 0.75 * k, t);
}

fn shake(a: &mut Actor, p: f32) {
    let k = bump(p, 0.1, 0.9);
    let t = a.transform(Xf {
        dx: 0.13 * (p * 60.0).sin() * k,
        degrees: 10.0 * (p * 47.0).sin() * k,
        ..Default::default()
    });
    a.draw(1.0, t);
}

fn wave(a: &mut Actor, p: f32) {
    let k = bump(p, 0.05, 0.95);
    a.draw(1.0, move |it: Pt| Pt::new(it.x, it.y + 0.22 * (2.0 * PI * (it.x * 1.2 + it.y * 0.3 - p * 3.0)).sin() * k));
}

fn slither(a: &mut Actor, p: f32) {
    let k = bump(p, 0.05, 0.95);
    a.draw(1.0, move |it: Pt| Pt::new(it.x + 0.24 * (2.0 * PI * (it.y * 1.1 - p * 3.0)).sin() * k, it.y));
}

fn chomp(a: &mut Actor, p: f32) {
    let u = clamp((p - 0.1) / 0.8);
    let k = if u > 0.0 && u < 1.0 { (3.0 * PI * u).sin().abs() } else { 0.0 };
    let (cy, height, width) = (a.centre_y, a.height, a.width);
    a.draw(1.0, move |it: Pt| {
        // The two halves part like jaws, hinged on the left.
        let side = ((it.y - cy) / (0.2 * height)).clamp(-1.0, 1.0);
        Pt::new(it.x, it.y + side * 0.42 * k * (it.x + 0.15) / (width + 0.15))
    });
}

/// The letter lifted and a little smaller, with room for legs below. Returns where the two hips are.
fn on_legs(a: &mut Actor, e: f32, dx: f32, dy: f32, degrees: f32) -> (Pt, Pt) {
    let foot = a.foot;
    let bottom = foot - LEG * e;
    let t = a.transform(Xf {
        dx,
        dy: bottom - foot + dy,
        degrees,
        scale_x: 1.0 - 0.1 * e,
        scale_y: 1.0 - 0.2 * e,
        py: Some(foot),
        ..Default::default()
    });
    a.draw(1.0 - 0.1 * e, t);
    (
        Pt::new(a.centre_x - 0.17 + dx, bottom + dy),
        Pt::new(a.centre_x + 0.17 + dx, bottom + dy),
    )
}

fn split(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let k = bump(p, 0.25, 0.85);
    let (left, right) = on_legs(a, e, 0.0, LEG * 0.8 * k * e, 0.0);
    if e > 0.02 {
        let foot = a.foot;
        for (hip, side) in [(left, -1.0f32), (right, 1.0)] {
            a.line(&[hip, Pt::new(hip.x + side * (0.05 + 0.75 * k) * e, foot)], 0.7);
        }
    }
    a.room(0.65 * k + 0.12 * e, 0.65 * k + 0.12 * e);
}

fn walk(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let u = clamp((p - 0.15) / 0.7);
    let dx = 0.35 * (2.0 * PI * u).sin();
    let (left, right) = on_legs(a, e, dx, -0.07 * (8.0 * PI * u).sin().abs() * e, 0.0);
    if e > 0.02 {
        let foot = a.foot;
        for (i, hip) in [left, right].into_iter().enumerate() {
            let phase = 8.0 * PI * u + i as f32 * PI;
            a.line(&[hip, Pt::new(hip.x + 0.3 * phase.sin() * e, foot - 0.18 * 0f32.max(phase.cos()) * e)], 0.7);
        }
    }
    a.room(0.5 * e, 0.5 * e);
}

fn kick(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.82, 1.0);
    // The kicking leg: down, drawn back, swung through, lowered.
    let angle = track(p, &[(0.2, 90.0), (0.42, 145.0), (0.45, 145.0), (0.55, -5.0), (0.7, -5.0), (0.85, 90.0)]);
    let reach = hold(p, 0.45, 0.55, 0.7, 0.85);
    let (standing, kicking) = on_legs(a, e, 0.0, 0.0, -20.0 * reach);
    if e > 0.02 {
        let foot = a.foot;
        a.line(&[standing, Pt::new(standing.x, foot)], 0.7);
        a.line(&[kicking, polar(kicking, angle, LEG * e + 0.35 * reach)], 0.7);
    }
    a.room(0.2 * e, 0.45 * e);
    let hit = hold(p, 0.52, 0.63, 0.7, 0.95);
    a.next = Nudge {
        dx: 0.75 * hit,
        dy: -0.7 * hit * (1.0 - 0.6 * smooth((p - 0.63) / 0.1)),
        degrees: 50.0 * hit,
    };
    if p > 0.53 && p < 0.68 {
        let at = Pt::new(a.width + 0.65, a.foot - 0.45);
        burst(a, at, &[-100.0, -55.0, -10.0, 35.0], 0.2);
    }
}

fn hello(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let t = a.transform(Xf { degrees: 6.0 * (p * 25.0).sin() * e, py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
    if e > 0.02 {
        let shoulder = a.joint(a.width, a.centre_y);
        let elbow = polar(shoulder, -15.0, 0.28 * e);
        a.line(&[shoulder, elbow], 0.7);
        a.line(&[elbow, polar(elbow, -75.0 + 35.0 * (p * 32.0).sin(), 0.38 * e)], 0.7);
        let other = a.joint(0.0, a.centre_y);
        a.line(&[other, polar(other, 125.0, 0.4 * e)], 0.7);
    }
    a.room(0.35 * e, 0.55 * e);
}

fn cheer(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let up = (3.0 * PI * clamp((p - 0.2) / 0.6)).sin().abs() * e;
    let dy = -0.4 * up;
    let t = a.transform(Xf { dy, ..Default::default() });
    a.draw(1.0, t);
    if e > 0.02 {
        for side in [-1.0f32, 1.0] {
            let joined = a.joint(if side < 0.0 { 0.0 } else { a.width }, a.centre_y);
            let shoulder = Pt::new(joined.x, joined.y + dy);
            let elbow = polar(shoulder, -90.0 + side * 75.0, 0.4 * e);
            a.line(&[shoulder, elbow], 0.7);
            a.line(&[elbow, polar(elbow, -90.0 + side * (30.0 - 18.0 * up), 0.45 * e)], 0.7);
        }
    }
    a.room(0.55 * e, 0.55 * e);
}

fn fly(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let dy = -1.0 * hold(p, 0.2, 0.45, 0.65, 0.9) - 0.1 * (p * 38.0).sin() * e;
    let dx = 0.35 * (2.0 * PI * clamp((p - 0.2) / 0.7)).sin();
    let t = a.transform(Xf { dx, dy, ..Default::default() });
    a.draw(1.0, t);
    if e > 0.02 {
        let beat = (p * 38.0).sin();
        for side in [-1.0f32, 1.0] {
            let joined = a.joint(if side < 0.0 { 0.0 } else { a.width }, a.centre_y);
            let root = Pt::new(joined.x + dx, joined.y + dy);
            let elbow = Pt::new(root.x + side * 0.32 * e, root.y - (0.12 + 0.3 * beat) * e);
            let tip = Pt::new(elbow.x + side * 0.3 * e, elbow.y + (0.14 - 0.2 * beat) * e);
            a.line(&[root, elbow], 0.55);
            a.line(&[elbow, tip], 0.4);
        }
    }
    a.room(0.55 * e, 0.55 * e);
}

fn helicopter(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.2, 0.8, 1.0);
    let k = hold(p, 0.25, 0.55, 0.65, 0.92);
    let dy = -1.0 * k;
    let t = a.transform(Xf { dy, degrees: 8.0 * (p * 20.0).sin() * k, ..Default::default() });
    a.draw(1.0, t);
    if e > 0.02 {
        let hub = Pt::new(a.centre_x, a.top + dy - 0.33 * e);
        let start = Pt::new(a.centre_x, a.top + dy);
        a.line(&[start, hub], 0.4);
        let half = 0.65 * e * (p * 55.0).cos().abs() + 0.08 * e;
        a.line(&[Pt::new(hub.x - half, hub.y), Pt::new(hub.x + half, hub.y)], 0.55);
    }
}

fn sleep(a: &mut Actor, p: f32) {
    let k = hold(p, 0.05, 0.35, 0.75, 0.98);
    let t = a.transform(Xf { degrees: 78.0 * k, px: Some(a.width), py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
    for (i, at) in [0.35f32, 0.48, 0.61].into_iter().enumerate() {
        if p > at && p < 0.85 {
            let x = a.width + 0.15 + i as f32 * 0.28;
            let y = a.top - 0.05 - i as f32 * 0.28;
            let s = 0.12 + 0.05 * i as f32;
            a.line(&[Pt::new(x, y), Pt::new(x + s, y), Pt::new(x, y + s), Pt::new(x + s, y + s)], THIN);
        }
    }
    a.room(0.0, a.height * k);
}

fn fall(a: &mut Actor, p: f32) {
    let wobble = 9.0 * (p * 45.0).sin() * bump(p, 0.05, 0.3);
    let down = smooth((p - 0.28) / 0.2) * (1.0 - smooth((p - 0.75) / 0.2));
    let t = a.transform(Xf { degrees: wobble + 90.0 * down, px: Some(a.width), py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
    a.room(0.0, a.height * down);
    if p > 0.48 && p < 0.62 {
        let at = Pt::new(a.width + a.height * 0.6, a.foot - 0.15);
        burst(a, at, &[-130.0, -90.0, -50.0], 0.3);
    }
}

fn dive(a: &mut Actor, p: f32) {
    let dx = track(p, &[(0.1, 0.0), (0.3, -0.9), (0.48, -0.45), (0.64, 0.0)]);
    let dy = track(p, &[(0.1, 0.0), (0.3, -1.3), (0.48, -1.7), (0.64, 0.55), (0.72, 1.2), (0.9, 0.0)]);
    // Head first into the water, then surfaces upright.
    let degrees = if p > 0.72 { 0.0 } else { track(p, &[(0.1, 0.0), (0.3, 45.0), (0.48, 120.0), (0.64, 180.0)]) };
    let t = a.transform(Xf { dx, dy, degrees, ..Default::default() });
    a.draw(1.0, t);
    if p > 0.1 && p < 0.95 {
        let count = ((a.width + 2.6) / 0.1) as usize + 1;
        let foot = a.foot;
        let water: Vec<Pt> = (0..count)
            .map(|i| Pt::new(-1.3 + i as f32 * 0.1, foot + 0.24 + 0.05 * (i as f32 * 0.9 + p * 30.0).sin()))
            .collect();
        a.line(&water, THIN);
    }
    if p > 0.64 && p < 0.8 {
        let spread = (p - 0.64) / 0.16;
        let at = Pt::new(a.centre_x, a.foot + 0.2);
        burst(a, at, &[-150.0, -115.0, -65.0, -30.0], 0.35 + 0.25 * spread);
    }
}

/// A chute that starts high on the left and drops into the letter's place.
fn chute(u: f32) -> Pt {
    Pt::new(
        (1.0 - u) * (1.0 - u) * -1.6 + 2.0 * u * (1.0 - u) * -0.1,
        (1.0 - u) * (1.0 - u) * -2.3 + 2.0 * u * (1.0 - u) * -2.0,
    )
}

fn slide(a: &mut Actor, p: f32) {
    let (dx, dy, degrees) = if p < 0.3 {
        // Hops up to the top of the chute.
        let up = smooth((p - 0.05) / 0.2);
        (chute(0.0).x * up, chute(0.0).y * up - 0.5 * (PI * up).sin(), -40.0 * up)
    } else {
        let at = chute(smooth((p - 0.35) / 0.4));
        let degrees = -40.0 * (1.0 - smooth((p - 0.6) / 0.2)) + 8.0 * bump(p, 0.72, 0.9);
        (at.x, at.y, degrees)
    };
    let t = a.transform(Xf { dx, dy, degrees, py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
    if p > 0.08 && p < 0.88 {
        let (cx, foot) = (a.centre_x, a.foot);
        let mut path: Vec<Pt> = (0..=20)
            .map(|i| {
                let it = chute(i as f32 / 20.0);
                Pt::new(cx + it.x, foot + 0.14 + it.y)
            })
            .collect();
        path.push(Pt::new(cx + a.width / 2.0 + 0.2, foot + 0.14));
        a.line(&path, THIN);
    }
    if p > 0.42 && p < 0.68 {
        let (cx, cy) = (a.centre_x, a.centre_y);
        for k in [0.2f32, 0.5, 0.8] {
            a.line(
                &[Pt::new(cx + dx - 0.8, cy + dy + k - 0.8), Pt::new(cx + dx - 0.52, cy + dy + k - 0.66)],
                THIN,
            );
        }
    }
}

fn skip(a: &mut Actor, p: f32) {
    let e = hold(p, 0.0, 0.18, 0.82, 1.0);
    let below = (clamp((p - 0.18) / 0.64) * 3.0 * 2.0 * PI).cos(); // 1 while the rope passes under the feet.
    let hop = if p > 0.18 && p < 0.82 { -0.55 * 0f32.max(below) * 0f32.max(below) } else { 0.0 };
    let t = a.transform(Xf { dy: hop, scale_y: 1.0 - 0.2 * e, py: Some(a.foot), ..Default::default() });
    a.draw(1.0, t);
    if e > 0.5 {
        let from = -0.32;
        let to = a.width + 0.32;
        let middle = a.centre_y + (a.height * 0.75 + 0.3) * below;
        let cy = a.centre_y;
        let rope: Vec<Pt> = (0..=20)
            .map(|i| {
                let s = i as f32 / 20.0;
                let y = cy * ((1.0 - s) * (1.0 - s) + s * s) + 2.0 * (1.0 - s) * s * (2.0 * middle - cy);
                Pt::new(from + (to - from) * s, y)
            })
            .collect();
        a.line(&rope, THIN);
    }
    a.room(0.3 * e, 0.3 * e);
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::scene::glyphs::rig_for;

    fn points_of(actor: &Actor) -> Vec<Pt> {
        actor.lines.iter().flat_map(|l| l.points.iter().copied()).collect()
    }

    #[test]
    fn every_animation_rests_at_progress_0_and_1() {
        for animation in Animation::ALL {
            for character in ['A', 'h', 'g'] {
                let rig = rig_for(character).unwrap().clone();
                let mut plain = Actor::new(rig.clone(), Pt::new(0.0, 0.0), 10.0, 10.0);
                plain.draw(1.0, |p| p);
                let rest = points_of(&plain);
                for progress in [0.0f32, 1.0] {
                    let mut moved = Actor::new(rig.clone(), Pt::new(0.0, 0.0), 10.0, 10.0);
                    animation.play(&mut moved, progress);
                    let got: Vec<Pt> = points_of(&moved);
                    // Helper lines drawn at rest are allowed to be absent; every resting stroke point must match.
                    for (i, p) in rest.iter().enumerate().take(got.len()) {
                        assert!(
                            (p.x - got[i].x).abs() < 1e-3 && (p.y - got[i].y).abs() < 1e-3,
                            "{:?} at {progress} moved {character}: {:?} vs {:?}",
                            animation,
                            p,
                            got[i]
                        );
                    }
                }
            }
        }
    }

    #[test]
    fn library_has_27_animations_with_unique_ids() {
        let mut ids: Vec<&str> = Animation::ALL.iter().map(|a| a.id()).collect();
        ids.sort();
        ids.dedup();
        assert_eq!(ids.len(), 27);
        assert_eq!(Animation::of("jump"), Some(Animation::Jump));
    }
}
