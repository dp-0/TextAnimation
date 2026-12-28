# Scene actions: Implementation Plan

**Goal:** All ten actions from `docs/superpowers/specs/2026-12-28-letter-characters-design.md`.
**Constraints:** the user builds and tests. Poses are sketched outside the app first (`docs/actions-sketch.mp4`).

- [x] `scene/SceneAction.kt` (words and casting), `scene/Stage.kt` (drawing helpers), `scene/Actions.kt` (ten actions).
- [x] `buildScene` finds the action word and casts an actor; editor has "Act out" and "Who acts".
- [x] Tests in `scene/SceneTest.kt` (not yet run).
