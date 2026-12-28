# Animation library: Implementation Plan

**Goal:** One library of animations that work on every character. The app picks a letter and an animation
for each word; the user can change both.

**Replaces:** the whole-text presets, keyframe specs, font text and the figure-based word actions.

- `scene/Rigs.kt`: character shapes.
- `scene/Actor.kt`: what an animation can do to a letter.
- `scene/Animations.kt`: the library (`Animation`).
- `scene/Scenes.kt`: automatic pick, layout, one frame. Words play one after another.
- `spec/AnimationSpec.kt`: text, one `Act(letterIndex, animationId)` per animated character, duration, style.

**Limits:** English letters, digits and basic punctuation only. Every animation starts and ends as plain text.
The user builds and tests; nothing here has been compiled.

**Editing:** suggestions are live previews. Tapping a letter in the editor switches its animation on or off
and picks it from previews of the whole library (`ui/LetterDialog.kt`). Animated letters take turns.

**Screens:** home shows the typed text in every animation as a scrolling grid. A bottom bar switches to saved templates,
recent clips and settings. Export asks for file type and shape in a labelled dialog (`ui/ExportPanel.kt`).

**Sentences:** shown whole, with one moving letter in every word (`scene/Shots.kt`). A new part starts only
at punctuation or a new line. Clips run up to 30 seconds. With AI on, the provider picks each word's letter and
animation and is told the style made for each character; the app keeps its own parts.

**Library:** Settings opens a character library (`ui/LibraryScreen.kt`). Its tiles and the letter picker
draw without a background (`ui/AnimationTiles.kt`).

**Typewriter:** an option (`AnimationSpec.typewriter`) that types the text in, subtitle style; each
moving letter starts as the typing reaches it. A setting, on by default, decides it for new animations.

**Canvas editing:** pinch to resize; hold one second then drag to move, or lift for a menu with Edit text
(`ui/Preview.kt`). There are no size or position sliders.

**Templates on Create:** saved templates show above the suggestions, four at first with a Show all button.
