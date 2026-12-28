# Letter characters: Design (draft for approval)

> **Superseded in part (2026-12-28):** animation now comes from one library that works on every character. See `docs/superpowers/plans/2026-12-28-animation-library.md`.

Date: 2026-12-28
Status: Draft. Nothing is built yet.
Extends: `docs/design/2026-12-28-text-animation-app-design.md`

## Intent

A typed word becomes a small scene: one letter turns into a character and acts out the word. In "KICK", the K grows a head and kicks the I. The app's current whole-letter motion (slide, shake, fade) does not do this.

## Goals

- Type an action word and get a clip where a letter performs it.
- Any letter A–Z, a–z can be drawn as a character, so new words work without hand animation.
- The user can change the action and which letter acts, then export GIF or MP4 as before.

## Non-goals (v1)

- Characters for non-Latin scripts. Those keep the current motions.
- AI-drawn art or AI-invented movements.
- More than one scene per clip.

## Anti-goals

- No tracing of the reference video's letter art, and no watermarks. Our alphabet and movements are our own.
- A scene must still read as the word once the action ends or while it holds.

## Approaches

| Approach | Gets | Costs |
|---|---|---|
| **A. Letter rigs + reusable actions (chosen)** | Works for new words; each action is written once | We must draw the alphabet; less polished than hand work |
| B. Hand-made scene per word | Best look | Only listed words work |
| C. AI moves whole letters | Already half built | Cannot make a letter kick or jump |

## Design

### Alphabet

Our own bold, single-weight letters with round ends, drawn as lines and curves on the canvas. No system font is used in a scene. Each letter is a list of strokes; each stroke has a pivot joint so it can swing, and a role (body, front limb, back limb). Each letter also says where a head would sit.

Digits and basic punctuation are drawn but never act.

### Actions

An action is a timeline of poses for roles, not for specific letters: the **actor**, an optional **target** (a neighbouring letter), and the rest of the word. Phases: word appears, actor transforms, action, hold. About 3 seconds.

| Action | Words (and their -s, -ed, -ing forms) | What happens | Extra drawing |
|---|---|---|---|
| kick | kick | Actor swings a limb, target flies and returns | impact lines |
| jump | jump, hop | Actor crouches, leaps, lands | none |
| dive | dive | Actor arcs head first into its place | water line |
| slide | slide | Actor leans and glides | ground line |
| fall | fall, kill, die | Actor tips over and lies flat | none |
| bounce | bounce | Actor drops and rebounds | dashed path |
| grow | grow, big, volume, loud | Letters rise in height, left to right | sound arcs for loud |
| slim | slim, thin | Actor narrows | none |
| skip | skip | Two letters hop through a rope | rope |
| wait | wait | Actor taps a foot and looks to the side | none |

### Choosing the actor

Each action ranks letters by how well they can do it. The highest-ranked letter in the word acts; ties go to the earliest. First draft:

| Kind | Letters | Good at |
|---|---|---|
| Has limbs | K R X Y A H M | kick, jump, wait, skip |
| Upright with a dot or top | i j l T P | dive, fall, slim |
| Round | O o Q C D b d p q | bounce, skip |
| One bending line | S J L U V W Z N G | slide, dive, grow |
| Stiff (usually the target) | I E F B | being hit |

Every letter can perform every action; a low rank only means it is picked last.

### In the app

- A scene is stored as `actionId` and `actorIndex` inside the animation spec, with the existing style (colors, size, position). Poses are computed, so saved presets and recent clips keep working.
- When the text contains an action word, the matching scene is the first suggestion, with its reason ("K kicks because you wrote kick"). The first such word gets the scene; other words stay still.
- The editor gets an Action picker and an Actor picker. Keyframe controls that do not apply to a scene are hidden.
- The optional AI may choose only the action and the actor (for example, "punt" → kick). Invalid choices fall back to the on-device pick.
- Export, ads and settings are unchanged.

## Order of work

1. **KICK only:** letters K, I, C and the kick action, visible in preview and export. You judge the look before anything else is drawn.
2. The rest of the alphabet.
3. The other nine actions.

## Calls made for you

- Scenes default to black on off-white; you can change the colors.
- The clip is about 3 seconds, with a duration slider as today.
- You build and test each step; I only write the code.

## Left to the builder

Exact stroke coordinates, pose timings and the rank order inside each group.
