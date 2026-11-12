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
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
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

    /** A note of the default colour, the "Aa" panel open on a selected word. */
    @Test
    fun formattingLight() =
        capture("Editor_formatting_light", dark = false, open = MainTestData.id("Lectures")) {
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0, 7))
            onNodeWithContentDescription("Mise en forme").performClick()
        }

    /** The same panel in the dark theme, without a selection: its explanation and "Select word". */
    @Test
    fun formattingDark() =
        capture("Editor_formatting_dark", dark = true, open = meeting) {
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(3))
            onNodeWithContentDescription("Mise en forme").performClick()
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

    private fun capture(
        name: String,
        dark: Boolean,
        open: String?,
        width: Int = WINDOW_WIDTH,
        then: ComposeUiTest.() -> Unit = {},
    ) =
        runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
            showEditorWindow(data, darkTheme = dark) { model -> openNote(model, open) }
            awaitTag(EDITOR_TITLE_TAG)
            then()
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
