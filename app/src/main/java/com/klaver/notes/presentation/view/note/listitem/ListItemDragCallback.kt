package com.klaver.notes.presentation.view.note.listitem

import android.graphics.Canvas
import android.view.HapticFeedbackConstants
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
import com.klaver.notes.R
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.utils.DragLog
import kotlin.math.abs

/**
 * ItemTouchHelper.Callback that allows dragging ListItem with its children.
 *
 * The list doesn't change while dragging: moving its items would lay it out again, the whole of it
 * (it is inside a NestedScrollView), on every item passed over. The other items slide aside instead
 * (translation only) to show where the dragged one would land, and the move is made once, on drop.
 *
 * Moving the finger sideways indents the dragged item (a subtask) or unindents it (a task), as
 * shown by its offset while dragged. An item with subtasks stays a task. A subtask stays among the
 * subtasks of its task: moved left before being moved up or down, it becomes a task and passes over
 * the tasks with their subtasks; moved up or down first, it stays a subtask of its task.
 */
class ListItemDragCallback(private val elevation: Float, internal val listManager: ListManager) :
    ItemTouchHelper.Callback() {

    private var lastState = ItemTouchHelper.ACTION_STATE_IDLE
    private var lastIsCurrentlyActive = false
    /**
     * Ids of the folded subtasks: all of them while a top-level item is dragged, so that the list
     * is shorter and the item can't land among the subtasks of another one.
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
     * Positions of the subtasks of the task of the dragged subtask, itself included: it stays among
     * them until moved left, out of its task.
     */
    private var siblings: IntRange? = null

    /** Whether the dragged subtask was moved left, out of its task. */
    private var leftTask = false

    /**
     * Whether the dragged subtask was moved up or down before being moved left: it stays a subtask
     * of its task, moving it left no longer takes it out.
     */
    private var movedInTask = false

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
        val translationBefore = itemView.translationY
        itemView.translationY =
            when {
                // Dropped: stays where it was let go, even once the list shows the move
                drop != null && !isCurrentlyActive -> drop - itemView.top
                actionState == ItemTouchHelper.ACTION_STATE_DRAG ->
                    dragTranslationY(recyclerView, itemView, dY)
                else -> dY
            }
        if (DragLog.active) {
            DragLog.d {
                "onChildDraw position=${viewHolder.absoluteAdapterPosition} state=$actionState" +
                    " active=$isCurrentlyActive dX=$dX dY=$dY ty $translationBefore ->" +
                    " ${itemView.translationY} top=${itemView.top} drop=$drop" +
                    " confined=$confined indented=$indented scrollY=${scrollYOf(recyclerView)}"
            }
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
     * outside of it, the item would land out of sight), and a subtask among the subtasks of its
     * task.
     */
    internal fun dragTranslationY(recyclerView: RecyclerView, itemView: View, dY: Float): Float {
        val bounds = if (confined) siblingBounds(recyclerView) else null
        val min = ((bounds?.first ?: 0) - itemView.top).toFloat()
        val max = ((bounds?.last ?: recyclerView.height) - itemView.bottom).toFloat()
        return dY.coerceIn(min, max.coerceAtLeast(min))
    }

    /**
     * Indents the dragged item once the finger moved sideways by more than half an indent, and
     * shows it at that indent: the item doesn't follow the finger sideways. A subtask moved up or
     * down first stays one.
     */
    private fun updateIndent(itemView: View, dX: Float, dY: Float) {
        val indentWidth = itemView.resources.getDimension(R.dimen.list_item_indent)
        if (startIndented && !leftTask && !movedInTask && abs(dY) > itemView.height / 2f) {
            movedInTask = true
            DragLog.d { "updateIndent: moved within its task first (dY=$dY), stays a subtask" }
        }
        val indent =
            when {
                movedInTask -> true
                !canIndent -> false
                dX > indentWidth / 2 -> true
                dX < -indentWidth / 2 -> false
                else -> startIndented
            }
        if (indent != (indented ?: startIndented)) {
            itemView.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            DragLog.d {
                "updateIndent: indented ${indented ?: startIndented} -> $indent dX=$dX dY=$dY" +
                    " leftTask=$leftTask"
            }
        }
        indented = indent
        if (startIndented && !indent && !leftTask) {
            leftTask = true
            DragLog.d { "updateIndent: moved left out of its task, siblings were $siblings" }
        }
        val translationX =
            (if (indent) indentWidth else 0f) - (if (startIndented) indentWidth else 0f)
        if (itemView.translationX != translationX) {
            itemView.animate().translationX(translationX).setDuration(SHIFT_DURATION).start()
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
                    DragLog.d {
                        "makeRoom position=${recyclerView.getChildViewHolder(child).absoluteAdapterPosition}" +
                            " shift ${shifts[child] ?: 0f} -> $shift group=${group.size}" +
                            " groupTop=$top center=$center dragged=$draggedTop..$draggedBottom" +
                            " confined=$confined leftTask=$leftTask indented=$indented"
                    }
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
                    // Folded checked subtasks, passed with their header
                    while (isFoldedAway(to + 1)) to++
                    to
                }
                // Moving up: before the first item passed over
                else -> passed.minOf { it.absoluteAdapterPosition }
            }
        DragLog.d {
            "onDrop from=$from to=$to passed=${passed.map { it.absoluteAdapterPosition }}" +
                " dropTop=$dropTop itemTop=${holder.itemView.top} scrollY=${scrollYOf(recyclerView)}" +
                " confined=$confined leftTask=$leftTask movedInTask=$movedInTask" +
                " indented=$indented subtasksFolded=$subtasksFolded"
        }
        // The list lays out the move at once, the items stay where they are on screen
        itemAnimator = recyclerView.itemAnimator
        recyclerView.itemAnimator = null
        awaitingCommit = to != null
        dropMoved = to != null && move(from, to) { onCommitted(recyclerView) }
        DragLog.d { "onDrop moved=$dropMoved scrollY=${scrollYOf(recyclerView)}" }
        if (!dropMoved) {
            awaitingCommit = false
            onCommitted(recyclerView)
        }
    }

    /** The list shows the move: the items slid aside now are where they were shown. */
    private fun onCommitted(recyclerView: RecyclerView) {
        DragLog.d { "onCommitted: list shows the move, scrollY=${scrollYOf(recyclerView)}" }
        recyclerView.doOnPreDraw {
            DragLog.d {
                "onCommitted preDraw scrollY=${scrollYOf(recyclerView)} focused=" +
                    DragLog.describe(recyclerView.findFocus())
            }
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
        DragLog.d {
            "clearView position=${viewHolder.absoluteAdapterPosition} awaitingCommit=$awaitingCommit" +
                " scrollY=${scrollYOf(recyclerView)}"
        }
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
        DragLog.d {
            "settle position=${holder.absoluteAdapterPosition} drop=$drop top=${itemView.top}" +
                " ty=${itemView.translationY} scrollY=${scrollYOf(recyclerView)}" +
                " unfolding=${collapsedIds.size} focused=${DragLog.describe(recyclerView.findFocus())}"
        }
        DragLog.onDragSettled()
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
            .withEndAction { itemView.elevation = 0f }
            .start()
        (holder as? ListItemVH)?.apply {
            onDragEnded()
            // Shows where it landed, among the subtasks unfolding around it
            if (dropMoved && draggedHasSubtasks) highlightDrop()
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
        fold(recyclerView, ids, collapsed = false, dragged = itemView)
        DragLog.d { "settle done scrollY=${scrollYOf(recyclerView)}" }
    }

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
        DragLog.onDragStarted()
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
        siblings =
            if (item.isChild) {
                listManager.findParent(item)?.let { (position, parent) ->
                    position + 1..position + parent.children.size
                }
            } else null
        DragLog.d {
            val scrollView =
                recyclerView.ancestors.filterIsInstance<NestedScrollView>().firstOrNull()
            "onDragStart position=$startPosition id=${item.id} isChild=${item.isChild}" +
                " subtasks=${item.children.size} siblings=$siblings" +
                " item=${DragLog.describe(viewHolder.itemView)} list=${DragLog.describe(recyclerView)}" +
                " children=${recyclerView.childCount} scrollY=${scrollView?.scrollY}" +
                " scrollViewH=${scrollView?.height} focused=${DragLog.describe(recyclerView.findFocus())}" +
                "\n${listManager.describeStructure()}"
        }
        (viewHolder as? ListItemVH)?.onDragStarted()
        listManager.onDragStateChanged?.invoke(true)
        setCursorsVisible(recyclerView, false)
        // Its height doesn't change until the drop: only the list is laid out, not the whole note
        recyclerView.setHasFixedSize(true)
        if (draggedHasSubtasks) {
            // Folds all the subtasks: the list closes up and gets shorter, and the item, staying a
            // task, can't land among the subtasks of another one
            subtasksFolded = true
            for (i in 0 until recyclerView.childCount) {
                val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
                if (holder is ListItemVH) {
                    // Folded checked subtasks stay folded once dropped
                    if (holder.boundIsChild && !holder.collapsed) {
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
        val draggedFormerTop = dragged.top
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
            DragLog.d {
                "fold collapsed=$collapsed ids=${ids.size} heightChangeAbove=$heightChangeAbove" +
                    " scrolled=$scrolled scrollY=${scrollView?.scrollY} draggedTop" +
                    " $draggedFormerTop -> ${dragged.top}"
            }
            if (collapsed) {
                touchHelper?.onScrolledWhileDragging(scrolled)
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

    internal fun onDragEnd() {
        DragLog.d {
            "onDragEnd from=$positionFrom to=$positionTo indented=$indented" +
                " startIndented=$startIndented leftTask=$leftTask movedInTask=$movedInTask" +
                " startPosition=$startPosition"
        }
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
            // Dropped where it was, only indented or unindented
            listManager.changeIsChild(startPosition, indented)
            recyclerView?.adapter?.notifyItemChanged(startPosition)
        }
    }

    private fun scrollYOf(recyclerView: RecyclerView) =
        recyclerView.ancestors.filterIsInstance<NestedScrollView>().firstOrNull()?.scrollY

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
