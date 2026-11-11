package com.klaver.notes.shared.merge

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class OrderMergeTest {

    private fun merge(base: List<Int>?, first: List<Int>, second: List<Int>): List<Int> =
        mergeOrder(base, first, second, (first + second).toSet())

    @Test
    fun oneVersionReordered() {
        assertEquals(
            listOf(3, 1, 2, 4),
            merge(listOf(1, 2, 3, 4), listOf(3, 1, 2, 4), listOf(1, 2, 3, 4)),
        )
        assertEquals(
            listOf(3, 1, 2, 4),
            merge(listOf(1, 2, 3, 4), listOf(1, 2, 3, 4), listOf(3, 1, 2, 4)),
        )
        assertEquals(
            listOf(4, 3, 2, 1),
            merge(listOf(1, 2, 3, 4), listOf(4, 3, 2, 1), listOf(1, 2, 3, 4)),
        )
    }

    @Test
    fun oneReorderedTheOtherAdded() {
        // 5 added at the end, 4 moved to the top: 5 stays at the end
        assertEquals(
            listOf(4, 1, 2, 3, 5),
            merge(listOf(1, 2, 3, 4), listOf(4, 1, 2, 3), listOf(1, 2, 3, 4, 5)),
        )
        // 5 added after 2, 4 moved to the top
        assertEquals(
            listOf(4, 1, 2, 5, 3),
            merge(listOf(1, 2, 3, 4), listOf(4, 1, 2, 3), listOf(1, 2, 5, 3, 4)),
        )
    }

    @Test
    fun bothMovedDifferentThings() {
        assertEquals(
            listOf(4, 1, 3, 2, 5),
            merge(listOf(1, 2, 3, 4, 5), listOf(4, 1, 2, 3, 5), listOf(1, 3, 2, 4, 5)),
        )
    }

    @Test
    fun bothMovedTheSameThingTheFirstDecides() {
        assertEquals(
            listOf(3, 1, 2, 4),
            merge(listOf(1, 2, 3, 4), listOf(3, 1, 2, 4), listOf(1, 2, 4, 3)),
        )
    }

    @Test
    fun bothAddedAtTheSamePlace() {
        val merged = merge(listOf(1, 2), listOf(1, 10, 2), listOf(1, 20, 2))
        assertEquals(listOf(1, 10, 20, 2), merged)
    }

    @Test
    fun removedThingsAreLeftOut() {
        assertEquals(
            listOf(3, 1),
            mergeOrder(listOf(1, 2, 3), listOf(3, 1, 2), listOf(1, 3), setOf(1, 3)),
        )
    }

    @Test
    fun withoutBaseTheCommonOrderIsKept() {
        assertEquals(listOf(1, 10, 2, 20, 3), merge(null, listOf(1, 10, 2, 3), listOf(1, 2, 20, 3)))
    }

    @Test
    fun everyKeyOnceWhateverTheChanges() {
        val random = Random(11)
        repeat(500) {
            val base = (0 until random.nextInt(0, 10)).toList()
            var next = 100
            fun edited() =
                base.toMutableList().also { list ->
                    repeat(random.nextInt(0, 4)) {
                        when (random.nextInt(3)) {
                            0 -> list.add(random.nextInt(list.size + 1), next++)
                            1 -> if (list.isNotEmpty()) list.removeAt(random.nextInt(list.size))
                            else ->
                                if (list.size > 1) {
                                    val moved = list.removeAt(random.nextInt(list.size))
                                    list.add(random.nextInt(list.size + 1), moved)
                                }
                        }
                    }
                }
            val first = edited()
            val second = edited()
            val kept =
                (first + second).filter { it >= 100 || (it in first && it in second) }.toSet()
            val merged = mergeOrder(base, first, second, kept)
            assertEquals(kept, merged.toSet())
            assertEquals(kept.size, merged.size)
            // One version alone decides
            assertEquals(first, mergeOrder(base, first, base, first.toSet()))
            assertEquals(first, mergeOrder(base, base, first, first.toSet()))
        }
    }
}
