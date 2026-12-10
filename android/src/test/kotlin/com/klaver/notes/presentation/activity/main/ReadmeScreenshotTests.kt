package com.klaver.notes.presentation.activity.main

import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.android.material.button.MaterialButton
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Color
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.toColorString
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_SELECTED_BASE_NOTE
import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.preferences
import com.klaver.notes.test.toMillis
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The phone images of `README.md` (android/src/screenshots/ReadmeScreenshotTests), on made-up notes
 * in English: `./gradlew updatePublishedScreenshots` records them, `./gradlew
 * checkPublishedScreenshots` compares, so the README follows the interface
 * (docs/agent/documentation-site.md).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class ReadmeScreenshotTests {
    @get:Rule
    val roborazziRule =
        RoborazziRule(
            options =
                RoborazziRule.Options(
                    roborazziOptions =
                        RoborazziOptions(
                            compareOptions =
                                RoborazziOptions.CompareOptions(changeThreshold = 0.05f)
                        )
                )
        )

    private val fixedTime = Date("2026-01-02 12:00".toMillis())

    /** Reference date of the notes, in the future so that their reminders are upcoming. */
    private val notesTime = Date("2030-05-02 12:00".toMillis())

    private val folder = ReadmeScreenshotTests::class.java.simpleName

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        // The database is shared between the tests of this class
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    /** The notes in the dark theme. */
    @Test @Config(qualifiers = "+night") fun homeDark() = home(lists = false, "home_notes_dark")

    /** The lists in the light theme. */
    @Test fun homeLight() = home(lists = true, "home_lists_light")

    /** A note in the dark theme. */
    @Test @Config(qualifiers = "+night") fun noteDark() = editor(list = false, "editor_note_dark")

    /** A list in the dark theme. */
    @Test @Config(qualifiers = "+night") fun listDark() = editor(list = true, "editor_list_dark")

    private fun home(lists: Boolean, name: String) = runTest {
        SystemClock.setCurrentTimeMillis(fixedTime.time)
        withContext(Dispatchers.IO) {
            insert(notesTime)
            preferences.notesView.save(NotesView.GRID)
            preferences.overviewTab.save(Type.NOTE.name)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            if (lists) {
                scenario.onActivity { activity ->
                    activity.findViewById<MaterialButton>(R.id.OverviewTabLists).performClick()
                }
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/$name.png")
        }
    }

    private fun editor(list: Boolean, name: String) = runTest {
        SystemClock.setCurrentTimeMillis(fixedTime.time)
        val ids = withContext(Dispatchers.IO) { insert(notesTime) }
        val intent =
            Intent(
                    context,
                    if (list) EditListActivity::class.java else EditNoteActivity::class.java,
                )
                .apply {
                    putExtra(EXTRA_SELECTED_BASE_NOTE, ids[if (list) LIST_INDEX else NOTE_INDEX])
                }
        ActivityScenario.launch<android.app.Activity>(intent).use {
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/$name.png")
        }
    }

    private suspend fun insert(now: Date): List<Long> {
        database.clearAllTables()
        database.getLabelDao().insert(LABELS.mapIndexed { idx, label -> Label(label, idx) })
        return database.getBaseNoteDao().insert(notes(now))
    }

    private val LABELS = listOf("Home", "Work", "Personal", "Cooking", "Books", "Travel")

    /** Index in [notes] of the note shown in its editor. */
    private val NOTE_INDEX = 0

    /** Index in [notes] of the list shown in its editor. */
    private val LIST_INDEX = 6

    private fun notes(now: Date): List<BaseNote> {
        val time = now.time
        val hour = 60 * 60 * 1000L
        return listOf(
            createBaseNote(
                title = "Weekend ideas",
                body =
                    "Hike to the lake if the weather is nice, otherwise the photo exhibition." +
                        "\nBook a table for Friday night.",
                color = Color.DUSK.toColorString(),
                pinned = true,
                labels = listOf("Personal"),
                reminders = listOf(Reminder(1, Date(time + 26 * hour), null)),
                timestamp = time - 1000,
                modifiedTimestamp = time - 1000,
            ),
            createBaseNote(
                title = "Apartment info",
                body = "Building door: ask the caretaker\nMailbox: second row\nWater meter: cellar",
                pinned = true,
                labels = listOf("Home"),
                timestamp = time - 2000,
                modifiedTimestamp = time - 2000,
            ),
            createBaseNote(
                title = "Living room makeover",
                body = "Sage and linen tones, a paper lamp, a low oak shelf.",
                color = Color.SAGE.toColorString(),
                labels = listOf("Home"),
                timestamp = time - 3000,
                modifiedTimestamp = time - 3000,
            ),
            createBaseNote(
                title = "Team meeting",
                body = "• Plan the next release\n• Review the onboarding\n• Demo on the 14th",
                labels = listOf("Work"),
                timestamp = time - 4000,
                modifiedTimestamp = time - 4000,
            ),
            createBaseNote(
                title = "Pancakes",
                body = "250 g flour, 4 eggs, 500 ml milk, a pinch of salt, 50 g melted butter.",
                color = Color.CORAL.toColorString(),
                labels = listOf("Cooking"),
                timestamp = time - 6000,
                modifiedTimestamp = time - 6000,
            ),
            createBaseNote(
                title = "Reading notes",
                body = "Chapter 3: small habits beat motivation.",
                color = Color.FOG.toColorString(),
                labels = listOf("Personal", "Books"),
                timestamp = time - 7000,
                modifiedTimestamp = time - 7000,
            ),
            createBaseNote(
                type = Type.LIST,
                title = "Groceries",
                color = Color.STORM.toColorString(),
                pinned = true,
                labels = listOf("Home"),
                items =
                    listOf(
                        createListItem("Oat milk", order = 0),
                        // In progress: a task, a subtask (its task shown in progress)
                        createListItem("Wholemeal bread", order = 1).started(time - 24 * hour),
                        createListItem("Tomatoes", order = 2),
                        createListItem("Cheese", order = 3),
                        createListItem("Cheddar", isChild = true, order = 4).started(time - hour),
                        createListItem("Coffee", checked = true, order = 5),
                        createListItem("Pasta", checked = true, order = 6),
                        createListItem("Bananas", checked = true, order = 7),
                    ),
                timestamp = time - 8000,
                modifiedTimestamp = time - 8000,
            ),
            createBaseNote(
                type = Type.LIST,
                title = "Lisbon trip",
                color = Color.ORANGE.toColorString(),
                labels = listOf("Travel"),
                items =
                    listOf(
                        createListItem("Passport", order = 0),
                        createListItem("Charger", order = 1).started(time - 2 * hour),
                        createListItem("Sunscreen", checked = true, order = 2),
                        createListItem("Tickets", checked = true, order = 3),
                    ),
                reminders = listOf(Reminder(1, Date(time + 50 * hour), null)),
                timestamp = time - 9000,
                modifiedTimestamp = time - 9000,
            ),
            createBaseNote(
                type = Type.LIST,
                title = "Home repairs",
                labels = listOf("Home"),
                items =
                    listOf(
                        createListItem("Paint the bedroom", order = 0),
                        createListItem("Bathroom sealant", order = 1),
                        createListItem("Cupboard handle", checked = true, order = 2),
                    ),
                timestamp = time - 10000,
                modifiedTimestamp = time - 10000,
            ),
            // The documents: their count in the tab
            createBaseNote(
                type = Type.DOCUMENT,
                title = "Apartment lease",
                body = "Signed on October 3.",
                labels = listOf("Home"),
                timestamp = time - 11000,
                modifiedTimestamp = time - 11000,
            ),
            createBaseNote(
                type = Type.DOCUMENT,
                title = "Insurance policy",
                body = "Received by post on November 2.",
                timestamp = time - 12000,
                modifiedTimestamp = time - 12000,
            ),
        )
    }

    private fun ListItem.started(at: Long) = apply { startedTimestamp = at }
}
