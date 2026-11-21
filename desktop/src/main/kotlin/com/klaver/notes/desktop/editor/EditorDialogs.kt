package com.klaver.notes.desktop.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseSearchField
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTextField
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.clear
import com.klaver.notes.desktop.resources.display_text
import com.klaver.notes.desktop.resources.edit_link
import com.klaver.notes.desktop.resources.empty_note
import com.klaver.notes.desktop.resources.link
import com.klaver.notes.desktop.resources.save
import com.klaver.notes.desktop.resources.search
import com.klaver.notes.desktop.resources.select_note
import com.klaver.notes.shared.model.NoteType
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val LINK_TEXT_FIELD_TAG = "link-text"
const val LINK_URL_FIELD_TAG = "link-url"
const val NOTE_PICKER_TAG = "note-picker-"

/**
 * What the link dialog changes: a new link in place of the selection ([link] `null`) or an existing
 * link; [url] is the address shown at first (for a new link, the one copied, if any).
 */
data class LinkRequest(val link: StyleRun?, val text: String, val url: String)

/**
 * The dialog of a link, as the one of Notes Android ("Edit link"): the text shown and the address
 * (not for a link to a note, which keeps its note); "Clear" removes an existing link to a web
 * address.
 */
@Composable
internal fun LinkDialog(
    request: LinkRequest,
    onSave: (text: String, url: String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(request.text) }
    var url by remember { mutableStateOf(request.url) }
    val isNoteUrl = request.url.isNoteUrl()
    val focus = remember { FocusRequester() }
    val canSave = url.isNotBlank()
    ArdoiseDialog(
        title = stringResource(Res.string.edit_link),
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(Res.string.save),
        onConfirm = { if (canSave) onSave(text, url.trim()) },
        confirmEnabled = canSave,
        neutralLabel =
            if (request.link != null && !isNoteUrl) stringResource(Res.string.clear) else null,
        onNeutral = onClear,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space4)) {
            ArdoiseTextField(
                value = text,
                onValueChange = { text = it },
                label = stringResource(Res.string.display_text),
                fieldModifier =
                    Modifier.testTag(LINK_TEXT_FIELD_TAG)
                        .then(if (isNoteUrl) Modifier.focusRequester(focus) else Modifier),
                onImeAction = { if (canSave) onSave(text, url.trim()) },
            )
            if (!isNoteUrl) {
                ArdoiseTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = stringResource(Res.string.link),
                    fieldModifier = Modifier.testTag(LINK_URL_FIELD_TAG).focusRequester(focus),
                    onImeAction = { if (canSave) onSave(text, url.trim()) },
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out yet
        }
    }
}

/**
 * "Link note" (`PickNoteActivity` of Android, as a dialog): the notes and the archived notes, never
 * a hidden one nor the note of the editor ([exclude]), filtered by a search; [onPick] gets the note
 * chosen.
 */
@Composable
internal fun NotePickerDialog(
    model: MainModel,
    exclude: String?,
    onPick: (StoredNote) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val notes by remember(query) { model.notesToLink(query) }.collectAsState(emptyList())
    val shown = notes.filter { it.id != exclude }
    val emptyTitle = stringResource(Res.string.empty_note)
    ArdoiseDialog(title = stringResource(Res.string.select_note), onDismissRequest = onDismiss) {
        ArdoiseSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(Res.string.search),
        )
        LazyColumn(
            modifier =
                Modifier.padding(top = ArdoiseDimens.space2)
                    .heightIn(max = PICKER_HEIGHT)
                    .fillMaxWidth()
        ) {
            items(shown, key = { it.id }) { stored ->
                val note = stored.note
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = ArdoiseDimens.touchMin)
                            .clip(ArdoiseShapes.small)
                            .clickable(role = Role.Button) { onPick(stored) }
                            .testTag(NOTE_PICKER_TAG + stored.id)
                            .padding(horizontal = ArdoiseDimens.space2),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
                ) {
                    Icon(
                        if (note.type == NoteType.LIST) NotesIcons.Checkbox
                        else NotesIcons.Notebook,
                        contentDescription = null,
                        tint = ArdoiseTheme.colors.inkSecondary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title.ifBlank { note.preview().ifBlank { emptyTitle } },
                            style = ArdoiseTheme.textStyles.body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (note.title.isNotBlank() && note.preview().isNotBlank()) {
                            Text(
                                text = note.preview(),
                                style = ArdoiseTheme.textStyles.subtext,
                                color = ArdoiseTheme.colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The first line of the text (or the first item) of a note. */
private fun com.klaver.notes.shared.model.Note.preview(): String =
    when (type) {
        NoteType.NOTE,
        NoteType.DOCUMENT -> body.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
        NoteType.LIST -> items.firstOrNull { it.body.isNotBlank() }?.body.orEmpty().trim()
    }

private val PICKER_HEIGHT = 360.dp
