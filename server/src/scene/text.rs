//! Words, the default animation for each letter, and how a text is cut into shots and timed.
//! Port of the text rules in scene/Scenes.kt and scene/Shots.kt.
// The spec builder and its rules are kept for a future endpoint; /plan does not use them yet.
#![allow(dead_code)]

use super::animations::Animation;
use super::glyphs::rig_for;
use crate::spec::{Act, Figure, Scene, Spec, Style};
use std::collections::HashSet;

pub const MAX_CHARS: usize = 200;
pub const MAX_CLIP_MS: i64 = 100_000;
pub const ACT_MS: i64 = 3000;
pub const TYPE_MS: i64 = 150;
pub const MOVE_MS: i64 = 2000;
pub const MAX_MOVE_SHARE: f32 = 0.6;
const SENTENCE_BREAKS: &str = ".,!?;:";
const SAME_AS: [(&str, &str); 7] = [
    ("\u{2019}", "'"),
    ("\u{2018}", "'"),
    ("\u{201C}", "\""),
    ("\u{201D}", "\""),
    ("\u{2026}", "..."),
    ("\u{2013}", "-"),
    ("\u{2014}", "-"),
];
/// Letters whose animation shows off best, strongest first.
const RANKING: &str = "PKTVOMASWYZXGCJIRLBDEFHNQU";

/// The words of `text` in characters we can draw, where there is a plain equivalent.
pub fn words_of(text: &str) -> Vec<String> {
    let mut plain = text.to_string();
    for (from, to) in SAME_AS {
        plain = plain.replace(from, to);
    }
    plain.split_whitespace().map(String::from).collect()
}

pub fn can_draw(text: &str) -> bool {
    words_of(text).iter().all(|word| word.chars().all(|c| rig_for(c).is_some()))
}

/// The animation a character gets unless the user picks another.
pub fn default_animation(character: char) -> Animation {
    use Animation::*;
    match character.to_uppercase().next().unwrap_or(character) {
        'A' => Split, 'B' => Puff, 'C' => Chomp, 'D' => Wide, 'E' => Stretch, 'F' => Hello, 'G' => Spin,
        'H' => Jump, 'I' => Stretch, 'J' => Swing, 'K' => Kick, 'L' => Slide, 'M' => Walk, 'N' => Flip,
        'O' => Roll, 'P' => Zoom, 'Q' => Shake, 'R' => Walk, 'S' => Slither, 'T' => Helicopter, 'U' => Skip,
        'V' => Fly, 'W' => Wave, 'X' => Spin, 'Y' => Cheer, 'Z' => Sleep, '0' => Roll,
        _ if character.is_ascii_digit() => Spin,
        _ => Jump,
    }
}

/// Positions in a word, best actor first.
pub fn ranked_letters(word: &[char]) -> Vec<usize> {
    let mut positions: Vec<usize> = (0..word.len()).collect();
    positions.sort_by_key(|&i| {
        let upper = word[i].to_ascii_uppercase();
        match RANKING.find(upper) {
            Some(rank) => rank,
            None if word[i].is_ascii_digit() => RANKING.len(),
            None => RANKING.len() + 1,
        }
    });
    positions
}

/// The letter of `word` that moves (index within the word) and its animation. Choice 0 is the app's own pick:
/// the animation the word names, if it names one. Higher numbers move other letters, then other animations.
pub fn auto_act(word: &str, choice: usize) -> (usize, Animation) {
    let chars: Vec<char> = word.chars().collect();
    let ranked = ranked_letters(&chars);
    let actor = ranked[choice % ranked.len()];
    let named = Animation::ALL.iter().copied().find(|a| a.named_by(word));
    let base = match (choice, named) {
        (0, Some(animation)) => animation,
        _ => default_animation(chars[actor]),
    };
    let index = Animation::ALL.iter().position(|a| *a == base).unwrap_or(0);
    let animation = Animation::ALL[(index + choice / ranked.len()) % Animation::ALL.len()];
    (actor, animation)
}

/// Where each word begins in the joined text.
pub fn starts_of(lengths: &[usize]) -> Vec<usize> {
    let mut starts = Vec::with_capacity(lengths.len());
    let mut start = 0;
    for length in lengths {
        starts.push(start);
        start += length + 1;
    }
    starts
}

pub fn duration_for(animated: usize) -> i64 {
    (animated.max(1) as i64 * ACT_MS).min(MAX_CLIP_MS)
}

/// The text split at punctuation and new lines; each part is shown on its own.
pub fn parts_of(text: &str) -> Vec<Vec<String>> {
    let mut result = Vec::new();
    for line in text.split('\n') {
        let mut parts: Vec<Vec<String>> = Vec::new();
        for word in words_of(line) {
            let continues = parts
                .last()
                .and_then(|part| part.last())
                .and_then(|last| last.chars().last())
                .map(|c| !SENTENCE_BREAKS.contains(c))
                .unwrap_or(false);
            match parts.last_mut() {
                Some(part) if continues => part.push(word),
                _ => parts.push(vec![word]),
            }
        }
        result.extend(parts);
    }
    result
}

/// Null-free builder: a spec for the text with one letter of every word animated, as the app builds it.
/// Returns None when the text is blank, too long, or has characters we cannot draw.
pub fn build_spec(text: &str, style: Style, choice: usize) -> Option<Spec> {
    let words = words_of(text);
    let joined = words.join(" ");
    if words.is_empty() || joined.chars().count() > MAX_CHARS || !can_draw(&joined) {
        return None;
    }
    let lengths: Vec<usize> = words.iter().map(|w| w.chars().count()).collect();
    let starts = starts_of(&lengths);
    let acts = words
        .iter()
        .enumerate()
        .map(|(i, word)| {
            let (letter, animation) = auto_act(word, choice);
            Act { letter_index: starts[i] + letter, animation_id: Some(animation.id().to_string()) }
        })
        .collect();
    let parts = parts_of(text);
    let scenes = if parts.len() == 1 {
        Vec::new()
    } else {
        parts.iter().map(|p| Scene { words: p.len(), weight: p.len() as i64 * ACT_MS }).collect()
    };
    let spec = Spec {
        text: joined,
        acts,
        duration_ms: duration_for(words.len()),
        style,
        scenes,
        typewriter: false,
        stickers: Vec::new(),
        figures: Vec::new(),
        timeline: Vec::new(),
        background: None,
        size: None,
        format: None,
    };
    Some(timed(spec, false))
}

/// Sets the clip length and scene weights from the parts of the text. `typed` gives the typewriter pacing.
pub fn timed(spec: Spec, typed: bool) -> Spec {
    let parts: Vec<String> = shots_of(&spec).into_iter().map(|s| s.spec.text).collect();
    let millis: Vec<i64> = parts
        .iter()
        .map(|p| {
            if typed {
                p.chars().count() as i64 * TYPE_MS + MOVE_MS
            } else {
                words_of(p).len() as i64 * ACT_MS
            }
        })
        .collect();
    let scenes = if parts.len() == 1 {
        Vec::new()
    } else {
        parts
            .iter()
            .enumerate()
            .map(|(i, p)| Scene { words: words_of(p).len(), weight: millis[i] })
            .collect()
    };
    Spec {
        typewriter: typed,
        scenes,
        duration_ms: millis.iter().sum::<i64>().min(MAX_CLIP_MS),
        ..spec
    }
}

/// One scene as a spec of its own, and when it starts.
#[derive(Clone)]
pub struct Shot {
    pub spec: Spec,
    pub start_ms: i64,
}

pub fn shots_of(spec: &Spec) -> Vec<Shot> {
    if spec.scenes.is_empty() {
        return vec![Shot { spec: spec.clone(), start_ms: 0 }];
    }
    let words = words_of(&spec.text);
    let total: i64 = spec.scenes.iter().map(|s| s.weight).sum::<i64>().max(1);
    let mut word = 0usize;
    let mut offset = 0usize;
    let mut before = 0i64;
    let mut shots = Vec::new();
    for scene in &spec.scenes {
        let end_word = (word + scene.words).min(words.len());
        let text = words[word.min(end_word)..end_word].join(" ");
        let text_len = text.chars().count();
        let start = spec.duration_ms * before / total;
        before += scene.weight;
        let end = spec.duration_ms * before / total;
        let acts = spec
            .acts
            .iter()
            .filter(|a| a.letter_index >= offset && a.letter_index < offset + text_len)
            .map(|a| Act { letter_index: a.letter_index - offset, animation_id: a.animation_id.clone() })
            .collect();
        let figures = spec
            .figures
            .iter()
            .filter(|f| f.letter_index >= offset && f.letter_index < offset + text_len)
            .map(|f| Figure { letter_index: f.letter_index - offset, ..f.clone() })
            .collect();
        let part = Spec {
            text,
            acts,
            figures,
            duration_ms: (end - start).max(1),
            scenes: Vec::new(),
            ..spec.clone()
        };
        shots.push(Shot { spec: part, start_ms: start });
        word += scene.words;
        offset += text_len + 1;
    }
    shots
}

/// The shot on screen at `time_ms`; the last one stays up after the clip ends.
pub fn shot_at(spec: &Spec, time_ms: i64) -> Shot {
    let shots = shots_of(spec);
    shots
        .iter()
        .rev()
        .find(|s| s.start_ms <= time_ms)
        .cloned()
        .unwrap_or_else(|| shots[0].clone())
}

/// Everything that takes a turn: the moving letters, and the stick-men playing a letter animation.
pub fn turns(spec: &Spec) -> Vec<Act> {
    let replaced: HashSet<usize> = spec.figures.iter().map(|f| f.letter_index).collect();
    let mut acts: Vec<Act> = spec
        .acts
        .iter()
        .filter(|a| !replaced.contains(&a.letter_index))
        .cloned()
        .collect();
    acts.extend(spec.figures.iter().filter_map(|f| {
        f.animation.as_ref().map(|animation| Act { letter_index: f.letter_index, animation_id: Some(animation.clone()) })
    }));
    acts.sort_by_key(|a| a.letter_index);
    acts
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn words_are_split_and_quotes_normalised() {
        assert_eq!(words_of("  Hi\u{2019}s   there "), vec!["Hi's", "there"]);
    }

    #[test]
    fn starts_count_one_space_between_words() {
        assert_eq!(starts_of(&[2, 3, 1]), vec![0, 3, 7]);
    }

    #[test]
    fn parts_break_at_punctuation_and_new_lines() {
        let parts = parts_of("one two, three four\nfive");
        assert_eq!(parts.len(), 3);
        assert_eq!(parts[0], vec!["one", "two,"]);
        assert_eq!(parts[1], vec!["three", "four"]);
        assert_eq!(parts[2], vec!["five"]);
    }

    #[test]
    fn default_animations_match_the_app() {
        assert_eq!(default_animation('H'), Animation::Jump);
        assert_eq!(default_animation('g'), Animation::Spin);
        assert_eq!(default_animation('7'), Animation::Spin);
        assert_eq!(default_animation('!'), Animation::Jump);
    }

    #[test]
    fn a_trigger_word_picks_its_animation_on_the_first_letter() {
        assert_eq!(auto_act("spin", 0).1, Animation::Spin);
        // The best actor for "PK" is P (rank 0 in the ranking).
        assert_eq!(auto_act("pk", 0).0, 0);
    }

    #[test]
    fn build_spec_gives_one_act_per_word_inside_the_text() {
        let spec = build_spec("hello big world", Style::default(), 0).unwrap();
        assert_eq!(spec.acts.len(), 3);
        assert!(spec.acts.iter().all(|a| a.letter_index < spec.text.chars().count()));
        assert_eq!(spec.duration_ms, 3 * ACT_MS);
    }

    #[test]
    fn shots_shift_letter_positions_into_their_own_text() {
        let mut spec = build_spec("ab cd", Style::default(), 0).unwrap();
        spec.scenes = vec![Scene { words: 1, weight: 1 }, Scene { words: 1, weight: 1 }];
        let shots = shots_of(&spec);
        assert_eq!(shots.len(), 2);
        assert_eq!(shots[1].spec.text, "cd");
        assert!(shots[1].spec.acts.iter().all(|a| a.letter_index < 2));
    }
}
