//! Draws the frames with tiny-skia and writes the video: MP4 or WebM through the ffmpeg command, GIF with the gif crate.
//! The text is drawn as a layer. A transparent background keeps that layer's alpha (WebM only).
use crate::scene::geom::Pt;
use crate::scene::layout::{STROKE_WIDTH, scene_frame};
use crate::scene::stick::sticker_frame;
use crate::spec::{Background, Spec, parse_color, segment_spec};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use tiny_skia::{Color, FillRule, IntSize, LineCap, LineJoin, Paint, PathBuilder, Pixmap, PixmapPaint, Stroke, Transform};

pub const FPS: i64 = 15;

/// Where the background comes from, resolved from the spec's uploads before rendering.
#[derive(Clone, Debug)]
pub enum Behind {
    /// A solid colour; the style colour when the spec has no background field.
    Colour(String),
    /// Nothing behind the text; the output keeps alpha.
    Transparent,
    Picture(PathBuf),
    Video(PathBuf),
}

impl Behind {
    pub fn from_spec(spec: &Spec, upload_path: impl Fn(&str) -> Option<PathBuf>) -> Result<Behind, String> {
        Ok(match &spec.background {
            None => Behind::Colour(spec.style.background.clone()),
            Some(Background::Color { value }) => Behind::Colour(value.clone()),
            Some(Background::None) => Behind::Transparent,
            Some(Background::Image { id }) => Behind::Picture(upload_path(id).ok_or("the background picture is missing")?),
            Some(Background::Video { id }) => Behind::Video(upload_path(id).ok_or("the background video is missing")?),
        })
    }
}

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
pub async fn render(spec: Spec, output: PathBuf, behind: Behind) -> Result<(), String> {
    tokio::task::spawn_blocking(move || render_blocking(&spec, &output, &behind))
        .await
        .map_err(|e| format!("render task stopped: {e}"))?
}

/// Width and height of a video, rounded down to even numbers, and its length.
pub struct VideoInfo {
    pub width: u32,
    pub height: u32,
    pub duration_ms: i64,
}

pub fn probe(path: &Path) -> Result<VideoInfo, String> {
    let output = Command::new("ffprobe")
        .args(["-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height:format=duration", "-of", "json"])
        .arg(path)
        .output()
        .map_err(|e| format!("cannot run ffprobe: {e}"))?;
    let value: serde_json::Value = serde_json::from_slice(&output.stdout).map_err(|_| "the background video cannot be read")?;
    let width = value["streams"][0]["width"].as_u64().ok_or("the background video has no picture")? as u32;
    let height = value["streams"][0]["height"].as_u64().ok_or("the background video has no picture")? as u32;
    let seconds: f64 = value["format"]["duration"]
        .as_str()
        .and_then(|d| d.parse().ok())
        .ok_or("the background video has no length")?;
    Ok(VideoInfo { width: width & !1, height: height & !1, duration_ms: (seconds * 1000.0).round() as i64 })
}

fn render_blocking(spec: &Spec, output: &Path, behind: &Behind) -> Result<(), String> {
    let transparent = matches!(behind, Behind::Transparent);
    let (width, height, duration_ms) = match behind {
        Behind::Video(path) => {
            let info = probe(path)?;
            (info.width, info.height, if spec.duration_ms > 0 { spec.duration_ms.min(info.duration_ms) } else { info.duration_ms })
        }
        _ => {
            let (w, h) = dimensions(spec.size.as_deref());
            (w, h, spec.duration_ms)
        }
    };
    let frames = frame_count(duration_ms);
    let format = spec.format.as_deref().unwrap_or("mp4");
    let mut frame_source = FrameSource::new(behind, width, height)?;
    let mut encoder = Encoder::start(format, output, width, height, transparent)?;
    for index in 0..frames {
        let time = frame_time(index);
        let mut layer = Pixmap::new(width, height).ok_or("the canvas size is not allowed")?;
        draw_text_layer(spec, time, width, height, &mut layer)?;
        let pixels = match frame_source.next(width, height)? {
            None => demultiply(layer.data()),
            Some(mut canvas) => {
                canvas.draw_pixmap(0, 0, layer.as_ref(), &PixmapPaint::default(), Transform::identity(), None);
                canvas.data().to_vec()
            }
        };
        encoder.write(&pixels, width, height)?;
    }
    encoder.finish()
}

/// The background of each frame.
enum FrameSource {
    /// A fixed picture (solid colour or uploaded picture), or nothing when transparent.
    Still(Option<Pixmap>),
    /// The frames of an uploaded video, read through ffmpeg.
    Video { child: Child, last: Option<Pixmap>, frame_bytes: usize },
}

impl FrameSource {
    fn new(behind: &Behind, width: u32, height: u32) -> Result<FrameSource, String> {
        Ok(match behind {
            Behind::Transparent => FrameSource::Still(None),
            Behind::Colour(hex) => {
                let (r, g, b) = parse_color(hex)?;
                let mut pixmap = Pixmap::new(width, height).ok_or("the canvas size is not allowed")?;
                pixmap.fill(Color::from_rgba8(r, g, b, 255));
                FrameSource::Still(Some(pixmap))
            }
            Behind::Picture(path) => FrameSource::Still(Some(cover_picture(path, width, height)?)),
            Behind::Video(path) => {
                let child = Command::new("ffmpeg")
                    .args(["-loglevel", "error", "-i"])
                    .arg(path)
                    .args(["-an", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", &format!("{width}x{height}"), "-r", &FPS.to_string(), "pipe:1"])
                    .stdin(Stdio::null())
                    .stdout(Stdio::piped())
                    .stderr(Stdio::null())
                    .spawn()
                    .map_err(|e| format!("cannot start ffmpeg to read the background video: {e}"))?;
                FrameSource::Video { child, last: None, frame_bytes: (width * height * 4) as usize }
            }
        })
    }

    /// The background for the next frame, or None when the background is transparent.
    fn next(&mut self, width: u32, height: u32) -> Result<Option<Pixmap>, String> {
        match self {
            FrameSource::Still(pixmap) => Ok(pixmap.clone()),
            FrameSource::Video { child, last, frame_bytes } => {
                let mut buffer = vec![0u8; *frame_bytes];
                let stdout = child.stdout.as_mut().ok_or("the background video is not open")?;
                // Past the end of the video, the last frame stays up.
                match stdout.read_exact(&mut buffer) {
                    Ok(()) => *last = Some(Pixmap::from_vec(buffer, IntSize::from_wh(width, height).ok_or("bad size")?).ok_or("bad frame")?),
                    Err(_) => {}
                }
                last.clone().map(Some).ok_or_else(|| "the background video has no frames".to_string())
            }
        }
    }
}

/// An uploaded picture scaled to cover the frame, centred, as premultiplied pixels.
fn cover_picture(path: &Path, width: u32, height: u32) -> Result<Pixmap, String> {
    let picture = image::open(path).map_err(|e| format!("the background picture cannot be read: {e}"))?;
    let rgba = picture.resize_to_fill(width, height, image::imageops::FilterType::Triangle).to_rgba8();
    let mut data = rgba.into_raw();
    for px in data.chunks_exact_mut(4) {
        let a = px[3] as u32;
        for c in &mut px[0..3] {
            *c = ((*c as u32 * a + 127) / 255) as u8;
        }
    }
    Pixmap::from_vec(data, IntSize::from_wh(width, height).ok_or("bad size")?).ok_or_else(|| "bad picture".into())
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

/// The video encoder, or the GIF writer. Frames arrive as straight RGBA.
enum Encoder {
    Ffmpeg { child: Child },
    Gif { encoder: gif::Encoder<std::fs::File>, frame_delay: u16 },
}

impl Encoder {
    fn start(format: &str, output: &Path, width: u32, height: u32, transparent: bool) -> Result<Encoder, String> {
        if format == "gif" {
            let file = std::fs::File::create(output).map_err(|e| format!("cannot create the gif: {e}"))?;
            let mut encoder = gif::Encoder::new(file, width as u16, height as u16, &[]).map_err(|e| e.to_string())?;
            encoder.set_repeat(gif::Repeat::Infinite).map_err(|e| e.to_string())?;
            return Ok(Encoder::Gif { encoder, frame_delay: (100 / FPS) as u16 });
        }
        let mut command = Command::new("ffmpeg");
        command
            .args(["-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba"])
            .args(["-s", &format!("{width}x{height}"), "-r", &FPS.to_string(), "-i", "-"]);
        if format == "webm" {
            let pixel_format = if transparent { "yuva420p" } else { "yuv420p" };
            command.args(["-c:v", "libvpx-vp9", "-b:v", "0", "-crf", "32", "-pix_fmt", pixel_format]);
        } else {
            command.args(["-c:v", "libx264", "-pix_fmt", "yuv420p", "-movflags", "+faststart"]);
        }
        let child = command
            .arg(output)
            .stdin(Stdio::piped())
            .stdout(Stdio::null())
            .stderr(Stdio::piped())
            .spawn()
            .map_err(|e| format!("cannot start ffmpeg (is it installed?): {e}"))?;
        Ok(Encoder::Ffmpeg { child })
    }

    fn write(&mut self, pixels: &[u8], width: u32, height: u32) -> Result<(), String> {
        match self {
            Encoder::Ffmpeg { child } => {
                let stdin = child.stdin.as_mut().ok_or("ffmpeg input is not open")?;
                // If ffmpeg stopped reading, finish() reports why.
                let _ = stdin.write_all(pixels);
                Ok(())
            }
            Encoder::Gif { encoder, frame_delay } => {
                let mut bytes = pixels.to_vec();
                let mut frame = gif::Frame::from_rgba_speed(width as u16, height as u16, &mut bytes, 10);
                frame.delay = *frame_delay;
                encoder.write_frame(&frame).map_err(|e| e.to_string())
            }
        }
    }

    fn finish(self) -> Result<(), String> {
        match self {
            Encoder::Ffmpeg { mut child } => {
                drop(child.stdin.take());
                let result = child.wait_with_output().map_err(|e| format!("ffmpeg did not finish: {e}"))?;
                if result.status.success() {
                    Ok(())
                } else {
                    Err(format!("ffmpeg failed: {}", String::from_utf8_lossy(&result.stderr).trim()))
                }
            }
            Encoder::Gif { .. } => Ok(()),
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
    }

    #[test]
    fn demultiply_restores_straight_colour() {
        // Premultiplied: half-transparent white is stored as (128,128,128,128).
        let out = demultiply(&[128, 128, 128, 128, 0, 0, 0, 0]);
        assert_eq!(&out[0..4], &[255, 255, 255, 128]);
        assert_eq!(&out[4..8], &[0, 0, 0, 0]);
    }
}
