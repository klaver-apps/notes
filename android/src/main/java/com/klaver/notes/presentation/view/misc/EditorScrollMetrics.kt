package com.klaver.notes.presentation.view.misc

import androidx.recyclerview.widget.RecyclerView
import java.util.function.IntPredicate
import kotlin.math.roundToInt

/**
 * The height of the note shown by the list of the list editor ([EditorListView]), and how far the
 * list is scrolled in it, for its scroll bar ([EditorListScrollHelper]) and for
 * [android.view.View.canScrollVertically].
 *
 * The list only lays out the rows on screen: the height of the others is the one they had the last
 * time they were laid out, kept by identity ([Rows.key]: an item moved, checked or unchecked keeps
 * it), and for the rows never laid out, the average height of the rows of their kind laid out
 * (items, checked items...). The rows folded away have no height. The estimates of
 * [androidx.recyclerview.widget.LinearLayoutManager] (the rows on screen as tall as their average,
 * the folded rows counted as rows) changed with the rows on screen: the thumb jumped as the header
 * of the note, much taller than an item, or a long item, came or went.
 *
 * Exact at the top and at the end of the note, and once all the rows were seen.
 */
class EditorScrollMetrics(private val hidden: IntPredicate) {

    /** What the metrics need to know of the rows of the list. */
    fun interface Rows {
        /**
         * Identity of the row at [position] of the list, which stays the same as the rows move: its
         * kind in the high 32 bits ([key]), rows of the same kind being estimated alike.
         */
        fun keyOf(position: Int): Long
    }

    var rows: Rows = Rows { position -> key(0, position) }
        set(value) {
            field = value
            invalidateRows()
        }

    /** Height of the rows laid out at least once, by [Rows.key]. */
    private val heights = HashMap<Long, Int>()

    /** Width of the list the [heights] were measured at: they don't hold at another one. */
    private var width = -1

    /** By position: the key of each row, whether it is hidden, its height (-1: never laid out). */
    private var keys = LongArray(0)
    private var hiddenRows = BooleanArray(0)
    private var rowHeights = IntArray(0)

    /** Top of each row in the note, by position, and the height of the note at the end. */
    private var tops = LongArray(1)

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

    /** The rows laid out changed (the list scrolled). */
    fun invalidateMeasures() {
        rowsMeasured = true
    }

    /** How far [list] is scrolled in the note, in pixels. */
    fun offset(list: RecyclerView): Int {
        update(list)
        return offset
    }

    /** The height of the note in [list], with its paddings. */
    fun range(list: RecyclerView): Int {
        update(list)
        return range
    }

    /**
     * The row of the note at [offset] (how far the list would be scrolled) and how far in it, to
     * scroll [list] there.
     */
    fun rowAt(list: RecyclerView, offset: Int): Pair<Int, Int> {
        update(list)
        val count = rowHeights.size
        if (count == 0) return 0 to 0
        // The last row starting at or before the offset, not folded away
        var low = 0
        var high = count - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (tops[middle] <= offset) low = middle else high = middle - 1
        }
        var position = low
        while (position > 0 && hiddenRows[position]) position--
        while (position < count - 1 && hiddenRows[position]) position++
        return position to (offset - tops[position]).toInt()
    }

    private fun update(list: RecyclerView) {
        if (!rowsChanged && !rowsMeasured) return
        val layoutManager = list.layoutManager ?: return
        // Positions of the rows laid out not those of the adapter yet: the last values hold
        if (list.hasPendingAdapterUpdates() || list.isComputingLayout) return
        if (list.width != width) {
            width = list.width
            heights.clear()
        }
        val count = layoutManager.itemCount
        if (rowsChanged || keys.size != count) {
            keys = LongArray(count) { rows.keyOf(it) }
            hiddenRows = BooleanArray(count) { hidden.test(it) }
            rowHeights = IntArray(count) { heights[keys[it]] ?: UNKNOWN }
            tops = LongArray(count + 1)
            rowsChanged = false
        }
        // The rows laid out: their height now, and the first one on screen
        var anchor: android.view.View? = null
        var anchorPosition = Int.MAX_VALUE
        for (index in 0 until layoutManager.childCount) {
            val child = layoutManager.getChildAt(index) ?: continue
            val params = child.layoutParams as RecyclerView.LayoutParams
            if (params.isItemRemoved || params.isViewInvalid) continue
            val position = params.viewLayoutPosition
            if (position !in 0 until count || hiddenRows[position]) continue
            val top = layoutManager.getDecoratedTop(child) - params.topMargin
            val bottom = layoutManager.getDecoratedBottom(child) + params.bottomMargin
            val height = bottom - top
            if (rowHeights[position] != height) {
                rowHeights[position] = height
                heights[keys[position]] = height
            }
            if (bottom > list.paddingTop && position < anchorPosition) {
                anchor = child
                anchorPosition = position
            }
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
        val estimates =
            IntArray(KINDS) {
                (if (counts[it] > 0) sums[it].toDouble() / counts[it] else anyHeight).roundToInt()
            }
        for (position in 0 until count) {
            val height = rowHeights[position]
            tops[position + 1] =
                tops[position] +
                    when {
                        hiddenRows[position] -> 0
                        height != UNKNOWN -> height
                        else -> estimates[kindOf(keys[position])]
                    }
        }
        rowsMeasured = false
        range = (tops[count] + list.paddingTop + list.paddingBottom).toInt()
        offset =
            anchor?.let {
                val params = it.layoutParams as RecyclerView.LayoutParams
                val top = layoutManager.getDecoratedTop(it) - params.topMargin
                (tops[anchorPosition] + list.paddingTop - top).toInt().coerceAtLeast(0)
            } ?: 0
    }

    companion object {
        private const val UNKNOWN = -1

        /** Kinds of rows: their number at most, see [key]. */
        private const val KINDS = 8

        /** Height of a row when no row was laid out yet: an item of one line. */
        private const val DEFAULT_HEIGHT_DP = 48

        /** Key of a row of [kind] (below 8) whose identity among those of its kind is [id]. */
        fun key(kind: Int, id: Int): Long = (kind.toLong() shl 32) or (id.toLong() and 0xffffffffL)

        private fun kindOf(key: Long): Int = (key ushr 32).toInt().coerceIn(0, KINDS - 1)
    }
}
