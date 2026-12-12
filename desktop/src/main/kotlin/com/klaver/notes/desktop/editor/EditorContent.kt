package com.klaver.notes.desktop.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.klaver.notes.desktop.ardoise.ArdoiseAddChip
import com.klaver.notes.desktop.ardoise.ArdoiseColors
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseLabelChip
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTooltip
import com.klaver.notes.desktop.ardoise.LocalArdoiseColors
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseSurfaceEdge
import com.klaver.notes.desktop.integration.SystemFormats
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
import kotlinx.coroutines.delay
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
    /** What the empty field shows: "Note" by default ("Text" for a document). */
    hint: String? = null,
    /** The margins around the field, those of the fields of the document by default. */
    padding: PaddingValues =
        PaddingValues(
            start = ArdoiseDimens.space6,
            end = ArdoiseDimens.space6,
            top = ArdoiseDimens.space2,
        ),
    /** The style of the text: body, subtext in the low zone of a document (21d, MP10). */
    textStyle: TextStyle = ArdoiseTheme.textStyles.body,
) {
    val style = textStyle.copy(color = ink)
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

    Box(modifier = modifier.fillMaxWidth().padding(padding)) {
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
                            text = hint ?: stringResource(Res.string.note),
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
 * The labels of the note (`.chip` of the mockup), then "+ Label" (dashed); a click on either opens
 * the labels of the note (the dialog where they are given or taken away). [reminder], the reminder
 * of the note (sous-étape 17), comes first. Not editable in the bin. On a colour ([tonal]), the
 * labels are a wash of the [ink] of the note.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun LabelTags(
    labels: List<String>,
    ink: Color,
    tonal: Boolean,
    editable: Boolean,
    onOpen: () -> Unit,
    reminder: (@Composable () -> Unit)? = null,
    /** Takes a label away (the menu of its chip, a right click), with "Undo". */
    onRemove: (String) -> Unit = {},
    /** The colours of the window, for the menu of a chip (the chips have those of the note). */
    menuColors: ArdoiseColors = ArdoiseTheme.colors,
    /** The margins around the labels, those of the fields of the document by default. */
    padding: PaddingValues =
        PaddingValues(
            start = ArdoiseDimens.space6,
            end = ArdoiseDimens.space6,
            bottom = ArdoiseDimens.space8,
        ),
    /** After the chips, on their line: "4 pages · modified …" of a document (21d, MP9). */
    trailing: (@Composable () -> Unit)? = null,
) {
    if (labels.isEmpty() && !editable && reminder == null && trailing == null) return
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(padding),
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        reminder?.invoke()
        labels.forEach { label ->
            var menu by remember { mutableStateOf(false) }
            Box(
                modifier =
                    Modifier.onPointerEvent(PointerEventType.Press) { event ->
                        if (editable && event.buttons.isSecondaryPressed) menu = true
                    }
            ) {
                if (tonal) {
                    ArdoiseLabelChip(
                        label,
                        onClick = if (editable) onOpen else null,
                        containerColor = ink.copy(alpha = TAG_ALPHA),
                        contentColor = ink,
                        modifier = Modifier.testTag(EDITOR_LABEL_TAG + label),
                    )
                } else {
                    ArdoiseLabelChip(
                        label,
                        onClick = if (editable) onOpen else null,
                        modifier = Modifier.testTag(EDITOR_LABEL_TAG + label),
                    )
                }
                CompositionLocalProvider(LocalArdoiseColors provides menuColors) {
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
        }
        if (editable) {
            ArdoiseTooltip(stringResource(Res.string.add_label)) {
                ArdoiseAddChip(
                    stringResource(Res.string.add_label_short),
                    onClick = onOpen,
                    modifier = Modifier.testTag(EDITOR_ADD_LABEL_TAG),
                )
            }
        }
        if (trailing != null) {
            Box(Modifier.align(Alignment.CenterVertically).padding(start = ArdoiseDimens.space1)) {
                trailing()
            }
        }
    }
}

/**
 * The dates of the note, at the top of its document (before: at the top of the menu of the editor),
 * as the sheet of Android: "Modified just now · Created Nov 7, 2026".
 */
@Composable
internal fun NoteDates(
    created: Long,
    modified: Long,
    now: Long,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val modifiedText = modifiedLabel(modified, now)
    Text(
        text = stringResource(Res.string.note_dates, modifiedText, shortDate(created)),
        style = ArdoiseTheme.textStyles.subtext,
        color = color,
        modifier = modifier,
    )
}

/**
 * When the note was [modified], as of [now]: "Modified just now", "Modified at 09:12" (today),
 * "Modified yesterday", "Modified on Nov 7, 2026" (the first half of [NoteDates]).
 */
@Composable
internal fun modifiedLabel(modified: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val modifiedDay = Instant.ofEpochMilli(modified).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when {
        now - modified < MINUTE_MILLIS -> stringResource(Res.string.modified_just_now)
        modifiedDay == today ->
            stringResource(
                Res.string.desktop_modified_at,
                SystemFormats.timeFormat().format(Date(modified)),
            )
        modifiedDay == today.minusDays(1) -> stringResource(Res.string.modified_yesterday)
        else -> stringResource(Res.string.modified_on, shortDate(modified))
    }
}

/**
 * The time [NoteDates] reads: [clock] now, read again each time the line of the dates could say
 * something else ("just now" after a minute, "today" after midnight), so that it never stays behind
 * while the note is open (sous-étape 08). [modified] restarts it when the note is saved.
 */
@Composable
internal fun rememberNow(
    clock: () -> Long,
    modified: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    var now by remember(modified) { mutableLongStateOf(clock()) }
    LaunchedEffect(modified) {
        while (true) {
            now = clock()
            delay(millisBeforeDatesChange(modified, now, zone))
        }
    }
    return now
}

/**
 * How long, from [now], the line of the dates of a note [modified] at that time keeps its text: a
 * minute ("just now"), then until the next midnight (the time of today, "yesterday", the date).
 */
internal fun millisBeforeDatesChange(
    modified: Long,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val untilMinute = modified + MINUTE_MILLIS - now
    if (untilMinute > 0) return untilMinute
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val midnight = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return (midnight - now).coerceAtLeast(1)
}

private fun shortDate(timestamp: Long): String =
    SystemFormats.dateFormat(DateFormat.MEDIUM).format(Date(timestamp))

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
    // The cursor followed when it moves or the text changes, not when the text only takes the
    // focus again: a tab shown again stays where it was scrolled, its cursor out of view
    val cursor = state.body.selection.end
    val seen = remember { SeenCursor(cursor) }
    LaunchedEffect(cursor, layout, bodyFocused) {
        val text = layout ?: return@LaunchedEffect
        val typed = text.layoutInput.text.text
        val moved = cursor != seen.cursor || seen.text != null && typed != seen.text
        seen.cursor = cursor
        seen.text = typed
        if (!bodyFocused || !moved) return@LaunchedEffect
        val top = fieldTop() ?: return@LaunchedEffect
        val rect = text.getCursorRect(cursor.coerceIn(0, text.layoutInput.text.length))
        scroll.show(top + rect.top, top + rect.bottom, centered = false)
    }
}

/**
 * Holds back, while [held], what the content of the note asks to be brought into view (a text field
 * that takes the focus brings its cursor into view): a tab shown again gives the focus to its text
 * and stays where it was scrolled. Put inside the scroll (after `verticalScroll`).
 */
internal fun Modifier.holdInView(held: () -> Boolean): Modifier = this then HoldInViewElement(held)

private data class HoldInViewElement(val held: () -> Boolean) :
    ModifierNodeElement<HoldInViewNode>() {
    override fun create() = HoldInViewNode(held)

    override fun update(node: HoldInViewNode) {
        node.held = held
    }
}

private class HoldInViewNode(var held: () -> Boolean) : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        if (held()) return
        // Passed on to the scroll, in the coordinates of this content
        val own = requireLayoutCoordinates()
        bringIntoView {
            if (!own.isAttached || !childCoordinates.isAttached) return@bringIntoView null
            val local = boundsProvider() ?: Rect(Offset.Zero, childCoordinates.size.toSize())
            Rect(own.localPositionOf(childCoordinates, local.topLeft), local.size)
        }
    }
}

/** Where the cursor of the text was, and its text, the last time [KeepInView] saw them. */
private class SeenCursor(var cursor: Int) {
    /** `null` before the text is laid out. */
    var text: String? = null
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

// Dimensions of the bubble (Android: LinkMovementMethod dialog) that the design does not name
private val BUBBLE_GAP = 4.dp
private val BUBBLE_MAX_WIDTH = 480.dp
private const val TAG_ALPHA = 0.1f
