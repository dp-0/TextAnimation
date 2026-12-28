package com.example.textanimation.ai

import com.example.textanimation.scene.Animation

val SYSTEM_PROMPT = """
You choose how a short text animates. In each word, exactly one character moves.
Reply with JSON only, no prose and no code fences:
{"acts":[{"letter":int,"animation":string}]}

Give one entry per word of the user's text, in order. Words are separated by spaces.
"letter" is the position of the moving character within its word, counting from 0.
"animation" is one of: ${Animation.entries.joinToString { "${it.id} (${it.title})" }}.
Pick what suits the meaning of the word and the shape of the character.
""".trimIndent()
