package com.klaver.notes.desktop.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseTab
import com.klaver.notes.desktop.ardoise.ArdoiseTabBar
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.editor.document.DocumentViewer
import com.klaver.notes.desktop.editor.document.ViewerMode
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.noteColor
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_close_tab
import com.klaver.notes.desktop.resources.empty_list
import com.klaver.notes.desktop.resources.empty_note
import com.klaver.notes.desktop.resources.new_list
import com.klaver.notes.desktop.resources.new_note
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteType
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests: the bar of the tabs, a tab, the tab shown. */
const val EDITOR_TAB_BAR_TAG = "editor-tabs"
const val EDITOR_TAB_TAG = "editor-tab"
const val EDITOR_ACTIVE_TAB_TAG = "editor-tab-active"

/**
 * The panel of the editor (new design, sous-étape 06): the bar of the tabs of the notes open
 * ([MainModel.editors]), then the editor of the tab [shown]. A click on a tab shows it (the one
 * left is saved), its "×" closes it. The tab shown has the colour of its note, as the editor under
 * it.
 */
@Composable
fun EditorPane(model: MainModel, shown: EditorTab, attachments: NoteAttachments?) {
    Column(modifier = Modifier.fillMaxSize()) {
        EditorTabBar(model, shown)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            key(shown.key) {
                // What the fields read from the clipboard is a paste: it keeps its aliases of
                // arrows, which typing turns into arrows
                val clipboard = LocalClipboard.current
                val watched =
                    remember(clipboard) { PasteWatchingClipboard(clipboard, shown.state.pastes) }
                CompositionLocalProvider(LocalClipboard provides watched) {
                    // A document: its viewer (sous-étape 18 of archive/document-scanning)
                    if (shown.viewer != null) DocumentViewer(model, shown)
                    else NoteEditor(model, shown, attachments)
                }
            }
        }
    }
}

@Composable
private fun EditorTabBar(model: MainModel, shown: EditorTab) {
    val tabs by model.editors.tabs.collectAsState()
    val colors = ArdoiseTheme.colors
    ArdoiseTabBar(modifier = Modifier.testTag(EDITOR_TAB_BAR_TAG)) {
        tabs.forEachIndexed { index, tab ->
            // Each tab reads its note: it follows what is typed and what the database receives
            val note = tab.note
            val title = tabTitle(note, isNew = tab.noteId == null)
            val selected = tab.key == shown.key
            val closeLabel = stringResource(Res.string.desktop_close_tab, title)
            ArdoiseTab(
                title = title,
                icon =
                    when {
                        note.type == NoteType.LIST -> ArdoiseIcons.Checklist
                        // A document being edited takes the icon of a pencil (design P2)
                        tab.viewer?.shownMode == ViewerMode.EDIT -> NotesIcons.Edit
                        note.type == NoteType.DOCUMENT -> NotesIcons.Document
                        else -> NotesIcons.Notebook
                    },
                selected = selected,
                onSelect = { model.editors.activate(tab) },
                onClose = { model.editors.close(tab) },
                closeLabel = closeLabel,
                closeTooltip =
                    if (selected) withShortcut(closeLabel, shortcut("W")) else closeLabel,
                containerColor = noteColor(note.color, colors.isDark, colors.surface),
                // Its colour kept, darker, when the tab is not shown (P11 of 21c)
                colored = note.color != Note.COLOR_DEFAULT,
                first = index == 0,
                modifier =
                    Modifier.testTag(if (selected) EDITOR_ACTIVE_TAB_TAG else EDITOR_TAB_TAG),
            )
        }
    }
}

/**
 * The name of a tab: the title of its note, else its first line (the first item of a list), else
 * "New note" for a note not created yet and "Empty note" for one without text (as its card).
 */
@Composable
internal fun tabTitle(note: Note, isNew: Boolean): String {
    note.title
        .trim()
        .takeIf { it.isNotEmpty() }
        ?.let {
            return it
        }
    val firstLine =
        if (note.type == NoteType.LIST) note.items.firstOrNull { it.body.isNotBlank() }?.body
        else note.body.lineSequence().firstOrNull { it.isNotBlank() }
    firstLine?.trim()?.let {
        return it
    }
    val list = note.type == NoteType.LIST
    return stringResource(
        when {
            isNew && list -> Res.string.new_list
            isNew -> Res.string.new_note
            list -> Res.string.empty_list
            else -> Res.string.empty_note
        }
    )
}
