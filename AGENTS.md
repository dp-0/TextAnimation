# Text Animation: guide for AI assistants

An Android app that turns typed text into a looping animated post. A user picks an animation, adjusts it on
the canvas, and shares or saves it as MP4 or GIF.

## Working rules

- **Do not run Gradle builds, tests or emulators.** The owner builds and tests. Write the code and tests,
  check them by reading, and say plainly that they are unverified.
- Write a test with each change in behaviour, even though you will not run it.
- Work on a branch, not `main`. Commit only your own changes.
- Explain things in plain words. The owner reads results, not code walkthroughs.

Commands for the owner:

```bash
./gradlew testDebugUnitTest installDebug
./gradlew connectedDebugAndroidTest
```

## Stack

Kotlin, Jetpack Compose (Material 3), DataStore, kotlinx.serialization, OkHttp, MediaCodec/MediaMuxer, our own
GIF encoder, AdMob with the consent SDK. minSdk 24, compileSdk 36.1.

The Android Gradle plugin has Kotlin built in: do not add the `org.jetbrains.kotlin.android` plugin. Check a
new library's required compileSdk before adding it.

## Product decisions

These came from the owner. Do not undo them without asking.

- Animation is **per character**: one letter moves and the rest stay readable. Whole-word effects and word
  "action scenes" were tried and rejected.
- Letters are our own stroke drawings. **No downloadable fonts**: they cannot bend. Only English letters,
  digits and basic punctuation can be drawn.
- No emoji stickers. The stick-man can stand on the canvas or replace any character, and can play any letter animation
  as well as its own moves.
- A sentence stays whole on screen. It splits into parts only at `. , ! ? ; :` or a new line.
- Typewriter is a setting, on by default.
- No "offline only" setting.
- AI is optional, uses the user's own provider and key, and may only choose from our animations. The app
  falls back to its own rules when a reply is unusable.

## Code map

Under `app/src/main/java/com/example/textanimation/`:

| Folder | What it holds |
|---|---|
| `spec/` | `AnimationSpec`, the one description of a post, and its validator |
| `scene/` | Pure geometry: letter shapes (`Rigs`), the animation library (`Animations`), layout and timing (`Scenes`, `Shots`), stick-man poses (`Stickers`) |
| `render/` | `drawFrame`, used by preview **and** export |
| `export/` | MP4 and GIF writers, saving |
| `editor/` | Undo/redo, edits, view model, saved templates and recent clips |
| `ui/` | Compose screens; `Preview` handles the canvas gestures |
| `ai/`, `analysis/` | Provider calls and the built-in suggestion rules |
| `settings/`, `ads/`, `net/`, `config/` | Settings and key storage, ads and consent, URL policy, limits |

## Rules that keep it working

- Anything drawn goes through `drawFrame`, so preview and export always match.
- Keep `scene/` free of Android classes, so unit tests can run it.
- A field added to `AnimationSpec` needs a default (old saved data must open), a check in `SpecValidator`,
  and handling in `shotsOf`, `withText` and `SavedPreset.applyTo`.
- Character positions are indexes into the whole text; a shot shifts them by its offset.
- At a move's progress 0 and 1 a letter is at rest.
- Limits live in `config/Limits.kt`: 200 characters, 30 seconds, 15 frames a second.

Built-in templates live in `editor/BuiltInTemplates.kt`. Their words are original lines written for this
app: do not add quotes from books, songs or named people.

Canvas gestures: tap a character or stick-man to change it; pinch to resize; hold one second, then drag to move.

## Before release

Replace the test ad IDs, add a privacy policy and an "ad privacy choices" entry in Settings, fill in the
store's data-safety form, and change the `com.example` package name.

## History

Designs and plans are in `docs/superpowers/`. Several are superseded (kick scene, scene actions, the first
letter-characters design); when they disagree with this file or the code, the code is right.
