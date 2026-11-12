package com.klaver.notes.desktop.editor.list

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.FakeClipboard
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.showEditorWindow
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.runBlocking

/**
 * The list of the tests of the screen, as the lists of the tests of Android
 * (`EditListCheckedSubtasksTest`, the redesign images): a task with unchecked and checked subtasks,
 * a task alone, a task with a subtask, and two checked tasks (one with a checked subtask).
 */
internal fun listNote(color: String = Note.COLOR_DEFAULT): Note =
    Note(
        type = NoteType.LIST,
        title = "Courses",
        color = color,
        labels = listOf("Maison"),
        timestamp = 1_000,
        modifiedTimestamp = 2_000,
        items =
            listOf(
                NoteItem("Marché"),
                NoteItem("Lait", isChild = true),
                NoteItem("Pain", isChild = true),
                NoteItem("Œufs", checked = true, isChild = true, checkedTimestamp = 20),
                NoteItem("Beurre", checked = true, isChild = true, checkedTimestamp = 10),
                NoteItem("Tomates", checked = true, checkedTimestamp = 30),
                NoteItem("Appeler la banque"),
                NoteItem("Fromage"),
                NoteItem("Comté", isChild = true),
                NoteItem("Café", checked = true, checkedTimestamp = 40),
                NoteItem("Grains", checked = true, isChild = true, checkedTimestamp = 40),
            ),
    )

/** The identities the editor gives to the items of [listNote] (unchecked first, then checked). */
internal object ListIds {
    const val MARKET = 0
    const val MILK = 1
    const val BREAD = 2
    const val EGGS = 3
    const val BUTTER = 4
    const val BANK = 5
    const val CHEESE = 6
    const val COMTE = 7
    const val TOMATOES = 8
    const val COFFEE = 9
    const val GRAINS = 10
}

/**
 * Creates [note] in the database of [data], opens it in the editor; returns the model and its
 * identity.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openList(
    data: MainTestData,
    note: Note = listNote(),
    darkTheme: Boolean = false,
    clipboard: FakeClipboard = FakeClipboard(),
): Pair<MainModel, String> {
    val id = runBlocking { data.database.createNote(note).id }
    val model =
        showEditorWindow(data, darkTheme = darkTheme, clipboard = clipboard) { model ->
            model.openNote(runBlocking { data.database.note(id) }!!)
        }
    awaitTag(EDITOR_TITLE_TAG)
    awaitTag(LIST_TAG)
    return Pair(model, id)
}

/** The items of the note [id] in the database. */
internal fun MainTestData.items(id: String): List<NoteItem> =
    runBlocking { database.note(id) }!!.note.items

/** The texts of the items of the note [id], "x" before a checked one, ">" before a subtask. */
internal fun MainTestData.itemTexts(id: String): List<String> =
    items(id).map { (if (it.checked) "x" else "") + (if (it.isChild) ">" else "") + it.body }

/** Whether a node tagged [tag] is shown. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.isShown(tag: String): Boolean =
    onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/** Waits until the note [id] has [texts] (see [itemTexts]) in the database. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitItems(data: MainTestData, id: String, vararg texts: String) {
    try {
        waitUntil(timeoutMillis = TIMEOUT) { data.itemTexts(id) == texts.toList() }
    } catch (e: Throwable) {
        throw AssertionError("expected ${texts.toList()}, saved ${data.itemTexts(id)}", e)
    }
}
