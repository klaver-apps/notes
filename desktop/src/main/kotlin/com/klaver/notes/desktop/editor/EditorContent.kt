package com.klaver.notes.desktop.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTooltip
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseSurfaceEdge
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_label
import com.klaver.notes.desktop.resources.add_label_short
import com.klaver.notes.desktop.resources.change_note
import com.klaver.notes.desktop.resources.copy
import com.klaver.notes.desktop.resources.desktop_modified_at
import com.klaver.notes.desktop.resources.edit
import com.klaver.notes.desktop.resources.modified_just_now
import com.klaver.notes.desktop.resources.modified_on
import com.klaver.notes.desktop.resources.modified_yesterday
import com.klaver.notes.desktop.resources.note
import com.klaver.notes.desktop.resources.note_dates
import com.klaver.notes.desktop.resources.open_link
import com.klaver.notes.desktop.resources.open_note
import com.klaver.notes.desktop.resources.remove_label
import com.klaver.notes.desktop.resources.remove_link
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.IOException
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EDITOR_LINK_BUBBLE_TAG = "editor-link-bubble"
const val EDITOR_LABEL_TAG = "editor-label-"
const val EDITOR_ADD_LABEL_TAG = "editor-add-label"

/**
 * The text of the note, with its formatting ([RichTextTransformation]) and the occurrences of a
 * search. A link the cursor is in shows a bubble under it (open, copy, edit, remove), as the dialog
 * that a touch on a link opens on Android; Ctrl+click opens a link at once.
 */
@Composable
internal fun BodyField(
    state: NoteEditorState,
    ink: Color,
    placeholder: Color,
    linkColor: Color,
    highlights: SearchHighlights?,
    focusRequester: FocusRequester,
    showLinkBubble: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onLayout: (TextLayoutResult) -> Unit,
    onPlaced: (LayoutCoordinates) -> Unit,
    onOpenLink: (StyleRun) -> Unit,
    onEditLink: (StyleRun) -> Unit,
    onCopyLink: (StyleRun) -> Unit,
    onChangeNote: (StyleRun) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = ArdoiseTheme.textStyles.body.copy(color = ink)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    var handCursor by remember { mutableStateOf(false) }
    val currentLayout by rememberUpdatedState(layout)
    val currentOnOpen by rememberUpdatedState(onOpenLink)
    val transformation =
        remember(state.runs, linkColor, highlights) {
            RichTextTransformation(state.runs, linkColor, highlights)
        }
    val bringIntoView = remember {
        CursorOnlyBringIntoView {
            currentLayout?.let { text ->
                text.getCursorRect(
                    state.body.selection.end.coerceIn(0, text.layoutInput.text.length)
                )
            }
        }
    }

    /** The link under [x], [y] of the field, if any. */
    fun linkAt(x: Float, y: Float): StyleRun? {
        val text = currentLayout ?: return null
        val line = text.getLineForVerticalPosition(y)
        if (x < text.getLineLeft(line) || x > text.getLineRight(line)) return null
        val offset = text.getOffsetForPosition(Offset(x, y))
        return state.runs.firstOrNull {
            it.format == TextFormat.LINK && offset >= it.start && offset < it.end
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space6,
                    end = ArdoiseDimens.space6,
                    top = ArdoiseDimens.space2,
                )
    ) {
        BasicTextField(
            value = state.body,
            onValueChange = state::onBodyChange,
            textStyle = style,
            cursorBrush = SolidColor(ink),
            visualTransformation = transformation,
            onTextLayout = {
                layout = it
                onLayout(it)
            },
            modifier =
                Modifier.fillMaxWidth()
                    .defaultMinSize(minHeight = ArdoiseDimens.touchMin)
                    .bringIntoViewResponder(bringIntoView)
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        focused = it.isFocused
                        onFocusChanged(it.isFocused)
                    }
                    .onGloballyPositioned(onPlaced)
                    // Ctrl+click on a link opens it (before the field moves its cursor there)
                    .pointerInput(state) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull() ?: continue
                                val ctrl = event.keyboardModifiers.isCtrlPressed
                                val link =
                                    if (ctrl) linkAt(change.position.x, change.position.y) else null
                                when (event.type) {
                                    PointerEventType.Press ->
                                        if (link != null) {
                                            event.changes.forEach { it.consume() }
                                            currentOnOpen(link)
                                        }
                                    PointerEventType.Move,
                                    PointerEventType.Enter,
                                    PointerEventType.Exit ->
                                        handCursor =
                                            link != null && event.type != PointerEventType.Exit
                                }
                            }
                        }
                    }
                    .pointerHoverIcon(
                        if (handCursor) PointerIcon.Hand else PointerIcon.Text,
                        overrideDescendants = true,
                    )
                    .testTag(EDITOR_BODY_TAG),
            decorationBox = { inner ->
                Box {
                    if (state.body.text.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.note),
                            style = style.copy(color = placeholder),
                        )
                    }
                    inner()
                }
            },
        )
        val link = state.selectedLink
        val text = layout
        if (
            showLinkBubble &&
                focused &&
                state.body.selection.collapsed &&
                link != null &&
                text != null
        ) {
            val length = text.layoutInput.text.length
            val cursor = text.getCursorRect(state.body.selection.end.coerceIn(0, length))
            val start = link.start.coerceIn(0, length)
            val sameLine =
                text.getLineForOffset(start) ==
                    text.getLineForOffset(state.body.selection.end.coerceIn(0, length))
            val x =
                if (sameLine) text.getHorizontalPosition(start, usePrimaryDirection = true)
                else cursor.left
            val y = cursor.bottom + with(LocalDensity.current) { BUBBLE_GAP.toPx() }
            LinkBubble(
                link = link,
                linkText = state.textOf(link),
                onOpen = { onOpenLink(link) },
                onCopy = { onCopyLink(link) },
                onEdit = { onEditLink(link) },
                onRemove = { state.removeLink(link) },
                onChangeNote = { onChangeNote(link) },
                modifier =
                    Modifier.layout { measurable, constraints ->
                        val placeable =
                            measurable.measure(Constraints(maxWidth = constraints.maxWidth))
                        // Takes no room: it floats over the text under it
                        layout(0, 0) {
                            placeable.place(
                                x.toInt()
                                    .coerceIn(0, maxOf(0, constraints.maxWidth - placeable.width)),
                                y.toInt(),
                            )
                        }
                    },
            )
        }
    }
}

/**
 * Lets only the cursor of the text field be brought into view, where it is now: when it gets the
 * focus (a click in the middle of a long note), the field asks to show all of it, then its cursor
 * as it was before the click (the start of the text), and the note would jump to its top. Every
 * request shows the cursor where the click (or the typing) put it; nothing moves if it is in view.
 */
@OptIn(ExperimentalFoundationApi::class)
private class CursorOnlyBringIntoView(private val cursor: () -> Rect?) : BringIntoViewResponder {
    override fun calculateRectForParent(localRect: Rect): Rect = cursor() ?: localRect

    override suspend fun bringChildIntoView(localRect: () -> Rect?) = Unit
}

/**
 * The bubble of a link: its address (or the text of a link to a note), then open, copy (a web
 * address), change the note (a link to a note), edit, remove. Its buttons leave the focus in the
 * text.
 */
@Composable
private fun LinkBubble(
    link: StyleRun,
    linkText: String,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onChangeNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    val url = link.url.orEmpty()
    val isNote = url.isNoteUrl()
    val noFocus = Modifier.focusProperties { canFocus = false }
    Surface(
        modifier =
            modifier
                .widthIn(max = BUBBLE_MAX_WIDTH)
                .ardoiseSurfaceEdge(ArdoiseShapes.medium)
                .testTag(EDITOR_LINK_BUBBLE_TAG),
        shape = ArdoiseShapes.medium,
        color = colors.surfaceRaised,
        contentColor = colors.ink,
        shadowElevation = ArdoiseTheme.floatElevation,
    ) {
        Row(
            modifier = Modifier.padding(start = ArdoiseDimens.space3, end = ArdoiseDimens.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (isNote) NotesIcons.Notebook else NotesIcons.Link,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
            )
            Text(
                text = if (isNote) linkText else url,
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.link,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier.weight(1f, fill = false)
                        .padding(horizontal = ArdoiseDimens.space2)
                        .clickable(role = Role.Button, onClick = onOpen),
            )
            ArdoiseIconButton(
                ArdoiseIcons.OpenInNew,
                stringResource(if (isNote) Res.string.open_note else Res.string.open_link),
                onOpen,
                modifier = noFocus,
            )
            if (isNote) {
                ArdoiseIconButton(
                    NotesIcons.Notebook,
                    stringResource(Res.string.change_note),
                    onChangeNote,
                    modifier = noFocus,
                )
            } else {
                ArdoiseIconButton(
                    NotesIcons.ContentCopy,
                    stringResource(Res.string.copy),
                    onCopy,
                    modifier = noFocus,
                )
            }
            ArdoiseIconButton(
                NotesIcons.Edit,
                stringResource(Res.string.edit),
                onEdit,
                modifier = noFocus,
            )
            ArdoiseIconButton(
                ArdoiseIcons.Close,
                stringResource(Res.string.remove_link),
                onRemove,
                modifier = noFocus,
            )
        }
    }
}

/**
 * The labels of the note as tonal tags, then "+ Label" (dashed) that opens the labels dialog, as
 * Android (`bindLabels`). A click on a tag offers to take it away ("Remove", with "Undo"). Not
 * editable in the bin.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabelTags(
    labels: List<String>,
    ink: Color,
    editable: Boolean,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit,
    /** The reminder of the note (sous-étape 17), before its labels. */
    reminder: (@Composable () -> Unit)? = null,
) {
    if (labels.isEmpty() && !editable && reminder == null) return
    FlowRow(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space6,
                    end = ArdoiseDimens.space6,
                    top = ArdoiseDimens.space2,
                    bottom = ArdoiseDimens.space8,
                ),
        horizontalArrangement = Arrangement.spacedBy(TAG_SPACING),
        verticalArrangement = Arrangement.spacedBy(TAG_SPACING),
    ) {
        reminder?.invoke()
        labels.forEach { label -> LabelTag(label, ink, editable, onRemove) }
        if (editable) AddLabelTag(ink, onAdd)
    }
}

@Composable
private fun LabelTag(label: String, ink: Color, editable: Boolean, onRemove: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ArdoiseDimens.radiusSm)
    Box {
        Box(
            modifier =
                Modifier.heightIn(min = ArdoiseDimens.controlSm)
                    .clip(shape)
                    .background(ink.copy(alpha = TAG_ALPHA))
                    .clickable(enabled = editable, role = Role.Button) { menu = true }
                    .padding(horizontal = TAG_PADDING)
                    .testTag(EDITOR_LABEL_TAG + label),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = label, style = ArdoiseTheme.textStyles.subtext, color = ink, maxLines = 1)
        }
        ArdoiseDropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            groups =
                listOf(
                    listOf(
                        ArdoiseMenuItem(
                            stringResource(Res.string.remove_label),
                            { onRemove(label) },
                            ArdoiseIcons.Close,
                        )
                    )
                ),
        )
    }
}

@Composable
private fun AddLabelTag(ink: Color, onAdd: () -> Unit) {
    val shape = RoundedCornerShape(ArdoiseDimens.radiusSm)
    ArdoiseTooltip(stringResource(Res.string.add_label)) {
        Row(
            modifier =
                Modifier.heightIn(min = ArdoiseDimens.controlSm)
                    .clip(shape)
                    .drawBehind {
                        val width = ArdoiseDimens.lineWidth.toPx()
                        drawRoundRect(
                            color = ink.copy(alpha = DASH_ALPHA),
                            topLeft = Offset(width / 2, width / 2),
                            size =
                                Size(
                                    size.width - width,
                                    size.height - width,
                                ),
                            cornerRadius = CornerRadius(ArdoiseDimens.radiusSm.toPx()),
                            style =
                                Stroke(
                                    width = width,
                                    pathEffect =
                                        PathEffect.dashPathEffect(
                                            floatArrayOf(DASH.toPx(), DASH_GAP.toPx())
                                        ),
                                ),
                        )
                    }
                    .clickable(role = Role.Button, onClick = onAdd)
                    .padding(start = ADD_TAG_PADDING_START, end = TAG_PADDING)
                    .alpha(ADD_TAG_ALPHA)
                    .testTag(EDITOR_ADD_LABEL_TAG),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                ArdoiseIcons.Add,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(ADD_TAG_ICON),
            )
            Text(
                text = stringResource(Res.string.add_label_short),
                style = ArdoiseTheme.textStyles.caption,
                color = ink,
                modifier = Modifier.padding(start = ADD_TAG_ICON_GAP),
            )
        }
    }
}

/**
 * The dates of the note, at the top of the menu of the editor, as the sheet of Android: "Modified
 * just now · Created Nov 7, 2026".
 */
@Composable
internal fun NoteDates(created: Long, modified: Long, now: Long) {
    val zone = ZoneId.systemDefault()
    val modifiedDay = Instant.ofEpochMilli(modified).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val modifiedText =
        when {
            now - modified < MINUTE_MILLIS -> stringResource(Res.string.modified_just_now)
            modifiedDay == today ->
                stringResource(
                    Res.string.desktop_modified_at,
                    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(modified)),
                )
            modifiedDay == today.minusDays(1) -> stringResource(Res.string.modified_yesterday)
            else -> stringResource(Res.string.modified_on, shortDate(modified))
        }
    Text(
        text = stringResource(Res.string.note_dates, modifiedText, shortDate(created)),
        style = ArdoiseTheme.textStyles.caption,
        color = ArdoiseTheme.colors.inkSecondary,
        modifier =
            Modifier.padding(
                horizontal = ArdoiseDimens.space4,
                vertical = ArdoiseDimens.space3,
            ),
    )
}

private fun shortDate(timestamp: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))

/**
 * Keeps in view the occurrence of the search shown, and the cursor of the text while it is typed
 * (the text scrolls with the note, not in its field).
 *
 * @param fieldTop where the text field is in the content that scrolls
 */
@Composable
internal fun KeepInView(
    state: NoteEditorState,
    scroll: ScrollState,
    layout: TextLayoutResult?,
    fieldTop: () -> Float?,
    bodyFocused: Boolean,
) {
    val occurrence = state.searchResults.getOrNull(state.searchPosition)
    LaunchedEffect(occurrence, layout) {
        val text = layout ?: return@LaunchedEffect
        val range = occurrence ?: return@LaunchedEffect
        val top = fieldTop() ?: return@LaunchedEffect
        val box =
            text.getBoundingBox(range.first.coerceIn(0, maxOf(0, text.layoutInput.text.length - 1)))
        scroll.show(top + box.top, top + box.bottom, centered = true)
    }
    val cursor = state.body.selection.end
    LaunchedEffect(cursor, layout, bodyFocused) {
        if (!bodyFocused) return@LaunchedEffect
        val text = layout ?: return@LaunchedEffect
        val top = fieldTop() ?: return@LaunchedEffect
        val rect = text.getCursorRect(cursor.coerceIn(0, text.layoutInput.text.length))
        scroll.show(top + rect.top, top + rect.bottom, centered = false)
    }
}

/** Scrolls so that [top] to [bottom] of the content are in view (in its middle if [centered]). */
private suspend fun ScrollState.show(top: Float, bottom: Float, centered: Boolean) {
    val viewport = viewportSize
    if (viewport <= 0) return
    val margin = viewport * VIEW_MARGIN
    val target =
        when {
            top >= value + margin && bottom <= value + viewport - margin -> return
            centered -> (top - viewport / 2f).toInt()
            top < value + margin -> (top - margin).toInt()
            else -> (bottom - viewport + margin).toInt()
        }
    animateScrollTo(target.coerceIn(0, maxValue))
}

// --- Clipboard ---

/** The text of the clipboard, `null` if it has none. */
@OptIn(ExperimentalComposeUiApi::class)
internal suspend fun Clipboard.plainText(): String? =
    try {
        val transferable = getClipEntry()?.nativeClipEntry as? Transferable
        if (transferable?.isDataFlavorSupported(DataFlavor.stringFlavor) == true) {
            transferable.getTransferData(DataFlavor.stringFlavor) as? String
        } else null
    } catch (_: UnsupportedFlavorException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: IllegalStateException) {
        null
    }

/** Puts [text] in the clipboard. */
@OptIn(ExperimentalComposeUiApi::class)
internal suspend fun Clipboard.setPlainText(text: String) {
    setClipEntry(ClipEntry(StringSelection(text)))
}

/** Whether this text is one web address and nothing else (a link to make of it). */
internal fun String.isWebAddress(): Boolean =
    findWebUrls().singleOrNull()?.let { it.first == 0 && it.last == length - 1 } == true

private const val MINUTE_MILLIS = 60_000L
private const val VIEW_MARGIN = 0.1f

// Dimensions of the tags and of the bubble (Android: bindLabels, LinkMovementMethod dialog) that
// Ardoise does not name
private val TAG_SPACING = 6.dp
private val TAG_PADDING = 10.dp
private val ADD_TAG_PADDING_START = 6.dp
private val ADD_TAG_ICON = 16.dp
private val ADD_TAG_ICON_GAP = 2.dp
private val DASH = 4.dp
private val DASH_GAP = 3.dp
private val BUBBLE_GAP = 4.dp
private val BUBBLE_MAX_WIDTH = 480.dp
private const val TAG_ALPHA = 0.1f
private const val DASH_ALPHA = 0.5f
private const val ADD_TAG_ALPHA = 0.7f
