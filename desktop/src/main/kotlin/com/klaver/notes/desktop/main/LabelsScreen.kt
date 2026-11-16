package com.klaver.notes.desktop.main

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseEmptyState
import com.klaver.notes.desktop.ardoise.ArdoiseFab
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseOverflowMenu
import com.klaver.notes.desktop.ardoise.ArdoiseTextField
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTopAppBar
import com.klaver.notes.desktop.ardoise.ArdoiseTopBarNavigation
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_label
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_label_impact
import com.klaver.notes.desktop.resources.delete_label_named
import com.klaver.notes.desktop.resources.desktop_move_down
import com.klaver.notes.desktop.resources.desktop_move_up
import com.klaver.notes.desktop.resources.drag_handle
import com.klaver.notes.desktop.resources.edit_label
import com.klaver.notes.desktop.resources.empty_labels_message
import com.klaver.notes.desktop.resources.empty_labels_title
import com.klaver.notes.desktop.resources.hide_in_navigation
import com.klaver.notes.desktop.resources.label
import com.klaver.notes.desktop.resources.label_hidden_in_navigation
import com.klaver.notes.desktop.resources.labels
import com.klaver.notes.desktop.resources.new_label
import com.klaver.notes.desktop.resources.notes_count
import com.klaver.notes.desktop.resources.rename
import com.klaver.notes.desktop.resources.save
import com.klaver.notes.desktop.resources.show_in_navigation
import com.klaver.notes.desktop.resources.your_notes_associated
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val LABEL_ROW_TAG = "label-row-"
const val NEW_LABEL_TAG = "new-label"

/**
 * The management of the labels, as `LabelsFragment` of Notes Android: each label with the count of
 * its notes; a click renames it, its menu renames, hides from home (or shows there again), moves or
 * deletes it, its handle drags it to another place; "New label" adds one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelsScreen(model: MainModel) {
    val labels by model.labels.collectAsState()
    val summary by model.overview.collectAsState()
    val hiddenLabels by model.hiddenLabels.collectAsState()
    val dialogs = remember { LabelDialogs() }

    // The order while a label is dragged; the one of the database otherwise
    val values = labels.map { it.value }
    var order by remember(values) { mutableStateOf(values) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(1f) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ArdoiseTopAppBar(
                title = stringResource(Res.string.labels),
                navigation = ArdoiseTopBarNavigation.Back,
                onNavigate = { model.back() },
            )
            Box(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier =
                        Modifier.widthIn(max = ArdoiseDimens.readingMaxWidth)
                            .fillMaxWidth()
                            .padding(bottom = ArdoiseDimens.floatingBarClearance)
                ) {
                    if (values.isEmpty()) {
                        ArdoiseEmptyState(
                            icon = NotesIcons.Label,
                            title = stringResource(Res.string.empty_labels_title),
                            description = stringResource(Res.string.empty_labels_message),
                            modifier = Modifier.padding(top = ArdoiseDimens.space10),
                        )
                    }
                    order.forEachIndexed { index, value ->
                        val isDragged = value == dragged
                        LabelRow(
                            value = value,
                            count = summary.labelCounts[value] ?: 0,
                            hiddenFromHome = value in hiddenLabels,
                            onToggleHidden = {
                                model.setLabelHidden(value, value !in hiddenLabels)
                            },
                            first = index == 0,
                            last = index == order.lastIndex,
                            onRename = { dialogs.rename(value) },
                            onDelete = { dialogs.delete(value) },
                            onMove = { model.moveLabel(value, it) },
                            modifier =
                                Modifier.zIndex(if (isDragged) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragged) dragOffset else 0f
                                    }
                                    .onSizeChanged { rowHeight = it.height.toFloat() },
                            handle =
                                Modifier.pointerInput(value) {
                                    detectDragGestures(
                                        onDragStart = {
                                            dragged = value
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            val at = order.indexOf(value)
                                            val half = rowHeight / 2
                                            if (dragOffset > half && at < order.lastIndex) {
                                                order = order.moved(at, at + 1)
                                                dragOffset -= rowHeight
                                            } else if (dragOffset < -half && at > 0) {
                                                order = order.moved(at, at - 1)
                                                dragOffset += rowHeight
                                            }
                                        },
                                        onDragEnd = {
                                            dragged = null
                                            dragOffset = 0f
                                            model.reorderLabels(order)
                                        },
                                        onDragCancel = {
                                            dragged = null
                                            dragOffset = 0f
                                            order = values
                                        },
                                    )
                                },
                        )
                    }
                }
            }
        }
        ArdoiseFab(
            icon = ArdoiseIcons.Add,
            label = stringResource(Res.string.new_label),
            onClick = { dialogs.create() },
            extended = true,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(ArdoiseDimens.space4)
                    .testTag(NEW_LABEL_TAG),
        )
    }

    LabelDialogsHost(model, dialogs)
}

/** A label being created (`null`) or renamed. */
private data class LabelEdit(val value: String?)

/**
 * The dialogs that create, rename and delete a label, asked by the management screen and by the
 * menu on the left (its "+" and the menu of a label): one state, shown by [LabelDialogsHost].
 */
@Stable
internal class LabelDialogs {
    private var editing by mutableStateOf<LabelEdit?>(null)
    private var deleting by mutableStateOf<String?>(null)

    /** The dialog of a new label. */
    fun create() {
        editing = LabelEdit(null)
    }

    /** The dialog that renames [value]. */
    fun rename(value: String) {
        editing = LabelEdit(value)
    }

    /** The confirmation that deletes [value]. */
    fun delete(value: String) {
        deleting = value
    }

    @Composable
    fun Host(model: MainModel) {
        val summary by model.overview.collectAsState()
        val scope = rememberCoroutineScope()
        editing?.let { edit ->
            LabelDialog(
                initial = edit.value.orEmpty(),
                title =
                    stringResource(
                        if (edit.value == null) Res.string.add_label else Res.string.edit_label
                    ),
                onDismiss = { editing = null },
                onSave = { text ->
                    scope.launch {
                        val done =
                            if (edit.value == null) model.addLabel(text)
                            else model.renameLabel(edit.value, text)
                        if (done) editing = null
                    }
                },
            )
        }
        deleting?.let { value ->
            val count = summary.labelCounts[value] ?: 0
            ArdoiseConfirmationDialog(
                title = stringResource(Res.string.delete_label_named, value),
                message =
                    if (count > 0)
                        pluralStringResource(Res.plurals.delete_label_impact, count, count)
                    else stringResource(Res.string.your_notes_associated),
                confirmLabel = stringResource(Res.string.delete),
                onConfirm = {
                    deleting = null
                    model.deleteLabel(value)
                },
                onCancel = { deleting = null },
                destructive = true,
            )
        }
    }
}

/** Shows the dialogs asked of [dialogs]. */
@Composable
internal fun LabelDialogsHost(model: MainModel, dialogs: LabelDialogs) = dialogs.Host(model)

private fun List<String>.moved(from: Int, to: Int) =
    toMutableList().apply { add(to, removeAt(from)) }

@Composable
private fun LabelRow(
    value: String,
    count: Int,
    hiddenFromHome: Boolean,
    onToggleHidden: () -> Unit,
    first: Boolean,
    last: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier,
    handle: Modifier,
) {
    val colors = ArdoiseTheme.colors
    val dragLabel = stringResource(Res.string.drag_handle)
    Row(
        modifier = modifier.fillMaxWidth().testTag(LABEL_ROW_TAG + value),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                handle.size(ArdoiseDimens.touchMin).pointerHoverIcon(PointerIcon.Hand).semantics {
                    contentDescription = dragLabel
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(ArdoiseIcons.DragIndicator, contentDescription = null, tint = colors.inkSecondary)
        }
        ArdoiseListRow(
            title = value,
            subtitle =
                pluralStringResource(Res.plurals.notes_count, count, count).let {
                    if (hiddenFromHome) stringResource(Res.string.label_hidden_in_navigation, it)
                    else it
                },
            leadingIcon = if (hiddenFromHome) NotesIcons.VisibilityOff else NotesIcons.Label,
            onClick = onRename,
            modifier = Modifier.weight(1f),
        )
        ArdoiseOverflowMenu(
            listOf(
                listOf(
                    ArdoiseMenuItem(
                        stringResource(Res.string.rename),
                        onRename,
                        ArdoiseIcons.DriveFileRename,
                    ),
                    ArdoiseMenuItem(
                        stringResource(
                            if (hiddenFromHome) Res.string.show_in_navigation
                            else Res.string.hide_in_navigation
                        ),
                        onToggleHidden,
                        if (hiddenFromHome) NotesIcons.Visibility else NotesIcons.VisibilityOff,
                    ),
                    ArdoiseMenuItem(
                        stringResource(Res.string.desktop_move_up),
                        { onMove(-1) },
                        ArdoiseIcons.ArrowUpward,
                        enabled = !first,
                    ),
                    ArdoiseMenuItem(
                        stringResource(Res.string.desktop_move_down),
                        { onMove(1) },
                        ArdoiseIcons.ArrowDownward,
                        enabled = !last,
                    ),
                ),
                listOf(
                    ArdoiseMenuItem(
                        stringResource(Res.string.delete),
                        onDelete,
                        NotesIcons.Delete,
                        destructive = true,
                    )
                ),
            ),
            modifier = Modifier.padding(end = ArdoiseDimens.space2),
        )
    }
}

/** "Add label" or "Edit label": a field, then "Save" (Enter). */
@Composable
private fun LabelDialog(
    initial: String,
    title: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    val valid = text.isNotBlank()
    ArdoiseDialog(
        title = title,
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(Res.string.save),
        onConfirm = { if (valid) onSave(text) },
        confirmEnabled = valid,
    ) {
        ArdoiseTextField(
            value = text,
            onValueChange = { text = it },
            label = stringResource(Res.string.label),
            fieldModifier = Modifier.focusRequester(focus),
            onImeAction = { if (valid) onSave(text) },
        )
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
