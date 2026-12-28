package com.example.textanimation.ai

import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.defaultAnimation

/** What each movement looks like, so the provider can match it to a meaning. */
private val Animation.looks: String
    get() = when (this) {
        Animation.JUMP -> "crouches and hops high"
        Animation.SWING -> "hangs from its top and swings"
        Animation.SPIN -> "turns full circles in place"
        Animation.ZOOM -> "spins while growing to fill the screen"
        Animation.FLIP -> "flips over"
        Animation.ROLL -> "rolls away and back"
        Animation.BOUNCE -> "drops and bounces"
        Animation.STRETCH -> "grows very tall"
        Animation.WIDE -> "grows very wide"
        Animation.PUFF -> "swells up, loud"
        Animation.SLIM -> "squeezes thin"
        Animation.SHAKE -> "trembles"
        Animation.WAVE -> "ripples like water"
        Animation.SLITHER -> "slides along like a snake"
        Animation.CHOMP -> "opens and bites"
        Animation.SPLIT -> "grows legs that slide into a split"
        Animation.WALK -> "grows legs and walks"
        Animation.KICK -> "grows a leg and kicks the next letter"
        Animation.HELLO -> "grows an arm and waves"
        Animation.CHEER -> "grows arms and cheers"
        Animation.FLY -> "flaps and flies around"
        Animation.HELICOPTER -> "a rotor lifts it off"
        Animation.SLEEP -> "tips over and snoozes"
        Animation.FALL -> "wobbles and falls down"
        Animation.DIVE -> "dives into water and surfaces"
        Animation.SLIDE -> "rides a slide into place"
        Animation.SKIP -> "skips rope"
    }

val SYSTEM_PROMPT = """
You direct a short animated-text clip. Split the user's text into short scenes, shown one after another in
large letters. In each scene exactly one character moves.
Reply with JSON only, no prose and no code fences:
{"scenes":[{"words":string,"letter":int,"animation":string,"seconds":number}]}

"words": 1 to 3 consecutive words copied exactly from the user's text. In order, the scenes use every word once.
"letter": position of the moving character within "words", counting from 0, spaces included. Not a space.
"animation": one of the ids below.
"seconds": 1 to 6. All scenes together at most ${LIMITS.MAX_CLIP_MS / 1000}.
The message lists the style made for each character in the text. Prefer the moving character's own style,
and use another only when it suits the meaning of the words clearly better.

Animations:
""".trimIndent() + "\n" + Animation.entries.joinToString("\n") { "${it.id}: ${it.looks}" }

/** The text, with the style made for each character in it. Characters not in the text are left out. */
fun userPrompt(text: String): String {
    val styles = text.filterNot { it.isWhitespace() }.toList().distinct().joinToString("\n") {
        val style = defaultAnimation(it)
        "$it: ${style.id} (${style.looks})"
    }
    return "Text: $text\n\nStyle made for each character:\n$styles"
}
