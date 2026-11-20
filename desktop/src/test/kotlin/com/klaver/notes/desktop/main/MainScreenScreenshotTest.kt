package com.klaver.notes.desktop.main

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.shared.model.NoteType
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the main window at its size when it opens, on the sample notes, in French, in the light
 * and dark themes (desktop/src/screenshots/Main_*): `./gradlew :desktop:recordRoborazziJvm` records
 * them, `./gradlew :desktop:verifyRoborazziJvm` compares.
 */
@OptIn(ExperimentalTestApi::class)
class MainScreenScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var defaultZone: TimeZone
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        defaultZone = TimeZone.getDefault()
        Locale.setDefault(Locale.FRANCE)
        // The time of the reminder of a card (sous-étape 17) doesn't depend on the computer
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        data.close()
    }

    private val meeting = MainTestData.id("Réunion d'équipe")
    private val shopping = MainTestData.id("Courses de la semaine")

    @Test fun notesLight() = capture("Main_notes_light", dark = false, waitFor = meeting)

    @Test fun notesDark() = capture("Main_notes_dark", dark = true, waitFor = meeting)

    @Test
    fun listsLight() =
        capture("Main_lists_light", dark = false, waitFor = shopping) {
            it.selectType(NoteType.LIST)
        }

    @Test
    fun listsDark() =
        capture("Main_lists_dark", dark = true, waitFor = shopping) { it.selectType(NoteType.LIST) }

    /** A label: its notes (images, files), then its archived note. */
    @Test
    fun labelLight() =
        capture("Main_label_light", dark = false, waitFor = MainTestData.id("Week-end à la mer")) {
            it.navigate(Screen.LabelNotes(SampleData.LABEL_TRAVEL))
        }

    @Test
    fun selectionLight() =
        capture(
            "Main_selection_light",
            dark = false,
            waitFor = meeting,
            afterLoad = {
                it.toggleSelection(meeting)
                it.toggleSelection(MainTestData.id("Lectures"))
            },
        )

    @Test
    fun selectionDark() =
        capture(
            "Main_selection_dark",
            dark = true,
            waitFor = meeting,
            afterLoad = { it.toggleSelection(MainTestData.id("Week-end à la mer")) },
        )

    @Test
    fun searchDark() =
        capture("Main_search_dark", dark = true, waitFor = MainTestData.id("Travaux du jardin")) {
            it.setKeyword("jardin")
        }

    @Test
    fun archivedLight() =
        capture(
            "Main_archived_light",
            dark = false,
            waitFor = MainTestData.id("Déclaration d'impôts 2025"),
        ) {
            it.open(Screen.Archived)
        }

    @Test
    fun binDark() =
        capture("Main_bin_dark", dark = true, waitFor = MainTestData.id("Brouillon à jeter")) {
            it.open(Screen.Deleted)
        }

    /** One column ("List" of "View and sort"), the date of the sort on the cards. */
    @Test
    fun oneColumnLight() =
        capture("Main_one_column_light", dark = false, waitFor = meeting) {
            it.setView(NotesView.LIST)
            it.display.value = it.display.value.copy(cards = CardOptions(showDate = true))
        }

    /** The narrowest window: one column. */
    @Test
    fun narrowWindowDark() =
        capture("Main_narrow_dark", dark = true, waitFor = meeting, width = NARROW_WIDTH)

    /**
     * The narrowest window, a note open and the list in front of it: the row of the tabs, at the
     * top of the folded menu, gives the editor back.
     */
    @Test
    fun narrowWindowWithTabsLight() =
        capture(
            "Main_narrow_tabs_light",
            dark = false,
            waitFor = meeting,
            width = NARROW_WIDTH,
            then = {
                onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
                awaitTag(EDITOR_TITLE_TAG)
                onNodeWithTag(NavigationTags.NOTES).performClick()
                awaitCard(meeting)
            },
        )

    /** The same, the editor in front: the row of the tabs is the one selected. */
    @Test
    fun narrowWindowWithTheEditorDark() =
        capture(
            "Main_narrow_tabs_editor_dark",
            dark = true,
            waitFor = meeting,
            width = NARROW_WIDTH,
            then = {
                onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
                awaitTag(EDITOR_TITLE_TAG)
            },
        )

    @Test
    fun labelsLight() =
        capture("Main_labels_light", dark = false, waitFor = null) { it.open(Screen.Labels) }

    @Test
    fun labelsDark() =
        capture("Main_labels_dark", dark = true, waitFor = null) { it.open(Screen.Labels) }

    /** The labels of the menu folded to their header (the one of the screen shown stays). */
    @Test
    fun labelsFoldedLight() =
        capture(
            "Main_labels_folded_light",
            dark = false,
            waitFor = MainTestData.id("Week-end à la mer"),
            setUp = {
                it.settings.set(AppSettings.LabelsFolded, true)
                it.navigate(Screen.LabelNotes(SampleData.LABEL_TRAVEL))
            },
        )

    /** The menu of a label of the menu (right click). */
    @Test
    fun labelMenuDark() =
        capture(
            "Main_label_menu_dark",
            dark = true,
            waitFor = meeting,
            then = {
                onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_IDEAS)
                    .performMouseInput { rightClick() }
                awaitText("Renommer")
            },
        )

    private fun capture(
        name: String,
        dark: Boolean,
        waitFor: String?,
        width: Int = WINDOW_WIDTH,
        afterLoad: (MainModel) -> Unit = {},
        then: ComposeUiTest.() -> Unit = {},
        setUp: (MainModel) -> Unit = {},
    ) =
        runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
            val model = showMainWindow(data, darkTheme = dark, setUp = setUp)
            if (waitFor != null) awaitCard(waitFor)
            else waitUntil(timeoutMillis = TIMEOUT) { model.labels.value.isNotEmpty() }
            runOnIdle { afterLoad(model) }
            then()
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private companion object {
        const val NARROW_WIDTH = 420
    }
}
