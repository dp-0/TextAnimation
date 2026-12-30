//! The API description (OpenAPI 3) and a Swagger UI page at `/` that reads it.
use crate::scene::animations::Animation;
use serde_json::{Value, json};

const SWAGGER_PAGE: &str = r##"<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <title>Text Animation API</title>
  <link rel="stylesheet" href="https://unpkg.com/swagger-ui-dist@5/swagger-ui.css">
</head>
<body>
  <div id="swagger-ui"></div>
  <script src="https://unpkg.com/swagger-ui-dist@5/swagger-ui-bundle.js"></script>
  <script>
    window.ui = SwaggerUIBundle({ url: "/openapi.json", dom_id: "#swagger-ui" });
  </script>
</body>
</html>
"##;

pub fn page() -> &'static str {
    SWAGGER_PAGE
}

fn animation_ids() -> Vec<&'static str> {
    Animation::ALL.iter().map(|a| a.id()).collect()
}

fn error_response(description: &str) -> Value {
    json!({
        "description": description,
        "content": { "application/json": { "schema": { "$ref": "#/components/schemas/Error" } } }
    })
}

fn secured(mut operation: Value) -> Value {
    operation["security"] = json!([{ "apiKey": [] }]);
    operation["responses"]["401"] = error_response("Missing or wrong X-API-Key header");
    operation
}

/// The OpenAPI document. Enums (animations, stick-man moves, sizes, formats) come from the code, so they stay true.
pub fn openapi() -> Value {
    let moves = ["wave", "dance", "run", "jump", "point", "clap", "sit"];
    let text_style = json!({
        "type": "object",
        "description": "How the text looks. Colours are #RRGGBB.",
        "properties": {
            "sizeFraction": { "type": "number", "minimum": 0.01, "maximum": 1, "default": 0.12 },
            "color": { "type": "string", "default": "#000000" },
            "background": { "type": "string", "default": "#FAFAFA" },
            "positionX": { "type": "number", "minimum": 0, "maximum": 1, "default": 0.5 },
            "positionY": { "type": "number", "minimum": 0, "maximum": 1, "default": 0.5 },
            "zoom": { "type": "number", "minimum": 0.3, "maximum": 2.5, "default": 1.0 }
        }
    });
    json!({
        "openapi": "3.0.3",
        "info": {
            "title": "Text Animation API",
            "version": "0.1.0",
            "description": "Turns a sentence into an animated MP4, GIF or WebM, compressed for low bandwidth. Flow: GET /catalogue to see every animation and how to refer to characters, build a spec, POST /jobs, then poll GET /jobs/{id} and download GET /jobs/{id}/video. Limits: durationMs up to 100000, 15 frames per second. Text/JSON endpoints support Accept-Encoding: gzip and ETag / If-None-Match."
        },
        "components": {
            "securitySchemes": {
                "apiKey": { "type": "apiKey", "in": "header", "name": "X-API-Key" }
            },
            "schemas": {
                "Error": {
                    "type": "object",
                    "properties": { "error": { "type": "string" } }
                },
                "Background": {
                    "type": "object",
                    "description": "What is behind the text. Omit for white. Use type none for a see-through overlay.",
                    "required": ["type"],
                    "properties": {
                        "type": { "type": "string", "enum": ["color", "none"] },
                        "value": { "type": "string", "description": "#RRGGBB, for type color." }
                    }
                },
                "Segment": {
                    "type": "object",
                    "required": ["fromMs", "toMs", "text"],
                    "properties": {
                        "fromMs": { "type": "integer", "minimum": 0 },
                        "toMs": { "type": "integer", "minimum": 1 },
                        "text": { "type": "string" },
                        "acts": { "type": "array", "items": { "$ref": "#/components/schemas/Act" } }
                    }
                },
                "Act": {
                    "type": "object",
                    "required": ["letterIndex"],
                    "description": "Send either animationIndex or animationId.",
                    "properties": {
                        "letterIndex": { "type": "integer", "minimum": 0, "description": "Character position in the joined text (words separated by one space)." },
                        "animationIndex": { "type": "integer", "minimum": 0, "maximum": 26, "description": "Index from GET /catalogue animations[]." },
                        "animationId": { "type": "string", "enum": animation_ids() }
                    }
                },
                "Scene": {
                    "type": "object",
                    "required": ["words", "weight"],
                    "properties": {
                        "words": { "type": "integer", "minimum": 1, "description": "Words in this shot." },
                        "weight": { "type": "integer", "minimum": 1, "description": "Share of the clip time." }
                    }
                },
                "Sticker": {
                    "type": "object",
                    "description": "A stick-man on the canvas. Give move, or animation to play a letter animation instead.",
                    "properties": {
                        "move": { "type": "string", "enum": moves },
                        "x": { "type": "number", "default": 0.5 },
                        "y": { "type": "number", "default": 0.78 },
                        "size": { "type": "number", "minimum": 0.08, "maximum": 0.8, "default": 0.25 },
                        "flipped": { "type": "boolean", "default": false },
                        "animation": { "type": "string", "enum": animation_ids() }
                    }
                },
                "Figure": {
                    "type": "object",
                    "description": "A stick-man that takes the place of a character in the text.",
                    "required": ["letterIndex", "move"],
                    "properties": {
                        "letterIndex": { "type": "integer", "minimum": 0 },
                        "move": { "type": "string", "enum": moves },
                        "animation": { "type": "string", "enum": animation_ids() }
                    }
                },
                "Spec": {
                    "type": "object",
                    "required": [],
                    "properties": {
                        "text": { "type": "string" },
                        "acts": { "type": "array", "items": { "$ref": "#/components/schemas/Act" } },
                        "durationMs": { "type": "integer", "minimum": 0, "maximum": 100000, "description": "Clip length. Optional with a timeline." },
                        "background": { "$ref": "#/components/schemas/Background" },
                        "timeline": { "type": "array", "items": { "$ref": "#/components/schemas/Segment" } },
                        "style": text_style,
                        "scenes": { "type": "array", "items": { "$ref": "#/components/schemas/Scene" }, "description": "Empty means one shot. Words of all scenes must add up to the words in text." },
                        "typewriter": { "type": "boolean", "default": false },
                        "stickers": { "type": "array", "maxItems": 5, "items": { "$ref": "#/components/schemas/Sticker" } },
                        "figures": { "type": "array", "items": { "$ref": "#/components/schemas/Figure" } },
                        "size": { "type": "string", "enum": ["square", "portrait", "landscape"], "default": "square", "description": "square 720x720, portrait 720x1280, landscape 1280x720." },
                        "format": { "type": "string", "enum": ["mp4", "gif", "webm"], "description": "Defaults to webm when background is none, otherwise mp4." }
                    }
                },
                "Job": {
                    "type": "object",
                    "properties": {
                        "id": { "type": "string", "format": "uuid" },
                        "status": { "type": "string", "enum": ["queued", "running", "done", "failed"] },
                        "format": { "type": "string", "enum": ["mp4", "gif", "webm"] },
                        "error": { "type": "string", "nullable": true }
                    }
                }
            }
        },
        "paths": {
            "/catalogue": {
                "get": json!({
                    "summary": "Everything a client needs: every animation (with index, id and description), characters, stick-man moves and how to use them",
                    "responses": {
                        "200": { "description": "animations[] has index, id, title, trigger words and looks (description). usage explains how acts refer to characters.", "content": { "application/json": { "schema": { "type": "object" } } } }
                    }
                })
            },
            "/jobs": {
                "post": secured(json!({
                    "summary": "Queue a video. Returns at once; poll the job for the result.",
                    "requestBody": { "required": true, "content": { "application/json": { "schema": { "$ref": "#/components/schemas/Spec" } } } },
                    "responses": {
                        "202": { "description": "Queued.", "content": { "application/json": { "schema": { "type": "object", "properties": { "id": { "type": "string" }, "status": { "type": "string" } } } } } },
                        "400": error_response("The spec breaks a rule; the message says which")
                    }
                }))
            },
            "/jobs/{id}": {
                "get": secured(json!({
                    "summary": "Job status",
                    "parameters": [{ "name": "id", "in": "path", "required": true, "schema": { "type": "string", "format": "uuid" } }],
                    "responses": {
                        "200": { "description": "The job.", "content": { "application/json": { "schema": { "$ref": "#/components/schemas/Job" } } } },
                        "404": error_response("No such job")
                    }
                }))
            },
            "/jobs/{id}/video": {
                "get": secured(json!({
                    "summary": "Download the finished MP4, GIF or WebM",
                    "parameters": [
                        { "name": "id", "in": "path", "required": true, "schema": { "type": "string", "format": "uuid" } },
                        { "name": "result", "in": "query", "required": false, "schema": { "type": "string", "enum": ["content", "url"], "default": "content" }, "description": "url returns JSON {\"url\": ...} with a public link instead of the file." }
                    ],
                    "responses": {
                        "200": { "description": "The video file, or JSON {url} when result=url.", "content": { "video/mp4": { "schema": { "type": "string", "format": "binary" } }, "image/gif": { "schema": { "type": "string", "format": "binary" } }, "video/webm": { "schema": { "type": "string", "format": "binary" } } } },
                        "404": error_response("No such job"),
                        "406": error_response("The Accept header does not allow this job's file type"),
                        "409": error_response("The video is not ready yet")
                    }
                }))
            }
        }
    })
}

/// A plain-text guide for language models, served at /llms.txt. It needs no key.
pub fn llms_txt() -> &'static str {
    r##"# Text Animation API

Turns text into an animated video: MP4, GIF or WebM. The video holds only the text (and any stick-men), on a
solid colour or a transparent background (WebM with alpha, for overlays). Lay it over your own pictures or
footage yourself. Video output can be timed by second with a timeline.

## How to use it
1. GET /catalogue (no key needed; publicly cacheable). It lists every animation with its index, id and description,
   every character the server can draw, the stick-man moves and the style fields. Read "usage" first.
2. Choose an animation for each character you want to move. Every animation works on every character.
   Refer to an animation by animationIndex (its index) or animationId (its id).
3. POST /jobs with a spec (below). It returns {"id", "status": "queued"} at once.
4. GET /jobs/{id} until status is "done" (or "failed", with an error message).
5. GET /jobs/{id}/video for the file. Add ?result=url to get {"url": ...}, a public link with no key.
   Asking for the file with Accept: video/webm (or video/mp4, image/gif) is optional; a mismatch gives 406.

## Authentication
Every endpoint except /catalogue, /llms.txt, /openapi.json, /, and the public file link needs the header X-API-Key: <key>.

## Spec
- text: the words to draw. Spaces separate words; each word is joined by one space. Characters the server
  cannot draw are refused (see catalogue characters). No length limit.
- acts: [{"letterIndex": n, "animationIndex": i}] or [{"letterIndex": n, "animationId": "jump"}].
  letterIndex counts from 0 over the joined text, spaces included.
- durationMs: clip length in milliseconds, 1 to 100000. Optional with a timeline (the last entry's end is used).
- style: sizeFraction (0.01 to 1), color and background ("#RRGGBB"), positionX and positionY (0 to 1), zoom (0.3 to 2.5).
- background (optional; without it the background is white):
  - {"type": "color", "value": "#FAFAFA"}
  - {"type": "none"}: transparent. The format is then "webm". Use this for an overlay.
- timeline (optional): [{"fromMs": 0, "toMs": 2000, "text": "...", "acts": [...]}]. Each entry shows its text
  only between fromMs and toMs. Entries must not overlap, and must end within durationMs.
- figures: [{"letterIndex": n, "move": "clap"}], a stick-man in place of that character of a word. With
  "animation": "<animation id>" it plays a letter animation instead of the move. Never a space.
- stickers (up to 5): stick-men anywhere on the canvas. See the catalogue for stickManMoves.
- size: "square" (720x720), "portrait" (720x1280) or "landscape" (1280x720). MP4/WebM/GIF outputs are compressed efficiently without downscaling.
- format: "mp4", "gif" or "webm". The default is "webm" for a transparent background and "mp4" otherwise.
  MP4 and GIF cannot be transparent.

## Bandwidth & caching
- Text and JSON endpoints (/, /openapi.json, /catalogue, /llms.txt) support Accept-Encoding: gzip and ETag / If-None-Match (304 Not Modified).
- Finished videos (/jobs/{id}/video and /files/{name}) return ETag and Cache-Control headers and support If-None-Match.

## Overlay notes
A WebM made with background none keeps its alpha channel. Players and browsers that support VP9 alpha show it
transparent. Tools that decode with the default VP9 decoder may drop the alpha: with ffmpeg, add -c:v libvpx-vp9 before -i.

## Example: text overlay on a transparent background
{
  "text": "I love Nepal",
  "acts": [{"letterIndex": 0, "animationIndex": 19}, {"letterIndex": 7, "animationIndex": 12}],
  "durationMs": 6000,
  "background": {"type": "none"},
  "format": "webm"
}

## Example: timed text overlay
{
  "durationMs": 4000,
  "timeline": [
    {"fromMs": 0, "toMs": 2000, "text": "I love Nepal", "acts": [{"letterIndex": 0, "animationIndex": 19}]},
    {"fromMs": 2000, "toMs": 4000, "text": "Thank you", "acts": []}
  ],
  "background": {"type": "none"}
}

## Errors
Errors are JSON {"error": "..."}. 400 means the spec breaks a rule (the message says which), 401 means the key
is missing or wrong, 404 means no such job or file, 406 means the Accept header does not allow the file, and
409 means the video is not ready.
"##
}
