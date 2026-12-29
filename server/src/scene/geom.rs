//! Points, lines and dots, in cap heights unless a caller says otherwise.

#[derive(Clone, Copy, Debug, PartialEq, Default)]
pub struct Pt {
    pub x: f32,
    pub y: f32,
}

impl Pt {
    pub const fn new(x: f32, y: f32) -> Self {
        Pt { x, y }
    }
}

/// Weight of helper lines (ropes, water, marks) relative to a letter stroke.
pub const THIN: f32 = 0.18;

#[derive(Clone, Debug)]
pub struct Line {
    pub points: Vec<Pt>,
    pub weight: f32,
}

#[derive(Clone, Copy, Debug)]
pub struct Dot {
    pub centre: Pt,
    pub radius: f32,
}

/// The point `length` from `from` at `degrees`: 0 points right, 90 down, -90 up.
pub fn polar(from: Pt, degrees: f32, length: f32) -> Pt {
    let radians = (degrees as f64).to_radians();
    Pt::new(from.x + length * radians.cos() as f32, from.y + length * radians.sin() as f32)
}

pub fn distance(a: Pt, b: Pt) -> f32 {
    (a.x - b.x).hypot(a.y - b.y)
}

pub fn length(line: &[Pt]) -> f32 {
    line.windows(2).map(|w| distance(w[0], w[1])).sum()
}

/// `count` points spread evenly along `line`, so that a stroke can bend.
pub fn resample(line: &[Pt], count: usize) -> Vec<Pt> {
    let total = length(line);
    (0..count)
        .map(|i| {
            let mut remaining = total * i as f32 / (count - 1) as f32;
            let mut segment = 0;
            while segment + 2 < line.len() && remaining > distance(line[segment], line[segment + 1]) {
                remaining -= distance(line[segment], line[segment + 1]);
                segment += 1;
            }
            let a = line[segment];
            let b = line[segment + 1];
            let span = distance(a, b);
            let f = if span == 0.0 { 0.0 } else { (remaining / span).min(1.0) };
            Pt::new(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
        })
        .collect()
}
