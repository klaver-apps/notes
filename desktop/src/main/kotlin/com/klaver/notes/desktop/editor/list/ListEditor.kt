package com.klaver.notes.desktop.editor.list

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseIntegers
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTooltip
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.editor.RichTextTransformation
import com.klaver.notes.desktop.editor.SearchHighlights
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_item
import com.klaver.notes.desktop.resources.add_subtask
import com.klaver.notes.desktop.resources.checked_items_count
import com.klaver.notes.desktop.resources.checked_items_progress
import com.klaver.notes.desktop.resources.checked_subtasks_count
import com.klaver.notes.desktop.resources.collapsed
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_ellipsis
import com.klaver.notes.desktop.resources.desktop_list_item_in_progress_tooltip
import com.klaver.notes.desktop.resources.drag_handle
import com.klaver.notes.desktop.resources.expanded
import com.klaver.notes.desktop.resources.item
import com.klaver.notes.desktop.resources.list_item_in_progress
import com.klaver.notes.desktop.resources.list_item_in_progress_since
import com.klaver.notes.desktop.resources.list_item_in_progress_since_yesterday
import com.klaver.notes.desktop.resources.list_progress
import com.klaver.notes.desktop.resources.mark_in_progress
import com.klaver.notes.desktop.resources.mark_not_started
import com.klaver.notes.desktop.resources.subtasks_count
import com.klaver.notes.desktop.resources.uncheck_all
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val LIST_ITEM_TAG = "list-item-"
const val LIST_CHECKBOX_TAG = "list-checkbox-"
/** The box of an item, around its check box: a right click there puts it in progress. */
const val LIST_BOX_TAG = "list-box-"
const val LIST_IN_PROGRESS_SINCE_TAG = "list-in-progress-since-"
const val LIST_ROW_TAG = "list-row-"
const val LIST_HANDLE_TAG = "list-handle-"
const val LIST_FOLD_TAG = "list-fold-"
const val LIST_DELETE_TAG = "list-delete-"
const val LIST_ADD_ITEM_TAG = "list-add-item"
const val LIST_ADD_SUBTASK_TAG = "list-add-subtask-"
const val LIST_CHECKED_SUBTASKS_TAG = "list-checked-subtasks-"
const val LIST_CHECKED_HEADER_TAG = "list-checked-header"
const val LIST_UNCHECK_ALL_TAG = "list-uncheck-all"
const val LIST_DELETE_CHECKED_TAG = "list-delete-checked"
const val LIST_BADGE_TAG = "list-badge-"
const val LIST_TAG = "list"

/**
 * The colours of a list on the colour of its note, as Android works them out: the accent on a note
 * without colour, the ink of the note otherwise.
 *
 * @property accent checked boxes, "Add item", "Subtask" and the progress
 * @property controls unchecked boxes, the icons, the headers (the ink, softened)
 * @property lifted the item being dragged (`state-dragged` over the colour of the note)
 */
@Immutable
data class ListColors(
    val ink: Color,
    val accent: Color,
    val onAccent: Color,
    val controls: Color,
    val placeholder: Color,
    val danger: Color,
    val lifted: Color,
    val badge: Color,
    val track: Color,
    val highlight: Color,
    val currentHighlight: Color,
    val currentHighlightInk: Color,
)

/** The search in a list: the occurrences and the one shown. */
@Immutable data class ListSearch(val matches: List<ItemMatch>, val current: Int)

/**
 * The items of a list in the editor, as the list of the editor of Android (`EditListActivity`,
 * `ListItemVH`): each item with its drag handle, the chevron folding its subtasks, its check box,
 * its text and its delete button; "Subtask" under the last subtask of a task; the checked subtasks
 * closing a task folded under a toggle; "Add item"; the checked section, collapsed, with "Uncheck
 * all" and "Delete…". An item is dragged from its handle with the mouse (moved sideways: indented
 * or unindented), or moved with Alt+↑ and Alt+↓.
 *
 * @param viewport the part of the list in view (its own coordinates), for the scroll while dragging
 * @param scrollBy scrolls the note while dragging, returns how much it did
 * @param scrollLeft how far the note can still scroll up and down
 */
@Composable
internal fun ListEditor(
    state: ListEditorState,
    colors: ListColors,
    search: ListSearch?,
    onDeleteChecked: () -> Unit,
    viewport: () -> ClosedFloatingPointRange<Float>?,
    scrollBy: suspend (Float) -> Float,
    modifier: Modifier = Modifier,
    scrollLeft: () -> Pair<Float, Float> = { Pair(0f, 0f) },
) {
    val drag = remember(state) { ListDrag() }
    val density = LocalDensity.current
    val current = search?.matches?.getOrNull(search.current)
    LaunchedEffect(current) { current?.let { state.reveal(it.id) } }
    Column(modifier = modifier.fillMaxWidth().testTag(LIST_TAG)) {
        MainList(state, colors, drag, search, viewport, scrollBy, scrollLeft)
        AddItemButton(
            colors = colors,
            enabled = drag.id == null,
            onClick = state::addTask,
        )
        if (state.hasCheckedSection && state.checkedRows.isNotEmpty()) {
            CheckedSection(state, colors, search, onDeleteChecked)
        }
    }
    with(density) { drag.indentPx = ListDimens.indent.toPx() }
}

/** The unchecked items (all of them without auto-sort), which can be dragged. */
@Composable
private fun MainList(
    state: ListEditorState,
    colors: ListColors,
    drag: ListDrag,
    search: ListSearch?,
    viewport: () -> ClosedFloatingPointRange<Float>?,
    scrollBy: suspend (Float) -> Float,
    scrollLeft: () -> Pair<Float, Float>,
) {
    val density = LocalDensity.current
    val zoneEnd = with(density) { ListDimens.dragZoneEnd.toPx() }
    val indent = with(density) { ListDimens.indent.toPx() }
    val edge = with(density) { ListDimens.scrollEdge.toPx() }
    val currentState by rememberUpdatedState(state)
    val currentViewport by rememberUpdatedState(viewport)
    val currentScrollLeft by rememberUpdatedState(scrollLeft)

    /** How fast the note scrolls: the dragged item near the top (< 0) or the bottom of the view. */
    fun scrollSpeed(): Float {
        if (drag.id == null) return 0f
        val range = currentViewport() ?: return 0f
        val y = drag.pointerY
        return when {
            y < range.start + edge -> -(range.start + edge - y) * SCROLL_SPEED
            y > range.endInclusive - edge -> (y - (range.endInclusive - edge)) * SCROLL_SPEED
            else -> 0f
        }
    }
    // Scrolls the note while an item is dragged near the top or the bottom of the view (frames
    // are only asked for then)
    LaunchedEffect(drag.nearEdge) {
        while (drag.nearEdge) {
            withFrameNanos {}
            val speed = scrollSpeed()
            val scrolled = if (speed != 0f) scrollBy(speed) else 0f
            if (scrolled != 0f) {
                drag.pointerY += scrolled
                currentViewport()?.let { drag.pointerViewport = it.start }
                drag.update(currentState)
            }
            drag.nearEdge = scrolled != 0f && scrollSpeed() != 0f
        }
    }
    // Scrolls the note as the subtasks fold or unfold, once the list is laid out without or with
    // them: the dragged item stays where it is on screen
    LaunchedEffect(drag.scrollRequest) {
        val target = drag.takeScrollTarget() ?: return@LaunchedEffect
        withFrameNanos {}
        val start = currentViewport()?.start ?: return@LaunchedEffect
        scrollBy(target - start)
        currentViewport()?.let { drag.onListMoved(it.start) }
        drag.update(currentState)
    }
    Column(
        modifier =
            Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space1).pointerInput(state) {
                awaitEachGesture {
                    val down =
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val row =
                        drag.rowAt(currentState, down.position, zoneEnd, indent)
                            ?: return@awaitEachGesture
                    var dragging = false
                    currentViewport()?.let { drag.pointerViewport = it.start }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (dragging) {
                                change.consume()
                                drag.drop(currentState)
                            }
                            break
                        }
                        if (
                            !dragging &&
                                abs(change.position.y - down.position.y) >
                                    viewConfiguration.touchSlop / 2
                        ) {
                            dragging = true
                            drag.start(currentState, row, down.position, currentScrollLeft())
                        }
                        if (dragging) {
                            change.consume()
                            // The list may have moved under the pointer since its last event (made
                            // shorter as the subtasks fold): the item keeps its place in it
                            currentViewport()?.let { drag.onListMoved(it.start) }
                            drag.pointerX = change.position.x
                            drag.pointerY = change.position.y
                            drag.update(currentState)
                            drag.nearEdge = scrollSpeed() != 0f
                        }
                    }
                    if (dragging && drag.id != null) drag.drop(currentState)
                }
            }
    ) {
        // The room the note can't scroll away while the subtasks are folded (ListDrag.roomAbove)
        if (drag.roomAbove > 0f) {
            Spacer(Modifier.height(with(density) { drag.roomAbove.toDp() }))
        }
        state.rows.forEach { row ->
            key(row.id) {
                if (!drag.hides(row)) {
                    ItemRow(
                        state = state,
                        row = row,
                        colors = colors,
                        drag = drag,
                        highlights = search?.highlightsOf(row.id, colors),
                        isCurrentMatch = search?.matches?.getOrNull(search.current)?.id == row.id,
                    )
                }
            }
        }
        if (drag.roomBelow > 0f) {
            Spacer(Modifier.height(with(density) { drag.roomBelow.toDp() }))
        }
    }
}

/** The checked section: its header, its actions once expanded, its items. */
@Composable
private fun CheckedSection(
    state: ListEditorState,
    colors: ListColors,
    search: ListSearch?,
    onDeleteChecked: () -> Unit,
) {
    val count = state.checkedRows.size
    val expanded = state.checkedSectionExpanded
    val text = pluralStringResource(Res.plurals.checked_items_count, count, count)
    val stateText = stringResource(if (expanded) Res.string.expanded else Res.string.collapsed)
    val rotation by
        animateFloatAsState(
            if (expanded) 90f else 0f,
            tween(ArdoiseIntegers.durationControl),
        )
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = ListDimens.checkedHeaderMargin,
                    end = ListDimens.checkedHeaderMargin,
                    top = ArdoiseDimens.space2,
                )
                .heightIn(min = ArdoiseDimens.touchMin)
                .clip(RoundedCornerShape(ArdoiseDimens.radiusSm))
                .clickable(role = Role.Button, onClick = state::toggleCheckedSection)
                .semantics { stateDescription = stateText }
                .padding(start = ArdoiseDimens.space2)
                .testTag(LIST_CHECKED_HEADER_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            NotesIcons.ChevronRight,
            contentDescription = null,
            tint = colors.controls,
            modifier = Modifier.size(ArdoiseDimens.icon).rotate(rotation),
        )
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.subtext,
            color = colors.controls,
            modifier = Modifier.padding(start = ArdoiseDimens.space2),
        )
    }
    if (!expanded) return
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(start = ArdoiseDimens.space10, end = ListDimens.checkedHeaderMargin)
    ) {
        TextAction(
            stringResource(Res.string.uncheck_all),
            colors.accent,
            Modifier.testTag(LIST_UNCHECK_ALL_TAG),
        ) {
            state.checkAll(false)
        }
        TextAction(
            stringResource(Res.string.delete_ellipsis),
            colors.danger,
            Modifier.testTag(LIST_DELETE_CHECKED_TAG),
            onDeleteChecked,
        )
    }
    Column(modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space1)) {
        state.checkedRows.forEach { row ->
            key("checked", row.id) {
                if (!row.foldedAway) {
                    ItemRow(
                        state = state,
                        row = row,
                        colors = colors,
                        drag = null,
                        highlights = search?.highlightsOf(row.id, colors),
                        isCurrentMatch = search?.matches?.getOrNull(search.current)?.id == row.id,
                    )
                }
            }
        }
    }
}

/** A button of text of the checked section ("Uncheck all", "Delete…"). */
@Composable
private fun TextAction(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier =
            modifier
                .heightIn(min = ArdoiseDimens.controlMd)
                .clip(RoundedCornerShape(ArdoiseDimens.radiusSm))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = ArdoiseDimens.space3),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = ArdoiseTheme.textStyles.label, color = color)
    }
}

/**
 * An item: the header of the checked subtasks above it (on the first of them), its row, "Subtask"
 * under it (the last subtask of a task).
 */
@Composable
private fun ItemRow(
    state: ListEditorState,
    row: ListRow,
    colors: ListColors,
    drag: ListDrag?,
    highlights: SearchHighlights?,
    isCurrentMatch: Boolean,
) {
    val dragging = drag?.id != null
    val isDragged = drag?.id == row.id
    val shift = remember { Animatable(0f) }
    val target = drag?.shifts?.get(row.id) ?: 0f
    LaunchedEffect(target, dragging) {
        if (dragging) shift.animateTo(target, tween(ArdoiseIntegers.durationState))
        else shift.snapTo(0f)
    }
    val indentShift by
        animateFloatAsState(
            if (isDragged) drag?.offsetX ?: 0f else 0f,
            tween(ArdoiseIntegers.durationState),
        )
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(isCurrentMatch, row.rowShown) {
        if (isCurrentMatch && row.rowShown) {
            withFrameNanos {}
            bringIntoView.bringIntoView()
        }
    }
    // Moved away (a subtask unindented out of its task): brought into view at its new place
    val movedAway = state.movedAway
    LaunchedEffect(movedAway) {
        if (movedAway?.id == row.id && drag?.id == null) {
            withFrameNanos {}
            bringIntoView.bringIntoView()
        }
    }
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .zIndex(if (isDragged) 1f else 0f)
                .onSizeChanged { drag?.heights?.set(row.id, it.height) }
                .graphicsLayer {
                    translationY =
                        if (isDragged) drag!!.top - drag.layoutTop(state, row.id) else shift.value
                }
                .bringIntoViewRequester(bringIntoView)
    ) {
        row.checkedSubtasks?.let { header ->
            CheckedSubtasksHeader(state, row, header, colors, dragging)
        }
        if (row.rowShown) {
            Box(
                modifier =
                    Modifier.onPlaced { drag?.rowTops?.set(row.id, it.positionInParent().y) }
                        .onSizeChanged { drag?.rowHeights?.set(row.id, it.height) }
            ) {
                ItemLine(
                    state = state,
                    row = row,
                    colors = colors,
                    isDragged = isDragged,
                    dragging = dragging,
                    subtasksFolded = drag?.subtasksFolded == true,
                    indentShift = indentShift,
                    highlights = highlights,
                )
            }
        }
        if (row.addSubtaskAfter) {
            AddSubtaskButton(
                colors = colors,
                enabled = !dragging,
                modifier = Modifier.testTag(LIST_ADD_SUBTASK_TAG + row.id),
            ) {
                state.addSubtaskAfter(row)
            }
        }
    }
}

/** The row of an item: handle, fold, check box, text, badge, delete. */
@Composable
private fun ItemLine(
    state: ListEditorState,
    row: ListRow,
    colors: ListColors,
    isDragged: Boolean,
    dragging: Boolean,
    subtasksFolded: Boolean,
    indentShift: Float,
    highlights: SearchHighlights?,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val focused = state.focusedId == row.id
    val field = state.field(row)
    val focusRequester = remember { FocusRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val request = state.focusRequest
    LaunchedEffect(request) {
        if (request?.id == row.id && !row.inChecked) {
            try {
                focusRequester.requestFocus()
            } catch (_: IllegalStateException) {
                // Not laid out
            }
        }
    }
    val shape = RoundedCornerShape(ArdoiseDimens.radiusMd)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = indentShift }
                .then(
                    if (isDragged) {
                        Modifier.graphicsLayer {
                                shadowElevation = 8.dp.toPx()
                                this.shape = shape
                                clip = true
                            }
                            .background(colors.lifted, shape)
                    } else Modifier
                )
                .hoverable(hover)
                .heightIn(min = ArdoiseDimens.touchMin)
                // Nothing drawn in the indent of a subtask, as on Android (sous-étape 27: a light
                // line left of the handle was)
                .padding(start = if (row.isChild) ListDimens.indent else 0.dp)
                .testTag(LIST_ROW_TAG + row.id),
        verticalAlignment = Alignment.Top,
    ) {
        // Drag handle: shown on the item hovered or written, draggable from any item
        Box(
            modifier =
                Modifier.padding(start = ListDimens.listStart)
                    .width(ListDimens.handleWidth)
                    .height(ArdoiseDimens.touchMin)
                    .pointerHoverIcon(if (row.draggable) PointerIcon.Hand else PointerIcon.Default)
                    .testTag(LIST_HANDLE_TAG + row.id),
            contentAlignment = Alignment.CenterStart,
        ) {
            val shown = row.draggable && !row.inChecked && (hovered || focused || isDragged)
            val alpha by
                animateFloatAsState(if (shown && (!dragging || isDragged)) 1f else 0f, tween(150))
            if (row.draggable && !row.inChecked) {
                Icon(
                    ArdoiseIcons.DragIndicator,
                    contentDescription = stringResource(Res.string.drag_handle),
                    tint = colors.controls,
                    modifier = Modifier.padding(start = ArdoiseDimens.space1).alpha(alpha),
                )
            }
        }
        // Folds or unfolds the subtasks of a task; its room kept on every item
        Box(
            modifier = Modifier.width(ListDimens.foldWidth).height(ArdoiseDimens.touchMin),
            contentAlignment = Alignment.Center,
        ) {
            if (row.subtaskCount > 0) {
                val rotation by
                    animateFloatAsState(
                        if (row.collapsed) 0f else 90f,
                        tween(ArdoiseIntegers.durationControl),
                    )
                val description =
                    pluralStringResource(
                        Res.plurals.subtasks_count,
                        row.subtaskCount,
                        row.subtaskCount,
                    ) +
                        ", " +
                        stringResource(
                            if (row.collapsed) Res.string.collapsed else Res.string.expanded
                        )
                Box(
                    modifier =
                        Modifier.size(ListDimens.foldWidth)
                            .clip(RoundedCornerShape(ArdoiseDimens.radiusSm))
                            .clickable(role = Role.Button) { state.toggleFold(row) }
                            .focusProperties { canFocus = false }
                            .semantics { contentDescription = description }
                            .testTag(LIST_FOLD_TAG + row.id),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        NotesIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.controls,
                        modifier = Modifier.size(ArdoiseDimens.icon).rotate(rotation),
                    )
                }
            }
        }
        ItemBox(state, row, colors)
        val inProgress = row.inProgressSince != null
        val style =
            ArdoiseTheme.textStyles.body.copy(
                color = colors.ink,
                textDecoration = if (row.checked) TextDecoration.LineThrough else null,
                fontWeight = if (inProgress) IN_PROGRESS_WEIGHT else null,
            )
        Column(
            modifier =
                Modifier.weight(1f)
                    .padding(top = ListDimens.textPaddingTop, bottom = ArdoiseDimens.space2)
        ) {
            BasicTextField(
                value = field,
                onValueChange = { state.onTextChange(row.id, it) },
                textStyle = style,
                readOnly = row.checked,
                enabled = !row.inChecked && !row.checked,
                cursorBrush = SolidColor(if (dragging) Color.Transparent else colors.ink),
                visualTransformation =
                    highlights?.let { RichTextTransformation(emptyList(), colors.ink, it) }
                        ?: VisualTransformation.None,
                onTextLayout = { layout = it },
                modifier =
                    Modifier.fillMaxWidth()
                        .alpha(if (row.checked) CHECKED_ALPHA else 1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { state.onFocusChanged(row.id, it.isFocused) }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            onItemKey(
                                state,
                                row,
                                event.key,
                                event.isCtrlPressed,
                                event.isShiftPressed,
                                event.isAltPressed,
                                layout,
                            )
                        }
                        .testTag(LIST_ITEM_TAG + row.id),
                decorationBox = { inner ->
                    Box {
                        if (field.text.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.item),
                                style = style.copy(color = colors.placeholder),
                            )
                        }
                        inner()
                    }
                },
            )
            // "In progress since 9:40" (not when the time is unknown). Always on a task; on a
            // subtask only while it is hovered or written (decision of 2026-12-11), its row
            // shorter otherwise. Not shown on the rows a drag passes over: their height would
            // change under it (the row dragged keeps it)
            val showSince = !row.isChild || focused || (hovered && (!dragging || isDragged))
            val since =
                row.inProgressSince
                    ?.takeIf { showSince }
                    ?.let { inProgressSince(it, state.now()) }
                    ?.let { since ->
                        when (since) {
                            is InProgressSince.At ->
                                stringResource(Res.string.list_item_in_progress_since, since.text)
                            InProgressSince.Yesterday ->
                                stringResource(Res.string.list_item_in_progress_since_yesterday)
                        }
                    }
            if (since != null) {
                Text(
                    text = since,
                    style = ArdoiseTheme.textStyles.subtext,
                    color = colors.accent,
                    // Said by the state of the box: only found by the tests
                    modifier =
                        Modifier.clearAndSetSemantics {
                            testTag = LIST_IN_PROGRESS_SINCE_TAG + row.id
                        },
                )
            }
        }
        // Badge: the subtasks folded under a task. Folded by the user, those still to do or in
        // progress (none: no badge); while a task is dragged, all of them, which move with it
        val badgeCount = if (subtasksFolded) row.subtaskCount else row.openSubtaskCount
        val badge =
            badgeCount > 0 && (subtasksFolded || (row.collapsed && !row.checked && !focused))
        if (badge) {
            Box(
                modifier =
                    Modifier.padding(top = ListDimens.badgeTop, end = ArdoiseDimens.space2)
                        .clip(RoundedCornerShape(ArdoiseDimens.radiusFull))
                        .background(colors.badge)
                        .padding(horizontal = ArdoiseDimens.space3, vertical = ArdoiseDimens.space1)
                        .testTag(LIST_BADGE_TAG + row.id)
            ) {
                Text(
                    text = pluralStringResource(Res.plurals.subtasks_count, badgeCount, badgeCount),
                    style = ArdoiseTheme.textStyles.caption,
                    color = colors.ink,
                )
            }
        }
        // Delete: on the item written or hovered, and on the checked ones
        val showDelete = !badge && !dragging && (row.checked || focused || hovered)
        Box(modifier = Modifier.size(ArdoiseDimens.touchMin).alpha(if (showDelete) 1f else 0f)) {
            if (showDelete) {
                ArdoiseIconButton(
                    ArdoiseIcons.Close,
                    stringResource(Res.string.delete),
                    { state.delete(row) },
                    tint = colors.controls,
                    modifier =
                        Modifier.focusProperties { canFocus = false }
                            .testTag(LIST_DELETE_TAG + row.id),
                )
            }
        }
    }
}

/**
 * The keys of the text of an item: Enter (an item after it), Ctrl+Enter (checks it), Backspace in
 * an empty item (deletes it), Tab and Shift+Tab (indents, unindents), Alt+↑ and Alt+↓ (moves it), ↑
 * on its first line and ↓ on its last one (the item above or below).
 */
private fun onItemKey(
    state: ListEditorState,
    row: ListRow,
    key: Key,
    ctrl: Boolean,
    shift: Boolean,
    alt: Boolean,
    layout: TextLayoutResult?,
): Boolean =
    when {
        (key == Key.Enter || key == Key.NumPadEnter) && ctrl -> {
            state.checkFocused()
            true
        }
        (key == Key.Enter || key == Key.NumPadEnter) && !shift && !alt -> {
            state.onEnter(row.id)
            true
        }
        key == Key.Backspace && !ctrl && state.field(row).text.isEmpty() ->
            state.onBackspaceInEmpty(row.id)
        key == Key.Tab && !ctrl && !alt -> {
            state.indent(row.id, isChild = !shift)
            true
        }
        alt && !ctrl && (key == Key.DirectionUp || key == Key.DirectionDown) -> {
            state.moveWithKeyboard(row.id, down = key == Key.DirectionDown)
            true
        }
        !alt && !ctrl && !shift && key == Key.DirectionUp -> {
            val cursor = state.field(row).selection.start
            val onFirstLine = layout == null || layout.getLineForOffset(cursor) == 0
            onFirstLine && state.focusNext(row.id, up = true)
        }
        !alt && !ctrl && !shift && key == Key.DirectionDown -> {
            val cursor = state.field(row).selection.start
            val onLastLine =
                layout == null || layout.getLineForOffset(cursor) == layout.lineCount - 1
            onLastLine && state.focusNext(row.id, up = false)
        }
        else -> false
    }

/** "Subtask" under the last subtask of a task. */
@Composable
private fun AddSubtaskButton(
    colors: ListColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    AddButton(
        text = stringResource(Res.string.add_subtask),
        colors = colors,
        enabled = enabled,
        start = ListDimens.indent + ListDimens.addStart,
        minHeight = ListDimens.subtaskButtonHeight,
        modifier = modifier,
        onClick = onClick,
    )
}

/** "Add item": a task at the bottom of the unchecked items. */
@Composable
private fun AddItemButton(colors: ListColors, enabled: Boolean, onClick: () -> Unit) {
    AddButton(
        text = stringResource(Res.string.add_item),
        colors = colors,
        enabled = enabled,
        start = ListDimens.addStart,
        minHeight = ArdoiseDimens.touchMin,
        modifier = Modifier.testTag(LIST_ADD_ITEM_TAG),
        onClick = onClick,
    )
}

@Composable
private fun AddButton(
    text: String,
    colors: ListColors,
    enabled: Boolean,
    start: androidx.compose.ui.unit.Dp,
    minHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    // Fades out while an item is dragged: not a place to drop it, its room kept
    val alpha by
        animateFloatAsState(if (enabled) 1f else 0f, tween(ArdoiseIntegers.durationControl))
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .alpha(alpha)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(start = start),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            ArdoiseIcons.Add,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.width(ListDimens.checkboxWidth).size(ArdoiseDimens.icon),
        )
        Text(text = text, style = ArdoiseTheme.textStyles.body, color = colors.accent)
    }
}

/**
 * Above the checked subtasks closing a task: "Subtask" (before them), then the toggle folding them,
 * folded by default.
 */
@Composable
private fun CheckedSubtasksHeader(
    state: ListEditorState,
    row: ListRow,
    header: CheckedSubtasksHeader,
    colors: ListColors,
    dragging: Boolean,
) {
    Column {
        AddSubtaskButton(colors = colors, enabled = !dragging) { state.addSubtaskBefore(row) }
        val text =
            pluralStringResource(Res.plurals.checked_subtasks_count, header.count, header.count)
        val stateText =
            stringResource(if (header.expanded) Res.string.expanded else Res.string.collapsed)
        val rotation by
            animateFloatAsState(
                if (header.expanded) 90f else 0f,
                tween(ArdoiseIntegers.durationControl),
            )
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = ListDimens.subtaskButtonHeight)
                    .clickable(enabled = !dragging, role = Role.Button) {
                        state.toggleCheckedSubtasks(row)
                    }
                    .semantics { stateDescription = stateText }
                    .padding(start = ListDimens.indent + ListDimens.addStart)
                    .testTag(LIST_CHECKED_SUBTASKS_TAG + row.id),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                NotesIcons.ChevronRight,
                contentDescription = null,
                tint = colors.controls,
                modifier =
                    Modifier.width(ListDimens.checkboxWidth)
                        .size(ArdoiseDimens.icon)
                        .rotate(rotation),
            )
            Text(text = text, style = ArdoiseTheme.textStyles.subtext, color = colors.controls)
        }
    }
}

/**
 * The progress of a list under its title, as Android: a bar and "3 of 8" (the items checked, the
 * items of the list, subtasks included).
 */
@Composable
internal fun ListProgress(
    progress: Pair<Int, Int>,
    colors: ListColors,
    modifier: Modifier = Modifier,
) {
    val (checked, total) = progress
    if (total == 0) return
    val description = stringResource(Res.string.checked_items_progress, checked, total)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space6,
                    end = ArdoiseDimens.space6,
                    top = ListDimens.progressTop,
                )
                .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProgressBar(checked, total, colors, Modifier.weight(1f))
        Text(
            text = stringResource(Res.string.list_progress, checked, total),
            style = ArdoiseTheme.textStyles.caption,
            color = colors.controls,
            modifier = Modifier.padding(start = ListDimens.progressGap),
        )
    }
}

/**
 * The progress of a list in the top bar, once the one under the title scrolled away: its [title]
 * (when it has one, cut short to leave the bar half the room at least), the bar, "3/8".
 */
@Composable
internal fun CompactProgress(
    progress: Pair<Int, Int>,
    colors: ListColors,
    modifier: Modifier = Modifier,
    title: String = "",
) {
    val (checked, total) = progress
    BoxWithConstraints(modifier = modifier) {
        val titleMaxWidth = maxWidth / 2
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (title.isNotEmpty()) {
                Text(
                    text = title,
                    style = ArdoiseTheme.textStyles.label,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier.widthIn(max = titleMaxWidth).padding(end = ArdoiseDimens.space3),
                )
            }
            // The rest of the room
            CompactBar(checked, total, colors, Modifier.weight(1f))
        }
    }
}

/** The bar and "3/8", read as the progress under the title (as CompactProgressText of Android). */
@Composable
private fun CompactBar(checked: Int, total: Int, colors: ListColors, modifier: Modifier) {
    val description = stringResource(Res.string.checked_items_progress, checked, total)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProgressBar(checked, total, colors, Modifier.weight(1f))
        Text(
            text = "$checked/$total",
            style = ArdoiseTheme.textStyles.caption,
            color = colors.controls,
            modifier = Modifier.padding(start = ArdoiseDimens.space2),
        )
    }
}

@Composable
private fun ProgressBar(checked: Int, total: Int, colors: ListColors, modifier: Modifier) {
    val fraction = if (total == 0) 0f else checked.toFloat() / total
    val shape = RoundedCornerShape(ListDimens.progressRadius)
    Box(
        modifier =
            modifier.height(ListDimens.progressThickness).clip(shape).background(colors.track)
    ) {
        if (fraction > 0f) {
            Box(
                modifier =
                    Modifier.fillMaxWidth(fraction)
                        .height(ListDimens.progressThickness)
                        .clip(shape)
                        .background(colors.accent)
            )
        }
    }
}

/** The occurrences of the search in the item [id], the one shown among them. */
private fun ListSearch.highlightsOf(id: Int, colors: ListColors): SearchHighlights? {
    val indices = matches.indices.filter { matches[it].id == id }
    if (indices.isEmpty()) return null
    return SearchHighlights(
        ranges = indices.map { matches[it].range },
        current = indices.indexOf(current),
        background = colors.highlight,
        currentBackground = colors.currentHighlight,
        currentInk = colors.currentHighlightInk,
    )
}

/**
 * An item being dragged, as `ListItemDragCallback` of Android: the list doesn't change while
 * dragging, the other items slide aside ([shifts]) to show where the dragged one would land, and
 * the move is made once, on drop. Moved sideways, the item is indented (a subtask) or unindented (a
 * task); a task with subtasks stays a task; all the subtasks fold while a task (with subtasks or
 * not) is dragged, the note scrolling so that it stays where it is ([scrollRequest]); a task is
 * indented only where it was picked up: once moved up or down, it stays a task (sous-étape 17f); a
 * subtask stays among the subtasks of its task, unless moved left first.
 */
@Stable
internal class ListDrag {
    /** The item dragged, `null` when none is. */
    var id: Int? by mutableStateOf(null)
        private set

    /** Its position when picked up. */
    private var from = -1
    private var startIndented = false
    private var canIndent = false

    /** Whether it lands as a subtask, set by the sideways offset; `null` until moved sideways. */
    private var indented: Boolean? = null

    /** Positions of the subtasks of the task of a dragged subtask (but the checked ones). */
    private var siblings: IntRange? = null
    private var leftTask = false
    private var movedInTask = false

    /**
     * Whether the dragged task was moved up or down: it stays a task, a sideways drift of the
     * pointer no longer indents it (as `ListItemDragCallback.movedTask` of Android).
     */
    private var movedTask = false

    /** Whether the subtasks are folded (a task dragged, with subtasks or not). */
    var subtasksFolded by mutableStateOf(false)
        private set

    /**
     * Room added above the items while the subtasks are folded, where the note can't scroll back by
     * all the height they free above the dragged item (near its top): the items close up around it,
     * it stays under the pointer. As `ListItemDragCallback.roomAbove` of Android.
     */
    var roomAbove by mutableFloatStateOf(0f)
        private set

    /**
     * Room added below the items while the subtasks are folded, where the note would otherwise get
     * too short to stay scrolled where it is (near its bottom).
     */
    var roomBelow by mutableFloatStateOf(0f)
        private set

    /**
     * A scroll of the note asked for when the subtasks fold or unfold, as `ListItemDragCallback` of
     * Android: by the height they free or take above the dragged item, which stays where it is on
     * screen. Each request has a new serial, the screen scrolls to [takeScrollTarget].
     */
    var scrollRequest by mutableIntStateOf(0)
        private set

    private var scrollTarget: Float? = null

    /**
     * Where the top of the view is to be in the list for the last [scrollRequest], once: the note
     * may also have scrolled by itself meanwhile, made shorter.
     */
    fun takeScrollTarget(): Float? = scrollTarget.also { scrollTarget = null }

    private fun requestScroll(dy: Float) {
        if (dy == 0f) return
        scrollTarget = pointerViewport + dy
        scrollRequest++
    }

    /**
     * Where the top of the view was in the list when [pointerY] was last given: the list moved
     * since (scrolled) by the difference.
     */
    var pointerViewport = 0f

    /**
     * The view now starts at [viewportStart] in the list (the note scrolled, or got shorter): the
     * pointer, where it was on screen, is that much further in the list, and the dragged item stays
     * at its place in the list.
     */
    fun onListMoved(viewportStart: Float) {
        val moved = viewportStart - pointerViewport
        pointerViewport = viewportStart
        if (id == null || moved == 0f) return
        pointerY += moved
        grab += moved
    }

    /** The sideways offset shown (the indent it would get). */
    var offsetX by mutableFloatStateOf(0f)
        private set

    /** Where the dragged item is shown: its top, in the list. */
    var top by mutableFloatStateOf(0f)
        private set

    /** Whether the dragged item is near the top or the bottom of the view: the note scrolls. */
    var nearEdge by mutableStateOf(false)

    /** The pointer, in the list. */
    var pointerX = 0f
    var pointerY = 0f
    private var startX = 0f
    private var startY = 0f
    private var grab = 0f
    var indentPx = 0f

    /** The offset of each item slid aside to make room for the dragged one. */
    val shifts = mutableStateMapOf<Int, Float>()

    /** The heights of the items (header and "Subtask" included), the place of their row. */
    val heights = mutableStateMapOf<Int, Int>()
    val rowTops = mutableStateMapOf<Int, Float>()
    val rowHeights = mutableStateMapOf<Int, Int>()

    private val confined
        get() = siblings != null && !leftTask

    /** Whether [row] is not shown: folded away, or a subtask folded while a task is dragged. */
    fun hides(row: ListRow): Boolean = row.foldedAway || (subtasksFolded && row.isChild)

    /** The items shown, in order, with their top in the list and their height. */
    private fun geometry(state: ListEditorState): List<Placed> {
        var top = roomAbove
        return state.rows
            .filter { !hides(it) }
            .map { row ->
                val height = (heights[row.id] ?: 0).toFloat()
                Placed(row, top, height).also { top += height }
            }
    }

    fun layoutTop(state: ListEditorState, id: Int): Float =
        geometry(state).firstOrNull { it.row.id == id }?.top ?: 0f

    /**
     * The item whose drag zone is under [position] (from its start, past its handle by a little,
     * the fold and the check box: only a vertical move drags), if it can be dragged.
     */
    fun rowAt(state: ListEditorState, position: Offset, zoneEnd: Float, indent: Float): ListRow? {
        val placed =
            geometry(state).firstOrNull { position.y >= it.top && position.y < it.top + it.height }
                ?: return null
        val row = placed.row
        if (!row.draggable || !row.rowShown) return null
        val rowTop = placed.top + (rowTops[row.id] ?: 0f)
        val rowBottom = rowTop + (rowHeights[row.id] ?: 0)
        if (position.y < rowTop || position.y > rowBottom) return null
        val end = zoneEnd + if (row.isChild) indent else 0f
        return row.takeIf { position.x in 0f..end }
    }

    /** Picks up [row] at [position], the note able to scroll by [scrollLeft] (up, down). */
    fun start(
        state: ListEditorState,
        row: ListRow,
        position: Offset,
        scrollLeft: Pair<Float, Float> = Pair(0f, 0f),
    ) {
        val placed = geometry(state).firstOrNull { it.row.id == row.id } ?: return
        id = row.id
        from = row.position
        val hasSubtasks = !row.isChild && row.subtaskCount > 0
        startIndented = row.isChild
        canIndent = !hasSubtasks
        indented = null
        leftTask = false
        movedInTask = false
        movedTask = false
        // Not among the checked subtasks of its task either, kept at its bottom
        siblings = if (row.isChild) state.draggableSubtaskPositions(row.position) else null
        startX = position.x
        startY = position.y
        pointerX = position.x
        pointerY = position.y
        grab = position.y - placed.top
        top = placed.top
        offsetX = 0f
        shifts.clear()
        // A task, with subtasks or not: folds all the subtasks. The list closes up, and the task
        // can't land among the subtasks of another one (moved, it stays a task: see update)
        if (!row.isChild) {
            subtasksFolded = true
            // In its place in the list closed up; the note scrolls by as much to keep it under the
            // pointer (shown under the pointer, below its place, it would pass over the items in
            // between, and land elsewhere). What the note can't scroll by is room added above the
            // items, and below them what it would lack to stay scrolled where it is
            val (up, down) = scrollLeft
            val freedAbove = foldedHeight(state.rows.takeWhile { it.id != row.id })
            val freedBelow = foldedHeight(state.rows.dropWhile { it.id != row.id }.drop(1))
            roomAbove = (freedAbove - up).coerceAtLeast(0f)
            roomBelow = if (up + down == 0f) 0f else (freedBelow - down).coerceAtLeast(0f)
            val shift = freedAbove - roomAbove
            grab += shift
            top -= shift
            requestScroll(-shift)
        }
    }

    /** The height of the subtasks among [rows] that fold while a task is dragged. */
    private fun foldedHeight(rows: List<ListRow>): Float =
        rows.filter { it.isChild && !it.foldedAway }.sumOf { heights[it.id] ?: 0 }.toFloat()

    /**
     * The pointer moved: the indent, the place of the item, the items slid aside. A subtask moved
     * up or down first stays one; a task moved up or down (by half its height from its place, or
     * past another item) stays one too, even if shown indented before.
     */
    fun update(state: ListEditorState) {
        if (id == null) return
        val geometry = geometry(state)
        val dragged = geometry.firstOrNull { it.row.id == id } ?: return
        val dx = pointerX - startX
        val dy = pointerY - startY
        if (startIndented && !leftTask && !movedInTask && abs(dy) > dragged.height / 2) {
            movedInTask = true
        }
        // From its place in the list, closed up for a task (the note scrolls then: not dy)
        val offset = pointerY - grab - dragged.top
        if (
            !startIndented &&
                !movedTask &&
                (abs(offset) > dragged.height / 2 || shifts.values.any { it != 0f })
        ) {
            movedTask = true
        }
        val indent =
            when {
                movedInTask -> true
                movedTask -> false
                !canIndent -> false
                dx > indentPx / 2 -> true
                dx < -indentPx / 2 -> false
                else -> startIndented
            }
        indented = indent
        if (startIndented && !indent && !leftTask) leftTask = true
        offsetX = (if (indent) indentPx else 0f) - (if (startIndented) indentPx else 0f)
        // Kept within the list, and a subtask among the subtasks of its task
        val bounds =
            if (confined) {
                val inTask = geometry.filter { it.row.position in siblings!! }
                if (inTask.isEmpty()) null
                else inTask.minOf { it.top }..inTask.maxOf { it.top + it.height }
            } else null
        val listBottom = geometry.lastOrNull()?.let { it.top + it.height } ?: 0f
        val min = bounds?.start ?: roomAbove
        val max = ((bounds?.endInclusive ?: listBottom) - dragged.height).coerceAtLeast(min)
        top = (pointerY - grab).coerceIn(min, max)
        makeRoom(geometry, dragged)
    }

    /** Slides aside the items the dragged one has passed over, to show where it would land. */
    private fun makeRoom(geometry: List<Placed>, dragged: Placed) {
        val draggedTop = top
        val draggedBottom = top + dragged.height
        val room = dragged.height
        for (group in passableGroups(geometry, dragged)) {
            val groupTop = group.first().top
            val center = (groupTop + group.last().top + group.last().height) / 2f
            val shift =
                when {
                    groupTop > dragged.top && center < draggedBottom -> -room
                    groupTop < dragged.top && center > draggedTop -> room
                    else -> 0f
                }
            group.forEach { shifts[it.row.id] = shift }
        }
    }

    /**
     * The items the dragged one can pass over, in order, each group passed at once: only the other
     * subtasks of its task for a subtask kept in it, the tasks with their subtasks for a subtask
     * moved out of its task, otherwise each item alone.
     */
    private fun passableGroups(geometry: List<Placed>, dragged: Placed): List<List<Placed>> {
        val siblings = siblings
        val byTask = siblings != null && leftTask && indented == false
        val groups = mutableListOf<MutableList<Placed>>()
        var group: MutableList<Placed>? = null
        for (placed in geometry) {
            if (placed.row.id == dragged.row.id) {
                // The subtasks of its task above it and those below it are passed over apart
                group = null
                continue
            }
            when {
                placed.height == 0f -> continue
                siblings != null && !leftTask -> if (placed.row.position !in siblings) continue
                byTask && placed.row.isChild && group != null -> {
                    group.add(placed)
                    continue
                }
            }
            group = mutableListOf(placed).also { groups.add(it) }
        }
        return groups
    }

    /** Drops the item where the items slid aside made room for it. */
    fun drop(state: ListEditorState) {
        if (id == null) return
        val geometry = geometry(state)
        val passed = geometry.filter { (shifts[it.row.id] ?: 0f) != 0f }.map { it.row.position }
        val to =
            when {
                passed.isEmpty() -> null
                // Moving down: after the last item passed over, and after its folded subtasks
                passed.first() > from -> {
                    val last = passed.max()
                    var to = if (subtasksFolded) last + state.subtaskCountAt(last) else last
                    // Folded checked subtasks, passed with their header (a subtask kept in its task
                    // stays above them)
                    while (!confined && state.rows.getOrNull(to + 1)?.foldedAway == true) to++
                    to
                }
                // Moving up: before the first item passed over
                else -> passed.min()
            }
        // A task moved lands as a task (see update)
        val indented = if (to != null && !startIndented) false else indented
        val from = from
        val dropped = id!!
        id = null
        nearEdge = false
        offsetX = 0f
        shifts.clear()
        state.drop(from, to, indented)
        if (subtasksFolded) {
            // The subtasks unfold, the room added goes; the note scrolls by the height they take
            // above the dropped item, which stays where it is on screen
            val folded = layoutTop(state, dropped)
            subtasksFolded = false
            roomAbove = 0f
            roomBelow = 0f
            requestScroll(layoutTop(state, dropped) - folded)
        }
    }

    private class Placed(val row: ListRow, val top: Float, val height: Float)
}

/** The dimensions of the list of Android (`recycler_list_item`, `activity_edit`). */
internal object ListDimens {
    /** The indent of a subtask (`list_item_indent`). */
    val indent = 32.dp
    val listStart = 4.dp
    val handleWidth = 28.dp
    val foldWidth = 24.dp
    val checkboxWidth = 40.dp

    /**
     * The half box of an item in progress: its box (18 of its 24 units) as large as the 20 dp box
     * of the check box of Material.
     */
    val inProgressBox = 20.dp * 24 / 18
    val textPaddingTop = 12.dp

    /** The drag zone of an item: from its start to a bit past its handle. */
    val dragZoneEnd = listStart + handleWidth + 12.dp

    /** "+ Add item" and "+ Subtask": the "+" under the check box, the text under the text. */
    val addStart = listStart + handleWidth + foldWidth
    val subtaskButtonHeight = 40.dp
    val checkedHeaderMargin = 14.dp
    val badgeTop = 12.dp
    val progressTop = 6.dp
    val progressGap = 10.dp
    val progressThickness = 4.dp
    val progressRadius = 2.dp

    /** How close to the top or the bottom of the view a dragged item scrolls the note. */
    val scrollEdge = 48.dp
}

/** Pixels scrolled per frame and per pixel the dragged item is inside the edge of the view. */
private const val SCROLL_SPEED = 0.25f

/** The text of a checked item, as Android. */
private const val CHECKED_ALPHA = 0.6f

/** The text of an item in progress, as Android. */
private val IN_PROGRESS_WEIGHT = FontWeight(600)

/**
 * The check box of an item, as Android: a click checks or unchecks it, a right click (the long
 * press of Android) puts it in progress or back to not started, also when checked
 * ([ListEditorState.cycleInProgress]); no keyboard shortcut. In progress (a task also while one of
 * its subtasks is), the half box in place of the box of Material, which has no such drawing; a
 * click checks it. The screen readers get its state and the action of the right click.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ItemBox(state: ListEditorState, row: ListRow, colors: ListColors) {
    val inProgress = row.inProgressSince != null
    val inProgressText = stringResource(Res.string.list_item_in_progress)
    val actionLabel =
        stringResource(
            if (row.started || row.checked) Res.string.mark_not_started
            else Res.string.mark_in_progress
        )
    ArdoiseTooltip(stringResource(Res.string.desktop_list_item_in_progress_tooltip)) {
        Box(
            modifier =
                Modifier.width(ListDimens.checkboxWidth)
                    .height(ArdoiseDimens.touchMin)
                    // Before the box: the right click is not a click, nor the menu of the text
                    .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                        if (event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            state.cycleInProgress(row)
                        }
                    }
                    .semantics {
                        customActions =
                            listOf(
                                CustomAccessibilityAction(actionLabel) {
                                    state.cycleInProgress(row)
                                    true
                                }
                            )
                    }
                    .testTag(LIST_BOX_TAG + row.id),
            contentAlignment = Alignment.Center,
        ) {
            if (inProgress) {
                Box(
                    modifier =
                        Modifier.size(ArdoiseDimens.touchMin)
                            .clip(RoundedCornerShape(ArdoiseDimens.radiusFull))
                            .toggleable(
                                value = false,
                                role = Role.Checkbox,
                                onValueChange = { state.check(row, true) },
                            )
                            .focusProperties { canFocus = false }
                            .semantics { stateDescription = inProgressText }
                            .testTag(LIST_CHECKBOX_TAG + row.id),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        ArdoiseIcons.CheckBoxInProgress,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(ListDimens.inProgressBox),
                    )
                }
            } else {
                Checkbox(
                    checked = row.checked,
                    onCheckedChange = { state.check(row, it) },
                    colors =
                        CheckboxDefaults.colors(
                            checkedColor = colors.accent,
                            uncheckedColor = colors.controls,
                            checkmarkColor = colors.onAccent,
                        ),
                    modifier =
                        Modifier.focusProperties { canFocus = false }
                            .testTag(LIST_CHECKBOX_TAG + row.id),
                )
            }
        }
    }
}

/** What "In progress since …" says of a time. */
internal sealed interface InProgressSince {
    /** The time today, else the short date. */
    data class At(val text: String) : InProgressSince

    data object Yesterday : InProgressSince
}

/**
 * "In progress since 9:40" for an item started at [since]: the time if it is today, "yesterday",
 * otherwise the short date, in the formats of the session ([SystemFormats]). `null` when the time
 * is unknown (`0`, an imported item).
 */
internal fun inProgressSince(since: Long, now: Long): InProgressSince? {
    if (since <= 0) return null
    val day = Calendar.getInstance().apply { timeInMillis = since }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun Calendar.sameDayAs(other: Calendar) =
        get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
            get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        day.sameDayAs(today) -> InProgressSince.At(SystemFormats.timeFormat().format(Date(since)))
        day.sameDayAs(yesterday) -> InProgressSince.Yesterday
        else -> InProgressSince.At(SystemFormats.dateFormat(DateFormat.SHORT).format(Date(since)))
    }
}
