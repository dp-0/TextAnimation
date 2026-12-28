# Stickers and stick-man: design

## Intent
Someone making an animated text post should be able to dress it up with emoji and with a stick-man drawn
in the same line style as the letters, so the result is worth sharing.

**Goals:** add, place, resize and remove emoji and stick-man stickers; each moves; they appear in Share and
Export exactly as previewed.
**Not now:** background image, music, text styles (separate designs). Fonts are dropped: a downloaded font
cannot bend, so the letter animations would be lost.
**Anti-goal:** any sticker feature that stops or changes the letter animations.

## Approaches (C picked)
- **A. Sticker:** placed anywhere, plays its own move. Works with any text; least work.
- **B. Actor:** interacts with letters. More fun, but each action must fit letter shapes and positions.
- **C. Both in stages:** A first, then two or three B actions after seeing A. **Picked.**

## Stage A
**In the editor:** an **Add sticker** button with two tabs, *Stick-man* and *Emoji*. A new sticker lands
below the text. Tap it to change its move or delete it. The existing hold-to-move mode moves whatever is
under the finger (sticker or text), and pinch resizes it.

**Stick-man moves:** wave, dance, run, jump, point, clap, sit. Each loops. It takes the text color, and can
be flipped to face left or right. Drawn with our own strokes; it never becomes a letter.

**Emoji:** the phone's own emoji, chosen from Google's emoji picker (`androidx.emoji2:emojipicker`).
Moves: still, bounce, spin, pulse, shake. They look different between phone brands.

**Rules (builder's starting values, all my call)**
- Up to 5 stickers in one post.
- Stickers draw above the text and keep moving through every part of a sentence.
- Saved templates and recent clips keep their stickers.
- AI suggestions do not choose stickers.
- GIF export includes them; more movement makes larger GIFs.

**How it gets built**
- `AnimationSpec` gains `stickers` (kind, emoji or move, x, y, size, flipped), empty by default so
  saved data from before still opens. Validate count, ranges and known move names.
- One function draws stickers at a given time; `drawFrame` calls it, so preview and export match.
- One hit test decides which sticker a tap or hold is on; it takes priority over letters.
- Changes go through the editor state, so Undo covers them.

**Tests:** old saved data still loads; limits are enforced; a sticker's pose repeats each loop; the hit test
picks the sticker over the letter; templates keep stickers.

## Stage B (designed after Stage A is tried)
Two or three actions where the stick-man meets the text, likely *kicks a letter*, *sits on a letter* and
*pushes a word*. Earlier kick code is in git history.

## Left to the builder
Exact poses and timing, picker layout, library version that fits the current compile SDK.

## Change after Stage A was written
Emoji are removed. The stick-man can also replace any character of the text (`AnimationSpec.figures`),
chosen from the dialog that opens when the character is tapped.
