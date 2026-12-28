package com.example.textanimation.scene

import kotlin.math.hypot

private fun distance(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

private fun length(line: List<Pt>) = line.zipWithNext { a, b -> distance(a, b) }.sum()

/** [count] points spread evenly along [line]. */
internal fun resample(line: List<Pt>, count: Int): List<Pt> {
    val total = length(line)
    if (total == 0f) return List(count) { line.first() }
    return List(count) { i ->
        var remaining = total * i / (count - 1)
        var segment = 0
        while (segment < line.size - 2 && remaining > distance(line[segment], line[segment + 1])) {
            remaining -= distance(line[segment], line[segment + 1])
            segment++
        }
        val a = line[segment]
        val b = line[segment + 1]
        val span = distance(a, b)
        val f = if (span == 0f) 0f else (remaining / span).coerceAtMost(1f)
        Pt(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
    }
}

private val ORDERS = listOf(0, 1, 2, 3).let { all ->
    all.flatMap { a -> all.flatMap { b -> all.flatMap { c -> all.map { d -> listOf(a, b, c, d) } } } }
        .filter { it.toSet().size == 4 }
}

/**
 * Cuts a letter into four pieces and pairs each with the limb it has least far to travel to,
 * so that any letter can turn into a figure. Piece i of the result becomes limb i.
 */
internal fun piecesFor(strokes: List<List<Pt>>, limbs: List<List<Pt>>): List<List<Pt>> {
    val pieces = strokes.map { resample(it, 33) }.toMutableList()
    while (pieces.size < 4) {
        val longest = pieces.indices.maxBy { length(pieces[it]) }
        val whole = resample(pieces[longest], 33)
        pieces[longest] = whole.subList(0, 17)
        pieces.add(longest + 1, whole.subList(16, 33))
    }
    fun direct(piece: List<Pt>, limb: List<Pt>) =
        distance(piece.first(), limb.first()) + distance(piece.last(), limb.last())
    fun cost(piece: List<Pt>, limb: List<Pt>) = minOf(direct(piece, limb), direct(piece.asReversed(), limb))
    val order = ORDERS.minBy { order -> (0..3).sumOf { cost(pieces[order[it]], limbs[it]).toDouble() } }
    return (0..3).map { i ->
        val piece = pieces[order[i]]
        if (direct(piece, limbs[i]) <= direct(piece.asReversed(), limbs[i])) piece else piece.asReversed()
    }
}
