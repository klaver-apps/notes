package com.klaver.notes.desktop.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseCheckbox
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTopAppBar
import com.klaver.notes.desktop.ardoise.ArdoiseTopBarNavigation
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.noteColor
import com.klaver.notes.desktop.main.noteInk
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_item
import com.klaver.notes.desktop.resources.item
import com.klaver.notes.desktop.resources.note
import com.klaver.notes.desktop.resources.remove
import com.klaver.notes.desktop.resources.title
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EDITOR_TITLE_TAG = "editor-title"
const val EDITOR_BODY_TAG = "editor-body"

/**
 * **Provisional editor**, until the editor of the sous-étape 10: the title and the text of a note,
 * or the items of a list (check, text, add, remove). It saves as it goes, a short moment after each
 * change, and when it is left; a new note is only created once it has some content. The formatting
 * of the text is kept and follows the text typed (it can't be changed here).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftEditor(model: MainModel, id: String?, initial: Note) {
    val session = remember { DraftSession(model, id, initial) }
    var note by remember { mutableStateOf(initial) }
    val titleFocus = remember { FocusRequester() }

    fun change(transform: (Note) -> Note) {
        note = transform(note).copy(modifiedTimestamp = System.currentTimeMillis())
    }

    LaunchedEffect(note) {
        delay(SAVE_DELAY_MILLIS)
        session.saveLater(note)
    }
    // Left (Back, Échap): what is not saved yet is, then the note is not held by the editor
    DisposableEffect(Unit) {
        onDispose {
            session.saveLater(note)
            session.close()
        }
    }
    LaunchedEffect(Unit) { if (id == null) titleFocus.requestFocus() }

    val colors = ArdoiseTheme.colors
    val background = noteColor(note.color, colors.isDark, colors.bg)
    val ink = noteInk(background, note.color, colors)
    val styles = ArdoiseTheme.textStyles
    Column(modifier = Modifier.fillMaxSize()) {
        ArdoiseTopAppBar(
            title = "",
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
                        .padding(horizontal = ArdoiseDimens.space6)
                        .padding(bottom = ArdoiseDimens.floatingBarClearance),
                verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space4),
            ) {
                PlainField(
                    value = note.title,
                    onValueChange = { text -> change { it.copy(title = text) } },
                    placeholder = stringResource(Res.string.title),
                    style = styles.title.copy(color = ink),
                    modifier = Modifier.focusRequester(titleFocus).testTag(EDITOR_TITLE_TAG),
                    singleLine = true,
                )
                when (note.type) {
                    NoteType.NOTE ->
                        PlainField(
                            value = note.body,
                            onValueChange = { text ->
                                change {
                                    it.copy(body = text, spans = it.spans.follow(it.body, text))
                                }
                            },
                            placeholder = stringResource(Res.string.note),
                            style = styles.body.copy(color = ink),
                            modifier = Modifier.testTag(EDITOR_BODY_TAG),
                        )
                    NoteType.LIST ->
                        ItemsEditor(note.items, ink) { items -> change { it.copy(items = items) } }
                }
            }
        }
    }
}

@Composable
private fun ItemsEditor(items: List<NoteItem>, ink: Color, onChange: (List<NoteItem>) -> Unit) {
    val styles = ArdoiseTheme.textStyles
    val removeLabel = stringResource(Res.string.remove)
    Column {
        items.forEachIndexed { index, item ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(start = if (item.isChild) ArdoiseDimens.space6 else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArdoiseCheckbox(
                    checked = item.checked,
                    onCheckedChange = { checked ->
                        onChange(
                            items.replaced(
                                index,
                                item.copy(
                                    checked = checked,
                                    checkedTimestamp =
                                        if (checked) System.currentTimeMillis() else null,
                                ),
                            )
                        )
                    },
                )
                PlainField(
                    value = item.body,
                    onValueChange = { text ->
                        onChange(items.replaced(index, item.copy(body = text)))
                    },
                    placeholder = stringResource(Res.string.item),
                    style =
                        styles.body.copy(
                            color = ink,
                            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                        ),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                ArdoiseIconButton(
                    ArdoiseIcons.Close,
                    removeLabel,
                    { onChange(items.toMutableList().apply { removeAt(index) }) },
                    tint = ink,
                )
            }
        }
        ArdoiseButton(
            text = stringResource(Res.string.add_item),
            onClick = { onChange(items + NoteItem()) },
            variant = ArdoiseButtonVariant.Plain,
            icon = ArdoiseIcons.Add,
        )
    }
}

private fun List<NoteItem>.replaced(index: Int, item: NoteItem) =
    toMutableList().apply { set(index, item) }

/**
 * The saves of one note of the editor, one after the other and never cancelled (they run in the
 * scope of the main window): a new note is created once, then updated.
 */
private class DraftSession(private val model: MainModel, id: String?, initial: Note) {
    private val mutex = Mutex()
    private var id: String? = id
    private var saved: Note = initial

    /**
     * The note the editor holds: what the synchronisation receives for it waits until the editor is
     * closed, else the next save would write over it (`EditingNotes`).
     */
    private var held: String? = id?.also(model::beginEditing)

    fun saveLater(note: Note) {
        model.launch {
            mutex.withLock {
                if (note == saved) return@withLock
                id = model.saveNote(id, note)
                saved = note
                // A new note has its identity once it is created
                if (held == null) held = id?.also(model::beginEditing)
            }
        }
    }

    /** After the last save: the note can be written by the synchronisation again. */
    fun close() {
        model.launch {
            mutex.withLock {
                held?.let(model::endEditing)
                held = null
            }
        }
    }
}

/** A field without frame, its placeholder shown while it is empty. */
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
) {
    val colors = ArdoiseTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style,
        singleLine = singleLine,
        cursorBrush = SolidColor(colors.accent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(text = placeholder, style = style.copy(color = colors.placeholder))
                }
                inner()
            }
        },
    )
}

/**
 * The formatting of [oldText] moved onto [newText]: the text before and after the part that changed
 * keeps its formatting, a span cut by the change is shortened, one inside it disappears.
 */
internal fun List<NoteSpan>.follow(oldText: String, newText: String): List<NoteSpan> {
    if (isEmpty() || oldText == newText) return this
    val prefix = oldText.commonPrefixWith(newText).length
    val maxSuffix = minOf(oldText.length, newText.length) - prefix
    val suffix = oldText.commonSuffixWith(newText).length.coerceAtMost(maxSuffix)
    val oldEnd = oldText.length - suffix
    val newEnd = newText.length - suffix
    fun map(position: Int, isStart: Boolean): Int =
        when {
            position <= prefix -> position
            position >= oldEnd -> position + (newEnd - oldEnd)
            isStart -> newEnd
            else -> prefix
        }
    return mapNotNull { span ->
        val start = map(span.start, isStart = true)
        val end = map(span.end, isStart = false)
        if (end > start) span.copy(start = start, end = end) else null
    }
}

private const val SAVE_DELAY_MILLIS = 400L
