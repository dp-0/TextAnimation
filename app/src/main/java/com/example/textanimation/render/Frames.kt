package com.example.textanimation.render

import com.example.textanimation.spec.AnimationSpec

fun frameCount(spec: AnimationSpec, fps: Int): Int = ((spec.durationMs * fps + 999) / 1000).toInt()
