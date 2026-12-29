mod docs;
mod jobs;
mod render;
mod scene;
mod spec;
mod uploads;

use axum::{
    Json, Router,
    extract::{DefaultBodyLimit, Multipart, Path, Query, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    routing::{get, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use std::{path::PathBuf, sync::Arc};
use tokio::sync::mpsc;

#[derive(Clone)]
struct AppState {
    api_key: Arc<String>,
    catalogue: Arc<Value>,
    store: jobs::Store,
    queue: mpsc::Sender<String>,
    public_base: Arc<String>,
}

#[tokio::main]
async fn main() {
    let _ = dotenvy::dotenv();
    let api_key = std::env::var("API_KEY").expect("API_KEY must be set (see .env.example)");
    let port = std::env::var("PORT").unwrap_or_else(|_| "8080".into());
    let data_dir = PathBuf::from(std::env::var("DATA_DIR").unwrap_or_else(|_| "data".into()));

    let catalogue_text = std::fs::read_to_string("catalogue.json").expect("catalogue.json not found");
    let catalogue = with_usage(serde_json::from_str(&catalogue_text).expect("catalogue.json is not valid JSON"));

    let store = jobs::Store::new(data_dir).expect("cannot create the data folders");
    let sweeper = store.clone();
    tokio::spawn(async move {
        loop {
            sweeper.sweep();
            tokio::time::sleep(std::time::Duration::from_secs(60 * 60)).await;
        }
    });
    // One worker, one video at a time.
    let (queue, mut receiver) = mpsc::channel::<String>(100);
    let worker_store = store.clone();
    tokio::spawn(async move {
        while let Some(id) = receiver.recv().await {
            jobs::run(&worker_store, &id).await;
        }
    });

    let public_base = std::env::var("PUBLIC_BASE_URL")
        .map(|url| url.trim_end_matches('/').to_string())
        .unwrap_or_else(|_| format!("http://localhost:{port}"));

    let state = AppState {
        api_key: Arc::new(api_key),
        catalogue: Arc::new(catalogue),
        store,
        queue,
        public_base: Arc::new(public_base),
    };
    let app = Router::new()
        .route("/", get(get_docs_page))
        .route("/openapi.json", get(get_openapi))
        .route("/catalogue", get(get_catalogue))
        .route("/uploads", post(post_upload).layer(DefaultBodyLimit::max(uploads::VIDEO_LIMIT + 1024)))
        .route("/llms.txt", get(get_llms_txt))
        .route("/jobs", post(post_job).layer(DefaultBodyLimit::max(JOB_BODY_LIMIT)))
        .route("/jobs/{id}", get(get_job))
        .route("/jobs/{id}/video", get(get_video))
        .route("/files/{name}", get(get_file))
        .with_state(state);

    let listener = tokio::net::TcpListener::bind(format!("0.0.0.0:{port}"))
        .await
        .expect("cannot bind the port");
    println!("listening on port {port}");
    axum::serve(listener, app).await.expect("server stopped");
}

fn authorized(headers: &HeaderMap, key: &str) -> bool {
    headers.get("x-api-key").and_then(|value| value.to_str().ok()) == Some(key)
}

fn error(status: StatusCode, message: &str) -> Response {
    (status, Json(json!({ "error": message }))).into_response()
}

fn unauthorized() -> Response {
    error(StatusCode::UNAUTHORIZED, "missing or wrong X-API-Key header")
}

async fn get_docs_page() -> Response {
    axum::response::Html(docs::page()).into_response()
}

async fn get_openapi() -> Response {
    Json(docs::openapi()).into_response()
}

async fn get_catalogue(State(state): State<AppState>, headers: HeaderMap) -> Response {
    if !authorized(&headers, &state.api_key) {
        return unauthorized();
    }
    Json((*state.catalogue).clone()).into_response()
}

async fn post_job(State(state): State<AppState>, headers: HeaderMap, Json(mut body): Json<Value>) -> Response {
    if !authorized(&headers, &state.api_key) {
        return unauthorized();
    }
    if let Err(message) = resolve_animation_indexes(&mut body) {
        return error(StatusCode::BAD_REQUEST, &message);
    }
    if let Err(message) = store_inline_background(&mut body, state.store.uploads_dir()) {
        return error(StatusCode::BAD_REQUEST, &message);
    }
    let mut spec: spec::Spec = match serde_json::from_value(body) {
        Ok(spec) => spec,
        Err(e) => return error(StatusCode::BAD_REQUEST, &format!("invalid spec: {e}")),
    };
    if let Err(message) = spec::check(&mut spec) {
        return error(StatusCode::BAD_REQUEST, &message);
    }
    if let Err(message) = check_background(&mut spec, state.store.uploads_dir()) {
        return error(StatusCode::BAD_REQUEST, &message);
    }
    let id = match state.store.create(&spec) {
        Ok(id) => id,
        Err(_) => return error(StatusCode::INTERNAL_SERVER_ERROR, "could not save the job"),
    };
    if state.queue.send(id.clone()).await.is_err() {
        return error(StatusCode::INTERNAL_SERVER_ERROR, "the job queue is closed");
    }
    (StatusCode::ACCEPTED, Json(json!({ "id": id, "status": "queued" }))).into_response()
}

async fn get_job(State(state): State<AppState>, headers: HeaderMap, Path(id): Path<String>) -> Response {
    if !authorized(&headers, &state.api_key) {
        return unauthorized();
    }
    match state.store.load(&id) {
        Some(job) => Json(job).into_response(),
        None => error(StatusCode::NOT_FOUND, "no such job"),
    }
}

#[derive(Deserialize)]
struct VideoQuery {
    /// "content" (default) returns the file; "url" returns {"url": ...} pointing at the public file.
    result: Option<String>,
}

/// Whether the Accept header allows the job's file type. No Accept header allows anything.
fn accepts(headers: &HeaderMap, format: &str) -> bool {
    // A gif may be asked for as image/gif or video/gif.
    let names: &[&str] = match format {
        "gif" => &["image/gif", "video/gif"],
        "webm" => &["video/webm"],
        _ => &["video/mp4"],
    };
    match headers.get("accept").and_then(|v| v.to_str().ok()) {
        None => true,
        Some(accept) => accept.split(',').any(|item| {
            let kind = item.split(';').next().unwrap_or("").trim();
            names.contains(&kind) || kind == "*/*" || kind == "video/*" || kind == "image/*"
        }),
    }
}

fn mime_of(format: &str) -> &'static str {
    match format {
        "gif" => "image/gif",
        "webm" => "video/webm",
        _ => "video/mp4",
    }
}

async fn get_video(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(id): Path<String>,
    Query(query): Query<VideoQuery>,
) -> Response {
    if !authorized(&headers, &state.api_key) {
        return unauthorized();
    }
    let Some(job) = state.store.load(&id) else {
        return error(StatusCode::NOT_FOUND, "no such job");
    };
    if job.status != "done" {
        return error(StatusCode::CONFLICT, "the video is not ready yet");
    }
    // The url result is JSON, so the Accept header only matters for the file itself.
    if query.result.as_deref() != Some("url") && !accepts(&headers, &job.format) {
        return error(
            StatusCode::NOT_ACCEPTABLE,
            &format!("this job makes a {}; the Accept header does not allow it", mime_of(&job.format)),
        );
    }
    match query.result.as_deref().unwrap_or("content") {
        "url" => {
            let extension = jobs::extension(&job.format);
            let url = format!("{}/files/{}.{}", state.public_base, job.id, extension);
            Json(json!({ "url": url })).into_response()
        }
        "content" => match tokio::fs::read(state.store.video_path(&id, &job.format)).await {
            Ok(bytes) => ([("content-type", mime_of(&job.format))], bytes).into_response(),
            Err(_) => error(StatusCode::INTERNAL_SERVER_ERROR, "the video file is missing"),
        },
        _ => error(StatusCode::BAD_REQUEST, "result must be content or url"),
    }
}

/// Public file for a finished job. Needs no key: the link is the secret (an unguessable job id).
async fn get_file(State(state): State<AppState>, Path(name): Path<String>) -> Response {
    let Some((id, extension)) = name.rsplit_once('.') else {
        return error(StatusCode::NOT_FOUND, "no such file");
    };
    let Some(job) = state.store.load(id) else {
        return error(StatusCode::NOT_FOUND, "no such file");
    };
    let expected = jobs::extension(&job.format);
    if job.status != "done" || extension != expected {
        return error(StatusCode::NOT_FOUND, "no such file");
    }
    match tokio::fs::read(state.store.video_path(id, &job.format)).await {
        Ok(bytes) => ([("content-type", mime_of(&job.format))], bytes).into_response(),
        Err(_) => error(StatusCode::NOT_FOUND, "no such file"),
    }
}

/// Adds what a client needs to build a spec: each animation's index, and how acts refer to characters.
fn with_usage(mut catalogue: Value) -> Value {
    if let Some(animations) = catalogue["animations"].as_array_mut() {
        for (index, animation) in animations.iter_mut().enumerate() {
            animation["index"] = json!(index);
            // Trigger words are for the app's own suggestions; the LLM picks animations itself.
            if let Some(object) = animation.as_object_mut() {
                object.remove("words");
                if let Some(looks) = object.remove("looks") {
                    object.insert("description".into(), looks);
                }
            }
        }
    }
    catalogue["usage"] = json!({
        "rules": [
            "Every character can use every animation, so any animation id works on any character.",
            "A spec's acts is a list of {letterIndex, animationIndex} or {letterIndex, animationId}, one per animated character.",
            "animationIndex is the animation's index from animations[]. Either that or animationId can be sent.",
            "letterIndex is the position of the character in the text, counting from 0. Words are joined by one space, and that space counts as a position.",
            "animationId, when used, must be exactly one of the ids in animations[].id (case-sensitive).",
            "Stick-man figures use stickManMoves[] ids and take a letter position too (figures[].letterIndex)."
        ],
        "example": {
            "text": "Hi there",
            "acts": [
                { "letterIndex": 0, "animationIndex": 0 },
                { "letterIndex": 3, "animationId": "spin" }
            ],
            "durationMs": 6000
        },
        "notes": "In the example, position 0 is H and gets animation index 0 (jump). Position 3 is t and gets spin by id. H=0, i=1, space=2, t=3."
    });
    catalogue
}

/// Turns each act's animationIndex into the matching animationId, so the spec only has ids from then on.
fn resolve_animation_indexes(body: &mut Value) -> Result<(), String> {
    resolve_acts(body.get_mut("acts"))?;
    if let Some(segments) = body.get_mut("timeline").and_then(Value::as_array_mut) {
        for segment in segments {
            resolve_acts(segment.get_mut("acts"))?;
        }
    }
    Ok(())
}

fn resolve_acts(acts: Option<&mut Value>) -> Result<(), String> {
    let Some(acts) = acts.and_then(Value::as_array_mut) else {
        return Ok(());
    };
    for act in acts {
        let Some(object) = act.as_object_mut() else {
            continue;
        };
        if let Some(index) = object.remove("animationIndex") {
            let index = index.as_u64().ok_or("animationIndex must be a whole number")?;
            let animation = scene::animations::Animation::ALL
                .get(index as usize)
                .ok_or_else(|| format!("animationIndex {index} does not exist (see GET /catalogue)"))?;
            object.insert("animationId".into(), json!(animation.id()));
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn animation_index_becomes_its_id() {
        let mut body = json!({ "text": "Hi", "durationMs": 3000, "acts": [{ "letterIndex": 0, "animationIndex": 0 }] });
        resolve_animation_indexes(&mut body).unwrap();
        assert_eq!(body["acts"][0]["animationId"], "jump");
        assert!(body["acts"][0].get("animationIndex").is_none());
    }

    #[test]
    fn unknown_animation_index_is_refused() {
        let mut body = json!({ "text": "Hi", "durationMs": 3000, "acts": [{ "letterIndex": 0, "animationIndex": 99 }] });
        assert!(resolve_animation_indexes(&mut body).is_err());
    }
}

/// Checks that an uploaded background exists and fits, and takes a video's length when none was given.
fn check_background(spec: &mut spec::Spec, uploads: &PathBuf) -> Result<(), String> {
    let Some(background) = spec.background.clone() else {
        return Ok(());
    };
    let (id, wanted) = match &background {
        spec::Background::Image { id } => (id, uploads::Kind::Image),
        spec::Background::Video { id } => (id, uploads::Kind::Video),
        _ => return Ok(()),
    };
    let path = jobs::find_upload(uploads, id).ok_or("no uploaded background with that id")?;
    let extension = path.extension().and_then(|e| e.to_str()).unwrap_or("");
    if uploads::kind_of_extension(extension) != Some(wanted) {
        return Err(format!("that upload is not a {}", wanted.name()));
    }
    if wanted == uploads::Kind::Video {
        let info = render::probe(&path)?;
        if info.duration_ms > spec::MAX_CLIP_MS {
            return Err(format!("the background video is longer than {} seconds", spec::MAX_CLIP_MS / 1000));
        }
        if spec.duration_ms == 0 {
            spec.duration_ms = info.duration_ms;
        }
    }
    Ok(())
}

async fn post_upload(State(state): State<AppState>, headers: HeaderMap, mut multipart: Multipart) -> Response {
    if !authorized(&headers, &state.api_key) {
        return unauthorized();
    }
    let field = match multipart.next_field().await {
        Ok(Some(field)) => field,
        _ => return error(StatusCode::BAD_REQUEST, "send the file in a form field"),
    };
    let bytes = match field.bytes().await {
        Ok(bytes) => bytes,
        Err(_) => return error(StatusCode::BAD_REQUEST, "the upload could not be read"),
    };
    let Some((kind, extension)) = uploads::sniff(&bytes) else {
        return error(StatusCode::UNSUPPORTED_MEDIA_TYPE, "use a PNG, JPEG or WebP picture, or an MP4 or WebM video");
    };
    let limit = if kind == uploads::Kind::Image { uploads::IMAGE_LIMIT } else { uploads::VIDEO_LIMIT };
    if bytes.len() > limit {
        return error(StatusCode::PAYLOAD_TOO_LARGE, "the file is too large");
    }
    let id = uuid::Uuid::new_v4().to_string();
    let path = state.store.uploads_dir().join(format!("{id}.{extension}"));
    if tokio::fs::write(&path, &bytes).await.is_err() {
        return error(StatusCode::INTERNAL_SERVER_ERROR, "could not save the upload");
    }
    (StatusCode::CREATED, Json(json!({ "id": id, "kind": kind.name() }))).into_response()
}

async fn get_llms_txt() -> Response {
    ([("content-type", "text/plain; charset=utf-8")], docs::llms_txt()).into_response()
}

/// A job body can carry a picture or video inline, base64 in a data URL, so it may be large.
const JOB_BODY_LIMIT: usize = 140 * 1024 * 1024;

/// Turns an inline background ({"type": "image" | "video", "data": "data:<type>;base64,..."}) into a stored
/// upload, and rewrites the background to refer to it by id. Everything after this works as for an upload id.
fn store_inline_background(body: &mut Value, uploads: &PathBuf) -> Result<(), String> {
    use base64::Engine;
    let Some(background) = body.get_mut("background").and_then(Value::as_object_mut) else {
        return Ok(());
    };
    let Some(data) = background.get("data").and_then(Value::as_str).map(str::to_string) else {
        return Ok(());
    };
    let wanted = background.get("type").and_then(Value::as_str).unwrap_or("");
    let encoded = data.split_once(",").map(|(_, rest)| rest).unwrap_or(&data);
    let bytes = base64::engine::general_purpose::STANDARD
        .decode(encoded.trim())
        .map_err(|_| "the background data is not valid base64".to_string())?;
    let (kind, extension) = uploads::sniff(&bytes).ok_or("the background data is not a PNG, JPEG, WebP, MP4 or WebM file")?;
    if kind.name() != wanted {
        return Err(format!("the background type is {wanted} but the data is a {}", kind.name()));
    }
    let limit = if kind == uploads::Kind::Image { uploads::IMAGE_LIMIT } else { uploads::VIDEO_LIMIT };
    if bytes.len() > limit {
        return Err("the background file is too large".into());
    }
    let id = uuid::Uuid::new_v4().to_string();
    std::fs::write(uploads.join(format!("{id}.{extension}")), &bytes).map_err(|_| "could not save the background".to_string())?;
    background.remove("data");
    background.insert("id".into(), json!(id));
    Ok(())
}
