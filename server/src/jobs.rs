//! Job records: one JSON file for the job, one for its spec, and the finished video. One worker runs them in turn.
use crate::spec::Spec;
use serde::{Deserialize, Serialize};
use std::path::PathBuf;

#[derive(Clone)]
pub struct Store {
    dir: PathBuf,
}

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
pub struct Job {
    pub id: String,
    /// queued, running, done or failed
    pub status: String,
    /// mp4 or gif
    pub format: String,
    pub error: Option<String>,
}

impl Store {
    pub fn new(dir: PathBuf) -> std::io::Result<Self> {
        std::fs::create_dir_all(&dir)?;
        Ok(Store { dir })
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
        let extension = if format == "gif" { "gif" } else { "mp4" };
        self.dir.join(format!("{id}.{extension}"))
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
        Some(spec) => crate::render::render(spec, store.video_path(id, &job.format)).await,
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
