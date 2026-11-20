package com.klaver.notes.presentation.view.note.listitem

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.EditorLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.klaver.notes.R
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.utils.Probe
import kotlin.math.abs

/**
 * ItemTouchHelper.Callback that allows dragging ListItem with its children.
 *
 * The list doesn't change while dragging: moving its items would lay it out again, and bind their
 * rows again, on every item passed over. The other items slide aside instead (translation only) to
 * show where the dragged one would land, and the move is made once, on drop. The list keeps the row
 * of the dragged item, and the rows it passed over, laid out while it scrolls away from them
 * ([EditorLayoutManager.keptView]).
 *
 * Moving the finger sideways indents the dragged item (a subtask) or unindents it (a task), as
 * shown by its offset while dragged. An item with subtasks stays a task. A task, with subtasks or
 * not, folds all the subtasks while dragged; it is indented only where it was picked up: once moved
 * up or down, it stays a task, whatever the finger does sideways (sous-étape 17f). A subtask stays
 * among the subtasks of its task: moved left before being moved up or down, it becomes a task and
 * passes over the tasks with their subtasks; moved up or down first, it stays a subtask of its
 * task.
 */
class ListItemDragCallback(private val elevation: Float, internal val listManager: ListManager) :
    ItemTouchHelper.Callback() {

    private var lastState = ItemTouchHelper.ACTION_STATE_IDLE
    private var lastIsCurrentlyActive = false
    /**
     * Ids of the folded subtasks: all of them while a task (with subtasks or not) is dragged, so
     * that the list is shorter and the task can't land among the subtasks of another one.
     */
    private val collapsedIds = mutableSetOf<Int>()

    /** Whether an item is being dragged, until it settles in its place. */
    internal val isDragging
        get() = dragged != null

    /** Called when [isDragging] changes. */
    internal var onDraggingChanged: (() -> Unit)? = null

    /** Whether the dragged item was a subtask when picked up. */
    private var startIndented = false

    /** Whether the dragged item can become a subtask: not with subtasks of its own. */
    private var canIndent = false

    /** Whether the dragged item is to land as a subtask, set by the sideways finger offset. */
    private var indented: Boolean? = null

    /**
     * Positions of the subtasks of the task of the dragged subtask, itself included, but the
     * checked ones kept at its bottom: it stays among them until moved left, out of its task.
     */
    private var siblings: IntRange? = null

    /** Whether the dragged subtask was moved left, out of its task. */
    private var leftTask = false

    /**
     * Whether the dragged subtask was moved up or down before being moved left: it stays a subtask
     * of its task, moving it left no longer takes it out.
     */
    private var movedInTask = false

    /**
     * Whether the dragged task was moved up or down: it stays a task, a sideways drift of the
     * finger no longer indents it (only a task dropped where it was picked up can become a
     * subtask).
     */
    private var movedTask = false

    /** Whether the dragged item is a subtask kept among the subtasks of its task. */
    private val confined
        get() = siblings != null && !leftTask

    /** Position of the dragged item when picked up. */
    private var startPosition = RecyclerView.NO_POSITION

    /** Set by the adapter: scrolls the list at its edges, keeps the item under the finger. */
    internal var touchHelper: ListItemTouchHelper? = null

    internal fun isCollapsed(itemId: Int) = itemId in collapsedIds

    /**
     * Whether the item at a position is hidden among folded checked subtasks: an item dropped after
     * their header lands after them. Set by the adapter.
     */
    internal var isFoldedAway: (position: Int) -> Boolean = { false }

    /** Whether the subtasks are folded: each parent then shows how many it has. */
    internal var subtasksFolded = false
        private set

    /**
     * Room added above the items (between the header of the note and them), while the subtasks are
     * folded, where the note can't scroll back by all the height they free above the dragged item
     * (near the top of the note): the items closed up around it, it stays under the finger. Shown
     * by the decoration of the list (`EditListActivity`).
     */
    internal var roomAbove = 0
        private set

    /**
     * Room added below the items (before "Add item"), while the subtasks are folded, where the note
     * would otherwise get too short to stay scrolled where it is (near its bottom): the dragged
     * item stays under the finger.
     */
    internal var roomBelow = 0
        private set

    private var stateBefore: ListState? = null
    private var positionFrom: Int? = null
    private var parentBefore: ListItem? = null
    private var itemCount: Int? = null
    private var positionTo: Int? = null

    private var newPosition: Int? = null

    private var recyclerView: RecyclerView? = null
    private var dragged: ViewHolder? = null

    /** Offset of each item slid aside to make room for the dragged one. */
    private val shifts = mutableMapOf<View, Float>()

    /** Top of the dropped item, where it was let go, until it settles in its place. */
    private var dropTop: Float? = null
    private var itemAnimator: RecyclerView.ItemAnimator? = null
    private var awaitingCommit = false
    private var awaitingClear = false
    private var dropMoved = false

    /** Whether the dragged item has subtasks: they unfold on drop, hard to tell where it went. */
    private var draggedHasSubtasks = false

    override fun isLongPressDragEnabled() = false

    override fun onSwiped(viewHolder: ViewHolder, direction: Int) {}

    /** No move while dragging: see the class documentation. */
    override fun canDropOver(
        recyclerView: RecyclerView,
        current: ViewHolder,
        target: ViewHolder,
    ): Boolean = false

    override fun onMove(view: RecyclerView, viewHolder: ViewHolder, target: ViewHolder) = false

    override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: ViewHolder): Int {
        // Sideways: indents or unindents the dragged item
        val drag =
            ItemTouchHelper.UP or
                ItemTouchHelper.DOWN or
                ItemTouchHelper.START or
                ItemTouchHelper.END
        return makeMovementFlags(drag, 0)
    }

    /** The dropped item doesn't fly back to where it was picked up: it settles where it lands. */
    override fun getAnimationDuration(
        recyclerView: RecyclerView,
        animationType: Int,
        animateDx: Float,
        animateDy: Float,
    ): Long =
        if (animationType == ItemTouchHelper.ANIMATION_TYPE_DRAG) 0
        else super.getAnimationDuration(recyclerView, animationType, animateDx, animateDy)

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
        Probe.log("UI: drag state $actionState of ${viewHolder?.bindingAdapterPosition}")
        if (lastState != actionState && actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
            onDrop()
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
        val itemView = viewHolder.itemView
        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && isCurrentlyActive) {
            updateIndent(itemView, dX, dY)
        }
        val drop = dropTop
        itemView.translationY =
            when {
                // Dropped: stays where it was let go, even once the list shows the move
                drop != null && !isCurrentlyActive -> drop - itemView.top
                actionState == ItemTouchHelper.ACTION_STATE_DRAG ->
                    dragTranslationY(recyclerView, itemView, dY)
                else -> dY
            }
        if (isCurrentlyActive) {
            itemView.elevation = elevation
        }
        if (lastIsCurrentlyActive != isCurrentlyActive && isCurrentlyActive) {
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                onDragStart(viewHolder, recyclerView)
            }
        }
        if (isCurrentlyActive && actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
            makeRoom(recyclerView, itemView)
        }
        lastIsCurrentlyActive = isCurrentlyActive
    }

    /**
     * Where the dragged item is shown, offset by [dY] from its place: kept within the items
     * (dropped outside of them, the item would land out of sight, and not in the room added around
     * them), and a subtask among the subtasks of its task.
     */
    internal fun dragTranslationY(recyclerView: RecyclerView, itemView: View, dY: Float): Float {
        val confinedBounds = if (confined) siblingBounds(recyclerView) else null
        val (top, bottom) = confinedBounds ?: itemsArea(recyclerView)
        // Among its sibling subtasks: by its own item, as they are (not its "Subtask" or header)
        val item = itemView.findViewById<View>(R.id.SwipeLayout)
        val (itemTop, itemBottom) =
            if (confinedBounds != null && item != null) {
                Pair(itemView.top + item.top, itemView.top + item.bottom)
            } else Pair(itemView.top, itemView.bottom)
        val min = top - itemTop
        val max = bottom - itemBottom
        return dY.coerceIn(min, max.coerceAtLeast(min))
    }

    /** Whether [view] is the row of an item of the list (not of the checked section). */
    private fun RecyclerView.isItemRow(view: View): Boolean {
        val holder = getChildViewHolder(view)
        return holder is ListItemVH && holder.bindingAdapter === listManager.adapter
    }

    /**
     * Top of the first item and bottom of the last one, when laid out (a row of the note before
     * them, or after them, is): otherwise the items go on out of sight, unbounded.
     */
    private fun itemsArea(recyclerView: RecyclerView): Pair<Float, Float> {
        val children =
            (0 until recyclerView.childCount)
                .map { recyclerView.getChildAt(it) }
                .sortedBy { recyclerView.getChildViewHolder(it).layoutPosition }
        val first = children.indexOfFirst { recyclerView.isItemRow(it) }
        if (first == -1) return Pair(Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY)
        val last = children.indexOfLast { recyclerView.isItemRow(it) }
        val top = if (first > 0) children[first].top.toFloat() else Float.NEGATIVE_INFINITY
        val bottom =
            if (last < children.lastIndex) children[last].bottom.toFloat()
            else Float.POSITIVE_INFINITY
        return Pair(top, bottom)
    }

    /**
     * Indents the dragged item once the finger moved sideways by more than half an indent, and
     * shows it at that indent: the item doesn't follow the finger sideways. A subtask moved up or
     * down first stays one; a task moved up or down (by half its height, or past another item)
     * stays one too, even if shown indented before.
     */
    private fun updateIndent(itemView: View, dX: Float, dY: Float) {
        val indentWidth = itemView.resources.getDimension(R.dimen.list_item_indent)
        val moved = abs(dY) > itemView.height / 2f
        if (startIndented && !leftTask && !movedInTask && moved) {
            movedInTask = true
        }
        if (!startIndented && !movedTask && (moved || shifts.values.any { it != 0f })) {
            movedTask = true
        }
        val indent =
            when {
                movedInTask -> true
                movedTask -> false
                !canIndent -> false
                dX > indentWidth / 2 -> true
                dX < -indentWidth / 2 -> false
                else -> startIndented
            }
        if (indent != (indented ?: startIndented)) {
            itemView.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            // Animated when the indent changes, not whenever the item isn't at it yet: indented
            // then not between two frames (a task moved as the finger drifts right), it would
            // otherwise keep going to the indent
            val translationX =
                (if (indent) indentWidth else 0f) - (if (startIndented) indentWidth else 0f)
            itemView.animate().translationX(translationX).setDuration(SHIFT_DURATION).start()
        }
        indented = indent
        if (startIndented && !indent && !leftTask) {
            leftTask = true
        }
    }

    /**
     * Top of the first subtask of the task of the dragged one, and bottom of the last, when laid
     * out: otherwise the subtasks go on out of sight, unbounded (as [itemsArea]). Bounded by the
     * rows laid out, the dragged subtask couldn't be shown past the first row above the screen: the
     * list then stopped scrolling up once that row reached the top of the screen, the next one not
     * laid out yet.
     */
    private fun siblingBounds(recyclerView: RecyclerView): Pair<Float, Float>? {
        val siblings = siblings ?: return null
        fun row(position: Int) =
            recyclerView.rowOf(listManager.adapter, position)?.takeIf { it.itemView.height != 0 }
        val rows = siblings.mapNotNull { row(it) }
        if (rows.isEmpty()) return null
        // The item itself in each row, not what comes with it: "Subtask" under the last subtask
        // (hidden while dragging, its room kept), the header of the checked subtasks above the
        // first of them. Bounded by the whole row, the dragged subtask went one room too far down,
        // under the last one, until let go
        val top =
            if (row(siblings.first) != null) {
                rows.minOf { it.itemView.top + it.binding.SwipeLayout.top }.toFloat()
            } else Float.NEGATIVE_INFINITY
        val bottom =
            if (row(siblings.last) != null) {
                rows.maxOf { it.itemView.top + it.binding.SwipeLayout.bottom }.toFloat()
            } else Float.POSITIVE_INFINITY
        return Pair(top, bottom)
    }

    /** Slides aside the items the dragged one has passed over, to show where it would land. */
    private fun makeRoom(recyclerView: RecyclerView, dragged: View) {
        // Its leading edge passing the middle of an item: the bottom going down, the top going up.
        // Its center couldn't pass the last (or first) item, the dragged item stays in the list
        val draggedTop = dragged.top + dragged.translationY
        val draggedBottom = draggedTop + dragged.height
        val room = dragged.height.toFloat()
        for (group in passableGroups(recyclerView, dragged)) {
            val top = group.first().top
            val center = (top + group.last().bottom) / 2f
            val shift =
                when {
                    top > dragged.top && center < draggedBottom -> -room
                    top < dragged.top && center > draggedTop -> room
                    else -> 0f
                }
            for (child in group) {
                if ((shifts[child] ?: 0f) != shift) {
                    shifts[child] = shift
                    child
                        .animate()
                        .translationY(shift)
                        .setDuration(SHIFT_DURATION)
                        .setInterpolator(FOLD_INTERPOLATOR)
                        .start()
                }
            }
        }
    }

    /**
     * The items the dragged one can pass over, in order, each group passed over at once: only the
     * other subtasks of its task for a subtask kept in it, the tasks with their subtasks for a
     * subtask moved out of its task (it can't land among the subtasks of another one), otherwise
     * each item alone.
     */
    private fun passableGroups(recyclerView: RecyclerView, dragged: View): List<List<View>> {
        val views =
            recyclerView
                .rowsOf(listManager.adapter)
                .filter { it.bindingAdapterPosition != RecyclerView.NO_POSITION }
                .sortedBy { it.bindingAdapterPosition }
                .map { it.itemView }
        val siblings = siblings
        val byTask = siblings != null && leftTask && indented == false
        val groups = mutableListOf<MutableList<View>>()
        var group: MutableList<View>? = null
        for (view in views) {
            if (view == dragged) {
                // The subtasks of its task above it and those below it are passed over apart
                group = null
                continue
            }
            val holder = recyclerView.getChildViewHolder(view)
            when {
                // Folded subtasks travel with their parent
                view.height == 0 -> continue
                siblings != null && !leftTask ->
                    if (holder.bindingAdapterPosition !in siblings) continue
                byTask && (holder as? ListItemVH)?.boundIsChild == true && group != null -> {
                    group.add(view)
                    continue
                }
            }
            group = mutableListOf(view).also { groups.add(it) }
        }
        return groups
    }

    /** Moves the dropped item, once, where the items slid aside made room for it. */
    private fun onDrop() {
        val recyclerView = recyclerView ?: return
        val holder = dragged ?: return
        dropTop = holder.itemView.top + holder.itemView.translationY
        awaitingClear = true
        val from = holder.bindingAdapterPosition
        val passed =
            shifts
                .filterValues { it != 0f }
                .keys
                .filter { it.parent === recyclerView && recyclerView.isItemRow(it) }
                .map { recyclerView.getChildViewHolder(it) }
                .filter { it.bindingAdapterPosition != RecyclerView.NO_POSITION }
        val to =
            when {
                passed.isEmpty() || from == RecyclerView.NO_POSITION -> null
                // Moving down: after the last item passed over, and after its folded subtasks
                passed.first().bindingAdapterPosition > from -> {
                    val last = passed.maxBy { it.bindingAdapterPosition }.bindingAdapterPosition
                    val item = listManager.getItem(last)
                    var to =
                        if (subtasksFolded && !item.isChild) last + item.children.size else last
                    // Folded checked subtasks, passed with their header (a subtask kept in its
                    // task stays above them)
                    while (!confined && isFoldedAway(to + 1)) to++
                    to
                }
                // Moving up: before the first item passed over
                else -> passed.minOf { it.bindingAdapterPosition }
            }
        // A task moved lands as a task, even let go before being drawn moved (see updateIndent)
        if (to != null && !startIndented) indented = false
        // The list lays out the move at once, the items stay where they are on screen
        itemAnimator = recyclerView.itemAnimator
        recyclerView.itemAnimator = null
        awaitingCommit = to != null
        dropMoved = to != null && move(from, to) { onCommitted(recyclerView) }
        if (!dropMoved) {
            awaitingCommit = false
            onCommitted(recyclerView)
        }
    }

    /** The list shows the move: the items slid aside now are where they were shown. */
    private fun onCommitted(recyclerView: RecyclerView) {
        recyclerView.doOnPreDraw {
            shifts.keys.forEach { view ->
                view.animate().cancel()
                view.translationY = 0f
            }
            shifts.clear()
            awaitingCommit = false
            settleIfDone(recyclerView)
        }
        recyclerView.invalidate()
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: ViewHolder) {
        Probe.log("UI: drag ended at ${viewHolder.bindingAdapterPosition}")
        awaitingClear = false
        settleIfDone(recyclerView)
    }

    /**
     * Once dropped and moved: the item slides into its place, the subtasks unfold without moving it
     * on screen, and the list is back to normal.
     */
    private fun settleIfDone(recyclerView: RecyclerView) {
        if (awaitingClear || awaitingCommit) return
        val holder = dragged ?: return
        val itemView = holder.itemView
        val drop = dropTop
        dragged = null
        onDraggingChanged?.invoke()
        dropTop = null
        itemView.animate().cancel()
        itemView.translationX = 0f
        itemView.translationY = if (drop != null) drop - itemView.top else 0f
        itemView
            .animate()
            .translationY(0f)
            .setDuration(SHIFT_DURATION)
            .setInterpolator(FOLD_INTERPOLATOR)
            .layingDown(itemView)
            .start()
        (holder as? ListItemVH)?.apply {
            onDragEnded()
            // Shows where it landed, among the subtasks unfolding around it
            if (dropMoved && (draggedHasSubtasks || collapsedIds.isNotEmpty())) highlightDrop()
        }
        dropMoved = false
        (recyclerView.layoutManager as? EditorLayoutManager)?.keptView = null
        recyclerView.itemAnimator = itemAnimator
        itemAnimator = null
        listManager.onDragStateChanged?.invoke(false)
        setCursorsVisible(recyclerView, true)
        // Unfolds the subtasks, those of the dropped item under it at its new place
        val ids = collapsedIds.toSet()
        collapsedIds.clear()
        if (subtasksFolded) {
            subtasksFolded = false
            recyclerView.rowsOf(listManager.adapter).forEach { it.showSubtaskBadge(false) }
        }
        // The folded subtasks were left out of the list: laid out again, unfolded (a row kept
        // aside by the list is unfolded once back in it, see ListItemAdapterBase)
        fold(recyclerView, ids, collapsed = false, dragged = itemView)
    }

    /**
     * The list let go of the row [view], to show another item later: it is no longer an item slid
     * aside.
     */
    internal fun onRowRecycled(view: View) {
        if (shifts.remove(view) != null) {
            view.animate().cancel()
            view.translationY = 0f
        }
    }

    /**
     * Lays [view] down (no more shadow) once this animation ends, or is cancelled: by the list
     * animating the move of its item, e.g. unindented in place and gone after its task, which a
     * `withEndAction` wouldn't see (the row would keep its shadow).
     */
    private fun ViewPropertyAnimator.layingDown(view: View): ViewPropertyAnimator =
        setListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) = layDown()

                override fun onAnimationEnd(animation: Animator) = layDown()

                private fun layDown() {
                    view.elevation = 0f
                    setListener(null)
                }
            }
        )

    /** The text cursor of the focused item is hidden while dragging. */
    private fun setCursorsVisible(recyclerView: RecyclerView, visible: Boolean) {
        for (i in 0 until recyclerView.childCount) {
            val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
            (holder as? ListItemVH)?.setCursorVisible(visible)
        }
    }

    private fun onDragStart(viewHolder: ViewHolder, recyclerView: RecyclerView) {
        reset()
        if (viewHolder.bindingAdapterPosition == -1) {
            return
        }
        this.recyclerView = recyclerView
        dragged = viewHolder
        onDraggingChanged?.invoke()
        shifts.clear()
        startPosition = viewHolder.bindingAdapterPosition
        val item = listManager.getItem(startPosition)
        draggedHasSubtasks = !item.isChild && item.children.isNotEmpty()
        startIndented = item.isChild
        canIndent = !draggedHasSubtasks
        indented = null
        leftTask = false
        movedInTask = false
        movedTask = false
        // Not among the checked subtasks of its task either, kept at its bottom
        siblings = if (item.isChild) listManager.draggableSubtaskPositions(item) else null
        (viewHolder as? ListItemVH)?.onDragStarted()
        listManager.onDragStateChanged?.invoke(true)
        setCursorsVisible(recyclerView, false)
        // Its row stays laid out while the list scrolls far from it
        (recyclerView.layoutManager as? EditorLayoutManager)?.keptView = viewHolder.itemView
        if (!item.isChild) {
            // A task, with subtasks or not: folds all the subtasks, those out of sight too. The
            // list closes up and gets shorter, and the task can't land among the subtasks of
            // another one (moved, it stays a task: see updateIndent). Folded checked subtasks stay
            // folded once dropped
            subtasksFolded = true
            listManager.adapter.items.forEachIndexed { position, other ->
                if (other.isChild && !isFoldedAway(position)) collapsedIds.add(other.id)
            }
            // The tasks show how many subtasks they have
            recyclerView
                .rowsOf(listManager.adapter)
                .filter { it.boundItemId !in collapsedIds }
                .forEach { it.showSubtaskBadge(true) }
            fold(recyclerView, collapsedIds, collapsed = true, dragged = viewHolder.itemView)
        }
    }

    /**
     * Folds or unfolds the subtasks [ids] in a single layout pass (animating their height would lay
     * out the list on every frame): folded, the list leaves their rows out. The [dragged] item
     * stays in place on screen, the list laid out from it, and the other rows slide from their
     * former place to their new one. Folded, the list gets the room it can't scroll away
     * ([roomAbove], [roomBelow]): the dragged item stays under the finger. Unfolded, it gives it
     * back.
     */
    private fun fold(recyclerView: RecyclerView, ids: Set<Int>, collapsed: Boolean, dragged: View) {
        if (ids.isEmpty() && roomAbove == 0 && roomBelow == 0) return
        val holders = recyclerView.rowsOf(listManager.adapter).filter { it.boundItemId in ids }
        val folding = holders.map { it.itemView }.toSet()
        val others =
            (0 until recyclerView.childCount)
                .map { recyclerView.getChildAt(it) }
                .filter { it != dragged && it !in folding }
        val formerTops = others.associateWith { it.top + it.translationY }
        val draggedFormerTop = dragged.top
        if (!collapsed) {
            roomAbove = 0
            roomBelow = 0
        }
        holders.forEach { it.setCollapsed(collapsed, fadeIn = !collapsed) }
        keepInPlace(recyclerView, dragged, draggedFormerTop)
        // Lays the list out again: the rooms changed, and rows left out come back
        recyclerView.invalidateItemDecorations()
        val observer = recyclerView.viewTreeObserver
        observer.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                private var tries = 0

                override fun onPreDraw(): Boolean {
                    val moved = dragged.top - draggedFormerTop
                    if (collapsed && moved != 0 && tries < 2 && dragged.parent === recyclerView) {
                        // The items closed up beyond the end of the note: it moved to fill the
                        // screen. The room it lacked, above or below the items, and laid out again
                        // before being drawn
                        tries++
                        if (moved < 0) roomAbove -= moved else roomBelow += moved
                        keepInPlace(recyclerView, dragged, draggedFormerTop)
                        recyclerView.invalidateItemDecorations()
                        return false
                    }
                    if (observer.isAlive) observer.removeOnPreDrawListener(this)
                    else recyclerView.viewTreeObserver.removeOnPreDrawListener(this)
                    if (collapsed) {
                        // Not quite in place: shown at its place, away from the finger
                        touchHelper?.onPlaceMoved(moved)
                    } else if (moved != 0) {
                        // The dropped item, settling in its place, stays where it is on screen too
                        dragged.animate().cancel()
                        dragged.translationY -= moved
                        dragged
                            .animate()
                            .translationY(0f)
                            .setDuration(SHIFT_DURATION)
                            .setInterpolator(FOLD_INTERPOLATOR)
                            .withEndAction { dragged.elevation = 0f }
                            .start()
                    }
                    others
                        .filter { it.parent === recyclerView }
                        .forEach { view ->
                            val offset = formerTops.getValue(view) - view.top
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
                    if (!collapsed) {
                        // The subtasks left out, back in the list: they fade in
                        recyclerView
                            .rowsOf(listManager.adapter)
                            .filter {
                                it.boundItemId in ids &&
                                    it.itemView !in folding &&
                                    it.itemView.alpha == 1f
                            }
                            .forEach { holder ->
                                holder.itemView.alpha = 0f
                                holder.itemView
                                    .animate()
                                    .alpha(1f)
                                    .setDuration(FOLD_DURATION)
                                    .setInterpolator(FOLD_INTERPOLATOR)
                                    .start()
                            }
                    }
                    return true
                }
            }
        )
    }

    /**
     * Lays the list out from the row [view], at [top]: the rows above and below it change, it stays
     * where it is on screen (unless the list then ends before the screen does).
     */
    private fun keepInPlace(recyclerView: RecyclerView, view: View, top: Int) {
        val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
        val position = recyclerView.getChildViewHolder(view).absoluteAdapterPosition
        if (position == RecyclerView.NO_POSITION) return
        val margin = (view.layoutParams as? RecyclerView.LayoutParams)?.topMargin ?: 0
        val decoration = view.top - layoutManager.getDecoratedTop(view)
        layoutManager.scrollToPositionWithOffset(
            position,
            top - decoration - margin - recyclerView.paddingTop,
        )
    }

    internal fun onDragEnd() {
        val indented = indented
        this.indented = null
        if (positionTo != null && positionTo != -1 && stateBefore != null) {
            // The items have already been moved accordingly via move() calls
            listManager.finishMove(
                positionTo!!,
                itemCount!!,
                parentBefore,
                stateBefore!!,
                pushChange = true,
                indented = indented,
            )
        } else if (indented != null && indented != startIndented && startPosition > 0) {
            // Dropped where it was, only indented or unindented (its row is bound again)
            listManager.changeIsChild(startPosition, indented)
        }
    }

    internal fun reset() {
        positionFrom = null
        positionTo = null
        newPosition = null
        stateBefore = null
    }

    companion object {
        /** Ardoise duration and curve of a control that folds or unfolds. */
        const val FOLD_DURATION = 250L
        val FOLD_INTERPOLATOR = PathInterpolator(0.2f, 0f, 0f, 1f)

        /** Ardoise duration of a state: items making room for the dragged one. */
        private const val SHIFT_DURATION = 150L
    }
}
