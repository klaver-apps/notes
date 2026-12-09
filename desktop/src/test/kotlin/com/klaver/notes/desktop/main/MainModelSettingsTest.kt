package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.NoteSort
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * What the main window keeps in the settings (sous-étape 14), as Android keeps it in its
 * preferences: the view, the sort, the tabs, the labels hidden from home.
 */
class MainModelSettingsTest {
    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
    private val dir: File = Files.createTempDirectory("notes-settings-model").toFile()

    @Before
    fun setUp() {
        data = MainTestData()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun tearDown() {
        scope.cancelAndWait()
        data.close()
        check(dir.deleteRecursively())
    }

    private fun model(settings: SettingsStore) =
        MainModel(data.database, scope, clock = { data.now }, settings = settings)

    private fun <T> await(flow: Flow<T>, predicate: (T) -> Boolean): T = runBlocking {
        withTimeout(TIMEOUT) { flow.first(predicate) }
    }

    private val travel = MainTestData.id("Week-end à la mer")
    private val meeting = MainTestData.id("Réunion d'équipe")

    @Test
    fun theViewTheSortAndTheTabsAreKeptForTheNextStart() = runBlocking {
        val settings = SettingsStore.inDataDir(dir)
        val model = model(settings)
        assertEquals(NotesView.GRID, model.display.value.view)
        model.setView(NotesView.LIST)
        model.setSort(NoteSort(NoteSortBy.TITLE, SortDirection.ASC))
        model.selectType(NoteType.LIST)
        settings.flush()
        settings.close()

        // The app started again
        val again = model(SettingsStore.inDataDir(dir))
        assertEquals(NotesView.LIST, again.display.value.view)
        assertEquals(NoteSort(NoteSortBy.TITLE, SortDirection.ASC), again.display.value.sort)
        assertEquals(NoteType.LIST, again.overviewType.value)
        val titles = await(again.notes) { it != null }!!.map { it.note.title }
        // Pinned first, then by title
        val others = titles.filterNot { it == pinnedList() }
        assertEquals(others.sorted(), others)
        assertEquals(NoteType.NOTE, again.hiddenType.value)
    }

    /** The pinned list of the sample notes, if any (always first). */
    private fun pinnedList(): String? = runBlocking {
        data.database
            .read { notes(com.klaver.notes.desktop.data.NoteQuery()) }
            .firstOrNull { it.note.type == NoteType.LIST && it.note.pinned }
            ?.note
            ?.title
    }

    @Test
    fun theWindowFollowsTheSettingsImportedOrReset() {
        val settings = SettingsStore.inMemory()
        val model = model(settings)
        assertTrue(
            settings.import(
                """{"view": "list", "notesSorting": "autoSortByColor", "overviewTab": "LIST"}""",
                AppSettings.all,
            )
        )
        await(model.display) { it.view == NotesView.LIST && it.sort.by == NoteSortBy.COLOR }
        await(model.overviewType) { it == NoteType.LIST }
        settings.reset(AppSettings.all)
        await(model.display) { it.view == NotesView.GRID && it.sort == NoteSort() }
        await(model.overviewType) { it == NoteType.NOTE }
    }

    /**
     * The start view "notes without label" of an old export of Android (`startView`, value
     * `START_VIEW_UNLABELED` of NotallyX, never renamed): Android no longer has it (fixed since its
     * preferences schema 4), the computer has no such screen. Its file, or this value imported,
     * opens the overview, and the other settings of the file are still read.
     */
    @Test
    fun theStartViewWithoutLabelOfAnAndroidExportOpensTheOverview() = runBlocking {
        val android =
            """{"startView": "com.philkes.notallyx.startview.UNLABELED", "view": "list"}"""
        File(dir, "settings.json").writeText(android)
        val settings = SettingsStore.inDataDir(dir)
        val model = model(settings)
        assertEquals(listOf<Screen>(Screen.Overview), model.backStack.value)
        assertEquals(NotesView.LIST, model.display.value.view)
        await(model.notes) { notes -> notes?.any { it.id == meeting } == true }
        // Imported from the settings: same
        val imported = SettingsStore.inMemory()
        assertTrue(imported.import(android, AppSettings.all))
        assertEquals(listOf<Screen>(Screen.Overview), model(imported).backStack.value)
        settings.close()
    }

    @Test
    fun aLabelHiddenFromHomeHidesItsChipAndItsNotes() {
        val settings = SettingsStore.inMemory()
        val model = model(settings)
        val before = await(model.overview) { it.counts.isNotEmpty() }
        await(model.notes) { notes -> notes?.any { it.id == travel } == true }

        model.setLabelHidden(SampleData.LABEL_TRAVEL, true)
        assertEquals(setOf(SampleData.LABEL_TRAVEL), settings[AppSettings.LabelsHiddenInNavigation])
        val after =
            await(model.overview) {
                it.labelsByType[NoteType.NOTE]?.contains(SampleData.LABEL_TRAVEL) == false
            }
        await(model.notes) { notes -> notes != null && notes.none { it.id == travel } }
        // Not in the tabs either; still counted by the management of the labels
        assertTrue(after.counts.getValue(NoteType.NOTE) < before.counts.getValue(NoteType.NOTE))
        assertEquals(
            before.labelCounts[SampleData.LABEL_TRAVEL],
            after.labelCounts[SampleData.LABEL_TRAVEL],
        )
        // Its own screen still shows its notes
        model.navigate(Screen.LabelNotes(SampleData.LABEL_TRAVEL))
        await(model.notes) { notes -> notes?.any { it.id == travel } == true }

        model.navigate(Screen.Overview)
        model.setLabelHidden(SampleData.LABEL_TRAVEL, false)
        await(model.notes) { notes -> notes?.any { it.id == travel } == true }
        await(model.notes) { notes -> notes?.any { it.id == meeting } == true }
    }

    @Test
    fun aLabelHiddenFromHomeKeepsItWhenRenamedAndLosesItWhenDeleted() =
        runBlocking<Unit> {
            val settings = SettingsStore.inMemory()
            val model = model(settings)
            model.setLabelHidden(SampleData.LABEL_TRAVEL, true)
            assertTrue(model.renameLabel(SampleData.LABEL_TRAVEL, "Vacances"))
            assertEquals(setOf("Vacances"), settings[AppSettings.LabelsHiddenInNavigation])
            model.deleteLabel("Vacances")
            assertFalse("Vacances" in settings[AppSettings.LabelsHiddenInNavigation])
            // The deletion is written before the test closes the database
            await(model.labels) { labels -> labels.none { it.value == "Vacances" } }
        }
}
