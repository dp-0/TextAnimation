package com.example.textanimation.scene

/**
 * A word the letters can act out. [preference] lists the letters that do it best, best first;
 * [reason] finishes the sentence "<letter> ...".
 */
enum class SceneAction(
    val id: String,
    val title: String,
    val reason: String,
    private val pattern: String,
    val preference: String,
) {
    KICK("kick", "Kick", "kicks", "kick(s|ed|ing)?", "KkRrXxYyAaHhMm"),
    JUMP("jump", "Jump", "jumps", "jump(s|ed|ing)?|hop(s|ped|ping)?", "MmKkAaXxYyHhRr"),
    DIVE("dive", "Dive", "dives", "dive[sd]?|diving|dove", "IiJjLlTtPp"),
    SLIDE("slide", "Slide", "slides", "slides?|sliding|slid", "LlIiSsJjUuVvZzNn"),
    FALL("fall", "Fall", "falls", "fall(s|ing|en)?|fell|kill(s|ed|ing)?|die[sd]?|dying", "IiLlTtJjPp"),
    BOUNCE("bounce", "Bounce", "bounces", "bounce[sd]?|bouncing", "OoQqCcDbdp"),
    GROW("grow", "Grow", "and friends grow", "grow(s|n|ing)?|grew|big|volume|loud", ""),
    SLIM("slim", "Slim", "slims down", "slim(s|med|ming)?|thin", "IiLl1tTj"),
    SKIP("skip", "Skip", "skips rope", "skip(s|ped|ping)?", "pPoObdqCc"),
    WAIT("wait", "Wait", "waits", "wait(s|ed|ing)?", "TtIiLlKkYy");

    private val words = Regex("($pattern)[!?.,]*", RegexOption.IGNORE_CASE)

    fun matches(word: String) = words.matches(word)

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}
