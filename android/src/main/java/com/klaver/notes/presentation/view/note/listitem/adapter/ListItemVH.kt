package com.klaver.notes.presentation.view.note.listitem.adapter

import android.animation.ObjectAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.View.GONE
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.CompoundButton.OnCheckedChangeListener
import android.widget.EditText
import android.widget.TextView
import android.widget.TextView.INVISIBLE
import android.widget.TextView.VISIBLE
import androidx.annotation.ColorInt
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.NO_POSITION
import cn.leaqi.drawer.SwipeDrawer.DIRECTION_LEFT
import cn.leaqi.drawer.SwipeDrawer.STATE_CLOSE
import cn.leaqi.drawer.SwipeDrawer.STATE_OPEN
import com.google.android.material.R as MaterialR
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.shape.AbsoluteCornerSize
import com.google.android.material.shape.CornerSize
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.RelativeCornerSize
import com.google.android.material.shape.ShapeAppearanceModel
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.imports.txt.extractListItems
import com.klaver.notes.data.imports.txt.findListSyntaxRegex
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.databinding.ListItemCheckedSubtasksBinding
import com.klaver.notes.databinding.RecyclerListItemBinding
import com.klaver.notes.presentation.clone
import com.klaver.notes.presentation.createListTextWatcherWithHistory
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.setCompoundDrawableTint
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.setTextSizeSp
import com.klaver.notes.presentation.view.misc.EditTextAutoClearFocus
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.firstBodyOrEmptyString
import com.klaver.notes.presentation.view.note.listitem.inProgressSinceText
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.presentation.viewmodel.preference.editBodySize
import com.klaver.notes.presentation.viewmodel.preference.isAutoSortChecked
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.utils.Probe
import com.klaver.notes.utils.changehistory.EditTextState
import com.klaver.notes.utils.copyToClipBoard
import com.klaver.notes.utils.textMaxLengthFilter

class ListItemVH(
    val binding: RecyclerListItemBinding,
    val listManager: ListManager,
    private val touchHelper: ItemTouchHelper,
    textSize: Float,
    private val inCheckedList: Boolean,
    /** Folds or unfolds the checked subtasks closing a task, the first of them at the position. */
    private val onToggleCheckedSubtasks: (position: Int) -> Unit = {},
    /** Folds or unfolds the subtasks of the task at the position. */
    private val onToggleSubtasks: (position: Int) -> Unit = {},
) : RecyclerView.ViewHolder(binding.root) {

    private var dragHandleInitialY: Float = 0f

    init {
        val body = textSize.editBodySize
        binding.EditText.apply {
            setTextSizeSp(body)
            filters = context.textMaxLengthFilter()
            // Not when "Undo" gives it back to the item being written: the keyboard stays as it is
            keyboardOnFocus = { !listManager.givingFocusBack }
            textWatcher =
                createListTextWatcherWithHistory(
                    listManager,
                    this@ListItemVH::getAdapterPosition,
                    typedArrows = true,
                ) { text, start, count ->
                    if (count > 1) {
                        checkListPasted(text, start, count, this)
                    } else {
                        false
                    }
                }
        }

        // Dragged from the zone around the handle, by the list: see isInDragZone

        binding.FoldSubtasks.setOnClickListener {
            Probe.log("UI: fold subtasks of $bindingAdapterPosition")
            if (bindingAdapterPosition != NO_POSITION) {
                onToggleSubtasks(bindingAdapterPosition)
            }
        }

        binding.SwipeLayout.setOnDrawerChange { view, state, progress ->
            when (state) {
                STATE_OPEN -> listManager.changeIsChild(bindingAdapterPosition, true)
                STATE_CLOSE -> listManager.changeIsChild(bindingAdapterPosition, false)
            }
        }
    }

    /**
     * Whether [x], [y] (in the item) is in the zone that drags it: its row (not "Subtask" under it
     * nor the header of the checked subtasks above it), from its start (the indent of a subtask) to
     * a bit past the handle. Taps there still reach the controls (fold, check box): only a vertical
     * move drags, see [onDragZoneTouch].
     */
    internal fun isInDragZone(x: Float, y: Float): Boolean {
        val handle = binding.DragHandle
        if (handle.visibility != VISIBLE) return false
        val row = binding.SwipeLayout
        if (y < row.top || y > row.bottom) return false
        val itemLocation = IntArray(2).also { itemView.getLocationInWindow(it) }
        val handleLocation = IntArray(2).also { handle.getLocationInWindow(it) }
        val handleRight = handleLocation[0] - itemLocation[0] + handle.width
        return x >= 0 && x <= handleRight + DRAG_ZONE_EXTRA_DP.dp
    }

    /**
     * A touch started in the drag zone ([isInDragZone]), seen by the list ahead of the views of the
     * item (the drawer of the indent would take it), [y] in the list: reveals the handle, and drags
     * the item once moved vertically.
     */
    internal fun onDragZoneTouch(action: Int, y: Float) {
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                dragHandleInitialY = y
                // Hidden on items without focus, but still draggable: shown while touched
                showDragHandle(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val dY = Math.abs(dragHandleInitialY - y)
                if (!dragging && dY > binding.DragHandle.measuredHeight * 0.15f) {
                    dragging = true
                    touchHelper.startDrag(this)
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                // Released without dragging, otherwise hidden again by onDragEnded
                if (!dragging) showDragHandle(binding.EditText.hasFocus())
            }
        }
    }

    /** End margin of the text, keeping it clear of the delete button. */
    private val editTextMarginEnd by lazy {
        (binding.EditText.layoutParams as ViewGroup.MarginLayoutParams).marginEnd
    }

    fun bind(
        @ColorInt backgroundColor: Int,
        item: ListItem,
        position: Int,
        highlights: List<ListItemHighlight>?,
        autoSort: ListItemSort,
        viewMode: NoteViewMode,
        collapsed: Boolean = false,
        subtasksFolded: Boolean = false,
        fadeIn: Boolean = false,
    ) {
        boundItemId = item.id
        boundViewMode = viewMode
        boundIsChild = item.isChild
        boundSubtaskCount = if (item.isChild) 0 else item.children.size
        boundOpenSubtaskCount = if (item.isChild) 0 else item.children.count { !it.checked }
        boundChecked = item.checked
        this.backgroundColor = backgroundColor
        fold(collapsed, fadeIn)
        updateEditText(item, position, viewMode)
        showSubtaskBadge(subtasksFolded)

        updateCheckBox(item, position)

        updateDeleteButton(item, position, viewMode)

        updateSwipe(item.isChild, viewMode == NoteViewMode.EDIT && position != 0 && !item.checked)
        binding.DragHandle.apply {
            visibility =
                when {
                    viewMode != NoteViewMode.EDIT -> GONE
                    item.checked && autoSort.isAutoSortChecked -> INVISIBLE
                    else -> VISIBLE
                }
            // Only revealed on the focused item, but it can still be dragged from any item
            alpha = if (binding.EditText.hasFocus() || dragging) 1f else 0f
            contentDescription = "Drag$position"
        }

        highlights?.let {
            var selected: ListItemHighlight? = null
            val pairs = highlights.map { highlight ->
                if (highlight.selected) {
                    selected = highlight
                }
                Pair(highlight.startIdx, highlight.endIdx)
            }
            binding.EditText.highlight(pairs, -1)
            selected?.let { binding.EditText.select(it.startIdx, it.endIdx) }
        }
        binding.root.setControlsContrastColorForAllViews(backgroundColor)
        updateColors(backgroundColor)
    }

    private fun updateColors(@ColorInt backgroundColor: Int) {
        val context = binding.root.context
        val controlsColor = context.getContrastFontColor(backgroundColor)
        // Checked items use the primary color on notes without color
        val checkedColor =
            if (backgroundColor == context.getColorFromAttr(MaterialR.attr.colorSurface)) {
                context.getColorFromAttr(androidx.appcompat.R.attr.colorPrimary)
            } else controlsColor
        binding.CheckBox.buttonTintList =
            ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    // In progress: the half box, see showInProgressBox
                    intArrayOf(MaterialR.attr.state_indeterminate),
                    intArrayOf(),
                ),
                intArrayOf(checkedColor, checkedColor, controlsColor.withAlpha(0.72f)),
            )
        binding.InProgressSince.setTextColor(checkedColor)
        binding.Delete.imageTintList = ColorStateList.valueOf(controlsColor.withAlpha(0.72f))
        binding.DragHandle.imageTintList = ColorStateList.valueOf(controlsColor.withAlpha(0.72f))
        binding.FoldSubtasks.imageTintList = ColorStateList.valueOf(controlsColor.withAlpha(0.72f))
        // Like "Add item": the primary color on notes without color
        addSubtask?.apply {
            setTextColor(checkedColor)
            setCompoundDrawableTint(checkedColor)
            backgroundTintList = null
        }
        checkedSubtasks?.apply {
            CheckedSubtasksAdd.root.apply {
                setTextColor(checkedColor)
                setCompoundDrawableTint(checkedColor)
                backgroundTintList = null
            }
            // Like the header of the checked items section
            val toggleColor = controlsColor.withAlpha(0.72f)
            CheckedSubtasksChevron.imageTintList = ColorStateList.valueOf(toggleColor)
            CheckedSubtasksChevron.backgroundTintList = null
            CheckedSubtasksText.setTextColor(toggleColor)
            CheckedSubtasksText.backgroundTintList = null
        }
    }

    /**
     * Button adding a subtask after the last subtask of a task, created the first time it is shown:
     * most items never show it, and creating it slows the opening of a list.
     */
    private var addSubtask: TextView? = null

    private fun addSubtask(): TextView =
        addSubtask
            ?: (binding.AddSubtaskStub.inflate() as TextView).also { view ->
                addSubtask = view
                view.setOnClickListener {
                    Probe.log("UI: add subtask after $bindingAdapterPosition")
                    if (bindingAdapterPosition != NO_POSITION) {
                        // After this last subtask: the new item is a subtask of the same task
                        listManager.add(bindingAdapterPosition + 1)
                    }
                }
                // Not bound yet: bind() colors it
                if (backgroundColor != 0) {
                    view.setControlsContrastColorForAllViews(backgroundColor)
                    updateColors(backgroundColor)
                }
            }

    /**
     * Shows, under the last subtask of a task, the button adding a subtask after it. [hidden] while
     * an item is dragged: it keeps its room, the list doesn't change height.
     */
    fun showAddSubtask(show: Boolean, hidden: Boolean) {
        if (!show && addSubtask == null) return
        addSubtask().apply {
            visibility = if (show) VISIBLE else GONE
            alpha = if (hidden) 0f else 1f
            isEnabled = !hidden
        }
    }

    /**
     * Header of the checked subtasks closing a task, on the first of them: "Subtask" (before them),
     * then the toggle folding them. Created the first time it is shown, see [addSubtask].
     */
    private var checkedSubtasks: ListItemCheckedSubtasksBinding? = null

    private fun checkedSubtasks(): ListItemCheckedSubtasksBinding =
        checkedSubtasks
            ?: ListItemCheckedSubtasksBinding.bind(binding.CheckedSubtasks.inflate()).also { header
                ->
                checkedSubtasks = header
                header.CheckedSubtasksAdd.root.setOnClickListener {
                    Probe.log("UI: add subtask before the checked ones at $bindingAdapterPosition")
                    if (bindingAdapterPosition != NO_POSITION) {
                        // Before this first checked subtask: an unchecked subtask of the same task
                        listManager.add(bindingAdapterPosition)
                    }
                }
                header.CheckedSubtasksToggle.setOnClickListener {
                    Probe.log("UI: fold checked subtasks at $bindingAdapterPosition")
                    if (bindingAdapterPosition != NO_POSITION) {
                        onToggleCheckedSubtasks(bindingAdapterPosition)
                    }
                }
                // Not bound yet: bind() colors it
                if (backgroundColor != 0) {
                    header.root.setControlsContrastColorForAllViews(backgroundColor)
                    updateColors(backgroundColor)
                }
            }

    /**
     * Shows, on the first of the [count] checked subtasks closing a task (none: hidden), the header
     * adding a subtask before them, when [canAdd], and folding them. While an item is [dragging],
     * "Subtask" fades out as "Add item" and the toggle is disabled: the header keeps its room, the
     * list doesn't change height.
     */
    fun showCheckedSubtasks(
        count: Int,
        expanded: Boolean,
        canAdd: Boolean,
        dragging: Boolean,
        animate: Boolean = false,
    ) {
        if (count == 0) {
            checkedSubtasks?.root?.visibility = GONE
            return
        }
        checkedSubtasks().apply {
            root.visibility = VISIBLE
            CheckedSubtasksAdd.root.apply {
                visibility = if (canAdd) VISIBLE else GONE
                alpha = if (dragging) 0f else 1f
                isEnabled = !dragging
            }
            CheckedSubtasksToggle.isEnabled = !dragging
            val context = root.context
            CheckedSubtasksText.text =
                context.resources.getQuantityString(R.plurals.checked_subtasks_count, count, count)
            CheckedSubtasksToggle.contentDescription =
                "${CheckedSubtasksText.text}, ${
                    context.getString(if (expanded) R.string.expanded else R.string.collapsed)
                }"
            val rotation = if (expanded) 90f else 0f
            CheckedSubtasksChevron.animate().cancel()
            if (animate) {
                CheckedSubtasksChevron.animate()
                    .rotation(rotation)
                    .setDuration(ListItemDragCallback.FOLD_DURATION)
                    .setInterpolator(ListItemDragCallback.FOLD_INTERPOLATOR)
                    .start()
            } else {
                CheckedSubtasksChevron.rotation = rotation
            }
        }
    }

    /**
     * Shows the item itself, or only the header above it: the first of the checked subtasks closing
     * a task, folded. Fades in when [fadeIn].
     */
    fun showRow(show: Boolean, fadeIn: Boolean = false) {
        val wasShown = binding.SwipeLayout.visibility == VISIBLE
        binding.SwipeLayout.visibility = if (show) VISIBLE else GONE
        if (!show) {
            // Shown by bind() on checked items
            binding.Delete.visibility = GONE
        } else if (!wasShown) {
            binding.Delete.visibility = restingDeleteVisibility()
            binding.SwipeLayout.animate().cancel()
            if (fadeIn) {
                binding.SwipeLayout.alpha = 0f
                binding.SwipeLayout.animate()
                    .alpha(1f)
                    .setDuration(ListItemDragCallback.FOLD_DURATION)
                    .setInterpolator(ListItemDragCallback.FOLD_INTERPOLATOR)
                    .start()
            } else {
                binding.SwipeLayout.alpha = 1f
            }
        }
    }

    /**
     * Shows, on a task with [subtaskCount] subtasks, [openSubtaskCount] of them not checked, the
     * chevron folding or unfolding them, as they are [folded]: pointing to the task when folded, to
     * its subtasks when unfolded. Without subtasks, its column stays empty.
     */
    fun showFoldSubtasks(
        subtaskCount: Int,
        openSubtaskCount: Int,
        folded: Boolean,
        animate: Boolean = false,
    ) {
        boundSubtaskCount = subtaskCount
        boundOpenSubtaskCount = openSubtaskCount
        val show = subtaskCount > 0
        boundFolded = show && folded
        binding.FoldSubtasks.apply {
            visibility = if (show) VISIBLE else INVISIBLE
            val unfoldedRotation = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) -90f else 90f
            val rotation = if (folded) 0f else unfoldedRotation
            animate().cancel()
            if (animate) {
                animate()
                    .rotation(rotation)
                    .setDuration(ListItemDragCallback.FOLD_DURATION)
                    .setInterpolator(ListItemDragCallback.FOLD_INTERPOLATOR)
                    .start()
            } else {
                this.rotation = rotation
            }
            contentDescription =
                if (!show) null
                else
                    "${
                        context.resources.getQuantityString(
                            R.plurals.subtasks_count,
                            subtaskCount,
                            subtaskCount,
                        )
                    }, ${context.getString(if (folded) R.string.collapsed else R.string.expanded)}"
        }
        updateSubtaskBadge()
    }

    /** Visibility of the delete button, outside of a drag: see [updateDeleteButton]. */
    private fun restingDeleteVisibility() =
        when {
            boundViewMode != NoteViewMode.EDIT -> GONE
            boundChecked || binding.EditText.hasFocus() -> VISIBLE
            else -> INVISIBLE
        }

    /** Badge of a dragged parent, created the first time it is shown, see [addSubtask]. */
    private var dragBadge: TextView? = null

    private fun dragBadge(): TextView =
        dragBadge ?: (binding.DragBadgeStub.inflate() as TextView).also { dragBadge = it }

    /** Reveals the fine editing controls (drag handle, delete) only on the focused item. */
    private fun onFocusChanged(hasFocus: Boolean) {
        binding.Delete.visibility = if (hasFocus) VISIBLE else INVISIBLE
        showDragHandle(hasFocus || dragging)
        // "In progress since" of a subtask, only while it is written
        updateInProgressSince()
        // Not over the text being written, nor over the delete button
        updateSubtaskBadge()
    }

    /** Whether the item is being dragged by its handle. */
    private var dragging = false

    private fun showDragHandle(show: Boolean) {
        binding.DragHandle.animate().alpha(if (show) 1f else 0f).setDuration(150).start()
    }

    /** Id of the bound [ListItem]. */
    var boundItemId = -1
        private set

    /** Number of subtasks of the bound [ListItem]. */
    private var boundSubtaskCount = 0

    /** Number of subtasks of the bound [ListItem] not checked (to do or in progress). */
    private var boundOpenSubtaskCount = 0

    /** Whether the bound [ListItem] is a subtask. */
    var boundIsChild = false
        private set

    private var boundChecked = false
    private var boundViewMode = NoteViewMode.EDIT
    @ColorInt private var backgroundColor = 0

    /**
     * Lifts the item at the start of a drag: `shadow-float` (elevation set by the drag callback)
     * and `state-dragged` layer.
     */
    fun onDragStarted() {
        itemView.performHapticFeedback(HapticFeedbackConstants.DRAG_START)
        dropHighlight?.end()
        backgroundBeforeDrag = itemView.background
        lifted = true
        itemView.background =
            rowDrawable(
                roundedDrawable(
                    itemView.context.resources.getDimension(CommonsR.dimen.ardoise_radius_md),
                    liftedColor(),
                )
            )
        binding.Delete.visibility = INVISIBLE
        if (dragBadge?.visibility == VISIBLE) {
            // On the lifted color
            updateSubtaskBadge()
        }
    }

    private var lifted = false

    @ColorInt
    private fun liftedColor(): Int {
        val context = itemView.context
        val contentColor = context.getContrastFontColor(backgroundColor)
        val draggedAlpha = context.resources.getFloat(CommonsR.dimen.ardoise_state_dragged)
        return ColorUtils.compositeColors(contentColor.withAlpha(draggedAlpha), backgroundColor)
    }

    /** Whether all the subtasks are folded during a drag: every task shows how many it has. */
    private var dragFolded = false

    /** Whether the bound task has subtasks, folded under it. */
    private var boundFolded = false

    /** Shows, on a parent whose subtasks are folded during a drag, a badge with their number. */
    fun showSubtaskBadge(show: Boolean) {
        dragFolded = show
        updateSubtaskBadge()
    }

    /**
     * Shows the folded subtasks of the task: their number on a badge. Folded by the user, those
     * still to do or in progress (none: no badge), not on the item being written nor on a checked
     * one (its delete button is there); during a drag, all of them, which move with their task.
     */
    private fun updateSubtaskBadge() {
        val count = if (dragFolded) boundSubtaskCount else boundOpenSubtaskCount
        val show =
            count > 0 &&
                (dragFolded || (boundFolded && !boundChecked && !binding.EditText.hasFocus()))
        if (!show) {
            dragBadge?.visibility = GONE
            return
        }
        dragBadge().apply {
            val contentColor = context.getContrastFontColor(backgroundColor)
            val surfaceColor = if (lifted) liftedColor() else backgroundColor
            text = context.resources.getQuantityString(R.plurals.subtasks_count, count, count)
            setTextColor(contentColor)
            // Opaque, so that it stays readable over a long item text
            background =
                roundedDrawable(
                    RelativeCornerSize(0.5f),
                    ColorUtils.compositeColors(contentColor.withAlpha(0.1f), surfaceColor),
                )
            // bind() tints the background of every view in the content color
            backgroundTintList = null
            visibility = VISIBLE
        }
    }

    private var backgroundBeforeDrag: Drawable? = null

    /** Called once the item is dropped: its handle is hidden again unless it has the focus. */
    fun onDragEnded() {
        dragging = false
        showDragHandle(binding.EditText.hasFocus())
        itemView.background = backgroundBeforeDrag
        backgroundBeforeDrag = null
        lifted = false
        if (binding.Delete.visibility != GONE) {
            binding.Delete.visibility =
                if (boundChecked || binding.EditText.hasFocus()) VISIBLE else INVISIBLE
        }
    }

    private var dropHighlight: ObjectAnimator? = null

    /**
     * Shows where the item landed after a drop: its row is highlighted briefly in `selection`, then
     * fades out (no blinking), like an item restored by "Undo".
     */
    fun highlightDrop() {
        dropHighlight?.end()
        val context = itemView.context
        val background = itemView.background
        val highlight =
            roundedDrawable(
                context.resources.getDimension(CommonsR.dimen.ardoise_radius_md),
                dropHighlightColor(),
            )
        itemView.background = rowDrawable(highlight)
        val shown = itemView.background
        dropHighlight =
            ObjectAnimator.ofInt(highlight, "alpha", 255, 0).apply {
                startDelay = DROP_HIGHLIGHT_HOLD
                duration = DROP_HIGHLIGHT_FADE
                doOnEnd {
                    if (itemView.background === shown) {
                        itemView.background = background
                    }
                    dropHighlight = null
                }
                start()
            }
    }

    /** Whether the item is highlighted, see [highlightDrop]. */
    internal val highlighted: Boolean
        get() = dropHighlight != null

    /**
     * Shows the item moved away by a change other than a drag (a subtask unindented out of its
     * task): the note scrolls to its row if out of sight, and it is highlighted as a dropped task.
     */
    fun showMovedAway() {
        val row = binding.SwipeLayout
        itemView.requestRectangleOnScreen(Rect(0, row.top, itemView.width, row.bottom), false)
        highlightDrop()
    }

    /**
     * `selection`, softened, on a note without color; on a colored note, a deeper shade of its own
     * color, so that the highlight fits it.
     */
    @ColorInt
    private fun dropHighlightColor(): Int {
        val context = itemView.context
        if (backgroundColor == context.getColorFromAttr(MaterialR.attr.colorSurface)) {
            val selection = context.getColor(CommonsR.color.ardoise_selection)
            return ColorUtils.compositeColors(selection.withAlpha(0.6f), backgroundColor)
        }
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(backgroundColor, hsl)
        val isLight = ColorUtils.calculateLuminance(backgroundColor) > 0.5
        hsl[1] = (hsl[1] + 0.15f).coerceAtMost(1f)
        hsl[2] = (hsl[2] + if (isLight) -0.08f else 0.08f).coerceIn(0f, 1f)
        return ColorUtils.HSLToColor(hsl)
    }

    /**
     * [drawable] over the row of the item only, not over "Subtask" under it nor over the header of
     * the checked subtasks above it, which only some items show. Its shadow too, when lifted.
     */
    private fun rowDrawable(drawable: Drawable): Drawable =
        object : DrawableWrapper(drawable) {
            /** Whether the bounds of [drawable] are being changed, see [fitRow]. */
            private var fitting = false

            /** Whether the outline was asked for while [fitting]: with the former bounds. */
            private var outlineOutdated = false

            /**
             * Fits [drawable] to the row. Changing its bounds invalidates it before they change,
             * and the item then rebuilds its outline (its shadow), which fits it again: without the
             * guard, endlessly, a StackOverflowError as soon as the row changed (folded away while
             * lifted). The outline asked for meanwhile is rebuilt once the bounds are set.
             */
            private fun fitRow() {
                if (fitting) return
                val row = binding.SwipeLayout
                val top = if (row.height > 0) bounds.top + row.top else bounds.top
                val bottom = if (row.height > 0) bounds.top + row.bottom else bounds.bottom
                fitting = true
                try {
                    drawable.setBounds(bounds.left, top, bounds.right, bottom)
                } finally {
                    fitting = false
                }
                if (outlineOutdated) {
                    outlineOutdated = false
                    invalidateSelf()
                }
            }

            override fun onBoundsChange(bounds: Rect) {
                fitRow()
            }

            override fun draw(canvas: Canvas) {
                fitRow()
                drawable.draw(canvas)
            }

            override fun getOutline(outline: Outline) {
                if (fitting) outlineOutdated = true
                fitRow()
                drawable.getOutline(outline)
            }
        }

    private fun roundedDrawable(radius: Float, @ColorInt color: Int) =
        roundedDrawable(AbsoluteCornerSize(radius), color)

    private fun roundedDrawable(radius: CornerSize, @ColorInt color: Int) =
        MaterialShapeDrawable(ShapeAppearanceModel.builder().setAllCornerSizes(radius).build())
            .apply { fillColor = ColorStateList.valueOf(color) }

    /**
     * Whether the item is folded away: under its parent being dragged, or among the checked
     * subtasks closing a task, folded.
     */
    var collapsed = false
        private set

    private var fadeInAnimator: ObjectAnimator? = null

    /**
     * Folds the item away (no height, transparent) while its parent is dragged, or unfolds it once
     * dropped, fading in when [fadeIn]. The height changes at once: animating it would lay out the
     * list on every frame, the views below slide instead (see [ListItemDragCallback]). Folded away,
     * the list leaves its row out at its next layout (see `EditorLayoutManager`).
     */
    fun setCollapsed(collapsed: Boolean, fadeIn: Boolean = false) {
        this.collapsed = collapsed
        fadeInAnimator?.cancel()
        fadeInAnimator = null
        itemView.updateLayoutParams { height = if (collapsed) 0 else WRAP_CONTENT }
        if (collapsed || !fadeIn) {
            itemView.alpha = if (collapsed) 0f else 1f
        } else {
            fadeInAnimator =
                ObjectAnimator.ofFloat(itemView, View.ALPHA, 0f, 1f).apply {
                    duration = ListItemDragCallback.FOLD_DURATION
                    interpolator = ListItemDragCallback.FOLD_INTERPOLATOR
                    start()
                }
        }
    }

    /** Folds the item away or unfolds it, if it isn't already, see [setCollapsed]. */
    fun fold(collapsed: Boolean, fadeIn: Boolean = false) {
        if (collapsed != this.collapsed) {
            setCollapsed(collapsed, fadeIn = fadeIn && !collapsed)
        }
    }

    fun setCursorVisible(visible: Boolean) {
        binding.EditText.isCursorVisible = visible
    }

    fun focusEditText(
        selectionStart: Int = binding.EditText.text!!.length,
        selectionEnd: Int = selectionStart,
        inputMethodManager: InputMethodManager?,
    ) {
        binding.EditText.focusAndSelect(selectionStart, selectionEnd, inputMethodManager)
    }

    private fun updateDeleteButton(item: ListItem, position: Int, viewMode: NoteViewMode) {
        binding.Delete.apply {
            visibility =
                when {
                    viewMode != NoteViewMode.EDIT -> GONE
                    item.checked -> VISIBLE
                    else -> INVISIBLE
                }
            setOnClickListener {
                Probe.log("UI: delete $bindingAdapterPosition (checked list $inCheckedList)")
                listManager.delete(bindingAdapterPosition, inCheckedList = inCheckedList)
            }
            contentDescription = "Delete$position"
        }
    }

    /** The typeface of the text of the items, and the one of an item in progress (weight 600). */
    private val normalTypeface by lazy { binding.EditText.typeface }
    private val inProgressTypeface by lazy {
        Typeface.create(normalTypeface, IN_PROGRESS_WEIGHT, false)
    }

    /** Whether the bound item is shown in progress ([ListItem.shownInProgressSince]). */
    private var boundInProgress = false

    /**
     * "In progress since …" of the bound item, null if not in progress or since an unknown time.
     */
    private var boundSince: String? = null

    /**
     * Shows "In progress since …" under the text of an item in progress: always on a task, on a
     * subtask only while it is written (decision of 2026-12-11), its row shorter otherwise. The box
     * says the state to the screen readers, and since when while the line is hidden.
     */
    private fun updateInProgressSince() {
        val since = boundSince
        val shown = since != null && (!boundIsChild || binding.EditText.hasFocus())
        binding.InProgressSince.visibility = if (shown) VISIBLE else GONE
        binding.CheckBox.stateDescription =
            when {
                !boundInProgress -> null
                since != null && !shown -> since
                else -> binding.root.context.getString(R.string.list_item_in_progress)
            }
    }

    private fun updateEditText(item: ListItem, position: Int, viewMode: NoteViewMode) {
        val since = item.shownInProgressSince
        boundInProgress = since != null
        boundSince = since?.let { binding.root.context.inProgressSinceText(it) }
        binding.InProgressSince.text = boundSince
        updateInProgressSince()
        binding.EditText.apply {
            typeface = if (since != null) inProgressTypeface else normalTypeface
            setText(item.body)
            paintFlags =
                if (item.checked) {
                    paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                } else {
                    paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                }
            alpha = if (item.checked) 0.6f else 1.0f
            contentDescription = "EditText$position"
            if (viewMode == NoteViewMode.EDIT) {
                setOnFocusChangeListener { _, hasFocus -> onFocusChanged(hasFocus) }
                binding.Content.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            } else {
                onFocusChangeListener = null
                binding.Content.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
            setCanEdit(viewMode == NoteViewMode.EDIT)
            isFocusable = !item.checked
            when (viewMode) {
                NoteViewMode.EDIT -> {
                    setOnClickListener(null)
                    setOnLongClickListener(null)
                }
                NoteViewMode.READ_ONLY -> {
                    setOnClickListener {
                        if (bindingAdapterPosition != NO_POSITION) {
                            listManager.changeChecked(
                                bindingAdapterPosition,
                                !item.checked,
                                inCheckedList,
                            )
                        }
                    }
                    setOnLongClickListener {
                        context?.copyToClipBoard(item.body)
                        true
                    }
                }
            }
            setOnNextAction {
                val position = bindingAdapterPosition
                // After a folded task: a task after its subtasks, not a hidden subtask
                if (boundFolded) listManager.addAfterSubtasks(position)
                else listManager.add(position + 1)
            }
            setOnKeyListener { _, keyCode, event ->
                if (
                    event.action == KeyEvent.ACTION_DOWN &&
                        keyCode == KeyEvent.KEYCODE_DEL &&
                        item.body.isEmpty()
                ) {
                    // TODO: when there are multiple checked items above it does not jump to the
                    // last
                    // unchecked item but always re-adds a new item
                    listManager.delete(
                        bindingAdapterPosition,
                        inCheckedList = inCheckedList,
                        force = false,
                    )
                } else {
                    false
                }
            }
        }
    }

    private var checkBoxListener: OnCheckedChangeListener? = null

    private fun updateCheckBox(item: ListItem, position: Int) {
        if (checkBoxListener == null) {
            checkBoxListener = OnCheckedChangeListener { _, isChecked ->
                Probe.log(
                    "UI: box of $bindingAdapterPosition -> $isChecked (checked list $inCheckedList)"
                )
                binding.CheckBox.setOnCheckedChangeListener(null)
                if (bindingAdapterPosition != NO_POSITION) {
                    listManager.changeChecked(bindingAdapterPosition, isChecked, inCheckedList)
                }
                binding.CheckBox.setOnCheckedChangeListener(checkBoxListener)
            }
        }
        val inProgress = item.shownInProgressSince != null
        binding.CheckBox.apply {
            setOnCheckedChangeListener(null)
            // In progress: indeterminate, a touch checks it
            checkedState =
                when {
                    item.checked -> MaterialCheckBox.STATE_CHECKED
                    inProgress -> MaterialCheckBox.STATE_INDETERMINATE
                    else -> MaterialCheckBox.STATE_UNCHECKED
                }
            showInProgressBox(inProgress)
            setOnCheckedChangeListener(checkBoxListener)
            contentDescription = "CheckBox$position"
            // Not started ⇄ in progress, checked → not started (the long press vibrates)
            setOnLongClickListener {
                Probe.log("UI: long press on the box of $bindingAdapterPosition")
                if (bindingAdapterPosition != NO_POSITION) {
                    Probe.time("cycleInProgress (${listManager.adapter.itemCount} items)") {
                        listManager.cycleInProgress(bindingAdapterPosition, inCheckedList)
                    }
                }
                true
            }
        }
        updateInProgressAction(item)
        // After its checked state: the state said by the box
        updateInProgressSince()
    }

    /** The defaults of the check box, given back once it no longer shows the half box. */
    private var defaultButton: Drawable? = null
    private var defaultButtonIcon: Drawable? = null
    private var showingInProgressBox = false

    /**
     * The half box of an item in progress in place of the box of Material, whose indeterminate
     * state shows a dash: tinted as checked (state indeterminate, see [updateColors]).
     */
    private fun showInProgressBox(show: Boolean) {
        val box = binding.CheckBox
        if (show == showingInProgressBox) return
        if (show) {
            defaultButton = box.buttonDrawable
            defaultButtonIcon = box.buttonIconDrawable
            box.buttonDrawable =
                AppCompatResources.getDrawable(
                    box.context,
                    R.drawable.ardoise_ic_check_box_in_progress,
                )
            box.buttonIconDrawable = null
        } else {
            box.buttonDrawable = defaultButton
            box.buttonIconDrawable = defaultButtonIcon
        }
        showingInProgressBox = show
    }

    private var inProgressActionId: Int? = null

    /**
     * The action of the long press for the screen readers: "Mark in progress" on an item not
     * started, "Set back to to do" on an item in progress or checked.
     */
    private fun updateInProgressAction(item: ListItem) {
        val box = binding.CheckBox
        inProgressActionId?.let { ViewCompat.removeAccessibilityAction(box, it) }
        val label =
            if (item.checked || item.startedTimestamp != null) R.string.mark_not_started
            else R.string.mark_in_progress
        inProgressActionId =
            ViewCompat.addAccessibilityAction(box, box.context.getString(label)) { _, _ ->
                if (bindingAdapterPosition != NO_POSITION) {
                    listManager.cycleInProgress(bindingAdapterPosition, inCheckedList)
                }
                true
            }
    }

    /** Whether the item is indented (child), i.e. its left drawer is open. */
    private var indented = false

    private fun updateSwipe(open: Boolean, canSwipe: Boolean) {
        indented = open
        // The indent pushes the text to the right, towards the delete button: as much margin more
        binding.EditText.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginEnd = editTextMarginEnd + if (open) binding.IndentSpace.layoutParams.width else 0
        }
        binding.SwipeLayout.apply {
            intercept = canSwipe
            // Applied right away (not posted) so that child items are indented from their first
            // frame. Before its first layout, the drawer keeps an opening for its first layout
            if (open) {
                openDrawer(DIRECTION_LEFT, false, false)
            } else {
                closeDrawer(DIRECTION_LEFT, false, false)
                // ...which a closing can't cancel: closed again once laid out, before drawing
                if (!isLaidOut) {
                    doOnNextLayout { if (!indented) closeDrawer(DIRECTION_LEFT, false, false) }
                }
            }
        }
    }

    /**
     * Turns lines pasted in the item into items. Whether it did: otherwise (no line, or only list
     * markers, "-⏎-") the text pasted is a change of the item as any other, else the item would
     * show it while the note keeps, and saves, the text the item had before (BUG-7-08).
     */
    private fun checkListPasted(
        text: CharSequence,
        start: Int,
        count: Int,
        editText: EditTextAutoClearFocus,
    ): Boolean {
        val changedText = text.substring(start, start + count)
        val containsLines = changedText.isNotBlank() && changedText.contains("\n")
        var pasted = false
        if (containsLines) {
            changedText
                .findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
                ?.let { listSyntaxRegex ->
                    val items = changedText.extractListItems(listSyntaxRegex)
                    if (items.isNotEmpty()) {
                        pasted = true
                        listManager.startBatchChange(start)
                        val position = bindingAdapterPosition
                        // What the item had before and after the place of the paste is kept, as
                        // in a text editor: the first line pasted follows the text before, the
                        // text after follows the last line pasted
                        val textBefore = text.substring(0, start).ifBlank { "" }
                        val textAfter = text.substring(start + count).ifBlank { "" }
                        val lastPastedItem = items.last()
                        // Where the cursor goes: right after the last line pasted
                        val cursorPos =
                            if (items.size == 1) textBefore.length + lastPastedItem.body.length
                            else lastPastedItem.body.length
                        lastPastedItem.body += textAfter
                        editText.changeText(position, textBefore + items.firstBodyOrEmptyString())
                        items.drop(1).forEachIndexed { index, it ->
                            listManager.add(position + 1 + index, it, pushChange = false)
                        }
                        val focusedPos = position + items.size - 1
                        listManager.finishBatchChange(focusedPos, cursorPos)
                        if (items.size == 1) {
                            editText.setSelection(cursorPos.coerceAtMost(editText.length()))
                        } else listManager.focusItem(focusedPos, cursorPos)
                    }
                }
        }
        return pasted
    }

    private fun EditText.changeText(position: Int, after: CharSequence) {
        setText(after)
        val stateAfter = EditTextState(editableText.clone(), selectionStart)
        listManager.changeText(position, stateAfter, pushChange = false)
    }

    fun getSelection() = with(binding.EditText) { Pair(selectionStart, selectionEnd) }

    /**
     * Runs [bind], the cursor of the item being written kept where it was when [keep]: binding sets
     * its text again, which puts the cursor at its start.
     */
    internal fun keepingCursor(keep: Boolean, bind: () -> Unit) {
        val editText = binding.EditText
        val kept = if (keep && editText.hasFocus()) getSelection() else null
        bind()
        kept?.let { (start, end) ->
            val length = editText.length()
            editText.setSelection(start.coerceIn(0, length), end.coerceIn(0, length))
        }
    }

    companion object {
        /** Weight of the text of an item in progress. */
        private const val IN_PROGRESS_WEIGHT = 600

        /** Ardoise: an item restored or moved is highlighted for 1 s in all. */
        private const val DROP_HIGHLIGHT_HOLD = 700L
        private const val DROP_HIGHLIGHT_FADE = 300L

        /** How far past the drag handle (towards the check box) the item can be dragged from. */
        private const val DRAG_ZONE_EXTRA_DP = 12
    }
}
