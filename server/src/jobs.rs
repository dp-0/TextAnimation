//! Job records: one JSON file for the job, one for its spec, and the finished video. One worker runs them in turn.
use crate::spec::Spec;
use serde::{Deserialize, Serialize};
use std::path::PathBuf;

#[derive(Clone)]
pub struct Store {
    dir: PathBuf,
    uploads: PathBuf,
}

/// Files older than this are deleted.
pub const KEEP_FOR: std::time::Duration = std::time::Duration::from_secs(24 * 60 * 60);

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
pub struct Job {
    pub id: String,
    /// queued, running, done or failed
    pub status: String,
    /// mp4 or gif
    pub format: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub error: Option<String>,
}

impl Store {
    /// `data_dir` holds `jobs/` and `uploads/`.
    pub fn new(data_dir: PathBuf) -> std::io::Result<Self> {
        let dir = data_dir.join("jobs");
        let uploads = data_dir.join("uploads");
        std::fs::create_dir_all(&dir)?;
        std::fs::create_dir_all(&uploads)?;
        Ok(Store { dir, uploads })
    }

    pub fn uploads_dir(&self) -> &PathBuf {
        &self.uploads
    }

    /// Deletes jobs and uploads older than KEEP_FOR.
    pub fn sweep(&self) {
        for dir in [&self.dir, &self.uploads] {
            let Ok(entries) = std::fs::read_dir(dir) else {
                continue;
            };
            for entry in entries.flatten() {
                let old = entry
                    .metadata()
                    .and_then(|m| m.modified())
                    .ok()
                    .and_then(|t| t.elapsed().ok())
                    .map(|age| age > KEEP_FOR)
                    .unwrap_or(false);
                if old {
                    let _ = std::fs::remove_file(entry.path());
                }
            }
        }
    }

/// Only a UUID is a valid job id, so an id can never point outside the folder.
    fn valid_id(id: &str) -> bool {
        uuid::Uuid::parse_str(id).is_ok()
    }

    fn job_path(&self, id: &str) -> PathBuf {
        self.dir.join(format!("{id}.json"))
    }

    fn spec_path(&self, id: &str) -> PathBuf {
        self.dir.join(format!("{id}.spec.json"))
    }

    pub fn video_path(&self, id: &str, format: &str) -> PathBuf {
        self.dir.join(format!("{id}.{}", extension(format)))
    }

    /// Saves the spec and a queued job record; returns the new id.
    pub fn create(&self, spec: &Spec) -> std::io::Result<String> {
        let id = uuid::Uuid::new_v4().to_string();
        std::fs::write(self.spec_path(&id), serde_json::to_vec(spec)?)?;
        let format = spec.format.clone().unwrap_or_else(|| "mp4".into());
        self.save(&Job { id: id.clone(), status: "queued".into(), format, error: None })?;
        Ok(id)
    }

    pub fn save(&self, job: &Job) -> std::io::Result<()> {
        std::fs::write(self.job_path(&job.id), serde_json::to_vec(job)?)
    }

    pub fn load(&self, id: &str) -> Option<Job> {
        if !Self::valid_id(id) {
            return None;
        }
        let bytes = std::fs::read(self.job_path(id)).ok()?;
        serde_json::from_slice(&bytes).ok()
    }

    pub fn spec(&self, id: &str) -> Option<Spec> {
        if !Self::valid_id(id) {
            return None;
        }
        let bytes = std::fs::read(self.spec_path(id)).ok()?;
        serde_json::from_slice(&bytes).ok()
    }
}

/// Runs one queued job from start to finish and records the result.
pub async fn run(store: &Store, id: &str) {
    let Some(mut job) = store.load(id) else {
        return;
    };
    job.status = "running".into();
    let _ = store.save(&job);

    let result = match store.spec(id) {
        Some(spec) => {
            let uploads = store.uploads_dir().clone();
            let behind = crate::render::Behind::from_spec(&spec, |upload| find_upload(&uploads, upload));
            match behind {
                Ok(behind) => crate::render::render(spec, store.video_path(id, &job.format), behind).await,
                Err(message) => Err(message),
            }
        }
        None => Err("the saved spec is missing".to_string()),
    };
    match result {
        Ok(()) => job.status = "done".into(),
        Err(message) => {
            job.status = "failed".into();
            job.error = Some(message);
        }
    }
    let _ = store.save(&job);
}

/// The file of an upload by its id, whatever its extension is.
pub fn find_upload(dir: &PathBuf, id: &str) -> Option<PathBuf> {
    if uuid::Uuid::parse_str(id).is_err() {
        return None;
    }
    std::fs::read_dir(dir)
        .ok()?
        .flatten()
        .map(|entry| entry.path())
        .find(|path| path.file_stem().and_then(|s| s.to_str()) == Some(id))
}

/// The file extension for a format.
pub fn extension(format: &str) -> &'static str {
    match format {
        "gif" => "gif",
        "webm" => "webm",
        _ => "mp4",
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn job_json_omits_none_error() {
        let job = Job { id: "id".into(), status: "done".into(), format: "mp4".into(), error: None };
        let value = serde_json::to_value(&job).unwrap();
        assert!(value.get("error").is_none());
    }
}
