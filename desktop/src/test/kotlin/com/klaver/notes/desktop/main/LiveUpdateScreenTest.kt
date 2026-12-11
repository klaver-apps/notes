package com.klaver.notes.desktop.main

import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.data.NotesWriter
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.EDITOR_ACTIVE_TAB_TAG
import com.klaver.notes.desktop.editor.EDITOR_DATES_TAG
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.sync.DeviceRow
import com.klaver.notes.desktop.sync.SyncProblem
import com.klaver.notes.desktop.sync.formatPercent
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.engine.SyncAmount
import com.klaver.notes.shared.transport.DeviceKind
import io.github.takahirom.roborazzi.captureRoboImage
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * New design, sous-étape 08: the window follows the database and the synchronisation by itself,
 * rendered off screen on the sample notes, in French. The phone is played by writes of another
 * origin (what the synchronisation does to the database of the computer); `SyncSynchronisationTest`
 * does the same through a real synchronisation.
 */
@OptIn(ExperimentalTestApi::class)
class LiveUpdateScreenTest {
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

    private fun <T> fromThePhone(block: NotesWriter.() -> T): T =
        data.database.writeBlocking(PHONE, block)

    @Test
    fun theCountsOfTheMenuAndItsLabelsChangeWhenThePhoneWrites() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            val before = model.overview.value
            val notes = before.counts.getValue(NoteType.NOTE)
            val travel = before.labelCounts.getValue(SampleData.LABEL_TRAVEL)
            val travelRow = NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL
            onNodeWithTag(NavigationTags.NOTES).assertTextEquals("Notes", notes.toString())

            val created = fromThePhone {
                createNote(
                    Note(
                        title = "Du téléphone",
                        labels = listOf(SampleData.LABEL_TRAVEL),
                        timestamp = data.now,
                        modifiedTimestamp = data.now,
                    )
                )
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(NOTE_CARD_TAG + created.id).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(NavigationTags.NOTES).assertTextEquals("Notes", (notes + 1).toString())
            onNodeWithTag(travelRow)
                .assertTextEquals(SampleData.LABEL_TRAVEL, (travel + 1).toString())

            // Deleted there: back to what it was
            fromThePhone { deleteNote(created.id) }
            awaitNoCard(created.id)
            onNodeWithTag(NavigationTags.NOTES).assertTextEquals("Notes", notes.toString())
            onNodeWithTag(travelRow).assertTextEquals(SampleData.LABEL_TRAVEL, travel.toString())
        }

    @Test
    fun theLabelsOfTheMenuComeChangeAndGoWhenThePhoneCreatesRenamesAndDeletesThem() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            fun row(label: String) = NavigationTags.LABEL_PREFIX + label
            fun shown(label: String) =
                onAllNodesWithTag(row(label)).fetchSemanticsNodes().isNotEmpty()

            fromThePhone { addLabel("Lecture") }
            waitUntil(timeoutMillis = TIMEOUT) { shown("Lecture") }
            fromThePhone { renameLabel("Lecture", "Livres") }
            waitUntil(timeoutMillis = TIMEOUT) { shown("Livres") && !shown("Lecture") }

            // The label shown is renamed there: the window follows it, its row stays selected
            runOnIdle { model.navigate(Screen.LabelNotes(SampleData.LABEL_TRAVEL)) }
            onNodeWithTag(row(SampleData.LABEL_TRAVEL)).assertIsSelected()
            fromThePhone { renameLabel(SampleData.LABEL_TRAVEL, "Voyages") }
            waitUntil(timeoutMillis = TIMEOUT) { shown("Voyages") && !shown("Voyage") }
            onNodeWithTag(row("Voyages")).assertIsSelected()

            // ... deleted there: its row goes and the window is back on the notes
            fromThePhone { deleteLabel("Voyages") }
            waitUntil(timeoutMillis = TIMEOUT) { !shown("Voyages") }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
            onNodeWithTag(NavigationTags.NOTES).assertIsSelected()
            fromThePhone { deleteLabel("Livres") }
            waitUntil(timeoutMillis = TIMEOUT) { !shown("Livres") }
        }

    @Test
    fun theRemindersRowComesWithTheFirstReminderOfThePhoneAndGoesWithTheLast() =
        MainTestData(empty = true).use { empty ->
            runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
                showMainWindow(empty)
                fun shown() =
                    onAllNodesWithTag(NavigationTags.REMINDERS).fetchSemanticsNodes().isNotEmpty()
                assertEquals(false, shown())
                val id =
                    empty.database
                        .writeBlocking(PHONE) {
                            createNote(
                                Note(
                                    title = "Rappel",
                                    reminders =
                                        listOf(NoteReminder(id = 0, dateTime = empty.now + 1_000)),
                                    timestamp = empty.now,
                                    modifiedTimestamp = empty.now,
                                )
                            )
                        }
                        .id
                waitUntil(timeoutMillis = TIMEOUT) { shown() }
                onNodeWithTag(NavigationTags.REMINDERS).assertTextEquals("Rappels", "1")
                empty.database.writeBlocking(PHONE) { deleteNote(id) }
                waitUntil(timeoutMillis = TIMEOUT) { !shown() }
            }
        }

    @Test
    fun theCardTheTabAndTheDatesOfTheOpenNoteFollowThePhoneThenItsDeletion() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle { model.openNote(runBlocking { data.database.note(meeting)!! }) }
            awaitTag(EDITOR_TITLE_TAG)
            assertTrue(tabShows("Réunion d'équipe"))

            fromThePhone {
                updateNote(meeting) {
                    it.copy(title = "Réunion annulée", modifiedTimestamp = data.now + 1_000)
                }
            }
            val card = hasTestTag(NOTE_CARD_TAG + meeting) and hasText("Réunion annulée", true)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(card).fetchSemanticsNodes().isNotEmpty()
            }
            waitUntil(timeoutMillis = TIMEOUT) { tabShows("Réunion annulée") }
            assertEquals(meeting, model.editors.activeNoteId.value)

            fromThePhone { deleteNote(meeting) }
            awaitNoCard(meeting)
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            assertNull(model.editors.activeNoteId.value)
            onAllNodesWithTag(EDITOR_ACTIVE_TAB_TAG).assertCountEquals(0)
        }

    /**
     * The line of the dates of the open note: "just now" turns into the time once a minute has gone
     * by, with nobody touching the note (before: it stayed as long as nothing redrew it).
     */
    @Test
    fun theDatesOfTheOpenNoteDoNotStayAtJustNow() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            fromThePhone { updateNote(meeting) { it.copy(modifiedTimestamp = data.now) } }
            runOnIdle { model.openNote(runBlocking { data.database.note(meeting)!! }) }
            awaitTag(EDITOR_TITLE_TAG)
            val dates = { onNodeWithTag(EDITOR_DATES_TAG, useUnmergedTree = true) }
            dates().assertTextContains("Modifié à l'instant", substring = true)

            data.now += 2 * MINUTE
            mainClock.advanceTimeBy(MINUTE + 1_000)
            waitForIdle()
            dates().assertTextContains("Modifié à ", substring = true)
            onAllNodes(
                    hasTestTag(EDITOR_DATES_TAG) and hasText("à l'instant", substring = true),
                    useUnmergedTree = true,
                )
                .assertCountEquals(0)
        }

    /** Whether the tab shown (or what is in it) has [text]. */
    private fun androidx.compose.ui.test.ComposeUiTest.tabShows(text: String): Boolean {
        val tab = hasTestTag(EDITOR_ACTIVE_TAB_TAG)
        return onAllNodes(
                hasText(text, substring = true) and (tab or hasAnyAncestor(tab)),
                useUnmergedTree = true,
            )
            .fetchSemanticsNodes()
            .isNotEmpty()
    }

    @Test
    fun theDeviceRowsOfTheMenuFollowTheStateOfTheSynchronisation() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val devices = MutableStateFlow<List<DeviceRow>?>(emptyList())
            val unreadable = MutableStateFlow(false)
            setContent {
                val scope = rememberCoroutineScope()
                val model = remember { MainModel(data.database, scope, clock = { data.now }) }
                val list by devices.collectAsState()
                val cannotRead by unreadable.collectAsState()
                ArdoiseTheme(darkTheme = false) {
                    Surface(color = ArdoiseTheme.colors.bg) {
                        NavigationMenu(
                            model,
                            list,
                            compact = false,
                            devicesUnreadable = cannotRead,
                        )
                    }
                }
            }
            val pixel =
                DeviceRow(
                    "a".repeat(32),
                    "Pixel 7",
                    DeviceKind.PHONE,
                    connected = false,
                )
            val row = { onNodeWithTag(NavigationTags.DEVICE_PREFIX + pixel.id) }

            // No device paired yet: the way to pair one, or the list can't be read
            onNodeWithTag(NavigationTags.DEVICES).assertTextEquals("Appareils")
            unreadable.value = true
            waitForIdle()
            onNodeWithTag(NavigationTags.DEVICES).assertTextEquals("Appareils", "Indisponible")
            unreadable.value = false

            devices.value = listOf(pixel)
            waitForIdle()
            // Never synchronised and not connected
            row().assertTextEquals("Pixel 7", "Non connecté")
            devices.value = listOf(pixel.copy(connected = true))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "Synchronisation…")
            onNodeWithTag(NavigationTags.DEVICE_PROGRESS_PREFIX + pixel.id).assertDoesNotExist()
            // How far it is over all the two devices exchange, and the bar of Ardoise under the
            // row (C1 of 21f of archive/document-scanning): 12 of 48, 3.2 MB of 40 MB
            devices.value =
                listOf(
                    pixel.copy(connected = true, amount = SyncAmount(12, 48, 3_200_000, 40_000_000))
                )
            waitForIdle()
            row().assertTextEquals("Pixel 7", formatPercent(12))
            onNodeWithTag(NavigationTags.DEVICE_PROGRESS_PREFIX + pixel.id).assertIsDisplayed()
            onNodeWithTag(NavigationTags.MENU).captureRoboImage("Menu_device_syncing_light.png")
            devices.value = listOf(pixel.copy(connected = true, upToDate = true))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À jour")
            onNodeWithTag(NavigationTags.DEVICE_PROGRESS_PREFIX + pixel.id).assertDoesNotExist()
            // An app to update (C4 of 21e, mockup P7), in warning: said while the phone tries
            // again; another problem is to look at on the screen of the devices
            devices.value = listOf(pixel.copy(problem = SyncProblem.UPDATE_THIS_APP))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À mettre à jour")
            row().captureRoboImage("Menu_device_update_light.png")
            devices.value =
                listOf(pixel.copy(connected = true, problem = SyncProblem.UPDATE_OTHER_APP))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À mettre à jour")
            devices.value = listOf(pixel.copy(problem = SyncProblem.INTERRUPTED))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À vérifier")
            devices.value = listOf(pixel.copy(connected = true, upToDate = true))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À jour")
            // Forgotten: no row of a device, the way to pair one is back
            devices.value = emptyList()
            waitForIdle()
            onAllNodesWithTag(NavigationTags.DEVICE_PREFIX + pixel.id).assertCountEquals(0)
            onNodeWithTag(NavigationTags.DEVICES).assertTextEquals("Appareils")
        }

    @Test
    fun theRowOfADeviceNotConnectedSaysWhenItLastSynchronised() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val zone = ZoneId.systemDefault()
            fun at(day: Int, hour: Int, minute: Int) =
                ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
            // 23:55 on the 11th: a synchronisation at 23:50 is "of today"
            data.now = at(11, 23, 55)
            val devices = MutableStateFlow<List<DeviceRow>?>(emptyList())
            setContent {
                val scope = rememberCoroutineScope()
                val model = remember { MainModel(data.database, scope, clock = { data.now }) }
                val list by devices.collectAsState()
                ArdoiseTheme(darkTheme = false) {
                    Surface(color = ArdoiseTheme.colors.bg) {
                        NavigationMenu(model, list, compact = false)
                    }
                }
            }
            val pixel =
                DeviceRow(
                    "a".repeat(32),
                    "Pixel 7",
                    DeviceKind.PHONE,
                    connected = false,
                    lastSync = at(11, 23, 50),
                )
            val row = { onNodeWithTag(NavigationTags.DEVICE_PREFIX + pixel.id) }
            devices.value = listOf(pixel)
            waitForIdle()
            row().assertTextEquals("Pixel 7", "23:50")
            // Said in full to a screen reader, the row shows the time alone
            row().assert(stateDescriptionIs("Dernière synchronisation : 23:50"))
            // The app stays open across midnight: the time becomes the date
            data.now = at(12, 0, 5)
            mainClock.advanceTimeBy(2 * MINUTE)
            waitForIdle()
            row().assertTextEquals("Pixel 7", "11 déc.")
            row().assert(stateDescriptionIs("Dernière synchronisation : 11 déc."))
            // Another day, an older date
            devices.value = listOf(pixel.copy(lastSync = at(3, 9, 0)))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "3 déc.")
            // The other states say what they said, with or without a last synchronisation
            devices.value = listOf(pixel.copy(connected = true, upToDate = true))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À jour")
            devices.value = listOf(pixel.copy(problem = SyncProblem.INTERRUPTED))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À vérifier")
            devices.value = listOf(pixel.copy(problem = SyncProblem.UPDATE_THIS_APP))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "À mettre à jour")
            devices.value = listOf(pixel.copy(lastSync = null))
            waitForIdle()
            row().assertTextEquals("Pixel 7", "Non connecté")
        }

    private fun stateDescriptionIs(text: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)

    private companion object {
        const val PHONE = "0123456789abcdef0123456789abcdef"
        const val MINUTE = 60_000L
    }
}
