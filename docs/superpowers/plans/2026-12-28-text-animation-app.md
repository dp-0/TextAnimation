# Text Animation App Implementation Plan (Kotlin)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A native Android app where a user types text, gets a suggested animation (rules on device, optional AI from the user's own provider), edits it, and saves it as GIF or MP4, with an export interstitial and a home banner.

**Architecture:** One Kotlin module, `app/`, with Jetpack Compose. Pure Kotlin packages (`spec`, `analysis`, `ai`, `settings` validation, `render` math, `editor` state) are tested with JUnit on the JVM. Android-only code (drawing, encoding, Keystore, file saving, ads) sits behind interfaces that tests fake.

**Tech Stack:** Kotlin (AGP 9.3.3 built-in, Kotlin 2.2.10), Compose Material 3, ViewModel, DataStore Preferences, Android Keystore (AES-GCM), kotlinx.serialization, OkHttp + MockWebServer, coroutines, `android.graphics.Canvas`, `MediaCodec` + `MediaMuxer`, `com.squareup:gifencoder:0.10.1` (Apache 2.0), Google Mobile Ads and UMP.

**Spec:** `docs/design/2026-12-28-text-animation-app-design.md`

All source paths below are under `app/src/main/java/com/example/textanimation/`; test paths are under `app/src/test/java/com/example/textanimation/`.

## Global Constraints

- minSdk 24, targetSdk 36, package `com.example.textanimation`.
- Export formats: GIF and MP4 only. No transparent background.
- No watermarks or third-party branded templates in any output.
- No import, edit, or overlay of user videos.
- API keys are stored only Keystore-encrypted, excluded from backup, and never logged.
- Text leaves the device only to the endpoint the user configured. Offline-only mode makes no AI call and shows no ads.
- Ads: one interstitial when Export is confirmed, one banner on Home only, hidden while the text field has focus or the keyboard is open. No ad in the editor, preview, settings, or during rendering.
- No paid app and no in-app purchase.
- Limits come from `LIMITS` (Task 2); no literal copies elsewhere.
- Unit tests: `./gradlew testDebugUnitTest`. No test makes a real network call.

## Drawing model (used by Tasks 2, 3, 6, 9, 10, 12)

- Output sizes: `SQUARE` 720×720, `PORTRAIT` 720×1280, `LANDSCAPE` 1280×720. MP4 uses these; GIF uses half of each. 15 fps.
- The canvas is filled with `style.background` each frame. Defaults: white text `#FFFFFF` on black `#000000`.
- Base text size = `style.sizeFraction` × canvas height (default 0.12).
- Layout: units form centered lines, wrapping at 90% of canvas width (between words; a single word wider than that breaks between letters). The block's center is at (`style.positionX`, `style.positionY`) as fractions of the canvas, default (0.5, 0.5).
- Keyframe `x`, `y` are offsets from the unit's laid-out position, as fractions of canvas width and height. `scale` and `rotation` (degrees) apply around the unit's center.
- Keyframe `t` is 0..1 within the unit's own duration. Before `startMs` a unit shows its first keyframe; after its end, its last.

## Review Focus

- **Keyboard or rotation while editing:** rotating the screen or leaving the app keeps the text, the spec, and undo history (Task 12).
- **Unreadable colors:** text color equal to background color shows a warning before export (Task 12).
- **Long single word or 200 letters:** stays inside the canvas by wrapping and shrinking (Task 6).
- **Stored key can't be decrypted** (restore to a new phone): Settings shows an empty key, no crash (Task 8).
- **AI returns different text than typed:** rejected, rules used (Task 7).

---

### Task 1: Compose setup

**Files:**
- Modify: `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`
- Create: `MainActivity.kt`

**Interfaces:**
- Produces: launcher `MainActivity` (Compose); all dependencies used later.

- [ ] **Step 1: Add plugins and dependencies.** Plugins at version `2.2.10` (must match AGP's bundled Kotlin): `org.jetbrains.kotlin.plugin.compose` and `org.jetbrains.kotlin.plugin.serialization`. Do not add `org.jetbrains.kotlin.android`; AGP 9 has Kotlin built in. Libraries: Compose BOM, `material3`, `activity-compose`, `lifecycle-viewmodel-compose`, `datastore-preferences`, `kotlinx-serialization-json:1.9.0`, `okhttp`, `mockwebserver`, `kotlinx-coroutines-android`, `kotlinx-coroutines-test`, `play-services-ads`, `user-messaging-platform`, `gifencoder:0.10.1`. Use the newest stable versions that pass the compileSdk 36 AAR metadata check. Set `buildFeatures { compose = true; buildConfig = true }`.
- [ ] **Step 2: Replace the Views theme in the same step as removing `material` and `appcompat`.** Both `themes.xml` files become `<style name="Theme.TextAnimation" parent="android:Theme.Material.NoActionBar" />` (night) and `android:Theme.Material.Light.NoActionBar` (day).
- [ ] **Step 3: Manifest.** Add `INTERNET` and `ACCESS_NETWORK_STATE` permissions, the `MainActivity` launcher entry, and the AdMob test app ID meta-data `ca-app-pub-3940256099942544~3347511713`. `MainActivity` shows `Text("Text Animation")` in a `MaterialTheme`.
- [ ] **Step 4: Build.** Run `./gradlew assembleDebug testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `git init`, check `.gitignore` excludes `local.properties` and `build/`, then `git add -A && git commit -m "switch to compose"`.

---

### Task 2: Limits and text pieces

**Files:**
- Create: `config/Limits.kt`, `spec/TextPieces.kt`
- Test: `spec/TextPiecesTest.kt`

**Interfaces:**
- Produces:
  - `object LIMITS { const val MAX_TEXT_CHARS = 200; const val MAX_CLIP_MS = 10_000L; const val FPS = 15 }`
  - `enum class UnitMode { LETTER, WORD }`
  - `data class TextPiece(val text: String, val spaceBefore: Boolean)`
  - `fun splitPieces(text: String, mode: UnitMode): List<TextPiece>`: whitespace is never a piece; letter mode uses `java.text.BreakIterator.getCharacterInstance()`.

- [ ] **Step 1: Write failing tests**

```kotlin
@Test fun letters() = assertEquals(listOf("S","T","O","P"), splitPieces("STOP", LETTER).map { it.text })
@Test fun spacesBecomeFlags() =
    assertEquals(listOf(TextPiece("a", false), TextPiece("b", true)), splitPieces(" a  b ", LETTER))
@Test fun emojiStaysWhole() = assertEquals(listOf("👍🏽","o"), splitPieces("👍🏽o", LETTER).map { it.text })
@Test fun nepaliMarksStayAttached() = assertEquals(listOf("कि"), splitPieces("कि", LETTER).map { it.text })
@Test fun blankIsEmpty() = assertEquals(emptyList<TextPiece>(), splitPieces("   ", WORD))
```

- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests "*TextPiecesTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run again.** Expected: PASS. Emoji and Devanagari are also checked on a device in Task 14, since Android's `BreakIterator` differs from the JVM's on old versions.
- [ ] **Step 5: Commit** `add limits and text splitting`.

---

### Task 3: Animation spec and validation

**Files:**
- Create: `spec/AnimationSpec.kt`, `spec/SpecValidator.kt`
- Test: `spec/SpecValidatorTest.kt`

**Interfaces:**
- Consumes: `LIMITS`.
- Produces (all `@Serializable`):
  - `enum class FontChoice { SANS, SERIF, MONO, CONDENSED }`
  - `data class TextStyle(val font: FontChoice = SANS, val sizeFraction: Double = 0.12, val color: String = "#FFFFFF", val background: String = "#000000", val positionX: Double = 0.5, val positionY: Double = 0.5)`
  - `data class Keyframe(val t: Double, val x: Double = 0.0, val y: Double = 0.0, val scale: Double = 1.0, val rotation: Double = 0.0, val opacity: Double = 1.0, val color: String? = null)` (null means `style.color`)
  - `data class AnimUnit(val text: String, val spaceBefore: Boolean, val startMs: Long, val durationMs: Long, val easing: String, val keyframes: List<Keyframe>)`
  - `data class AnimationSpec(val version: Int = 1, val motionId: String, val durationMs: Long, val style: TextStyle = TextStyle(), val units: List<AnimUnit>)`
  - `val EASINGS = setOf("linear","easeIn","easeOut","easeInOut","bounce")`
  - `fun validateSpec(spec): List<String>` (empty means valid; each error starts with the field path)

Rules: `version == 1`; `durationMs` in 1..MAX_CLIP_MS; units 1..MAX_TEXT_CHARS; unit `startMs >= 0`, `durationMs > 0`, `startMs + durationMs <= spec.durationMs`; easing in `EASINGS`; keyframes non-empty with strictly increasing `t` in 0..1; `opacity` 0..1; `scale` in (0, 10]; `x`,`y` in -2..2; all numbers finite; `sizeFraction` 0.02..0.5; positions 0..1; every color matches `#[0-9A-Fa-f]{6}`.

- [ ] **Step 1: Write failing tests.** One `valid()` helper spec, then one test per rule that changes a single field and asserts an error containing its path, for example `color = "red"` gives `units[0].keyframes[0].color`, `easing = "wobble"` gives `units[0].easing`, `durationMs = 10_001` gives `durationMs`.
- [ ] **Step 2: Run** `--tests "*SpecValidatorTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add animation spec and validation`.

---

### Task 4: Presets and rules engine

**Files:**
- Create: `analysis/Presets.kt`, `analysis/RulesEngine.kt`
- Test: `analysis/RulesEngineTest.kt`

**Interfaces:**
- Consumes: Tasks 2 and 3.
- Produces:
  - `data class Preset(val id: String, val name: String, val mode: UnitMode, val build: (List<TextPiece>, TextStyle) -> AnimationSpec)`
  - `val PRESETS`: `snap`, `slow-fade`, `bounce`, `slide`, `jump`, `dive`, `shake`, `stretch`, `split`, `typewriter`
  - `fun applyPreset(presetId: String, text: String, style: TextStyle = TextStyle()): AnimationSpec`
  - `data class Suggestion(val presetId: String, val name: String, val reason: String, val spec: AnimationSpec)`
  - `fun suggest(text: String): List<Suggestion>`: at most 4, best first, empty for blank text.

Scoring: ALL CAPS and `!` favor `snap` and `split`; `...` favors `slow-fade` and `typewriter`; the words stop→`snap`, wait→`slow-fade`, jump→`jump`, bounce→`bounce`, dive→`dive`, slide→`slide`, shake→`shake`; more than 6 words favors `typewriter`.

- [ ] **Step 1: Write failing tests**
  - `suggest("STOP!").first().presetId == "snap"`, reason non-blank
  - `suggest("wait...").first().presetId == "slow-fade"`
  - `suggest("")` is empty
  - every preset applied to `"Hi"` and to `"a".repeat(MAX_TEXT_CHARS)` passes `validateSpec`
- [ ] **Step 2: Run** `--tests "*RulesEngineTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Presets must shrink the stagger so the last unit ends within `MAX_CLIP_MS`.
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add presets and rules engine`.

---

### Task 5: Interpolation and timing

**Files:**
- Create: `render/Interpolate.kt`
- Test: `render/InterpolateTest.kt`

**Interfaces:**
- Consumes: Task 3.
- Produces:
  - `data class UnitState(val x: Double, val y: Double, val scale: Double, val rotation: Double, val opacity: Double, val color: String)`
  - `fun ease(name: String, t: Double): Double`
  - `fun stateAt(unit: AnimUnit, timeMs: Long, defaultColor: String): UnitState`
  - `fun frameCount(spec: AnimationSpec, fps: Int): Int` (rounds up)

- [ ] **Step 1: Write failing tests:** midpoint `x` with linear easing; time before `startMs` gives the first keyframe; time after the end gives the last; `ease(name, 0.0) == 0.0` and `ease(name, 1.0) == 1.0` for every name in `EASINGS`; color `#000000`→`#FFFFFF` midpoint is `#808080`; `frameCount` of 1000 ms at 10 fps is 10, of 1001 ms is 11.
- [ ] **Step 2: Run** `--tests "*InterpolateTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Ease the unit's progress first, then interpolate linearly between the surrounding keyframes.
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add interpolation`.

---

### Task 6: Layout and frame drawing

**Files:**
- Create: `render/Layout.kt`, `render/FrameDrawer.kt`
- Test: `render/LayoutTest.kt`

**Interfaces:**
- Consumes: Tasks 3 and 5; the Drawing model above.
- Produces:
  - `data class Placed(val unitIndex: Int, val centerX: Float, val centerY: Float)`
  - `data class BlockLayout(val textSize: Float, val items: List<Placed>)`
  - `fun layoutUnits(spec, width: Int, height: Int, measure: (text: String, textSize: Float) -> Float): BlockLayout`
  - `fun drawFrame(canvas: android.graphics.Canvas, spec: AnimationSpec, timeMs: Long, width: Int, height: Int)`

- [ ] **Step 1: Write failing tests** with `measure = { t, s -> t.length * s * 0.5f }`: one short line is centered on (width/2, height/2); two words too wide for 90% wrap onto two lines; a single over-wide word breaks between letters; 200 letters give every center inside the canvas, with `textSize` reduced until the block height fits 90%.
- [ ] **Step 2: Run** `--tests "*LayoutTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement layout, then `drawFrame`** as a thin layer: fill background, map `FontChoice` to `Typeface` (`SANS_SERIF`, `SERIF`, `MONOSPACE`, `sans-serif-condensed`), draw each unit at its `stateAt`.
- [ ] **Step 4: Run again.** Expected: PASS. Drawing is checked visually in Task 12.
- [ ] **Step 5: Commit** `add layout and frame drawing`.

---

### Task 7: AI client and suggestion service

**Files:**
- Create: `net/UrlPolicy.kt`, `ai/AiConfig.kt`, `ai/AiClient.kt`, `ai/Prompt.kt`, `analysis/SuggestionService.kt`
- Create: `app/src/main/res/xml/network_security_config.xml`, `app/src/debug/res/xml/network_security_config.xml`
- Modify: `AndroidManifest.xml` (`android:networkSecurityConfig`)
- Test: `ai/AiClientTest.kt`, `analysis/SuggestionServiceTest.kt`

**Interfaces:**
- Consumes: Tasks 2 to 4.
- Produces:
  - `fun isAllowedBaseUrl(url: String, debug: Boolean): Boolean`: `https` always; `http` only for `localhost` and `127.0.0.1`, plus `10.0.2.2` when `debug`.
  - `enum class Protocol { ANTHROPIC, OPENAI }`, `data class AiConfig(val protocol: Protocol, val baseUrl: String, val model: String, val apiKey: String)`
  - `enum class Reason { NETWORK, TIMEOUT, HTTP, INVALID, BAD_URL }`
  - `sealed interface AiResult { data class Ok(val spec: AnimationSpec); data class Failed(val reason: Reason) }`
  - `interface AiClient { suspend fun suggest(config, text): AiResult; suspend fun testConnection(config): Reason? }` (null means success), implemented by `HttpAiClient(http: OkHttpClient, debug: Boolean)`
  - `enum class Source { RULES, AI }`, `data class Suggestions(val source: Source, val notice: String?, val items: List<Suggestion>)`
  - `class SuggestionService(ai: AiClient) { suspend fun get(text: String, config: AiConfig?, offlineOnly: Boolean): Suggestions }`

Wire format (strip a trailing `/` or `/v1` from the base URL first):

| | Anthropic | OpenAI-compatible |
|---|---|---|
| Path | `/v1/messages` | `/v1/chat/completions` |
| Headers | `x-api-key`, `anthropic-version: 2023-06-01` | `Authorization: Bearer <key>` |
| Body | `model`, `max_tokens: 8000`, `system`, `messages` | `model`, `messages` (system + user) |
| Reply text | first `content[]` item with `type == "text"` | `choices[0].message.content` |

`testConnection` sends a one-word message with `max_tokens: 1` and only checks for a 2xx status. `Prompt.kt` states the `AnimationSpec` JSON schema, the Drawing model, the limits, the allowed easings, `motionId = "ai"`, and "reply with JSON only". Remove Markdown code fences before parsing. Reject a reply whose unit texts, with whitespace removed, do not join to the typed text. Timeout 20 s. Never log requests, keys, or replies. Disable redirects so the key is never forwarded to another host.

The AI result is placed first in `items` (name "AI pick", reason "Suggested by your AI provider"), followed by the rules list; on failure or offline-only, `source = RULES` with a `notice` naming why.

- [ ] **Step 1: Write failing tests.** MockWebServer, both protocols: a successful enveloped reply gives `Ok` (with and without code fences); the key is in the header and absent from URL and body; `http://example.com` gives `BAD_URL` with zero requests; 401 gives `HTTP`; a 302 gives `HTTP` and no second request; non-JSON gives `INVALID`; different text gives `INVALID`; a stalled reply with a short injected timeout gives `TIMEOUT`. Service with a fake client: offline-only never calls it; null config never calls it; blank or over-limit text returns no items and never calls it; `NETWORK` failure gives `RULES` with a notice.
- [ ] **Step 2: Run** `--tests "*AiClientTest*" --tests "*SuggestionServiceTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Catch `SocketTimeoutException`/`InterruptedIOException` before `IOException`. The network security configs permit cleartext for the same hosts as `isAllowedBaseUrl`.
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add ai client and suggestion service`.

---

### Task 8: Settings storage

**Files:**
- Create: `settings/Settings.kt`, `settings/KeyVault.kt`, `settings/SettingsRepository.kt`
- Modify: `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml` (exclude the settings DataStore file)
- Test: `settings/SettingsTest.kt`

**Interfaces:**
- Consumes: `Protocol`, `isAllowedBaseUrl`.
- Produces:
  - `enum class ExportFormat { GIF, MP4 }`, `enum class ClipSize(val width: Int, val height: Int) { SQUARE(720,720), PORTRAIT(720,1280), LANDSCAPE(1280,720) }`
  - `data class AppSettings(val aiEnabled: Boolean = false, val protocol: Protocol = ANTHROPIC, val baseUrl: String = "", val model: String = "", val apiKey: String = "", val defaultFormat: ExportFormat = MP4, val defaultSize: ClipSize = SQUARE, val offlineOnly: Boolean = false)`
  - `fun validateSettings(s: AppSettings, debug: Boolean): List<String>`: URL, model, and key are checked only when `aiEnabled`.
  - `fun AppSettings.aiConfig(): AiConfig?` (null unless `aiEnabled` and fields non-blank)
  - `interface KeyVault { suspend fun get(): String; suspend fun set(value: String) }`, implemented by `KeystoreKeyVault` (AES-GCM key in `AndroidKeyStore`, ciphertext in DataStore; any decrypt failure returns `""`)
  - `class SettingsRepository(store: DataStore<Preferences>, vault: KeyVault) { val settings: Flow<AppSettings>; suspend fun save(s: AppSettings) }`

- [ ] **Step 1: Write failing tests:** AI off with empty fields is valid; `http://example.com`, blank model, and blank key are each rejected when AI is on; `aiConfig()` is null when AI is off; repository round-trip with a temp-file DataStore and fake vault, asserting the key string is not in the preferences; a vault returning `""` loads an empty key.
- [ ] **Step 2: Run** `--tests "*SettingsTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add settings storage`.

---

### Task 9: Export pipeline

**Files:**
- Create: `export/ClipExporter.kt`, `export/GifWriter.kt`, `export/Mp4Writer.kt`
- Test: `export/ClipExporterTest.kt`

**Interfaces:**
- Consumes: Tasks 3, 5, 6, 8 (`ExportFormat`, `ClipSize`).
- Produces:
  - `enum class ExportError { CANCELLED, TOO_LONG, ENCODE_FAILED, STORAGE }`
  - `sealed interface ExportResult { data class Ok(val file: File, val mimeType: String); data class Failed(val error: ExportError) }`
  - `interface FrameWriter : Closeable { fun add(timeMs: Long); fun finish() }`
  - `class ClipExporter(outputDir: File, writerFor: (ExportFormat, AnimationSpec, ClipSize, File) -> FrameWriter) { suspend fun export(spec, format, size, onProgress: (Float) -> Unit): ExportResult }`

- [ ] **Step 1: Write failing tests** with a fake writer: over-limit duration gives `TOO_LONG` and creates no writer; success calls `add` `frameCount` times and progress ends at 1.0; cancelling gives `CANCELLED`; `IOException` gives `STORAGE`; other exceptions give `ENCODE_FAILED`; every failure deletes the partial file and closes the writer.
- [ ] **Step 2: Run** `--tests "*ClipExporterTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement** on `Dispatchers.Default`, checking `isActive` between frames and returning `CANCELLED` as a value. `GifWriter`: half size, loops forever, `com.squareup.gifencoder.GifEncoder`, accumulating delays in 10 ms steps so total length stays exact. `Mp4Writer`: H.264 `MediaCodec` with Surface input plus `MediaMuxer`, setting each frame's presentation time (use EGL with `eglPresentationTimeANDROID`, since `lockCanvas` cannot set timestamps).
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Device test.** Add `app/src/androidTest/java/com/example/textanimation/ExportDeviceTest.kt`: export a 2 s spec in both formats; assert MP4 duration via `MediaMetadataRetriever` is 2000 ms ± 100 and the GIF decodes. Run `./gradlew connectedDebugAndroidTest`. Expected: PASS.
- [ ] **Step 6: Commit** `add gif and mp4 export`.

---

### Task 10: Editor state

**Files:**
- Create: `editor/EditorState.kt`, `editor/SavedPresets.kt`
- Test: `editor/EditorStateTest.kt`, `editor/SavedPresetsTest.kt`

**Interfaces:**
- Consumes: Tasks 3, 4.
- Produces:
  - `data class EditorState(val text: String, val spec: AnimationSpec, val past: List<AnimationSpec>, val future: List<AnimationSpec>)` with `edit(newSpec)`, `undo()`, `redo()`; an edit that fails `validateSpec` is ignored; history capped at 50.
  - `fun AnimationSpec.withDuration(ms: Long)`, `withStagger(ms: Long)`, `withEasing(name: String)`, `withStyle(style: TextStyle)`, `withMotion(presetId: String, text: String)` (keeps style)
  - `@Serializable data class SavedPreset(val name: String, val spec: AnimationSpec)` and `data class RecentClip(val text: String, val spec: AnimationSpec)` (serializable)
  - `class Library(store: DataStore<Preferences>)`: `presets`, `recents` flows; `savePreset`, `addRecent` (newest first, max 10). `fun SavedPreset.applyTo(text: String): AnimationSpec` reuses its style and `motionId`; for `motionId = "ai"` it copies unit timing and keyframes by index, repeating the last for extra units.

- [ ] **Step 1: Write failing tests:** edit, undo, redo; a new edit after undo clears `future`; invalid edit ignored; each `with*` result passes `validateSpec`, including `withStagger` at its maximum on 200 units; `withMotion` keeps style; `applyTo` with longer text gives a valid spec; 11 recents keep 10.
- [ ] **Step 2: Run** `--tests "*EditorStateTest*" --tests "*SavedPresetsTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Corrupt stored JSON loads as an empty list.
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add editor state and saved presets`.

---

### Task 11: Ads

**Files:**
- Create: `ads/AdPolicy.kt`, `ads/AdManager.kt`, `ads/ConsentManager.kt`, `ads/HomeBanner.kt`
- Test: `ads/AdManagerTest.kt`

**Interfaces:**
- Produces:
  - `enum class AdOutcome { SHOWN, SKIPPED, FAILED }`
  - `interface InterstitialLoader { suspend fun load(): Boolean; suspend fun showAndWait(): AdOutcome }` (`AdMobInterstitial` implements it)
  - `class AdManager(loader, offline: () -> Boolean, timeoutMs: Long = 8_000) { suspend fun beforeExport(): AdOutcome }`: never throws; the timeout applies to `load()` only, not the time an ad is on screen.
  - `fun showBanner(offline: Boolean, textFocused: Boolean, keyboardOpen: Boolean): Boolean` (true only when all three are false)
  - `HomeBanner()` composable; `ConsentManager.ensureConsent(activity)`, which runs before `MobileAds.initialize` and before any ad request. No consent or ad request happens when offline.

`offline()` means the offline-only setting is on or there is no validated network. Test ad units: interstitial `ca-app-pub-3940256099942544/1033173712`, banner `ca-app-pub-3940256099942544/6300978111`.

- [ ] **Step 1: Write failing tests:** a throwing loader gives `FAILED`; a loader that never loads gives `FAILED` after the timeout (virtual time); offline gives `SKIPPED` with zero loader calls; `showBanner` truth table.
- [ ] **Step 2: Run** `--tests "*AdManagerTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement,** wrapping every SDK call in try/catch.
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add ads and consent`.

---

### Task 12: Home and editor screens, export flow

**Files:**
- Create: `editor/EditorViewModel.kt`, `ui/HomeScreen.kt`, `ui/EditorScreen.kt`, `ui/Preview.kt`, `export/FileSaver.kt`
- Modify: `MainActivity.kt`
- Test: `editor/EditorViewModelTest.kt`

**Interfaces:**
- Consumes: Tasks 6 to 11.
- Produces:
  - `sealed interface ExportUi { Idle; data class Ad; data class Rendering(val progress: Float); data class ReadyToSave(val file: File, val mimeType: String); data class Error(val message: String); Saved }`
  - `EditorViewModel(service, settings, library, adManager, exporter, saver, state: SavedStateHandle)` with `suggest()`, `open(spec)`, `edit(spec)`, `undo()`, `redo()`, `export(format, size)`, `cancelExport()`, `save(uri)`
  - `interface FileSaver { suspend fun save(file: File, uri: Uri): Boolean }`

Flow: Export opens a dialog with format and size (defaults from settings) and Cancel. Confirm → `beforeExport()` → `export(...)` with a progress bar and Cancel button → the system "Save as" picker (`ActivityResultContracts.CreateDocument`, which needs no storage permission). If the picker is dismissed, a Save button stays, without re-rendering or a second ad.

- **Home:** text field with a `n/200` counter, Suggest, suggestions with reasons and the source notice, saved presets, recent clips, Settings button, and the banner when `showBanner` allows.
- **Editor:** looping preview calling `drawFrame`; motion type, duration, delay (stagger), easing, font, size, position X/Y, text color, background color; undo, redo, Save as preset, Export. No ad slot.

- [ ] **Step 1: Write failing ViewModel tests** with fakes: blank text shows "Enter some text"; over-limit text shows "Text is limited to 200 characters" and no suggestions; AI `HTTP` failure shows rules with a notice; ad `FAILED` still exports; a second `export` while running is ignored; cancel and `STORAGE` keep the spec and show a message; failed save keeps `ReadyToSave`; a new ViewModel from the same `SavedStateHandle` restores text, spec, and history; equal text and background colors show a warning.
- [ ] **Step 2: Run** `--tests "*EditorViewModelTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement ViewModel and screens.** Screens only render state and send events.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest installDebug`. Expected: tests PASS. In the app, "STOP!" gives ranked suggestions, controls update the preview, and an exported file opens from the chosen location.
- [ ] **Step 5: Commit** `add home and editor screens`.

---

### Task 13: Settings screen

**Files:**
- Create: `ui/SettingsScreen.kt`, `settings/SettingsViewModel.kt`
- Modify: `MainActivity.kt`
- Test: `settings/SettingsViewModelTest.kt`

**Interfaces:**
- Consumes: `SettingsRepository`, `validateSettings` (Task 8), `AiClient.testConnection` (Task 7).
- Produces: `SettingsViewModel(repo, ai, debug)` with `update(AppSettings)`, `save()`, `testConnection()`, and state holding the draft, errors, and test status.

Fields: AI on/off, protocol, base URL, model, API key (masked), Test connection, default format, default size, offline-only, and this privacy note: "Your text is sent only to the provider address you enter here. In offline-only mode nothing is sent and no ads are shown. When online, the ad service may collect device data."

- [ ] **Step 1: Write failing tests:** invalid draft is not saved and shows errors; valid draft is saved; test connection with offline-only on makes no call and says so; each `Reason` maps to a distinct message.
- [ ] **Step 2: Run** `--tests "*SettingsViewModelTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `add settings screen`.

---

### Task 14: Device check

- [ ] **Step 1:** `./gradlew testDebugUnitTest connectedDebugAndroidTest assembleRelease`. Expected: all pass.
- [ ] **Step 2:** Check by hand, on API 24 and on a current device: blank, 200-character, emoji and Nepali text; both formats in all three sizes open in a viewer; a wrong API key; airplane mode and offline-only (no ads, no AI); cancel mid-export; rotation in the editor; banner hidden while typing; interstitial only on Export.
- [ ] **Step 3:** Fix what fails, each with a test, and commit.

## Before release (outside this plan)

Real AdMob IDs, a privacy policy, the store data-safety form declaring ad use, and a final application ID (`com.example.*` is not accepted by Play).
