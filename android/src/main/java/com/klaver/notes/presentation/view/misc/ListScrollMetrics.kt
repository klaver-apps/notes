package com.klaver.notes.presentation.view.misc

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import java.util.function.IntPredicate
import kotlin.math.roundToInt

/**
 * The height of the content of a list that only lays out the rows on screen, and how far the list
 * is scrolled in it, for its fast scroller ([ListScrollHelper]). Lists of the list editor
 * ([EditorListView]: header of the note, items, checked items...; also for
 * [android.view.View.canScrollVertically], see `EditorLayoutManager`) and of the home screen (cards
 * of notes and section headers, in a list or a staggered grid).
 *
 * The height of the rows not laid out is the one they had the last time they were laid out, kept by
 * identity ([Rows.keyOf]: an item moved, checked or unchecked, a note moving to the top of the home
 * keeps it), and for the rows never laid out, the average height of the rows of their kind laid out
 * (items, checked items...; notes, lists, documents...). The rows folded away ([hidden]) have no
 * height. The estimates of [androidx.recyclerview.widget.LinearLayoutManager] and
 * [StaggeredGridLayoutManager] (the rows on screen as tall as their average, the folded rows
 * counted as rows) changed with the rows on screen: the thumb jumped, even backwards, as a row much
 * taller than the others (the header of the note, a long item, a card of eight lines) came or went.
 *
 * In a staggered grid, the rows are placed as the grid places them from its top: each in its
 * shortest column, the rows spanning all the columns (section headers) below the longest one. How
 * far the list is scrolled comes from the first row on screen of each column (its place in the
 * content, less how far it is below the top of the list), on average; the height of the content
 * from the real ends of the columns laid out, the rows below them placed after them.
 *
 * Exact at the top and at the end of the content (the rows on screen are measured), and once all
 * the rows were seen (placed as the grid places them).
 */
class ListScrollMetrics(private val hidden: IntPredicate = IntPredicate { false }) {

    /** What the metrics need to know of the rows of the list. */
    fun interface Rows {
        /**
         * Identity of the row at [position] of the list, which stays the same as the rows move: its
         * kind in its high bits ([key]), rows of the same kind being estimated alike.
         */
        fun keyOf(position: Int): Long

        /** Whether the row at [position] spans all the columns of a grid (a section header). */
        fun isFullSpan(position: Int): Boolean = false
    }

    var rows: Rows = Rows { position -> key(0, position) }
        set(value) {
            field = value
            invalidateRows()
        }

    /** Height of the rows laid out at least once, by [Rows.keyOf]. */
    private val heights = HashMap<Long, Int>()

    /** Width of the list and its columns the [heights] were measured at: they hold at no other. */
    private var width = -1
    private var columns = 0

    /**
     * By position: the key of each row, whether it is hidden, whether it spans all the columns, its
     * height (-1: never laid out).
     */
    private var keys = LongArray(0)
    private var hiddenRows = BooleanArray(0)
    private var fullSpans = BooleanArray(0)
    private var rowHeights = IntArray(0)

    /** Top of each row in the content, by position, the rows placed from the top. */
    private var tops = LongArray(0)

    /** Height of the rows never laid out, by kind, see [height]. */
    private var estimates = IntArray(KINDS)

    private var rowsChanged = true
    private var rowsMeasured = true

    /** The last values, kept while the list waits for a layout. */
    private var offset = 0
    private var range = 0

    /** The rows may have changed (added, removed, moved, folded): see [update]. */
    fun invalidateRows() {
        rowsChanged = true
        rowsMeasured = true
    }

    /** The rows laid out changed (the list scrolled, a row changed its height). */
    fun invalidateMeasures() {
        rowsMeasured = true
    }

    /** How far [list] is scrolled in its content, in pixels. */
    fun offset(list: RecyclerView): Int {
        update(list)
        return offset
    }

    /** The height of the content of [list], with its paddings. */
    fun range(list: RecyclerView): Int {
        update(list)
        return range
    }

    /**
     * The row at [offset] in the content (how far the list would be scrolled) and how far in it, to
     * scroll [list] there: the first row, in order, that goes below it.
     */
    fun rowAt(list: RecyclerView, offset: Int): Pair<Int, Int> {
        update(list)
        var last = -1
        for (position in rowHeights.indices) {
            if (hiddenRows[position]) continue
            last = position
            if (tops[position] + height(position) > offset) {
                return position to (offset - tops[position]).toInt()
            }
        }
        if (last < 0) return 0 to 0
        return last to (offset - tops[last]).toInt()
    }

    /** The last row of [list] not folded away, -1 if none. */
    fun lastRow(list: RecyclerView): Int {
        update(list)
        return hiddenRows.indices.lastOrNull { !hiddenRows[it] } ?: -1
    }

    private fun height(position: Int): Int =
        when {
            hiddenRows[position] -> 0
            rowHeights[position] != UNKNOWN -> rowHeights[position]
            else -> estimates[kindOf(keys[position])]
        }

    private fun update(list: RecyclerView) {
        if (!rowsChanged && !rowsMeasured) return
        val layoutManager = list.layoutManager ?: return
        // Positions of the rows laid out not those of the adapter yet: the last values hold
        if (list.hasPendingAdapterUpdates() || list.isComputingLayout) return
        val columns = (layoutManager as? StaggeredGridLayoutManager)?.spanCount ?: 1
        if (list.width != width || columns != this.columns) {
            width = list.width
            this.columns = columns
            heights.clear()
            rowsChanged = true
        }
        val count = layoutManager.itemCount
        if (rowsChanged || keys.size != count) {
            keys = LongArray(count) { rows.keyOf(it) }
            hiddenRows = BooleanArray(count) { hidden.test(it) }
            fullSpans = BooleanArray(count) { columns > 1 && rows.isFullSpan(it) }
            rowHeights = IntArray(count) { heights[keys[it]] ?: UNKNOWN }
            tops = LongArray(count)
            rowsChanged = false
        }
        rowsMeasured = false

        // The rows laid out: their height now
        val children = mutableListOf<Child>()
        for (index in 0 until layoutManager.childCount) {
            val view = layoutManager.getChildAt(index) ?: continue
            val params = view.layoutParams as RecyclerView.LayoutParams
            if (params.isItemRemoved || params.isViewInvalid) continue
            val position = params.viewLayoutPosition
            if (position !in 0 until count || hiddenRows[position]) continue
            val top = layoutManager.getDecoratedTop(view) - params.topMargin
            val bottom = layoutManager.getDecoratedBottom(view) + params.bottomMargin
            if (rowHeights[position] != bottom - top) {
                rowHeights[position] = bottom - top
                heights[keys[position]] = bottom - top
            }
            children.add(Child(position, top, bottom, columnOf(params)))
        }

        // The rows never laid out: as tall as the others of their kind, on average
        val sums = LongArray(KINDS)
        val counts = IntArray(KINDS)
        for (position in 0 until count) {
            val height = rowHeights[position]
            if (height == UNKNOWN || hiddenRows[position]) continue
            val kind = kindOf(keys[position])
            sums[kind] += height.toLong()
            counts[kind]++
        }
        val seen = counts.sum()
        val anyHeight =
            if (seen > 0) sums.sum().toDouble() / seen
            else DEFAULT_HEIGHT_DP * list.resources.displayMetrics.density.toDouble()
        estimates =
            IntArray(KINDS) {
                (if (counts[it] > 0) sums[it].toDouble() / counts[it] else anyHeight).roundToInt()
            }

        // The rows placed in their columns from the top
        val preferLast = list.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val ends = LongArray(columns)
        for (position in 0 until count) {
            tops[position] = place(ends, position, preferLast)
        }
        val content = ends.max()

        if (children.isEmpty()) {
            offset = 0
            range = (content + list.paddingTop + list.paddingBottom).toInt()
            return
        }

        // How far the list is scrolled: from the first row on screen of each column
        val anchors = arrayOfNulls<Child>(columns)
        for (child in children) {
            if (child.bottom <= list.paddingTop) continue
            for (column in child.columns(columns)) {
                val anchor = anchors[column]
                if (anchor == null || child.position < anchor.position) anchors[column] = child
            }
        }
        val estimated = anchors.filterNotNull().map { tops[it.position] + list.paddingTop - it.top }
        offset = if (estimated.isEmpty()) 0 else estimated.average().roundToInt().coerceAtLeast(0)

        // The height of the content: down to the end of the rows laid out, then the rows after
        // them placed after the real ends of the columns
        val bottom = children.maxOf { it.bottom }
        val last = children.maxOf { it.position }
        val realEnds = LongArray(columns) { list.paddingTop - offset.toLong() }
        for (child in children) {
            for (column in child.columns(columns)) {
                realEnds[column] = maxOf(realEnds[column], child.bottom.toLong())
            }
        }
        for (position in last + 1 until count) place(realEnds, position, preferLast)
        val below = (realEnds.max() - bottom).coerceAtLeast(0)
        range = (offset + bottom + list.paddingBottom + below).toInt()
    }

    /**
     * Places the row at [position] in the columns whose ends are [ends], as the grid places it: in
     * the shortest column, or below all of them if it spans them. Returns its top.
     */
    private fun place(ends: LongArray, position: Int, preferLast: Boolean): Long {
        val height = height(position)
        if (hiddenRows[position]) return ends.min()
        if (ends.size == 1 || fullSpans[position]) {
            val top = ends.max()
            ends.fill(top + height)
            return top
        }
        var shortest = 0
        for (column in 1 until ends.size) {
            if (ends[column] < ends[shortest] || (preferLast && ends[column] == ends[shortest])) {
                shortest = column
            }
        }
        val top = ends[shortest]
        ends[shortest] += height
        return top
    }

    /** The column of a row laid out: [FULL_SPAN] if it spans them all. */
    private fun columnOf(params: RecyclerView.LayoutParams): Int {
        if (columns == 1) return 0
        val grid = params as? StaggeredGridLayoutManager.LayoutParams ?: return FULL_SPAN
        return if (grid.isFullSpan || grid.spanIndex < 0) FULL_SPAN else grid.spanIndex
    }

    /** A row laid out: its position, its top and bottom in the list, its column. */
    private class Child(val position: Int, val top: Int, val bottom: Int, val column: Int) {
        fun columns(count: Int): IntRange =
            if (column == FULL_SPAN) 0 until count else column..column
    }

    companion object {
        private const val UNKNOWN = -1
        private const val FULL_SPAN = -1

        /** Kinds of rows: their number at most, see [key]. */
        private const val KINDS = 8

        /** The bits of a [key] below its kind. */
        private const val KIND_SHIFT = 60

        /** Height of a row when no row was laid out yet: an item of one line. */
        private const val DEFAULT_HEIGHT_DP = 48

        /** Key of a row of [kind] (below 8) whose identity among those of its kind is [id]. */
        fun key(kind: Int, id: Long): Long =
            (kind.toLong() shl KIND_SHIFT) or (id and ((1L shl KIND_SHIFT) - 1))

        /** Key of a row of [kind] (below 8) whose identity among those of its kind is [id]. */
        fun key(kind: Int, id: Int): Long = key(kind, id.toLong() and 0xffffffffL)

        private fun kindOf(key: Long): Int = (key ushr KIND_SHIFT).toInt().coerceIn(0, KINDS - 1)
    }
}
