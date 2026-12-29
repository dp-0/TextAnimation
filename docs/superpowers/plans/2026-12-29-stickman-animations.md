# Stick-man Animations Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Steps use checkbox syntax.

**Goal:** a stick-man can play any letter animation.

**Architecture:** the standing stick-man becomes one more `Rig` (with a head), so `Actor` and the library work on it.

**Spec:** `docs/superpowers/specs/2026-12-29-stickman-animations-design.md`

**Global Constraints:** do not run Gradle (the owner does), so tests are written but unverified; `scene/` stays
free of Android classes; new fields have defaults; preview and export both go through `drawFrame`.

**Review Focus:** old saved posts without `animation`; a head that must follow its body; "jump"/"wave" meaning two
things; typewriter off (timing must count the stick-man's turn); flipped canvas stick-man.

### Task 1: Data and editing
**Files:** `spec/Sticker.kt`, `spec/SpecValidator.kt`, `scene/Shots.kt`, `editor/EditorState.kt`, `editor/SavedPresets.kt`
**Produces:** `Figure.animation: String? = null`, `Sticker.animation: String? = null`,
`AnimationSpec.turns(): List<Act>`, `withFigure(letterIndex, move, animation: String? = null)`
- [ ] Tests in `SpecValidatorTest`, `EditorStateTest`, `SavedPresetsTest`
- [ ] Implement, commit

### Task 2: Drawing
**Files:** `scene/Rigs.kt`, `scene/Actor.kt`, `scene/Stickers.kt`, `scene/Scenes.kt`, `render/FrameDrawer.kt`
**Produces:** `Rig.head: Dot?`, `Rig.weight: Float`, `stickRig(width: Float, side: Float): Rig`
- [ ] Tests in `StickersTest`
- [ ] Implement, commit

### Task 3: Picking it
**Files:** `ui/AnimationTiles.kt`, `ui/LetterDialog.kt`, `ui/StickerDialogs.kt`, `ui/EditorScreen.kt`
- [ ] Animation tiles that show the stick-man, in both dialogs
- [ ] Commit
