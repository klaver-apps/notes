package com.klaver.notes.presentation.view.note.listitem

import android.graphics.Canvas
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import androidx.core.view.ancestors
import androidx.core.view.doOnPreDraw
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.NestedScrollViewItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH

/** ItemTouchHelper.Callback that allows dragging ListItem with its children. */
class ListItemDragCallback(private val elevation: Float, internal val listManager: ListManager) :
    ItemTouchHelper.Callback() {

    private var lastState = ItemTouchHelper.ACTION_STATE_IDLE
    private var lastIsCurrentlyActive = false
    /**
     * Ids of the folded subtasks: all of them while a top-level item is dragged, so that the list
     * is shorter and the item can't land among the subtasks of another one.
     */
    private val collapsedIds = mutableSetOf<Int>()

    /** Set by the adapter: keeps the dragged item under the finger when the list scrolls. */
    internal var touchHelper: NestedScrollViewItemTouchHelper? = null

    internal fun isCollapsed(itemId: Int) = itemId in collapsedIds

    /** Whether the subtasks are folded: each parent then shows how many it has. */
    internal var subtasksFolded = false
        private set

    private var stateBefore: ListState? = null
    private var positionFrom: Int? = null
    private var parentBefore: ListItem? = null
    private var itemCount: Int? = null
    private var positionTo: Int? = null

    private var newPosition: Int? = null

    override fun isLongPressDragEnabled() = false

    override fun onSwiped(viewHolder: ViewHolder, direction: Int) {}

    /** Folded subtasks are not drop targets: they travel with their parent. */
    override fun canDropOver(
        recyclerView: RecyclerView,
        current: ViewHolder,
        target: ViewHolder,
    ): Boolean = !(target is ListItemVH && isCollapsed(target.boundItemId))

    override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: ViewHolder): Int {
        val drag = ItemTouchHelper.UP or ItemTouchHelper.DOWN
        return makeMovementFlags(drag, 0)
    }

    override fun onMove(view: RecyclerView, viewHolder: ViewHolder, target: ViewHolder): Boolean {
        val from = viewHolder.absoluteAdapterPosition
        var to = target.absoluteAdapterPosition
        // The list is diffed in the background: until it shows the previous move, positions and
        // views are those from before, and moving again would undo it (back and forth)
        if (from == -1 || to == -1 || movePending) {
            return false
        }
        // Moving down past an item whose subtasks are folded: lands after its subtasks
        if (to > from && collapsedIds.isNotEmpty()) {
            val targetItem = listManager.getItem(to)
            if (!targetItem.isChild) {
                to += targetItem.children.size
            }
        }
        movePending = true
        val moved =
            move(from, to) {
                // After the list laid out the move (posted on the next frame, like its update)
                view.postOnAnimation { movePending = false }
            }
        if (!moved) {
            movePending = false
        }
        return moved
    }

    /** Whether a move waits for the list to show it. */
    private var movePending = false

    /**
     * Moves are already laid out by the list: the default implementation scrolls it to the target,
     * which lays out the whole list again on every item passed over.
     */
    override fun onMoved(
        recyclerView: RecyclerView,
        viewHolder: ViewHolder,
        fromPos: Int,
        target: ViewHolder,
        toPos: Int,
        x: Int,
        y: Int,
    ) {}

    internal fun move(from: Int, to: Int, onCommitted: Runnable? = null): Boolean {
        if (positionFrom == null) {
            positionFrom = from
            stateBefore = listManager.getState(selectedPos = from)
            val item = listManager.getItem(from)
            parentBefore = if (item.isChild) listManager.findParent(item)?.second else null
        }
        val (positionTo, itemCount) = listManager.move(from, to, onCommitted)
        if (positionTo != -1) {
            this.itemCount = itemCount
            this.positionTo = positionTo
        }
        return positionTo != -1
    }

    override fun onSelectedChanged(viewHolder: ViewHolder?, actionState: Int) {
        if (lastState != actionState && actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
            onDragEnd()
        }
        lastState = actionState
        super.onSelectedChanged(viewHolder, actionState)
    }

    override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean,
    ) {
        viewHolder.itemView.translationX = dX
        // Kept within the list: dropped outside of it, the item would land out of sight
        val itemView = viewHolder.itemView
        viewHolder.itemView.translationY =
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                dY.coerceIn(
                    -itemView.top.toFloat(),
                    (recyclerView.height - itemView.bottom)
                        .toFloat()
                        .coerceAtLeast(-itemView.top.toFloat()),
                )
            } else dY
        if (isCurrentlyActive) {
            viewHolder.itemView.elevation = elevation
        }
        if (lastIsCurrentlyActive != isCurrentlyActive && isCurrentlyActive) {
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                onDragStart(viewHolder, recyclerView)
            }
        }
        lastIsCurrentlyActive = isCurrentlyActive
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: ViewHolder) {
        movePending = false
        viewHolder.itemView.apply {
            translationX = 0f
            translationY = 0f
            elevation = 0f
        }
        (viewHolder as? ListItemVH)?.onDragEnded()
        recyclerView.setHasFixedSize(false)
        // Unfolds the subtasks, those of the dropped item under it at its new place
        val ids = collapsedIds.toSet()
        collapsedIds.clear()
        if (subtasksFolded) {
            subtasksFolded = false
            for (i in 0 until recyclerView.childCount) {
                val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
                (holder as? ListItemVH)?.showSubtaskBadge(false)
            }
        }
        fold(recyclerView, ids, collapsed = false, dragged = viewHolder.itemView)
    }

    private fun onDragStart(viewHolder: ViewHolder, recyclerView: RecyclerView) {
        reset()
        if (viewHolder.absoluteAdapterPosition == -1) {
            return
        }
        val item = listManager.getItem(viewHolder.absoluteAdapterPosition)
        (viewHolder as? ListItemVH)?.onDragStarted()
        // Moves keep the height of the list: only the list is laid out again, not the whole note
        recyclerView.setHasFixedSize(true)
        if (!item.isChild) {
            // Folds all the subtasks: the list closes up and gets shorter
            subtasksFolded = true
            for (i in 0 until recyclerView.childCount) {
                val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
                if (holder is ListItemVH) {
                    if (holder.boundIsChild) {
                        collapsedIds.add(holder.boundItemId)
                    } else {
                        holder.showSubtaskBadge(true)
                    }
                }
            }
            fold(recyclerView, collapsedIds, collapsed = true, dragged = viewHolder.itemView)
        }
    }

    /**
     * Folds or unfolds the subtasks [ids] in a single layout pass (animating their height would lay
     * out the whole list on every frame). The note scrolls by the height they take or free above
     * the [dragged] item, which stays in place on screen, and the other views slide from their
     * former place to their new one.
     */
    private fun fold(recyclerView: RecyclerView, ids: Set<Int>, collapsed: Boolean, dragged: View) {
        if (ids.isEmpty()) return
        val holders = mutableListOf<ListItemVH>()
        val others = mutableListOf<View>()
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i)
            val holder = recyclerView.getChildViewHolder(child)
            when {
                holder is ListItemVH && holder.boundItemId in ids -> holders.add(holder)
                child != dragged -> others.add(child)
            }
        }
        (recyclerView.parent as? ViewGroup)?.let { parent ->
            for (i in 0 until parent.childCount) {
                parent.getChildAt(i).takeIf { it != recyclerView }?.let { others.add(it) }
            }
        }
        val formerTops = others.associateWith { it.top + it.translationY }
        val formerHeights = holders.associateWith { it.itemView.height }
        holders.forEach { it.setCollapsed(collapsed, fadeIn = !collapsed) }
        recyclerView.doOnPreDraw {
            val heightChangeAbove =
                holders
                    .filter { it.itemView.top <= dragged.top }
                    .sumOf { it.itemView.height - formerHeights.getValue(it) }
            val scrollView =
                recyclerView.ancestors.filterIsInstance<NestedScrollView>().firstOrNull()
            val scrolled =
                scrollView?.let {
                    val scrollYBefore = it.scrollY
                    it.scrollBy(0, heightChangeAbove)
                    it.scrollY - scrollYBefore
                } ?: 0
            if (collapsed) {
                touchHelper?.onScrolledWhileDragging(scrolled)
            }
            others.forEach { view ->
                val offset = formerTops.getValue(view) - view.top + scrolled
                if (offset != 0f) {
                    view.translationY = offset
                    view
                        .animate()
                        .translationY(0f)
                        .setDuration(FOLD_DURATION)
                        .setInterpolator(FOLD_INTERPOLATOR)
                        .start()
                }
            }
        }
    }

    internal fun onDragEnd() {
        Log.d(TAG, "onDragEnd: from: $positionFrom to: $positionTo")
        if (positionTo != null && positionTo != -1 && stateBefore != null) {
            // The items have already been moved accordingly via move() calls
            listManager.finishMove(
                positionTo!!,
                itemCount!!,
                parentBefore,
                stateBefore!!,
                pushChange = true,
            )
        }
    }

    internal fun reset() {
        positionFrom = null
        positionTo = null
        newPosition = null
        stateBefore = null
    }

    companion object {
        private const val TAG = "ListItemDragCallback"

        /** Ardoise duration and curve of a control that folds or unfolds. */
        const val FOLD_DURATION = 250L
        val FOLD_INTERPOLATOR = PathInterpolator(0.2f, 0f, 0f, 1f)
    }
}
