package com.klaver.notes.shared.merge

/**
 * Merges the order of things that two versions of a list put each in its own order: [first] and
 * [second] hold the keys of the things in the order of each version, [base] in the order they both
 * come from (`null`: what they have in common), a key once at most in each.
 *
 * The result holds the keys of [kept], once each. The things that neither version moved stay in
 * their order; a thing that a version moved or added goes after the thing it follows in that
 * version, among those the other version didn't move (the first version decides for a thing that
 * both moved or added).
 */
internal fun mergeOrder(
    base: List<Int>?,
    first: List<Int>,
    second: List<Int>,
    kept: Set<Int>,
): List<Int> {
    val a = first.filter { it in kept }
    val b = second.filter { it in kept }
    if (a == b) return a + (kept - a.toSet())
    val o =
        if (base != null) {
            base.filter { it in kept }
        } else {
            val common = diff(a, b)
            a.filterIndexed { index, _ -> common[index] >= 0 }
        }
    val inFirst = a.toSet()
    val inSecond = b.toSet()
    val unmovedInFirst = diff(o, a)
    val unmovedInSecond = diff(o, b)
    val inBase = o.toSet()

    // What neither version moved, in the order of the base
    val skeleton = o.filterIndexed { index, key ->
        (key !in inFirst || unmovedInFirst[index] >= 0) &&
            (key !in inSecond || unmovedInSecond[index] >= 0)
    }
    val result = ArrayList(skeleton)
    val placed = HashSet(skeleton)
    val movedByFirst =
        o.filterIndexedTo(HashSet()) { index, key -> key in inFirst && unmovedInFirst[index] < 0 }

    // What a version moved or added, after the nearest thing before it in that version that the
    // other version didn't place elsewhere. The second version first: at the same place, what the
    // first version puts there comes first.
    val decidedByFirst =
        a.filterTo(LinkedHashSet()) { it !in placed && (it !in inBase || it in movedByFirst) }
    val decidedBySecond = b.filterTo(LinkedHashSet()) { it !in placed && it !in decidedByFirst }
    fun place(sequence: List<Int>, decided: Set<Int>, byOther: Set<Int>) {
        var anchor = -1
        for (key in sequence) {
            when (key) {
                in decided -> {
                    result.add(anchor + 1, key)
                    placed.add(key)
                    anchor++
                }
                in byOther -> {}
                else -> anchor = result.indexOf(key)
            }
        }
    }
    place(b, decidedBySecond, decidedByFirst)
    place(a, decidedByFirst, decidedBySecond)
    return result + (kept - placed)
}
