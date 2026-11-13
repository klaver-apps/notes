package com.klaver.notes.presentation.view.note.listitem

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewPropertyAnimator
import android.view.animation.PathInterpolator
import androidx.core.view.ancestors
import androidx.core.view.doOnPreDraw
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.NestedScrollViewItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.klaver.notes.R
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import kotlin.math.abs

/**
 * ItemTouchHelper.Callback that allows dragging ListItem with its children.
 *
 * The list doesn't change while dragging: moving its items would lay it out again, the whole of it
 * (it is inside a NestedScrollView), on every item passed over. The other items slide aside instead
 * (translation only) to show where the dragged one would land, and the move is made once, on drop.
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

    /** Set by the adapter: keeps the dragged item under the finger when the list scrolls. */
    internal var touchHelper: NestedScrollViewItemTouchHelper? = null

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
     * Room added above the items, while the subtasks are folded, where the note can't scroll back
     * by all the height they free above the dragged item (near the top of the note): the items
     * closed up around it, it stays under the finger.
     */
    internal var roomAbove = 0
        private set

    /**
     * Room added below the items, while the subtasks are folded, where the note would otherwise get
     * too short to stay scrolled where it is (near its bottom): the dragged item stays under the
     * finger.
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
     * Where the dragged item is shown, offset by [dY] from its place: kept within the list (dropped
     * outside of it, the item would land out of sight, and not in the room added around its items),
     * and a subtask among the subtasks of its task.
     */
    internal fun dragTranslationY(recyclerView: RecyclerView, itemView: View, dY: Float): Float {
        val bounds = if (confined) siblingBounds(recyclerView) else null
        val min = ((bounds?.first ?: roomAbove) - itemView.top).toFloat()
        val max = ((bounds?.last ?: (recyclerView.height - roomBelow)) - itemView.bottom).toFloat()
        return dY.coerceIn(min, max.coerceAtLeast(min))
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

    /** Top of the first subtask of the task of the dragged one, and bottom of the last. */
    private fun siblingBounds(recyclerView: RecyclerView): IntRange? {
        val views =
            siblings
                ?.mapNotNull { recyclerView.findViewHolderForAdapterPosition(it)?.itemView }
                ?.filter { it.height != 0 }
        if (views.isNullOrEmpty()) return null
        return views.minOf { it.top }..views.maxOf { it.bottom }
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
            (0 until recyclerView.childCount)
                .map { recyclerView.getChildAt(it) }
                .filter {
                    recyclerView.getChildViewHolder(it).absoluteAdapterPosition !=
                        RecyclerView.NO_POSITION
                }
                .sortedBy { recyclerView.getChildViewHolder(it).absoluteAdapterPosition }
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
                    if (holder.absoluteAdapterPosition !in siblings) continue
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
        val from = holder.absoluteAdapterPosition
        val passed =
            shifts
                .filterValues { it != 0f }
                .keys
                .map { recyclerView.getChildViewHolder(it) }
                .filter { it.absoluteAdapterPosition != RecyclerView.NO_POSITION }
        val to =
            when {
                passed.isEmpty() || from == RecyclerView.NO_POSITION -> null
                // Moving down: after the last item passed over, and after its folded subtasks
                passed.first().absoluteAdapterPosition > from -> {
                    val last = passed.maxBy { it.absoluteAdapterPosition }.absoluteAdapterPosition
                    val item = listManager.getItem(last)
                    var to =
                        if (subtasksFolded && !item.isChild) last + item.children.size else last
                    // Folded checked subtasks, passed with their header (a subtask kept in its
                    // task stays above them)
                    while (!confined && isFoldedAway(to + 1)) to++
                    to
                }
                // Moving up: before the first item passed over
                else -> passed.minOf { it.absoluteAdapterPosition }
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
        recyclerView.setHasFixedSize(false)
        recyclerView.itemAnimator = itemAnimator
        itemAnimator = null
        listManager.onDragStateChanged?.invoke(false)
        setCursorsVisible(recyclerView, true)
        // Unfolds the subtasks, those of the dropped item under it at its new place
        val ids = collapsedIds.toSet()
        collapsedIds.clear()
        if (subtasksFolded) {
            subtasksFolded = false
            for (i in 0 until recyclerView.childCount) {
                val child = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
                (child as? ListItemVH)?.showSubtaskBadge(false)
            }
        }
        // Folded subtasks after the last item shown, without height, may have been left out of the
        // list as it closed up: unfolded once back in it, see ListItemAdapterBase
        fold(recyclerView, ids, collapsed = false, dragged = itemView)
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
        if (viewHolder.absoluteAdapterPosition == -1) {
            return
        }
        this.recyclerView = recyclerView
        dragged = viewHolder
        onDraggingChanged?.invoke()
        shifts.clear()
        startPosition = viewHolder.absoluteAdapterPosition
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
        // Its height doesn't change until the drop: only the list is laid out, not the whole note
        recyclerView.setHasFixedSize(true)
        if (!item.isChild) {
            // A task, with subtasks or not: folds all the subtasks. The list closes up and gets
            // shorter, and the task can't land among the subtasks of another one (moved, it stays
            // a task: see updateIndent)
            subtasksFolded = true
            for (i in 0 until recyclerView.childCount) {
                val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
                if (holder is ListItemVH) {
                    // Folded checked subtasks stay folded once dropped. Never the dragged task
                    // itself: it would vanish under the finger
                    if (holder !== viewHolder && holder.boundIsChild && !holder.collapsed) {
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
     * former place to their new one. Folded, the list gets the room the note can't scroll away
     * ([roomAbove], [roomBelow]): the dragged item stays under the finger. Unfolded, it gives it
     * back.
     */
    private fun fold(recyclerView: RecyclerView, ids: Set<Int>, collapsed: Boolean, dragged: View) {
        if (ids.isEmpty() && roomAbove == 0 && roomBelow == 0) return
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
        val draggedFormerTop = dragged.top
        val scrollView = recyclerView.ancestors.filterIsInstance<NestedScrollView>().firstOrNull()
        val scrollYBefore = scrollView?.scrollY ?: 0
        val roomAboveBefore = roomAbove
        val roomBelowBefore = roomBelow
        if (collapsed && scrollView != null) {
            makeRoomAround(scrollView, holders, dragged)
        } else {
            roomAbove = 0
            roomBelow = 0
        }
        recyclerView.updatePadding(
            top = recyclerView.paddingTop - roomAboveBefore + roomAbove,
            bottom = recyclerView.paddingBottom - roomBelowBefore + roomBelow,
        )
        holders.forEach { it.setCollapsed(collapsed, fadeIn = !collapsed) }
        recyclerView.doOnPreDraw {
            val heightChangeAbove =
                holders
                    .filter { it.itemView.top <= dragged.top }
                    .sumOf { it.itemView.height - formerHeights.getValue(it) } + roomAbove -
                    roomAboveBefore
            // From where it was before the layout: made shorter, the note may already have been
            // scrolled back as far as it now goes
            val scrolled =
                scrollView?.let {
                    it.scrollBy(0, heightChangeAbove - (it.scrollY - scrollYBefore))
                    it.scrollY - scrollYBefore
                } ?: 0
            if (collapsed) {
                // Its place in the list moved by heightChangeAbove, and the note under the finger
                // by as much (the room added for it): it stays under the finger
                touchHelper?.onScrolledWhileDragging(heightChangeAbove, scrolled)
            } else if (draggedFormerTop - dragged.top + scrolled != 0) {
                // The dropped item, settling in its place, stays where it is on screen too
                dragged.animate().cancel()
                dragged.translationY += draggedFormerTop - dragged.top + scrolled
                dragged
                    .animate()
                    .translationY(0f)
                    .setDuration(SHIFT_DURATION)
                    .setInterpolator(FOLD_INTERPOLATOR)
                    .withEndAction { dragged.elevation = 0f }
                    .start()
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

    /**
     * The room to add around the items as the subtasks [holders] fold, so that the note can scroll
     * by all the height they free above the [dragged] item, which then stays under the finger:
     * above, what the note can't scroll back (near its top); below, what it would lack to stay
     * scrolled where it is (near its bottom), shortened by the subtasks folding below the item.
     */
    private fun makeRoomAround(
        scrollView: NestedScrollView,
        holders: List<ListItemVH>,
        dragged: View,
    ) {
        val above = holders.filter { it.itemView.top < dragged.top }.sumOf { it.itemView.height }
        val below = holders.filter { it.itemView.top > dragged.top }.sumOf { it.itemView.height }
        val content = scrollView.getChildAt(0)?.height ?: 0
        val viewport = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        val scrollRange = (content - viewport).coerceAtLeast(0)
        roomAbove = (above - scrollView.scrollY).coerceAtLeast(0)
        roomBelow =
            if (scrollRange == 0) 0
            else (below - (scrollRange - scrollView.scrollY)).coerceAtLeast(0)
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
