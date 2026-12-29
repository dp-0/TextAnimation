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
            "description": "Turns a sentence into an animated MP4 or GIF. Flow: GET /catalogue to see what exists, POST /plan or build a spec, POST /jobs, then poll GET /jobs/{id} and download GET /jobs/{id}/video. Limits: text up to 200 characters, durationMs up to 30000, 15 frames per second."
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
                "Act": {
                    "type": "object",
                    "required": ["letterIndex", "animationId"],
                    "properties": {
                        "letterIndex": { "type": "integer", "minimum": 0, "description": "Character position in the joined text (words separated by one space)." },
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
                    "required": ["text", "acts", "durationMs"],
                    "properties": {
                        "text": { "type": "string", "maxLength": 200 },
                        "acts": { "type": "array", "items": { "$ref": "#/components/schemas/Act" } },
                        "durationMs": { "type": "integer", "minimum": 1, "maximum": 30000 },
                        "style": text_style,
                        "scenes": { "type": "array", "items": { "$ref": "#/components/schemas/Scene" }, "description": "Empty means one shot. Words of all scenes must add up to the words in text." },
                        "typewriter": { "type": "boolean", "default": false },
                        "stickers": { "type": "array", "maxItems": 5, "items": { "$ref": "#/components/schemas/Sticker" } },
                        "figures": { "type": "array", "items": { "$ref": "#/components/schemas/Figure" } },
                        "size": { "type": "string", "enum": ["square", "portrait", "landscape"], "default": "square", "description": "square 720x720, portrait 720x1280, landscape 1280x720." },
                        "format": { "type": "string", "enum": ["mp4", "gif"], "default": "mp4" }
                    }
                },
                "Job": {
                    "type": "object",
                    "properties": {
                        "id": { "type": "string", "format": "uuid" },
                        "status": { "type": "string", "enum": ["queued", "running", "done", "failed"] },
                        "format": { "type": "string", "enum": ["mp4", "gif"] },
                        "error": { "type": "string", "nullable": true }
                    }
                }
            }
        },
        "paths": {
            "/catalogue": {
                "get": secured(json!({
                    "summary": "List characters, stick-man moves, animations and style fields",
                    "responses": {
                        "200": { "description": "The catalogue. Animation descriptions are in animations[].looks.", "content": { "application/json": { "schema": { "type": "object" } } } }
                    }
                }))
            },
            "/plan": {
                "post": secured(json!({
                    "summary": "Turn a sentence into a full spec, using the app's own letter and animation choices",
                    "requestBody": {
                        "required": true,
                        "content": { "application/json": { "schema": { "type": "object", "required": ["text"], "properties": { "text": { "type": "string", "maxLength": 200 } } } } }
                    },
                    "responses": {
                        "200": { "description": "A spec ready for POST /jobs.", "content": { "application/json": { "schema": { "$ref": "#/components/schemas/Spec" } } } },
                        "400": error_response("The text is empty, too long, or has characters the server cannot draw")
                    }
                }))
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
                    "summary": "Download the finished MP4 or GIF",
                    "parameters": [
                        { "name": "id", "in": "path", "required": true, "schema": { "type": "string", "format": "uuid" } },
                        { "name": "result", "in": "query", "required": false, "schema": { "type": "string", "enum": ["content", "url"], "default": "content" }, "description": "url returns JSON {\"url\": ...} with a public link instead of the file." },
                        { "name": "Accept", "in": "header", "required": false, "schema": { "type": "string", "enum": ["video/mp4", "image/gif", "video/gif"] }, "description": "Needed for the file only. Must allow the job's file type, else 406. Not checked when result=url." }
                    ],
                    "responses": {
                        "200": { "description": "The video file, or JSON {url} when result=url.", "content": { "video/mp4": { "schema": { "type": "string", "format": "binary" } }, "image/gif": { "schema": { "type": "string", "format": "binary" } } } },
                        "404": error_response("No such job"),
                        "406": error_response("The Accept header does not allow this job's file type"),
                        "409": error_response("The video is not ready yet")
                    }
                }))
            }
        }
    })
}
