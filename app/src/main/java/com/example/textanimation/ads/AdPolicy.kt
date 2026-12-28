package com.example.textanimation.ads

/** The banner never sits next to someone who is typing. */
fun showBanner(offline: Boolean, textFocused: Boolean, keyboardOpen: Boolean): Boolean =
    !offline && !textFocused && !keyboardOpen
