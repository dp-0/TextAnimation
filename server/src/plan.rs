//! POST /plan: lists each unique character in the text and the animations that can be used on it.
use crate::scene::animations::Animation;
use crate::scene::glyphs::rig_for;
use crate::scene::text::{MAX_CHARS, default_animation, words_of};
use crate::spec::MOVE_IDS;
use serde::Deserialize;
use serde_json::{Value, json};
use std::collections::HashSet;

#[derive(Deserialize)]
pub struct PlanRequest {
    pub text: String,
}

/// Every character in the text once, in order of first appearance, each with the animations it can use.
/// Every animation works on every character, so each list is the full library; `defaultAnimation` is the
/// app's pick for that character.
pub fn make_plan(text: &str) -> Result<Value, String> {
    let normalised = words_of(text).join(" ");
    if normalised.is_empty() {
        return Err("text is empty".into());
    }
    if normalised.chars().count() > MAX_CHARS {
        return Err(format!("text must be at most {MAX_CHARS} characters"));
    }
    let animation_ids: Vec<&str> = Animation::ALL.iter().map(|a| a.id()).collect();
    let mut seen = HashSet::new();
    let mut characters = Vec::new();
    for character in normalised.chars() {
        if character == ' ' || !seen.insert(character) {
            continue;
        }
        if rig_for(character).is_none() {
            return Err(format!("the server cannot draw {character:?} (see GET /catalogue)"));
        }
        characters.push(json!({
            "char": character.to_string(),
            "defaultAnimation": default_animation(character).id(),
            "animations": animation_ids,
        }));
    }
    Ok(json!({
        "text": normalised,
        "characters": characters,
        "stickManMoves": MOVE_IDS,
    }))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn each_unique_character_is_listed_once_in_order() {
        let plan = make_plan("hello hi").unwrap();
        let chars: Vec<&str> = plan["characters"].as_array().unwrap().iter().map(|c| c["char"].as_str().unwrap()).collect();
        assert_eq!(chars, vec!["h", "e", "l", "o", "i"]);
    }

    #[test]
    fn each_character_lists_all_animations_and_its_default() {
        let plan = make_plan("H").unwrap();
        let first = &plan["characters"][0];
        assert_eq!(first["defaultAnimation"], "jump");
        assert_eq!(first["animations"].as_array().unwrap().len(), 27);
        assert_eq!(plan["stickManMoves"].as_array().unwrap().len(), 7);
    }

    #[test]
    fn plan_rejects_blank_long_and_undrawable_text() {
        assert!(make_plan("   ").is_err());
        assert!(make_plan(&"a".repeat(201)).is_err());
        assert!(make_plan("price 5€").is_err());
    }
}
