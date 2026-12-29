//! Draws the frames with tiny-skia, then writes an MP4 through the ffmpeg command or a GIF with the gif crate.
use crate::scene::layout::{STROKE_WIDTH, scene_frame};
use crate::scene::geom::Pt;
use crate::scene::stick::sticker_frame;
use crate::spec::{Spec, parse_color};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use tiny_skia::{Color, FillRule, LineCap, LineJoin, Paint, PathBuilder, Pixmap, Stroke, Transform};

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

fn render_blocking(spec: &Spec, output: &Path) -> Result<(), String> {
    let (width, height) = dimensions(spec.size.as_deref());
    let frames = frame_count(spec.duration_ms);
    match spec.format.as_deref().unwrap_or("mp4") {
        "gif" => write_gif(spec, output, width, height, frames),
        _ => write_mp4(spec, output, width, height, frames),
    }
}

fn write_mp4(spec: &Spec, output: &Path, width: u32, height: u32, frames: i64) -> Result<(), String> {
    let mut child = Command::new("ffmpeg")
        .args(["-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba"])
        .args(["-s", &format!("{width}x{height}"), "-r", &FPS.to_string(), "-i", "-"])
        .args(["-c:v", "libx264", "-pix_fmt", "yuv420p", "-movflags", "+faststart"])
        .arg(output)
        .stdin(Stdio::piped())
        .stdout(Stdio::null())
        .stderr(Stdio::piped())
        .spawn()
        .map_err(|e| format!("cannot start ffmpeg (is it installed?): {e}"))?;
    {
        let stdin = child.stdin.as_mut().ok_or("ffmpeg input is not open")?;
        for index in 0..frames {
            let pixels = draw_frame(spec, frame_time(index), width, height)?;
            // If ffmpeg stopped reading, its exit status below says why.
            if stdin.write_all(&pixels).is_err() {
                break;
            }
        }
    }
    drop(child.stdin.take());
    let result = child.wait_with_output().map_err(|e| format!("ffmpeg did not finish: {e}"))?;
    if result.status.success() {
        Ok(())
    } else {
        Err(format!("ffmpeg failed: {}", String::from_utf8_lossy(&result.stderr).trim()))
    }
}

fn write_gif(spec: &Spec, output: &Path, width: u32, height: u32, frames: i64) -> Result<(), String> {
    let file = std::fs::File::create(output).map_err(|e| format!("cannot create the gif: {e}"))?;
    let (w, h) = (width as u16, height as u16);
    let mut encoder = gif::Encoder::new(file, w, h, &[]).map_err(|e| e.to_string())?;
    encoder.set_repeat(gif::Repeat::Infinite).map_err(|e| e.to_string())?;
    for index in 0..frames {
        let mut pixels = draw_frame(spec, frame_time(index), width, height)?;
        let mut frame = gif::Frame::from_rgba_speed(w, h, &mut pixels, 10);
        // Delay is in hundredths of a second.
        frame.delay = (100 / FPS) as u16;
        encoder.write_frame(&frame).map_err(|e| e.to_string())?;
    }
    Ok(())
}

/// One frame as RGBA bytes. Same drawing path as the app's frame drawer: background, letters, then stickers.
pub fn draw_frame(spec: &Spec, time_ms: i64, width: u32, height: u32) -> Result<Vec<u8>, String> {
    let mut pixmap = Pixmap::new(width, height).ok_or("the canvas size is not allowed")?;
    let (br, bg, bb) = parse_color(&spec.style.background)?;
    pixmap.fill(Color::from_rgba8(br, bg, bb, 255));
    let (r, g, b) = parse_color(&spec.style.color)?;
    let mut paint = Paint::default();
    paint.anti_alias = true;
    paint.set_color_rgba8(r, g, b, 255);

    let frame = scene_frame(spec, time_ms, width, height);
    for line in &frame.lines {
        stroke_points(&mut pixmap, &paint, &line.points, STROKE_WIDTH * line.weight * frame.cap);
    }
    for dot in &frame.dots {
        fill_circle(&mut pixmap, &paint, dot.centre, dot.radius);
    }
    for sticker in &spec.stickers {
        let sticker_frame = sticker_frame(sticker, time_ms, width, height);
        for line in &sticker_frame.lines {
            stroke_points(&mut pixmap, &paint, &line.points, sticker_frame.stroke * line.weight);
        }
        for dot in &sticker_frame.dots {
            fill_circle(&mut pixmap, &paint, dot.centre, dot.radius);
        }
    }
    Ok(pixmap.data().to_vec())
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
    use crate::scene::text::build_spec;
    use crate::spec::Style;

    #[test]
    fn frame_has_canvas_size_and_background_colour_in_the_corner() {
        let spec = build_spec("hi", Style::default(), 0).unwrap();
        let pixels = draw_frame(&spec, 0, 720, 720).unwrap();
        assert_eq!(pixels.len(), 720 * 720 * 4);
        assert_eq!(&pixels[0..4], &[0xFA, 0xFA, 0xFA, 0xFF]);
    }

    #[test]
    fn frame_counts_round_up_to_whole_frames() {
        assert_eq!(frame_count(1000), 15);
        assert_eq!(frame_count(1), 1);
        assert_eq!(dimensions(Some("landscape")), (1280, 720));
    }
}
