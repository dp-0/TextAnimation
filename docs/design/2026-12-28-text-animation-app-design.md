# Text Animation App: Design (draft for approval)

> **Superseded in part (2026-12-28):** animation now comes from one library that works on every character. See `docs/superpowers/plans/2026-12-28-animation-library.md`.

Date: 2026-12-28
Status: Draft, awaiting approval. Nothing is built yet.

## Intent

An Android app where people turn text into short animated clips (GIF or MP4) without design skills. Two modes:

1. **Text clip:** the user types text. The app analyzes it, suggests the best animation and a few alternatives, and the user can edit the result.
2. **Export for overlay:** the user exports the animated text as a video (for example, a "STOP" clip). The user places it on their own footage in another app. The app does not import or overlay videos.

## Goals

- Suggest a good animation from text in one tap.
- Let users edit any suggestion (timing, motion, style, position, color) before export.
- Export GIF and MP4.
- Work offline for the basic path. AI suggestions are optional.
- Let the user choose their own AI provider (URL, API key, model) in settings.
- Earn side income from ads without interrupting the main flow.

## Non-goals (v1)

- No social sharing or hosting.
- No built-in stock video library.
- No training of our own models.
- No desktop or iOS version.
- No importing, editing, or overlaying of user videos.
- No paid app or in-app purchase to remove ads (paid apps can't be sold from Nepal for now).

## Anti-goals

- Must not add third-party watermarks or copy another product's branded template. The sample video carries logomaker.vn and TikTok watermarks, so the app's animations are our own.
- Must not send text or video anywhere the user has not configured. Offline use sends nothing.
- Must not show an unexplained "best" pick. Each suggestion shows why it was chosen, in one line.
- Ads must not cover the preview or the editor controls. The only full-screen ad is the one before export. None appears between typing and seeing a suggestion, or during rendering.

## Constraints

- Native Android app in Kotlin with Jetpack Compose.
- Phones are slower than desktops. Exporting text clips is short work, but the text length limit must be set (see Errors).
- The AI provider is not fixed. The app must work with any endpoint the user configures.
- API keys are secrets. They are stored with Android Keystore encryption and never written to logs.

## Approaches considered

- **A. On-device rules only.** Offline and free, but limited to patterns we write.
- **B. Cloud AI only.** Best suggestions, but needs internet and costs money per use, and it is locked to one provider.
- **C. Hybrid (chosen).** Rules run on the phone for instant suggestions. An optional AI suggestion uses the user's own provider settings. If AI fails or is off, rules are used.

## Design

### Animation spec (shared format)

Every suggestion, every edit, and every export uses one JSON format: a timeline of text units (word or letter), each with start time, duration, easing, and keyframes for position, scale, rotation, opacity, and color. The editor, the preview, and the renderer all read this format.

### Analysis

- **Rules engine (on device):** reads text features (length, punctuation, ALL CAPS, exclamation or question marks, ellipses, a small word list such as "stop", "wait", "jump", "bounce") and returns a ranked list of presets with a one-line reason each. Starts with about 10 presets.
- **AI suggestion (optional):** the app sends the text and a fixed prompt to the user's endpoint and asks for a spec in the shared format. The reply is validated against the schema before use. Invalid or failed replies fall back to the rules result, and the UI says so.
- **Provider settings:** base URL, API key, model name, and a protocol choice (Anthropic Messages or OpenAI-compatible chat). A "Test connection" button sends a tiny request.

### Editing

Sliders and pickers for duration, delay, easing, motion type, size, position, color, and font. Live preview runs from the spec. Undo and redo. Save as a preset.

### Rendering and export

- Preview: drawn from the spec on an Android canvas, using the same drawing code as export.
- Text-only export: render frames and encode MP4 with MediaCodec or GIF with a Java encoder, on a solid background color. The user picks where to save the file.
- No video overlay. Users place the exported clip on their own footage in another app.

### Ads

- Ad network: Google AdMob assumed (pending confirmation).
- **Export ad (confirmed by user):** when the user taps Export, a full-screen interstitial shows first. It has a close button after a few seconds. Export starts when the ad closes. The ad never appears during rendering, and the user can cancel before it opens.
- **Banner (proposed):** one banner at the bottom of the home screen (the list of presets and recent clips). No banner in the editor or on the preview, so the work area stays clear.
- **Not in v1 (proposed):** rewarded ads and ads after export completes. Both add friction for little gain at this stage, and can be added later.
- A consent prompt for EU users before any ad loads. The banner is hidden while the text field is focused or the keyboard is open.
- Offline (no connection, or the offline-only switch) shows no ads. The switch also turns off AI calls.
- Store listing and data-safety form must declare ad use.

### Settings

Provider (URL, key, model, protocol), default export format and size, offline-only switch, and privacy notes.

### Errors

- AI failure: fall back to rules, show a message.
- Text too long for a clip: refuse with a clear limit before rendering.
- Export failure: keep the spec so the user can retry.

### Rights

The app adds no watermark and does not host content.

## What is left to the builder

- Exact list of starter presets and the word list for the rules.
- Exact prompt text sent to the AI provider, and the JSON schema.
- UI layout details.

## Calls made without the user

- Stack: native Kotlin, replacing the earlier Capacitor and ffmpeg.wasm idea.
- Output formats: GIF and MP4 only in v1.
- Rules engine starts with about 10 presets.

## Open items for the user

- Export formats: GIF and MP4 are both offered (confirmed). The plan assumes a solid background only, no transparency, in v1.
- Limits assumed by the plan: 10 seconds per clip, 200 characters of text.
- Ads: placements are set (export interstitial, home banner); see Ads. No ad-free purchase in v1, since paid apps can't be sold from Nepal for now (user-confirmed).
