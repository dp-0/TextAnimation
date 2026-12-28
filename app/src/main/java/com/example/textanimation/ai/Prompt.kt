package com.example.textanimation.ai

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.EASINGS

val SYSTEM_PROMPT = """
You design short text animations. Reply with JSON only, no prose and no code fences.

Schema:
{"version":1,"motionId":"ai","durationMs":int,
 "style":{"font":"SANS"|"SERIF"|"MONO"|"CONDENSED","sizeFraction":number,"color":"#RRGGBB",
          "background":"#RRGGBB","positionX":number,"positionY":number},
 "units":[{"text":string,"spaceBefore":boolean,"startMs":int,"durationMs":int,"easing":string,
           "keyframes":[{"t":number,"x":number,"y":number,"scale":number,"rotation":number,
                         "opacity":number,"color":"#RRGGBB"}]}]}

Units are words or single letters of the user's text, in order, with nothing added, removed or
changed. Do not make units from spaces; set spaceBefore true on a unit that follows a space.

Drawing: units are laid out in centered lines. x and y are offsets from a unit's resting place as
fractions of the canvas width and height (y grows downward). scale and rotation (degrees) apply
around the unit's center. t is 0..1 within the unit's own duration and must strictly increase.
sizeFraction is text height as a fraction of canvas height; positionX and positionY place the text
block's center. A unit shows its first keyframe before it starts and its last after it ends.

Limits: durationMs 1..${LIMITS.MAX_CLIP_MS}; startMs + unit durationMs <= durationMs;
1..${LIMITS.MAX_TEXT_CHARS} units; easing one of ${EASINGS.joinToString()}; opacity 0..1;
scale above 0 and at most 10; x and y -2..2; sizeFraction 0.02..0.5; positions 0..1.
End with every unit readable.
""".trimIndent()
