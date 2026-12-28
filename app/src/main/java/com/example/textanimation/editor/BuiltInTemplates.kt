package com.example.textanimation.editor

import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.autoAct
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.startsOf
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.scene.wordsOf
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Figure
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.id

/** A finished post that ships with the app, with its own words. */
class BuiltInTemplate(val name: String, val category: String, val spec: AnimationSpec)

private const val MAN = "man-"

/** "love~spin," is the word "love," with the move "spin": punctuation stays with the word. */
private fun marked(token: String): Pair<String, String> {
    val after = token.substringAfter('~', "")
    val move = after.takeWhile { it.isLetter() || it == '-' }
    return token.substringBefore('~') + after.drop(move.length) to move
}

private fun look(text: String, background: String) = TextStyle(color = text, background = background)

internal val PAPER = look("#1A1A1A", "#FAFAFA")
private val ROSE = look("#FFFFFF", "#D6336C")
private val BLUSH = look("#A61E4D", "#FFE3EC")
private val WINE = look("#FFD6E0", "#5C0A2E")
private val NIGHT = look("#FFD43B", "#141A33")
private val SKY = look("#0B3D91", "#D0EBFF")
private val OCEAN = look("#FFFFFF", "#1864AB")
private val LEAF = look("#FFFFFF", "#2B8A3E")
private val MINT = look("#0B5345", "#D3F9D8")
private val SUN = look("#5C3A00", "#FFE066")
private val FIRE = look("#FFF3BF", "#C92A2A")
private val PLUM = look("#FFFFFF", "#5F3DC4")

/**
 * [script] is the words to show. "word~spin" gives that word's best letter the animation, "word~man-wave"
 * swaps a letter (an o where there is one) for the stick-man, and a new line starts a new part. [beside]
 * adds a stick-man under the text.
 */
internal fun template(
    name: String,
    category: String,
    script: String,
    style: TextStyle,
    beside: StickMove? = null,
): BuiltInTemplate {
    val lines = script.split('\n').map { line -> wordsOf(line).map(::marked) }
    val words = lines.flatten()
    val text = lines.joinToString("\n") { line -> line.joinToString(" ") { it.first } }
    val placed = if (beside == null) style else style.copy(positionY = 0.4)
    val base = requireNotNull(buildSpec(text, placed)) { name }
    val starts = startsOf(words.map { it.first.length })
    val acts = mutableListOf<Act>()
    val figures = mutableListOf<Figure>()
    words.forEachIndexed { i, (word, move) ->
        if (move.startsWith(MAN)) {
            figures += Figure(starts[i] + word.indexOf('o', ignoreCase = true).coerceAtLeast(0), move.removePrefix(MAN))
        } else if (move.isNotEmpty()) {
            val animation = requireNotNull(Animation.of(move)) { "$name: $move" }
            acts += Act(starts[i] + autoAct(word).letterIndex, animation.id)
        }
    }
    val stickers = listOfNotNull(beside?.let { Sticker(it.id, y = 0.78, size = 0.28) })
    val spec = base.copy(acts = acts, figures = figures, stickers = stickers).withTypewriter(true)
    return BuiltInTemplate(name, category, spec)
}

val BUILT_IN_TEMPLATES: List<BuiltInTemplate> = listOf(
    template("My home", "Love", "You~hello are my home~puff", ROSE),
    template("Every day", "Love", "I choose~jump you, every day~spin", BLUSH),
    template("Still you", "Love", "In every crowd~wave\nI look for you~man-wave", WINE),
    template("Heartbeat", "Love", "My heart~puff knows your name~bounce", ROSE),
    template("With you", "Love", "Home~man-dance is wherever you are~swing", NIGHT),
    template("Smile", "Love", "You're the reason I smile~cheer", BLUSH),
    template("Forever", "Love", "Forever~slither sounds good with you~hello", PLUM),
    template("Miss you", "Love", "I miss~fall you more than words~shake", SKY, StickMove.SIT),
    template("Two of us", "Love", "Two hearts~puff, one story~roll", WINE),
    template("Love you", "Love", "I love~man-jump you~zoom", ROSE),

    template("Same team", "Friendship", "Same team~cheer, always~spin", OCEAN),
    template("Laughs", "Friendship", "Good friends~bounce, loud~shake laughs~wave", SUN),
    template("Got you", "Friendship", "Fall~fall if you must.\nI've got you~man-wave", SKY),
    template("Rare one", "Friendship", "A friend like you is rare~zoom", PLUM),
    template("No matter", "Friendship", "Far~slide apart, never~stretch apart", MINT),
    template("Partner", "Friendship", "My partner in every silly~flip plan~kick", SUN, StickMove.DANCE),
    template("Old friends", "Friendship", "Old friends, new stories~roll", PAPER),

    template("Start now", "Motivation", "Start~kick small. Start~jump now.", FIRE),
    template("Keep going", "Motivation", "Slow~slither steps still move~walk you", LEAF, StickMove.RUN),
    template("Rise", "Motivation", "Fall~fall seven times, rise~jump eight", NIGHT),
    template("Your pace", "Motivation", "Go~walk at your own pace~slide", MINT),
    template("Dream big", "Motivation", "Dream~fly big. Work~shake hard.", PLUM),
    template("Not yet", "Motivation", "Not yet~swing is not never~kick", PAPER),
    template("Level up", "Motivation", "Today you level~stretch up~jump", OCEAN, StickMove.JUMP),
    template("Brave", "Motivation", "Be brave~man-jump for one minute", FIRE),

    template("Good morning", "Morning", "Good~man-wave morning, sunshine~spin", SUN),
    template("Fresh start", "Morning", "New day~zoom, new chance~jump", SKY),
    template("Coffee", "Morning", "First coffee~chomp, then the world~roll", PAPER),
    template("Wake up", "Morning", "Wake~shake up and shine~puff", SUN, StickMove.WAVE),
    template("Good night", "Morning", "Good night~sleep, sweet dreams~fly", NIGHT),
    template("Lazy day", "Morning", "Sunday mode~sleep: on", MINT, StickMove.SIT),

    template("Birthday", "Birthday", "Happy~cheer birthday~bounce!", PLUM, StickMove.DANCE),
    template("Cake time", "Birthday", "More cake~chomp, less counting~spin", BLUSH),
    template("Level one", "Birthday", "Another year~roll of being awesome~zoom", OCEAN),
    template("Big wish", "Birthday", "Make a wish~fly, then blow~puff", NIGHT),
    template("Party", "Birthday", "Party~man-dance starts now~kick", FIRE, StickMove.CLAP),
    template("Forever young", "Birthday", "Older~stretch? Never heard~shake of it", SUN),

    template("Thank you", "Thanks", "Thank~hello you for everything~puff", LEAF),
    template("So much", "Thanks", "You helped~jump more than you know~swing", MINT),
    template("Lucky", "Thanks", "Lucky~spin to have you around~wave", SKY),
    template("Mum", "Thanks", "Mum~puff, you're my first hero~fly", ROSE),
    template("Dad", "Thanks", "Dad~stretch, you hold us up~jump", OCEAN),
    template("Teacher", "Thanks", "Thanks for every lesson~walk", PAPER, StickMove.POINT),

    template("Congrats", "Wishes", "You did~jump it! Congrats~cheer!", PLUM, StickMove.CLAP),
    template("Good luck", "Wishes", "Good~man-wave luck. You've got this~kick", LEAF),
    template("Get well", "Wishes", "Get well soon~bounce, we miss~hello you", SKY),
    template("New year", "Wishes", "Happy new year~zoom!", NIGHT, StickMove.DANCE),
    template("Safe trip", "Wishes", "Fly~fly safe, come back~swing soon", OCEAN),
    template("Sorry", "Wishes", "I'm sorry~fall. Can we talk~hello?", BLUSH, StickMove.WAVE),
)

val TEMPLATE_CATEGORIES: List<String> = BUILT_IN_TEMPLATES.map { it.category }.distinct()
