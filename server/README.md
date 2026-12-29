# Text Animation server

Turns a sentence into an animated MP4 or GIF. A port of the Android app's drawing and timing, so a video from
here matches the app. Built with Axum; drawing uses tiny-skia; MP4 is written by the `ffmpeg` command.

## Setup

1. Install ffmpeg (it must be on the PATH).
2. `cp .env.example .env` and set `API_KEY`.
3. Run `cargo run`. The server listens on `PORT` (default 8080).

Every request needs the header `X-API-Key: <your key>`.

## Endpoints

| Method | Path | What it does |
|---|---|---|
| GET | `/catalogue` | Every character, stick-man move, animation (with description) and style field. |
| POST | `/plan` | Body `{"text": "..."}`. Returns a full spec with the app's own letter and animation choices. |
| POST | `/jobs` | Body is a spec (see below). Returns `202` with `{"id", "status": "queued"}`. |
| GET | `/jobs/{id}` | `{"id", "status": "queued \| running \| done \| failed", "format", "error"}`. |
| GET | `/jobs/{id}/video` | The MP4 or GIF once the job is `done`. `409` before that. |

### Spec

```json
{
  "text": "Jump and spin",
  "durationMs": 6000,
  "acts": [{"letterIndex": 0, "animationId": "jump"}, {"letterIndex": 9, "animationId": "spin"}],
  "style": {"sizeFraction": 0.12, "color": "#000000", "background": "#FAFAFA",
            "positionX": 0.5, "positionY": 0.5, "zoom": 1.0},
  "scenes": [],
  "typewriter": false,
  "stickers": [{"move": "dance", "x": 0.8, "y": 0.7, "size": 0.3}],
  "figures": [{"letterIndex": 5, "move": "clap"}],
  "size": "square",
  "format": "mp4"
}
```

- `letterIndex` counts characters in the joined text (words separated by one space).
- `size`: `square` (720x720), `portrait` (720x1280) or `landscape` (1280x720).
- `format`: `mp4` or `gif`.
- Limits: text up to 200 characters, `durationMs` up to 30000, 15 frames per second, up to 5 stickers.
- Not supported yet: background pictures (`style.backgroundImage` is refused).

## Layout

- `src/scene/` is the port of the app's `scene` package (letters, the 27 animations, stick-man, layout, timing).
- `src/render.rs` draws frames and writes the video.
- `src/jobs.rs` keeps job records on disk in `DATA_DIR`. One worker runs one job at a time.
- `catalogue.json` is generated from the app source by `tools/catalogue/gen_catalogue.py` in the app repository.

## Tests

`cargo test`
