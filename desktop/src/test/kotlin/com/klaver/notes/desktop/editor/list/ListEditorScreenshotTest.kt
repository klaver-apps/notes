package com.klaver.notes.desktop.editor.list

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.editor.EDITOR_CONTENT_TAG
import com.klaver.notes.desktop.editor.EDITOR_SEARCH_FIELD_TAG
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.shared.model.NoteColor
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the editor of the lists (desktop/src/screenshots/List_*), in French, light and dark:
 * `./gradlew :desktop:recordRoborazziJvm` records them. Compare with the lists of Android:
 * android/src/screenshots/ScreenshotTests/redesign_light/11_editor_list*.png and
 * android/src/screenshots/EditListCheckedSubtasksTest/.
 */
@OptIn(ExperimentalTestApi::class)
class ListEditorScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData(empty = true)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    /**
     * As it opens: the checked subtasks folded under their toggle, the checked section collapsed.
     */
    @Test fun listLight() = capture("List_light", dark = false)

    /** On a coloured note, in the dark theme. */
    @Test fun listDark() = capture("List_colored_dark", dark = true, color = NoteColor.SAND.light)

    /** The checked subtasks unfolded, the checked section expanded with its actions. */
    @Test
    fun unfoldedLight() =
        capture("List_unfolded_light", dark = false) {
            onNodeWithTag(LIST_CHECKED_SUBTASKS_TAG + ListIds.EGGS).performClick()
            onNodeWithTag(LIST_CHECKED_HEADER_TAG).performScrollTo().performClick()
            onNodeWithTag(LIST_ROW_TAG + ListIds.GRAINS).performScrollTo()
        }

    @Test
    fun unfoldedDark() =
        capture("List_unfolded_dark", dark = true) {
            onNodeWithTag(LIST_CHECKED_SUBTASKS_TAG + ListIds.EGGS).performClick()
            onNodeWithTag(LIST_CHECKED_HEADER_TAG).performScrollTo().performClick()
            onNodeWithTag(LIST_ROW_TAG + ListIds.GRAINS).performScrollTo()
        }

    /**
     * Items in progress (`design/listes-en-cours-plan.md`): "Lait" since 9:40 (its task "Marché"
     * shown in progress by it), "Appeler la banque" since yesterday, "Comté" at an unknown time (no
     * "since"); "Tomates" checked, started before. Compare with
     * android/src/screenshots/EditListInProgressTest/.
     */
    @Test
    fun inProgressLight() = capture("List_in_progress_light", dark = false, note = inProgress())

    @Test fun inProgressDark() = capture("List_in_progress_dark", dark = true, note = inProgress())

    private fun inProgress(): com.klaver.notes.shared.model.Note {
        // On the clock of the editor (the "now" of the tests), whatever the day of the run
        val now = data.now
        val today940 =
            java.util.Calendar.getInstance()
                .apply {
                    timeInMillis = now
                    set(java.util.Calendar.HOUR_OF_DAY, 9)
                    set(java.util.Calendar.MINUTE, 40)
                }
                .timeInMillis
        val yesterday = now - 24 * 60 * 60 * 1000L
        val note = listNote()
        return note.copy(
            items =
                note.items.map {
                    when (it.body) {
                        "Lait" -> it.copy(startedTimestamp = today940)
                        "Appeler la banque" -> it.copy(startedTimestamp = yesterday)
                        "Comté" -> it.copy(startedTimestamp = 0)
                        "Tomates" -> it.copy(startedTimestamp = 10)
                        else -> it
                    }
                }
        )
    }

    /** A task folded over its subtasks: their number on a badge. */
    @Test
    fun taskFoldedLight() =
        capture("List_task_folded_light", dark = false) {
            onNodeWithTag(LIST_FOLD_TAG + ListIds.MARKET).performClick()
        }

    /** An item written: its handle and its delete button shown. */
    @Test
    fun focusedLight() =
        capture("List_focused_light", dark = false) {
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK).performClick()
        }

    /** A task with subtasks being dragged: the subtasks folded, the others slid aside. */
    @Test
    fun draggingLight() =
        capture("List_dragging_light", dark = false) {
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.MARKET).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 30f))
                moveBy(Offset(0f, 60f))
            }
        }

    /**
     * A task dragged right where it is (moved up or down, it stays a task: 17f): it would land as a
     * subtask of the task above.
     */
    @Test
    fun draggingIndentedDark() =
        capture("List_dragging_indented_dark", dark = true) {
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.BANK).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 12f))
                moveBy(Offset(40f, -8f))
            }
        }

    /** The search in a list: its occurrences in the items, the checked ones too. */
    @Test
    fun searchLight() =
        capture("List_search_light", dark = false) {
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK).performClick()
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.F) }
            }
            onNodeWithTag(EDITOR_SEARCH_FIELD_TAG).performTextInput("ai")
        }

    /**
     * Scrolled down: the progress under the title out of view, in the toolbar (as the top bar of
     * Android), and the scrollbar of the note.
     */
    @Test
    fun scrolledLight() =
        capture("List_scrolled_light", dark = false) {
            onNodeWithTag(EDITOR_CONTENT_TAG).performSemanticsAction(SemanticsActions.ScrollBy) {
                it(0f, 300f)
            }
        }

    /** The narrowest window. */
    @Test fun narrowLight() = capture("List_narrow_light", dark = false, width = NARROW_WIDTH)

    private fun capture(
        name: String,
        dark: Boolean,
        color: String = com.klaver.notes.shared.model.Note.COLOR_DEFAULT,
        width: Int = WINDOW_WIDTH,
        note: com.klaver.notes.shared.model.Note = listNote(color),
        then: ComposeUiTest.() -> Unit = {},
    ) =
        runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
            openList(data, note, darkTheme = dark)
            then()
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private companion object {
        const val NARROW_WIDTH = 420
    }
}
