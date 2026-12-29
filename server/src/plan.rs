//! POST /plan: turns a sentence into a spec, using the app's own rules for which letter moves and how.
use crate::scene::text::build_spec;
use crate::spec::{Spec, Style};
use serde::Deserialize;

#[derive(Deserialize)]
pub struct PlanRequest {
    pub text: String,
}

pub fn make_plan(text: &str) -> Result<Spec, String> {
    let mut spec = build_spec(text, Style::default(), 0)
        .ok_or("the text is empty, longer than 200 characters, or has characters the server cannot draw")?;
    crate::spec::check(&mut spec)?;
    Ok(spec)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn plan_names_its_animation_from_the_word() {
        let spec = make_plan("spin hello").unwrap();
        assert_eq!(spec.acts[0].animation_id, "spin");
        assert_eq!(spec.text, "spin hello");
        assert!(spec.acts.iter().all(|a| a.letter_index < spec.text.chars().count()));
    }

    #[test]
    fn plan_rejects_blank_long_and_undrawable_text() {
        assert!(make_plan("   ").is_err());
        assert!(make_plan(&"a".repeat(201)).is_err());
        assert!(make_plan("price 5€").is_err());
    }
}
