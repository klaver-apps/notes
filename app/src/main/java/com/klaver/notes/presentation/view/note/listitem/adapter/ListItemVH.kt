package com.klaver.notes.presentation.view.note.listitem.adapter

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View.GONE
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.CompoundButton.OnCheckedChangeListener
import android.widget.EditText
import android.widget.TextView.INVISIBLE
import android.widget.TextView.VISIBLE
import androidx.annotation.ColorInt
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.NO_POSITION
import cn.leaqi.drawer.SwipeDrawer.DIRECTION_LEFT
import cn.leaqi.drawer.SwipeDrawer.STATE_CLOSE
import cn.leaqi.drawer.SwipeDrawer.STATE_OPEN
import com.google.android.material.R as MaterialR
import com.klaver.notes.data.imports.txt.extractListItems
import com.klaver.notes.data.imports.txt.findListSyntaxRegex
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.databinding.RecyclerListItemBinding
import com.klaver.notes.presentation.clone
import com.klaver.notes.presentation.createListTextWatcherWithHistory
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.setTextSizeSp
import com.klaver.notes.presentation.view.misc.EditTextAutoClearFocus
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.firstBodyOrEmptyString
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.presentation.viewmodel.preference.editBodySize
import com.klaver.notes.presentation.viewmodel.preference.isAutoSortChecked
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.utils.changehistory.EditTextState
import com.klaver.notes.utils.copyToClipBoard
import com.klaver.notes.utils.textMaxLengthFilter

class ListItemVH(
    val binding: RecyclerListItemBinding,
    val listManager: ListManager,
    touchHelper: ItemTouchHelper,
    textSize: Float,
    private val inCheckedList: Boolean,
) : RecyclerView.ViewHolder(binding.root) {

    private var dragHandleInitialY: Float = 0f

    init {
        val body = textSize.editBodySize
        binding.EditText.apply {
            setTextSizeSp(body)
            filters = context.textMaxLengthFilter()
            textWatcher =
                createListTextWatcherWithHistory(
                    listManager,
                    this@ListItemVH::getAdapterPosition,
                ) { text, start, count ->
                    if (count > 1) {
                        checkListPasted(text, start, count, this)
                    } else {
                        false
                    }
                }
        }

        binding.DragHandle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragHandleInitialY = event.y
                    // Hidden on items without focus, but still draggable: shown while touched
                    showDragHandle(true)
                }
                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_CANCEL -> {
                    val dY = Math.abs(dragHandleInitialY!! - event.y)
                    if (!dragging && dY > binding.DragHandle.measuredHeight * 0.15f) {
                        dragging = true
                        touchHelper.startDrag(this)
                    }
                }
            }
            // Released without dragging, otherwise hidden again by onDragEnded
            if (
                !dragging &&
                    (event.actionMasked == MotionEvent.ACTION_UP ||
                        event.actionMasked == MotionEvent.ACTION_CANCEL)
            ) {
                showDragHandle(binding.EditText.hasFocus())
            }
            false
        }

        binding.SwipeLayout.setOnDrawerChange { view, state, progress ->
            when (state) {
                STATE_OPEN -> listManager.changeIsChild(absoluteAdapterPosition, true)
                STATE_CLOSE -> listManager.changeIsChild(absoluteAdapterPosition, false)
            }
        }
    }

    fun bind(
        @ColorInt backgroundColor: Int,
        item: ListItem,
        position: Int,
        highlights: List<ListItemHighlight>?,
        autoSort: ListItemSort,
        viewMode: NoteViewMode,
    ) {
        updateEditText(item, position, viewMode)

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
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(checkedColor, controlsColor.withAlpha(0.72f)),
            )
        binding.Delete.imageTintList = ColorStateList.valueOf(controlsColor.withAlpha(0.72f))
        binding.DragHandle.imageTintList = ColorStateList.valueOf(controlsColor.withAlpha(0.72f))
    }

    /** Reveals the fine editing controls (drag handle, delete) only on the focused item. */
    private fun onFocusChanged(hasFocus: Boolean) {
        binding.Delete.visibility = if (hasFocus) VISIBLE else INVISIBLE
        showDragHandle(hasFocus || dragging)
    }

    /** Whether the item is being dragged by its handle. */
    private var dragging = false

    private fun showDragHandle(show: Boolean) {
        binding.DragHandle.animate().alpha(if (show) 1f else 0f).setDuration(150).start()
    }

    /** Called once the item is dropped: its handle is hidden again unless it has the focus. */
    fun onDragEnded() {
        dragging = false
        showDragHandle(binding.EditText.hasFocus())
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
                listManager.delete(absoluteAdapterPosition, inCheckedList = inCheckedList)
            }
            contentDescription = "Delete$position"
        }
    }

    private fun updateEditText(item: ListItem, position: Int, viewMode: NoteViewMode) {
        binding.EditText.apply {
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
                        if (absoluteAdapterPosition != NO_POSITION) {
                            listManager.changeChecked(
                                absoluteAdapterPosition,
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
            setOnNextAction { listManager.add(bindingAdapterPosition + 1) }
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
                        absoluteAdapterPosition,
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
                binding.CheckBox.setOnCheckedChangeListener(null)
                if (absoluteAdapterPosition != NO_POSITION) {
                    listManager.changeChecked(absoluteAdapterPosition, isChecked, inCheckedList)
                }
                binding.CheckBox.setOnCheckedChangeListener(checkBoxListener)
            }
        }
        binding.CheckBox.apply {
            setOnCheckedChangeListener(null)
            isChecked = item.checked
            setOnCheckedChangeListener(checkBoxListener)
            contentDescription = "CheckBox$position"
        }
    }

    /** Whether the item is indented (child), i.e. its left drawer is open. */
    private var indented = false

    private fun updateSwipe(open: Boolean, canSwipe: Boolean) {
        indented = open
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

    private fun checkListPasted(
        text: CharSequence,
        start: Int,
        count: Int,
        editText: EditTextAutoClearFocus,
    ): Boolean {
        val changedText = text.substring(start, start + count)
        val containsLines = changedText.isNotBlank() && changedText.contains("\n")
        if (containsLines) {
            changedText
                .findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
                ?.let { listSyntaxRegex ->
                    val items = changedText.extractListItems(listSyntaxRegex)
                    if (items.isNotEmpty()) {
                        listManager.startBatchChange(start)
                        val position = absoluteAdapterPosition
                        val itemHadTextBefore = text.trim().length > count
                        val firstPastedItemBody = items.firstBodyOrEmptyString()
                        val updatedText =
                            if (itemHadTextBefore) {
                                text.substring(0, start) + firstPastedItemBody
                            } else firstPastedItemBody
                        editText.changeText(position, updatedText)
                        items.drop(1).forEachIndexed { index, it ->
                            listManager.add(position + 1 + index, it, pushChange = false)
                        }
                        listManager.finishBatchChange(position + items.size - 1)
                    }
                }
        }
        return containsLines
    }

    private fun EditText.changeText(position: Int, after: CharSequence) {
        setText(after)
        val stateAfter = EditTextState(editableText.clone(), selectionStart)
        listManager.changeText(position, stateAfter, pushChange = false)
    }

    fun getSelection() = with(binding.EditText) { Pair(selectionStart, selectionEnd) }
}
