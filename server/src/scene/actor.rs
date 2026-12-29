//! The letter being animated: its strokes, head and the room it needs. Port of scene/Actor.kt.
use super::geom::{Dot, Line, Pt, THIN, distance, polar, resample, length};
use super::glyphs::Rig;

/// Extra motion for the letter right after an animated one.
#[derive(Clone, Copy, Debug, Default)]
pub struct Nudge {
    pub dx: f32,
    pub dy: f32,
    pub degrees: f32,
}

/// A transform: scale about (px, py), turn about the same point, then move. None means the letter's centre.
#[derive(Clone, Copy, Debug)]
pub struct Xf {
    pub dx: f32,
    pub dy: f32,
    pub degrees: f32,
    pub scale_x: f32,
    pub scale_y: f32,
    pub px: Option<f32>,
    pub py: Option<f32>,
}

impl Default for Xf {
    fn default() -> Self {
        Xf { dx: 0.0, dy: 0.0, degrees: 0.0, scale_x: 1.0, scale_y: 1.0, px: None, py: None }
    }
}

pub struct Actor {
    head: Option<Dot>,
    thickness: f32,
    strokes: Vec<Vec<Pt>>,
    pub width: f32,
    pub top: f32,
    pub foot: f32,
    pub height: f32,
    pub centre_x: f32,
    pub centre_y: f32,
    pub lines: Vec<Line>,
    pub dots: Vec<Dot>,
    pub room_left: f32,
    pub room_right: f32,
    /// 0..1: how far every other letter is pushed off the canvas.
    pub clear: f32,
    pub next: Nudge,
    pub view_centre: Pt,
    pub view_width: f32,
    pub view_height: f32,
}

impl Actor {
    pub fn new(rig: Rig, view_centre: Pt, view_width: f32, view_height: f32) -> Self {
        let head = rig.head;
        let strokes: Vec<Vec<Pt>> = rig
            .strokes
            .iter()
            .map(|s| if length(s) > 0.05 { resample(s, 33) } else { s.clone() })
            .collect();
        let stroke_top = strokes
            .iter()
            .flat_map(|s| s.iter().map(|p| p.y))
            .fold(f32::MAX, f32::min);
        let head_top = head.map(|h| h.centre.y - h.radius).unwrap_or(f32::MAX);
        let top = if stroke_top == f32::MAX && head_top == f32::MAX {
            0.0
        } else {
            stroke_top.min(head_top)
        };
        let foot = strokes.iter().flat_map(|s| s.iter().map(|p| p.y)).fold(f32::MIN, f32::max);
        let foot = if foot == f32::MIN { 0.0 } else { foot };
        let height = (foot - top).max(0.01);
        let width = rig.width;
        Actor {
            head,
            thickness: rig.weight,
            strokes,
            width,
            top,
            foot,
            height,
            centre_x: width / 2.0,
            centre_y: (top + foot) / 2.0,
            lines: Vec::new(),
            dots: Vec::new(),
            room_left: 0.0,
            room_right: 0.0,
            clear: 0.0,
            next: Nudge::default(),
            view_centre,
            view_width,
            view_height,
        }
    }

    pub fn room(&mut self, left: f32, right: f32) {
        self.room_left = left;
        self.room_right = right;
    }

    /// Returns a function that applies the transform to a point.
    pub fn transform(&self, t: Xf) -> impl Fn(Pt) -> Pt + use<> {
        let px = t.px.unwrap_or(self.centre_x);
        let py = t.py.unwrap_or(self.centre_y);
        let radians = (t.degrees as f64).to_radians();
        let c = radians.cos() as f32;
        let s = radians.sin() as f32;
        move |p: Pt| {
            let x = (p.x - px) * t.scale_x;
            let y = (p.y - py) * t.scale_y;
            Pt::new(px + t.dx + x * c - y * s, py + t.dy + x * s + y * c)
        }
    }

    /// Draws the letter's own strokes (and head), each point passed through `change`.
    pub fn draw(&mut self, weight: f32, change: impl Fn(Pt) -> Pt) {
        let thickness = self.thickness;
        let new_lines: Vec<Line> = self
            .strokes
            .iter()
            .map(|stroke| Line { points: stroke.iter().map(|p| change(*p)).collect(), weight: weight * thickness })
            .collect();
        self.lines.extend(new_lines);
        if let Some(head) = self.head {
            let centre = change(head.centre);
            // The head swells and shrinks with the body around it.
            let across = distance(centre, change(Pt::new(head.centre.x + head.radius, head.centre.y)));
            let down = distance(centre, change(Pt::new(head.centre.x, head.centre.y + head.radius)));
            self.dots.push(Dot { centre, radius: (across + down) / 2.0 });
        }
    }

    pub fn line(&mut self, points: &[Pt], weight: f32) {
        self.lines.push(Line { points: points.to_vec(), weight });
    }

    /// Short strokes flying out from `centre`.
    pub fn burst(&mut self, centre: Pt, angles: &[f32], from: f32) {
        for angle in angles {
            let a = polar(centre, *angle, from);
            let b = polar(centre, *angle, from + 0.22);
            self.line(&[a, b], THIN);
        }
    }

    /// The point of the letter closest to (x, y), where a limb or wing joins it.
    pub fn joint(&self, x: f32, y: f32) -> Pt {
        let target = Pt::new(x, y);
        self.strokes
            .iter()
            .flatten()
            .copied()
            .min_by(|a, b| distance(*a, target).total_cmp(&distance(*b, target)))
            .unwrap_or(target)
    }
}
