package com.klaver.notes.desktop.editor

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.document.DOCUMENT_PAGE_TAG
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.Thumbnails
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import io.github.takahirom.roborazzi.captureRoboImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * The computer images of `README.md` (desktop/src/screenshots/Readme_*), on made-up notes in
 * English: `./gradlew updatePublishedScreenshots` records them and frames them into docs/readme,
 * `./gradlew checkPublishedScreenshots` compares (docs/agent/documentation-site.md).
 */
@OptIn(ExperimentalTestApi::class)
class ReadmeScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var defaultZone: TimeZone
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        defaultZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        data = MainTestData(empty = true)
        fill()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        data.close()
    }

    /** The meeting note open, with the groceries and the trip in other tabs. */
    @Test fun editorDark() = editor("Readme_editor_dark", dark = true, shown = MEETING)

    /** The groceries open, with the meeting and the trip in other tabs. */
    @Test fun listEditorDark() = editor("Readme_list_dark", dark = true, shown = GROCERIES)

    /** The documents, the lease open to read, with the groceries in another tab. */
    @Test
    fun documentsDark() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val thumbnails =
                Thumbnails(data.storage.attachments).also {
                    runBlocking { DOCUMENT_FIRST_PAGES.forEach { name -> it.load(name) } }
                }
            val model =
                showMainWindow(
                    data,
                    darkTheme = true,
                    thumbnails = thumbnails,
                    documentExports =
                        DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "t"))),
                    setUp = { it.showType(NoteType.DOCUMENT) },
                )
            val groceries = runBlocking { data.database.note(id(GROCERIES)) }!!
            runOnIdle { model.openNote(groceries) }
            runOnIdle { runBlocking { model.openNote(id(LEASE)) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == id(LEASE) }
            val viewer = model.editors.active.value!!.viewer!!
            // Every page on screen drawn: stable images
            waitForIdle()
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.pages.all { page ->
                    onAllNodesWithTag(DOCUMENT_PAGE_TAG + page.number)
                        .fetchSemanticsNodes()
                        .isEmpty() ||
                        onAllNodesWithContentDescription("Page ${page.number}")
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                }
            }
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("Readme_documents_dark.png")
        }

    private fun editor(name: String, dark: Boolean, shown: Int) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val order = listOf(TRIP, GROCERIES, MEETING).filter { it != shown } + shown
            val notes = order.map { runBlocking { data.database.note(id(it)) }!! }
            val model = showEditorWindow(data, darkTheme = dark) { notes.forEach(it::openNote) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == order.size }
            awaitTag(EDITOR_TITLE_TAG)
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun fill() {
        val now = SampleData.NOW
        val notes = notes(now)
        // The pages of the documents: the made-up pages of the sample data (no text on them)
        SampleData.files
            .filter { it.name in DOCUMENT_FILES }
            .forEach {
                data.storage.attachments.add(it.kind, it.name, ByteArrayInputStream(it.content()))
            }
        data.storage.database.writeBlocking {
            LABELS.forEachIndexed { index, value -> addLabel(value, labelId(index + 1)) }
            reorderLabels(LABELS)
            notes.forEachIndexed { index, note -> putNote(id(index), note) }
        }
    }

    private fun notes(now: Long): List<Note> =
        listOf(
            Note(
                title = "Team meeting",
                body = MEETING_BODY,
                spans =
                    listOf(
                        MEETING_BODY.span("Agenda").copy(bold = true),
                        MEETING_BODY.span("next release").copy(italic = true),
                        MEETING_BODY.span(MEETING_LINK).copy(link = true, linkData = MEETING_LINK),
                        MEETING_BODY.span("Old item, moved to next week")
                            .copy(strikethrough = true),
                    ),
                pinned = true,
                color = NoteColor.STORM.light,
                labels = listOf(LABEL_WORK),
                timestamp = now - 3 * DAY,
                modifiedTimestamp = now - 2 * HOUR,
            ),
            Note(
                type = NoteType.LIST,
                title = "Groceries",
                items =
                    listOf(
                        NoteItem("Fruit and vegetables"),
                        // In progress: a subtask (its task shown in progress), a task
                        NoteItem("Apples", isChild = true, startedTimestamp = now - 20 * MINUTE),
                        NoteItem("Carrots", checked = true, isChild = true, checkedTimestamp = now),
                        NoteItem("Leeks", isChild = true),
                        NoteItem("Wholemeal bread", startedTimestamp = now - DAY),
                        NoteItem("Oat milk", checked = true, checkedTimestamp = now - DAY),
                        NoteItem("Coffee beans"),
                    ),
                pinned = true,
                color = NoteColor.DUSK.light,
                labels = listOf(LABEL_HOME),
                timestamp = now - 2 * DAY,
                modifiedTimestamp = now - HOUR,
            ),
            Note(
                type = NoteType.LIST,
                title = "Lisbon trip",
                items =
                    listOf(
                        NoteItem("Passport"),
                        NoteItem("Charger"),
                        NoteItem("Book the airport shuttle", startedTimestamp = now - HOUR),
                        NoteItem("Sunscreen", checked = true, checkedTimestamp = now - DAY),
                    ),
                color = NoteColor.SAND.light,
                labels = listOf(LABEL_TRAVEL),
                reminders = listOf(NoteReminder(id = 0, dateTime = now + 3 * DAY)),
                timestamp = now - 6 * DAY,
                modifiedTimestamp = now - 5 * DAY,
            ),
            Note(
                title = "Weekend ideas",
                body =
                    "Hike to the lake if the weather is nice, otherwise the photo exhibition.\n" +
                        "Book a table for Friday night.",
                color = NoteColor.SAGE.light,
                labels = listOf(LABEL_PERSONAL),
                timestamp = now - 4 * DAY,
                modifiedTimestamp = now - 4 * DAY,
            ),
            Note(
                title = "Dentist appointment",
                body = "Downtown practice, 2nd floor.",
                color = NoteColor.CORAL.light,
                reminders = listOf(NoteReminder(id = 0, dateTime = now + 2 * DAY)),
                timestamp = now - 10 * DAY,
                modifiedTimestamp = now - 9 * DAY,
            ),
            Note(
                title = "Pancakes",
                body = "250 g flour, 4 eggs, 500 ml milk, a pinch of salt, 50 g melted butter.",
                color = NoteColor.ORANGE.light,
                labels = listOf(LABEL_COOKING),
                timestamp = now - 12 * DAY,
                modifiedTimestamp = now - 12 * DAY,
            ),
            Note(
                title = "Reading notes",
                body =
                    "Chapter 3: small habits beat motivation.\n" +
                        "Chapter 5: make the good habit the easy one.",
                labels = listOf(LABEL_PERSONAL, LABEL_BOOKS),
                timestamp = now - 20 * DAY,
                modifiedTimestamp = now - 15 * DAY,
            ),
            Note(
                type = NoteType.LIST,
                title = "Garden",
                items =
                    listOf(
                        NoteItem("Trim the hedge", checked = true, checkedTimestamp = now - DAY),
                        NoteItem("Sow the broad beans"),
                        NoteItem("Bring the pots in before the frost"),
                    ),
                labels = listOf(LABEL_HOME),
                color = NoteColor.FOG.light,
                timestamp = now - 7 * DAY,
                modifiedTimestamp = now - 2 * DAY,
            ),
            Note(
                type = NoteType.DOCUMENT,
                title = "Apartment lease",
                body = "Signed on October 3. Deposit back after the final inspection.",
                pages =
                    listOf(
                        SampleData.imagePage(
                            1,
                            SampleData.PAGE_LEASE_1,
                            SampleData.PAGE_LEASE_1_DONE,
                        ),
                        SampleData.imagePage(
                            2,
                            SampleData.PAGE_LEASE_2,
                            SampleData.PAGE_LEASE_2_DONE,
                        ),
                    ),
                labels = listOf(LABEL_HOME),
                timestamp = now - 19 * DAY,
                modifiedTimestamp = now - 3 * HOUR,
            ),
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance policy",
                body = "Received by post on November 2.",
                pages =
                    listOf(
                        SampleData.imagePage(
                            3,
                            SampleData.PAGE_INSURANCE,
                            SampleData.PAGE_INSURANCE_DONE,
                        )
                    ),
                timestamp = now - 8 * DAY,
                modifiedTimestamp = now - 8 * DAY,
            ),
        )

    private fun String.span(part: String): NoteSpan {
        val start = indexOf(part)
        check(start >= 0)
        return NoteSpan(start, start + part.length)
    }

    private companion object {
        const val LABEL_WORK = "Work"
        const val LABEL_HOME = "Home"
        const val LABEL_PERSONAL = "Personal"
        const val LABEL_TRAVEL = "Travel"
        const val LABEL_COOKING = "Cooking"
        const val LABEL_BOOKS = "Books"
        val LABELS =
            listOf(LABEL_WORK, LABEL_HOME, LABEL_PERSONAL, LABEL_TRAVEL, LABEL_COOKING, LABEL_BOOKS)

        /** Indexes of the notes in [notes]. */
        const val MEETING = 0
        const val GROCERIES = 1
        const val TRIP = 2
        const val LEASE = 8

        /** The files of the pages of the documents, and the first page of each (thumbnails). */
        val DOCUMENT_FILES =
            setOf(
                SampleData.PAGE_LEASE_1,
                SampleData.PAGE_LEASE_1_DONE,
                SampleData.PAGE_LEASE_2,
                SampleData.PAGE_LEASE_2_DONE,
                SampleData.PAGE_INSURANCE,
                SampleData.PAGE_INSURANCE_DONE,
            )
        val DOCUMENT_FIRST_PAGES =
            listOf(SampleData.PAGE_LEASE_1_DONE, SampleData.PAGE_INSURANCE_DONE)

        const val MEETING_LINK = "https://example.org/roadmap"
        const val MEETING_BODY =
            "Agenda\n" +
                "Plan the next release and review the onboarding.\n" +
                "Roadmap: $MEETING_LINK\n" +
                "Demo on the 14th\n" +
                "Old item, moved to next week"

        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR

        fun id(index: Int): String = "4eadde00000000000000000000%06x".format(index + 1)

        fun labelId(number: Int): String = "4eadde0000000000000000001b%06x".format(number)
    }
}
