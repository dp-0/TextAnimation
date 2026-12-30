//! Draws the frames with tiny-skia and writes the video (MP4, WebM, or GIF) through the ffmpeg command.
//! The text is drawn as a layer. A transparent background keeps that layer's alpha (WebM only).
use crate::scene::geom::Pt;
use crate::scene::layout::{STROKE_WIDTH, scene_frame};
use crate::scene::stick::sticker_frame;
use crate::spec::{Background, Spec, parse_color, segment_spec};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use tiny_skia::{Color, FillRule, LineCap, LineJoin, Paint, PathBuilder, Pixmap, PixmapPaint, Stroke, Transform};

pub const FPS: i64 = 15;

/// Canvas size in pixels for the export sizes the app offers.
pub fn dimensions(size: Option<&str>) -> (u32, u32) {
    match size.unwrap_or("square") {
        "portrait" => (720, 1280),
        "landscape" => (1280, 720),
        _ => (720, 720),
    }
}

pub fn frame_count(duration_ms: i64) -> i64 {
    ((duration_ms * FPS + 999) / 1000).max(1)
}

fn frame_time(index: i64) -> i64 {
    index * 1000 / FPS
}

/// Renders a job in a worker thread, because drawing is CPU-heavy.
pub async fn render(spec: Spec, output: PathBuf) -> Result<(), String> {
    tokio::task::spawn_blocking(move || render_blocking(&spec, &output))
        .await
        .map_err(|e| format!("render task stopped: {e}"))?
}

/// The solid colour behind the text, or None when the output keeps its alpha.
fn background_of(spec: &Spec) -> Option<&str> {
    match &spec.background {
        None => Some(&spec.style.background),
        Some(Background::Color { value }) => Some(value),
        Some(Background::None) => None,
    }
}

fn render_blocking(spec: &Spec, output: &Path) -> Result<(), String> {
    let (width, height) = dimensions(spec.size.as_deref());
    let canvas = match background_of(spec) {
        Some(hex) => {
            let (r, g, b) = parse_color(hex)?;
            let mut pixmap = Pixmap::new(width, height).ok_or("the canvas size is not allowed")?;
            pixmap.fill(Color::from_rgba8(r, g, b, 255));
            Some(pixmap)
        }
        None => None,
    };
    let format = spec.format.as_deref().unwrap_or("mp4");
    let mut encoder = Encoder::start(format, output, width, height, canvas.is_none())?;
    for index in 0..frame_count(spec.duration_ms) {
        let time = frame_time(index);
        let mut layer = Pixmap::new(width, height).ok_or("the canvas size is not allowed")?;
        draw_text_layer(spec, time, width, height, &mut layer)?;
        let pixels = match &canvas {
            None => demultiply(layer.data()),
            Some(canvas) => {
                let mut frame = canvas.clone();
                frame.draw_pixmap(0, 0, layer.as_ref(), &PixmapPaint::default(), Transform::identity(), None);
                frame.data().to_vec()
            }
        };
        encoder.write(&pixels)?;
    }
    encoder.finish()
}

/// Premultiplied pixels to straight alpha, which is what ffmpeg and the gif crate expect.
fn demultiply(premultiplied: &[u8]) -> Vec<u8> {
    let mut out = premultiplied.to_vec();
    for px in out.chunks_exact_mut(4) {
        let a = px[3] as u32;
        if a > 0 && a < 255 {
            for c in &mut px[0..3] {
                *c = ((*c as u32 * 255 + a / 2) / a).min(255) as u8;
            }
        }
    }
    out
}

/// Draws the text (or the timeline entry playing at this time) and the stickers into `pixmap`.
fn draw_text_layer(spec: &Spec, time: i64, width: u32, height: u32, pixmap: &mut Pixmap) -> Result<(), String> {
    let (r, g, b) = parse_color(&spec.style.color)?;
    let mut paint = Paint::default();
    paint.anti_alias = true;
    paint.set_color_rgba8(r, g, b, 255);

    if spec.timeline.is_empty() {
        draw_scene(spec, time, width, height, pixmap, &paint);
    } else if let Some(segment) = spec.timeline.iter().find(|s| s.from_ms <= time && time < s.to_ms) {
        let layer = segment_spec(spec, segment);
        draw_scene(&layer, time - segment.from_ms, width, height, pixmap, &paint);
    }
    for sticker in &spec.stickers {
        let frame = sticker_frame(sticker, time, width, height);
        for line in &frame.lines {
            stroke_points(pixmap, &paint, &line.points, frame.stroke * line.weight);
        }
        for dot in &frame.dots {
            fill_circle(pixmap, &paint, dot.centre, dot.radius);
        }
    }
    Ok(())
}

fn draw_scene(spec: &Spec, time: i64, width: u32, height: u32, pixmap: &mut Pixmap, paint: &Paint) {
    let frame = scene_frame(spec, time, width, height);
    for line in &frame.lines {
        stroke_points(pixmap, paint, &line.points, STROKE_WIDTH * line.weight * frame.cap);
    }
    for dot in &frame.dots {
        fill_circle(pixmap, paint, dot.centre, dot.radius);
    }
}

/// The video/GIF encoder through ffmpeg. Frames arrive as straight RGBA.
struct Encoder {
    child: Child,
}

impl Encoder {
    fn start(format: &str, output: &Path, width: u32, height: u32, transparent: bool) -> Result<Encoder, String> {
        let mut command = Command::new("ffmpeg");
        command
            .args(["-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba"])
            .args(["-s", &format!("{width}x{height}"), "-r", &FPS.to_string(), "-i", "-"]);
        if format == "gif" {
            command.args([
                "-vf",
                "split[s0][s1];[s0]palettegen=max_colors=256:stats_mode=diff[p];[s1][p]paletteuse=dither=sierra2_4a:diff_mode=rectangle",
                "-loop",
                "0",
            ]);
        } else if format == "webm" {
            let pixel_format = if transparent { "yuva420p" } else { "yuv420p" };
            command.args([
                "-c:v", "libvpx-vp9",
                "-b:v", "0",
                "-crf", "32",
                "-deadline", "good",
                "-cpu-used", "2",
                "-row-mt", "1",
                "-pix_fmt", pixel_format,
            ]);
        } else {
            command.args(["-c:v", "libx264", "-preset", "slow", "-crf", "24", "-tune", "animation"]);
            command.args(["-pix_fmt", "yuv420p", "-movflags", "+faststart"]);
        }
        let child = command
            .arg(output)
            .stdin(Stdio::piped())
            .stdout(Stdio::null())
            .stderr(Stdio::piped())
            .spawn()
            .map_err(|e| format!("cannot start ffmpeg (is it installed?): {e}"))?;
        Ok(Encoder { child })
    }

    fn write(&mut self, pixels: &[u8]) -> Result<(), String> {
        let stdin = self.child.stdin.as_mut().ok_or("ffmpeg input is not open")?;
        // If ffmpeg stopped reading, finish() reports why.
        let _ = stdin.write_all(pixels);
        Ok(())
    }

    fn finish(mut self) -> Result<(), String> {
        drop(self.child.stdin.take());
        let result = self.child.wait_with_output().map_err(|e| format!("ffmpeg did not finish: {e}"))?;
        if result.status.success() {
            Ok(())
        } else {
            Err(format!("ffmpeg failed: {}", String::from_utf8_lossy(&result.stderr).trim()))
        }
    }
}

fn stroke_points(pixmap: &mut Pixmap, paint: &Paint, points: &[Pt], width: f32) {
    let mut builder = PathBuilder::new();
    let mut iter = points.iter();
    let Some(first) = iter.next() else {
        return;
    };
    builder.move_to(first.x, first.y);
    for point in iter {
        builder.line_to(point.x, point.y);
    }
    if let Some(path) = builder.finish() {
        let stroke = Stroke {
            width,
            line_cap: LineCap::Round,
            line_join: LineJoin::Round,
            ..Stroke::default()
        };
        pixmap.stroke_path(&path, paint, &stroke, Transform::identity(), None);
    }
}

fn fill_circle(pixmap: &mut Pixmap, paint: &Paint, centre: Pt, radius: f32) {
    if let Some(path) = PathBuilder::from_circle(centre.x, centre.y, radius) {
        pixmap.fill_path(&path, paint, FillRule::Winding, Transform::identity(), None);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn frame_counts_round_up_to_whole_frames() {
        assert_eq!(frame_count(1000), 15);
        assert_eq!(frame_count(1), 1);
        assert_eq!(dimensions(Some("landscape")), (1280, 720));
        assert_eq!(dimensions(None), (720, 720));
    }

    #[test]
    fn demultiply_restores_straight_colour() {
        // Premultiplied: half-transparent white is stored as (128,128,128,128).
        let out = demultiply(&[128, 128, 128, 128, 0, 0, 0, 0]);
        assert_eq!(&out[0..4], &[255, 255, 255, 128]);
        assert_eq!(&out[4..8], &[0, 0, 0, 0]);
    }
}
