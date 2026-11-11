package com.klaver.notes.shared.merge

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiffTest {

    private fun lcsLength(a: IntArray, b: IntArray): Int {
        val table = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices) {
            for (j in b.indices) {
                table[i + 1][j + 1] =
                    if (a[i] == b[j]) table[i][j] + 1 else maxOf(table[i][j + 1], table[i + 1][j])
            }
        }
        return table[a.size][b.size]
    }

    private fun assertValid(a: IntArray, b: IntArray, matches: IntArray) {
        var last = -1
        for (index in a.indices) {
            val match = matches[index]
            if (match < 0) continue
            assertEquals(a[index], b[match], "matched elements are equal")
            assertTrue(match > last, "matches don't cross")
            last = match
        }
    }

    @Test
    fun sameSequences() {
        val a = intArrayOf(1, 2, 3)
        assertEquals(listOf(0, 1, 2), diff(a, a.copyOf()).toList())
        assertEquals(emptyList(), diff(IntArray(0), a).toList())
        assertEquals(listOf(-1, -1, -1), diff(a, IntArray(0)).toList())
    }

    @Test
    fun insertionDeletionAndChange() {
        assertEquals(listOf(0, 2), diff(intArrayOf(1, 2), intArrayOf(1, 9, 2)).toList())
        assertEquals(listOf(0, -1, 1), diff(intArrayOf(1, 9, 2), intArrayOf(1, 2)).toList())
        assertEquals(listOf(0, -1, 2), diff(intArrayOf(1, 5, 2), intArrayOf(1, 6, 2)).toList())
    }

    @Test
    fun longestCommonSubsequenceOfRandomSequences() {
        val random = Random(42)
        repeat(500) {
            val a = IntArray(random.nextInt(0, 30)) { random.nextInt(0, 6) }
            val b = IntArray(random.nextInt(0, 30)) { random.nextInt(0, 6) }
            val matches = diff(a, b)
            assertValid(a, b, matches)
            assertEquals(lcsLength(a, b), matches.count { it >= 0 }, "${a.toList()} ${b.toList()}")
        }
    }

    @Test
    fun sequencesTooDifferentAreStillComparedRight() {
        // More edit steps than looked for: fewer matches than possible, but valid ones
        val a = IntArray(4000) { it * 2 }
        val b = IntArray(4000) { it * 2 + 1 }
        val matches = diff(intArrayOf(-1) + a + intArrayOf(-2), intArrayOf(-1) + b + intArrayOf(-2))
        assertEquals(0, matches.first())
        assertEquals(4001, matches.last())
        assertEquals(2, matches.count { it >= 0 })
    }

    @Test
    fun threeWayChunksCoverTheThreeSequences() {
        val random = Random(7)
        repeat(300) {
            val base = IntArray(random.nextInt(0, 20)) { random.nextInt(0, 5) }
            fun edited() =
                base
                    .toMutableList()
                    .also { list ->
                        repeat(random.nextInt(0, 4)) {
                            if (list.isNotEmpty() && random.nextBoolean()) {
                                list.removeAt(random.nextInt(list.size))
                            } else {
                                list.add(random.nextInt(list.size + 1), random.nextInt(0, 5))
                            }
                        }
                    }
                    .toIntArray()
            val first = edited()
            val second = edited()
            var o = 0
            var a = 0
            var b = 0
            for (chunk in diff3(base, first, second)) {
                assertEquals(o, chunk.baseStart)
                assertEquals(a, chunk.firstStart)
                assertEquals(b, chunk.secondStart)
                if (chunk.stable) {
                    assertTrue(base.sameRange(o, chunk.baseEnd, first, a, chunk.firstEnd))
                    assertTrue(base.sameRange(o, chunk.baseEnd, second, b, chunk.secondEnd))
                }
                o = chunk.baseEnd
                a = chunk.firstEnd
                b = chunk.secondEnd
            }
            assertEquals(base.size, o)
            assertEquals(first.size, a)
            assertEquals(second.size, b)
        }
    }
}
