# Stick-man animations

**Intent:** the stick-man should animate like a character, so it feels part of the text.

**Design (approved by the owner):**
- A stick-man, in a letter's place or on the canvas, can take any of its 7 moves or any of the 27 letter animations.
- In a letter's place, a letter animation plays once on its turn, then the stick-man stands still.
- On the canvas it has no turn, so the animation repeats with a short rest.
- The 7 moves behave as before.

**Not in scope:** removing or changing the 7 moves; new animations; AI choosing stick-man animations.

**Approaches considered:**
1. *Treat the standing stick-man as one more character shape* (picked): every letter animation works on it unchanged.
2. Hand-make a stick-man version of each animation: better limb movement, but 27 more to write and keep.
3. Keep only the 7 moves and time them like a letter: smallest, but not what was asked.

**Builder's calls:** a new optional `animation` field beside `move`, because "jump" and "wave" name both a move and a
letter animation.
