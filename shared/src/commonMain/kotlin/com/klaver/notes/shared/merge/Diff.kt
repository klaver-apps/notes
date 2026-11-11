package com.klaver.notes.shared.merge

/**
 * The most edit steps looked for between two sequences. Beyond it the sequences are taken as
 * unrelated between their common start and their common end: the merge is still right, only less
 * fine. It bounds the memory (the square of it, in integers) and the time of a comparison.
 */
private const val MAX_EDIT_DISTANCE = 1500

/**
 * A longest common subsequence of [a] and [b] (Myers' algorithm): for each index of [a], the index
 * of the element of [b] it is matched with, -1 if it has none. The matches never cross. The common
 * start and the common end of the sequences are always matched.
 */
internal fun diff(a: IntArray, b: IntArray): IntArray {
    val matches = IntArray(a.size) { -1 }
    var start = 0
    while (start < a.size && start < b.size && a[start] == b[start]) {
        matches[start] = start
        start++
    }
    var aEnd = a.size
    var bEnd = b.size
    while (aEnd > start && bEnd > start && a[aEnd - 1] == b[bEnd - 1]) {
        aEnd--
        bEnd--
        matches[aEnd] = bEnd
    }
    val n = aEnd - start
    val m = bEnd - start
    if (n == 0 || m == 0) return matches

    // v[k + offset]: the furthest x reached on the diagonal k = x - y; trace[d]: v before round d
    val max = minOf(n + m, MAX_EDIT_DISTANCE)
    val offset = max + 1
    val v = IntArray(2 * max + 3)
    val trace = ArrayList<IntArray>()
    var found = -1
    var d = 0
    search@ while (d <= max) {
        trace.add(v.copyOfRange(offset - d - 1, offset + d + 2))
        var k = -d
        while (k <= d) {
            var x =
                if (k == -d || (k != d && v[offset + k - 1] < v[offset + k + 1])) {
                    v[offset + k + 1]
                } else {
                    v[offset + k - 1] + 1
                }
            var y = x - k
            while (x < n && y < m && a[start + x] == b[start + y]) {
                x++
                y++
            }
            v[offset + k] = x
            if (x >= n && y >= m) {
                found = d
                break@search
            }
            k += 2
        }
        d++
    }
    if (found < 0) return matches

    var x = n
    var y = m
    for (round in found downTo 1) {
        // The copy of round d holds the diagonals -d - 1 to d + 1, the diagonal k at k + d + 1
        val before = trace[round]
        val k = x - y
        val previousK =
            if (
                k == -round || (k != round && before[k - 1 + round + 1] < before[k + 1 + round + 1])
            ) {
                k + 1
            } else {
                k - 1
            }
        val previousX = before[previousK + round + 1]
        val previousY = previousX - previousK
        while (x > previousX && y > previousY) {
            x--
            y--
            matches[start + x] = start + y
        }
        x = previousX
        y = previousY
    }
    while (x > 0 && y > 0) {
        x--
        y--
        matches[start + x] = start + y
    }
    return matches
}

/** [diff] of two lists of anything that has `equals` and `hashCode`. */
internal fun <T> diff(a: List<T>, b: List<T>): IntArray {
    val ids = HashMap<T, Int>()
    fun intern(list: List<T>) = IntArray(list.size) { ids.getOrPut(list[it]) { ids.size } }
    return diff(intern(a), intern(b))
}

/**
 * A part of three sequences compared by [diff3]: [stable] when it is the same in the three of them,
 * else a part that the first, the second or both changed.
 */
internal class Chunk(
    val stable: Boolean,
    val baseStart: Int,
    val baseEnd: Int,
    val firstStart: Int,
    val firstEnd: Int,
    val secondStart: Int,
    val secondEnd: Int,
)

/**
 * Cuts [base], [first] and [second] in chunks that follow each other: the parts that are in the
 * three of them, and between those the parts that changed (diff3 of Khanna, Kunal and Pierce).
 */
internal fun diff3(base: IntArray, first: IntArray, second: IntArray): List<Chunk> {
    val inFirst = diff(base, first)
    val inSecond = diff(base, second)
    val chunks = ArrayList<Chunk>()
    var o = 0
    var a = 0
    var b = 0
    while (true) {
        var length = 0
        while (
            o + length < base.size &&
                inFirst[o + length] == a + length &&
                inSecond[o + length] == b + length
        ) {
            length++
        }
        if (length > 0) {
            chunks.add(Chunk(true, o, o + length, a, a + length, b, b + length))
            o += length
            a += length
            b += length
            continue
        }
        var next = o
        while (next < base.size && (inFirst[next] < 0 || inSecond[next] < 0)) next++
        if (next == base.size) {
            if (o < base.size || a < first.size || b < second.size) {
                chunks.add(Chunk(false, o, base.size, a, first.size, b, second.size))
            }
            return chunks
        }
        chunks.add(Chunk(false, o, next, a, inFirst[next], b, inSecond[next]))
        o = next
        a = inFirst[next]
        b = inSecond[next]
    }
}

internal fun IntArray.sameRange(
    start: Int,
    end: Int,
    other: IntArray,
    otherStart: Int,
    otherEnd: Int,
): Boolean {
    if (end - start != otherEnd - otherStart) return false
    for (i in 0 until end - start) if (this[start + i] != other[otherStart + i]) return false
    return true
}
