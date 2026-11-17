package com.klaver.notes.desktop.reminders

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.showEditorWindow
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.ReminderFilter
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_reminder
import com.klaver.notes.desktop.resources.desktop_choose_date
import com.klaver.notes.desktop.resources.desktop_repetition_custom_choice
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the reminders (sous-étape 17), in French, light and dark (desktop/src/screenshots/
 * Reminders_*): the screen of the reminders, the reminder of a note in its editor, its dialogs.
 * Compared with `android/src/screenshots/ScreenshotTests/redesign_light/06_reminders.png`.
 */
@OptIn(ExperimentalTestApi::class)
class RemindersScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var defaultZone: TimeZone
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        defaultZone = TimeZone.getDefault()
        Locale.setDefault(Locale.FRANCE)
        TimeZone.setDefault(PARIS)
        data = MainTestData()
        data.addReminderNotes()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        data.close()
    }

    private val dentist = MainTestData.id("Rendez-vous dentiste")

    @Test
    fun upcomingLight() = screen("Reminders_upcoming_light", dark = false, ReminderFilter.UPCOMING)

    @Test
    fun upcomingDark() = screen("Reminders_upcoming_dark", dark = true, ReminderFilter.UPCOMING)

    @Test fun allLight() = screen("Reminders_all_light", dark = false, ReminderFilter.ALL)

    /** The editor of a note with reminders: its chip under the title. */
    @Test fun editorChipLight() = editor("Reminders_editor_light", dark = false)

    /** The reminders of the note (the chip clicked). */
    @Test
    fun noteRemindersDark() =
        editor("Reminders_note_dialog_dark", dark = true) {
            onNodeWithTag(REMINDER_CHIP_TAG).performClick()
            awaitTag(REMINDER_ROW_TAG + 1)
        }

    /** A new reminder: the date typed or picked, the time, the repetition. */
    @Test
    fun newReminderLight() =
        editor("Reminders_new_light", dark = false) {
            onNodeWithTag(REMINDER_CHIP_TAG).performClick()
            onNodeWithText(runBlocking { getString(Res.string.add_reminder) }).performClick()
            awaitTag(REMINDER_REPETITION_TAG)
        }

    /**
     * The calendar of the date field, in its popover (captured alone: it is a popup), on a month
     * far from the real today (the calendar marks it).
     */
    @Test
    fun calendarDark() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showEditorWindow(data, darkTheme = true) {
                it.openNote(runBlocking { data.database.note(dentist) }!!)
            }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(REMINDER_CHIP_TAG).performClick()
            onNodeWithText(runBlocking { getString(Res.string.add_reminder) }).performClick()
            onNodeWithTag(REMINDER_DATE_TAG).performTextReplacement("15/05/2030")
            onNodeWithContentDescription(runBlocking { getString(Res.string.desktop_choose_date) })
                .performClick()
            awaitTag(REMINDER_CALENDAR_TAG)
            onNodeWithTag(REMINDER_CALENDAR_TAG).captureRoboImage("Reminders_calendar_dark.png")
        }

    /** A custom repetition: every 2 weeks. */
    @Test
    fun customRepetitionDark() =
        editor("Reminders_custom_dark", dark = true) {
            onNodeWithTag(REMINDER_CHIP_TAG).performClick()
            onNodeWithText(runBlocking { getString(Res.string.add_reminder) }).performClick()
            onNodeWithTag(REMINDER_REPETITION_TAG).performClick()
            onNodeWithText(runBlocking { getString(Res.string.desktop_repetition_custom_choice) })
                .performClick()
            onNodeWithTag(REMINDER_VALUE_TAG).performTextReplacement("2")
            onNodeWithTag(REMINDER_UNIT_TAG).performClick()
            onNodeWithText("Semaines").performClick()
        }

    private fun screen(name: String, dark: Boolean, filter: ReminderFilter) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data, darkTheme = dark) {
                it.navigate(Screen.Reminders)
                it.reminderFilter.value = filter
            }
            awaitTag(REMINDER_NOTE_ROW_TAG + dentist)
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun editor(name: String, dark: Boolean, then: ComposeUiTest.() -> Unit = {}) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showEditorWindow(data, darkTheme = dark) {
                it.openNote(runBlocking { data.database.note(dentist) }!!)
            }
            awaitTag(EDITOR_TITLE_TAG)
            awaitTag(REMINDER_CHIP_TAG)
            then()
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }
}
