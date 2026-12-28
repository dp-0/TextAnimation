# KICK scene: Implementation Plan

**Goal:** Typing "KICK" gives a scene where the K becomes a character and kicks the I, in preview and export.
**Spec:** `docs/superpowers/specs/2026-12-28-letter-characters-design.md` (milestone 1)
**Constraints:** the user builds and tests; no Gradle runs while implementing. A–Z, a–z, digits and basic punctuation are drawn.

- [ ] `AnimationSpec.scene: Scene(actionId, actorIndex)`, validated in `SpecValidator`.
- [ ] `scene/Rigs.kt` (letter strokes), `scene/KickScene.kt` (poses), `scene/Scenes.kt` (`buildScene`, `sceneFrame`).
- [ ] `FrameDrawer` draws scenes, so preview, GIF and MP4 all get it.
- [ ] Scene is the first suggestion; AI replies cannot set it; saved presets rebuild it.
- [ ] Editor hides delay, easing and font for a scene.
- [ ] Tests in `scene/SceneTest.kt`.
