# Text Animation server

Turns a sentence into an animated MP4, GIF or WebM. A port of the Android app's drawing and timing, so a video from
here matches the app. Built with Axum; drawing uses tiny-skia; MP4, WebM and GIF are written by the `ffmpeg` command.

## Setup

1. Install ffmpeg (it must be on the PATH).
2. `cp .env.example .env` and set `API_KEY`.
3. Run `cargo run`. The server listens on `PORT` (default 8080).

Requests to `/jobs` and `/uploads` need the header `X-API-Key: <your key>`. `/catalogue`, `/llms.txt`, `/openapi.json`, and `/` are public and CDN-cacheable.

## Endpoints

| Method | Path | What it does |
|---|---|---|
| GET | `/catalogue` | Every animation (index, id, description), character, stick-man move and style field, plus `usage` rules for building acts. No key needed; publicly cacheable. |
| POST | `/jobs` | Body is a spec (see below). Returns `202` with `{"id", "status": "queued"}`. |
| GET | `/jobs/{id}` | `{"id", "status": "queued \| running \| done \| failed", "format", "error"}`. |
| POST | `/uploads` | Upload a background picture (PNG, JPEG, WebP) or video (MP4, WebM). Returns an id. |
| GET | `/jobs/{id}/video` | The MP4, GIF or WebM once the job is `done`. `409` before that. `?result=url` gives a public link. |
| GET | `/llms.txt` | A plain-text guide for language models. No key needed. |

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
- `size`: `square` (720x720), `portrait` (720x1280) or `landscape` (1280x720). MP4/WebM/GIF outputs are compressed efficiently without downscaling.
- `format`: `mp4`, `gif` or `webm`. A transparent background needs `webm`.
- Bandwidth & caching: text/JSON endpoints (`/`, `/openapi.json`, `/catalogue`, `/llms.txt`) support `Accept-Encoding: gzip` and `ETag` / `If-None-Match`; video downloads return `ETag` and `Cache-Control` headers.
- Limits: `durationMs` up to 100000 (100 seconds); uploaded videos up to 100 seconds, pictures 10 MB, videos 100 MB, 15 frames per second, up to 5 stickers. The text has no length limit.
- `background`: `{"type": "color", "value": "#FAFAFA"}`, `{"type": "none"}` (transparent, WebM only), `{"type": "image", "id"}` or `{"type": "video", "id"}`. Upload pictures and videos with `POST /uploads`. Uploads and jobs are deleted after 24 hours.
- `timeline`: a list of `{fromMs, toMs, text, acts}` entries shown during their time range.
- `format`: `mp4`, `gif` or `webm`. A transparent background needs `webm`.

## Layout

- `src/scene/` is the port of the app's `scene` package (letters, the 27 animations, stick-man, layout, timing).
- `src/render.rs` draws frames and writes the video.
- `src/jobs.rs` keeps job records on disk in `DATA_DIR`. One worker runs one job at a time.
- `catalogue.json` is generated from the app source by `tools/catalogue/gen_catalogue.py` in the app repository.

## Tests

`cargo test`
