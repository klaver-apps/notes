package com.klaver.notes.desktop.reminders

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.showEditorWindow
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.ReminderFilter
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_reminder
import com.klaver.notes.desktop.resources.add_reminder
import com.klaver.notes.desktop.resources.daily
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.elapsed
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.save
import com.klaver.notes.desktop.resources.this_week
import com.klaver.notes.desktop.resources.today
import com.klaver.notes.desktop.resources.tomorrow
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The reminders in the window (sous-étape 17), with the mouse, rendered off screen: the screen of
 * the reminders and its filters, the reminder of a note in its editor, adding, editing and deleting
 * one.
 */
@OptIn(ExperimentalTestApi::class)
class RemindersScreenTest {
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
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        data.close()
    }

    private fun text(resource: StringResource) = runBlocking { getString(resource) }

    private val dentist = MainTestData.id("Rendez-vous dentiste")

    private fun note(id: String): Note = runBlocking { data.database.note(id) }!!.note

    @Test
    fun theChipShowsTheRemindersByPeriodAndARowOpensItsNote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val ids = data.addReminderNotes()
            val model = showMainWindow(data)
            onNodeWithText(text(Res.string.reminders)).performClick()
            awaitTag(REMINDER_NOTE_ROW_TAG + dentist)
            assertEquals(Screen.Reminders, model.screen.value)
            // Upcoming: today, tomorrow, this week (titles in capitals); not the past one
            listOf(Res.string.today, Res.string.tomorrow, Res.string.this_week).forEach {
                awaitText(text(it).uppercase())
            }
            assertTrue(rows().containsAll(listOf(ids.getValue("Appeler le plombier"), dentist)))
            assertTrue(ids.getValue("Rendre les livres") !in rows())
            // Elapsed: the past one only
            onNodeWithText(text(Res.string.elapsed)).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                rows() == listOf(ids.getValue("Rendre les livres"))
            }
            assertEquals(ReminderFilter.ELAPSED, model.reminderFilter.value)
            onNodeWithTag(REMINDER_NOTE_ROW_TAG + ids.getValue("Rendre les livres")).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value?.noteId == ids.getValue("Rendre les livres")
            }
            awaitTag(REMINDER_CHIP_TAG)
        }

    private fun androidx.compose.ui.test.ComposeUiTest.rows(): List<String> =
        onAllNodes(hasTagPrefix(REMINDER_NOTE_ROW_TAG)).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.removePrefix(REMINDER_NOTE_ROW_TAG)
        }

    @Test
    fun theChipOfTheEditorAddsAndDeletesReminders() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val before = note(dentist)
            showEditorWindow(data) { open(it, dentist) }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(REMINDER_CHIP_TAG).performClick()
            awaitTag(REMINDER_ROW_TAG + 0)
            awaitTag(REMINDER_ROW_TAG + 1)
            onNodeWithText(text(Res.string.add_reminder)).performClick()
            // The next hour, daily
            onNodeWithTag(REMINDER_REPETITION_TAG).performClick()
            onNodeWithText(text(Res.string.daily)).performClick()
            onNodeWithText(text(Res.string.save)).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { note(dentist).reminders.size == 3 }
            val added = note(dentist).reminders.last()
            assertEquals(2L, added.id)
            assertEquals(data.at(0, 11), added.dateTime)
            assertEquals(NoteRepetition(1, RepetitionUnit.DAYS), added.repetition)
            // Back to the list: the first one deleted, after a question
            awaitTag(REMINDER_ROW_TAG + 2)
            onNodeWithContentDescriptionInRow(0, text(Res.string.delete))
            onNodeWithText(text(Res.string.delete)).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { note(dentist).reminders.size == 2 }
            assertEquals(listOf(1L, 2L), note(dentist).reminders.map { it.id })
            // The reminders don't date the note (Android: updateReminders)
            assertEquals(before.modifiedTimestamp, note(dentist).modifiedTimestamp)
        }

    /** Clicks the button [description] of the reminder [id] in the list of a note. */
    private fun androidx.compose.ui.test.ComposeUiTest.onNodeWithContentDescriptionInRow(
        id: Long,
        description: String,
    ) {
        onNode(
                androidx.compose.ui.test.hasContentDescription(description) and
                    androidx.compose.ui.test.hasAnyAncestor(
                        androidx.compose.ui.test.hasTestTag(REMINDER_ROW_TAG + id)
                    )
            )
            .performClick()
    }

    @Test
    fun theMenuOfANoteWithoutReminderOpensANewOne() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val meeting = MainTestData.id("Réunion d'équipe")
            showEditorWindow(data) { open(it, meeting) }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText(text(Res.string.action_reminder)).performClick()
            awaitText(text(Res.string.add_reminder))
            onNodeWithText(text(Res.string.save)).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { note(meeting).reminders.isNotEmpty() }
            assertEquals(data.at(0, 11), note(meeting).reminders.single().dateTime)
            // Saved, the dialog closes and the chip shows the reminder
            awaitTag(REMINDER_CHIP_TAG)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(hasTagPrefix(REMINDER_ROW_TAG)).fetchSemanticsNodes().isEmpty()
            }
        }

    private fun hasTagPrefix(prefix: String) =
        SemanticsMatcher("tag $prefix…") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
        }

    private fun open(model: MainModel, id: String) {
        model.openNote(runBlocking { data.database.note(id) }!!)
    }
}
