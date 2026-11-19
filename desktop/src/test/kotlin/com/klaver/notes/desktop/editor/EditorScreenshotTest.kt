package com.klaver.notes.desktop.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteType
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the editor at the size of the window when it opens, on the sample notes, in French, in
 * the light and dark themes (desktop/src/screenshots/Editor_*): `./gradlew
 * :desktop:recordRoborazziJvm` records them, `./gradlew :desktop:verifyRoborazziJvm` compares.
 * Compare with the editor of Android: the images 10 to 16 of
 * android/src/screenshots/ScreenshotTests/redesign_light (and _dark).
 */
@OptIn(ExperimentalTestApi::class)
class EditorScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private val meeting = MainTestData.id("Réunion d'équipe")

    /** A coloured note with every kind of formatting, its labels, pinned. */
    @Test fun noteLight() = capture("Editor_note_light", dark = false, open = meeting)

    @Test fun noteDark() = capture("Editor_note_dark", dark = true, open = meeting)

    /** A note of the default colour, a word made bold by the toolbar: its button is on. */
    @Test
    fun formattingLight() =
        capture("Editor_formatting_light", dark = false, open = MainTestData.id("Lectures")) {
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0, 7))
            onNodeWithContentDescription("Gras (Ctrl+B)").performClick()
        }

    /** The menu of the toolbar (⋮), with the colours of the window on a coloured note. */
    @Test
    fun menuDark() =
        capture("Editor_menu_dark", dark = true, open = meeting) {
            onNodeWithContentDescription("Plus d’options").performClick()
        }

    /** "Attach…" of the toolbar: its menu. */
    @Test
    fun attachLight() =
        capture("Editor_attach_light", dark = false, open = meeting) {
            onNodeWithContentDescription("Joindre…").performClick()
        }

    /** Three notes open: their tabs, the one shown of the colour of its note. */
    @Test fun tabsLight() = tabs("Editor_tabs_light", dark = false)

    @Test fun tabsDark() = tabs("Editor_tabs_dark", dark = true)

    private fun tabs(name: String, dark: Boolean) =
        capture(name, dark = dark, open = MainTestData.id("Lectures")) { model ->
            val others =
                listOf(MainTestData.id("Courses de la semaine"), meeting).map {
                    runBlocking { data.database.note(it) }!!
                }
            runOnUiThread { others.forEach { model.openNote(it) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 3 }
        }

    /** The cursor in a link: its bubble. */
    @Test
    fun linkLight() =
        capture("Editor_link_light", dark = false, open = meeting) {
            val body = runBlocking { data.database.note(meeting) }!!.note.body
            val start = body.indexOf("https://")
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(start + 8))
        }

    /** The row of the colours of the note. */
    @Test
    fun colorsDark() =
        capture("Editor_colors_dark", dark = true, open = meeting) {
            onNodeWithContentDescription("Modifier la couleur").performClick()
        }

    /** The row of the colours in the narrowest window: on two lines, every colour shown. */
    @Test
    fun colorsNarrowLight() =
        capture("Editor_colors_narrow_light", dark = false, open = meeting, width = NARROW_WIDTH) {
            onNodeWithContentDescription("Modifier la couleur").performClick()
        }

    /** The search in the note, its occurrences shown. */
    @Test
    fun searchLight() =
        capture("Editor_search_light", dark = false, open = MainTestData.id("Lectures")) {
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.F) }
            }
            onNodeWithTag(EDITOR_SEARCH_FIELD_TAG).performTextInput("défiler")
            onNodeWithTag(EDITOR_SEARCH_FIELD_TAG).performKeyInput { pressKey(Key.Enter) }
        }

    /** A new note: its fields empty. */
    @Test fun newNoteLight() = capture("Editor_new_light", dark = false, open = null)

    /** A list of the sample notes (its editor: the sous-étape 11, images List_*). */
    @Test
    fun listDark() =
        capture("Editor_list_dark", dark = true, open = MainTestData.id("Courses de la semaine"))

    /** The narrowest window. */
    @Test
    fun narrowLight() =
        capture("Editor_narrow_light", dark = false, open = meeting, width = NARROW_WIDTH)

    /** A very long title (30 sp) wraps in the narrowest panel, in the light and dark themes. */
    @Test fun longTitleNarrowLight() = longTitle("Editor_long_title_narrow_light", dark = false)

    @Test fun longTitleNarrowDark() = longTitle("Editor_long_title_narrow_dark", dark = true)

    private fun longTitle(name: String, dark: Boolean) {
        val id = runBlocking {
            data.database
                .createNote(
                    Note(
                        title =
                            "Un titre très long qui doit passer à la ligne proprement dans un " +
                                "panneau étroit",
                        body = "Le texte de la note commence ici.",
                    )
                )
                .id
        }
        capture(name, dark = dark, open = id, width = NARROW_WIDTH)
    }

    private fun capture(
        name: String,
        dark: Boolean,
        open: String?,
        width: Int = WINDOW_WIDTH,
        then: ComposeUiTest.(MainModel) -> Unit = {},
    ) =
        runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
            val model = showEditorWindow(data, darkTheme = dark) { openNote(it, open) }
            awaitTag(EDITOR_TITLE_TAG)
            then(model)
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun openNote(model: MainModel, id: String?) {
        if (id == null) {
            model.newNote(NoteType.NOTE)
            return
        }
        val stored = runBlocking { data.database.note(id) }!!
        model.openNote(stored)
    }

    private companion object {
        const val NARROW_WIDTH = 420
    }
}
