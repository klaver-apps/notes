package com.klaver.notes.presentation.activity.main

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.EditText
import androidx.annotation.IdRes
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.android.material.button.MaterialButton
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.activity.main.fragment.LabelsFragment
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_SELECTED_BASE_NOTE
import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.byContentDescription
import com.klaver.notes.test.byId
import com.klaver.notes.test.byText
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.generateNotes
import com.klaver.notes.test.onPositionView
import com.klaver.notes.test.preferences
import com.klaver.notes.test.toMillis
import com.klaver.notes.test.waitUntilSucceeds
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import io.mockk.clearStaticMockk
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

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
class ScreenshotTests {
    @get:Rule
    val roborazziRule =
        RoborazziRule(
            options =
                RoborazziRule.Options(
                    roborazziOptions =
                        RoborazziOptions(
                            compareOptions =
                                RoborazziOptions.CompareOptions(
                                    changeThreshold = 0.05f // For 1% accepted difference
                                    //                    imageComparator = SimpleImageComparator(
                                    //                        maxDistance = 0.007F, // 0.001F is
                                    // default value from Differ
                                    //                        vShift = 2, // Increasing the shift
                                    // can help resolve antialiasing issues
                                    //                        hShift = 2 // Increasing the shift can
                                    // help resolve antialiasing issues
                                    //                    )
                                )
                        )
                )
        )

    private val fixedTime = Date("2026-01-02 12:00".toMillis())

    /** Reference date of [ShowcaseData], in the future so that its reminders are upcoming. */
    private val showcaseTime = Date("2030-05-02 12:00".toMillis())

    companion object {
        /** Time for the search to open or close (postponed until its notes are displayed). */
        private const val SEARCH_SETTLE_MS = 500L

        /** Title of the first note of [ShowcaseData], displayed at the top of the search. */
        private const val SHOWCASE_FIRST_NOTE = "Idées week-end"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        // Clean up static mocks after each test
        clearStaticMockk(EncryptedSharedPreferences::class)
        // The database is shared between the tests of this class
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    @Test
    fun editNote() = runTest {
        val noteId =
            withContext(Dispatchers.IO) {
                    database.getBaseNoteDao().insert(generateNotes(1, fixedTime))
                }
                .first()
        val intent =
            Intent(context, EditNoteActivity::class.java).apply {
                putExtra(EXTRA_SELECTED_BASE_NOTE, noteId)
            }
        ActivityScenario.launch<EditNoteActivity>(intent).use { scenario ->
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/editNote/00_initial.png"
                )
            onView(withId(R.id.EnterTitle)).perform(typeText("Test Title"))
            onView(withId(R.id.EnterBody)).perform(typeText("Test Body"))
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/editNote/01_title_and_body.png"
                )
        }
    }

    @Test
    fun settings() = runTest {
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
            }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/settings/00_initial.png"
                )
            // All the settings on one page, as in the other Klaver apps
            scenario.scrollAndScreenshotScrollView(
                R.id.NestedScrollView,
                {
                    "${ScreenshotTests::class.java.simpleName}/settings/01_page_${"%02d".format(it)}.png"
                },
            )
            // Nothing of the tests that ran before: a device left paired by one of them was shown
            // here, too small a difference for the images to tell (sous-étape 25)
            onView(withId(R.id.PairedDevicesSummary))
                .check(matches(withText(R.string.sync_no_paired_device)))
        }
    }

    /**
     * Filter chips below the search bar (no navigation drawer): the labels of the notes of the
     * selected tab, except the hidden ones.
     */
    @Test
    fun filterChips() = runTest {
        withContext(Dispatchers.IO) {
            database.getLabelDao().apply { insert((1..5).map { Label("Label$it", it) }) }
            database
                .getBaseNoteDao()
                .insert(
                    (1..5).map { index ->
                        createBaseNote(title = "Note $index", labels = listOf("Label$index"))
                    } + createBaseNote(type = Type.LIST, title = "List", labels = listOf("Label5"))
                )
            preferences.labelsHidden.save(setOf("Label1", "Label4"))
            // the labels of the notes (Label5 is also a label of a list)
            preferences.overviewTab.save(Type.NOTE.name)
        }
        val folder = "${ScreenshotTests::class.java.simpleName}/filterChips"
        val label2Chip = allOf(withText("Label2"), isDescendantOfA(withId(R.id.FilterChips)))
        ActivityScenario.launch(MainActivity::class.java).use {
            // The chips follow the labels of the notes, counted in the background
            waitUntilSucceeds { onView(label2Chip).check(matches(isDisplayed())) }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/00_overview.png")
            // A label: its chip is checked, the header stays in place
            onView(label2Chip).perform(click())
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/01_label.png")
        }
    }

    @Test
    fun labels() = runTest {
        withContext(Dispatchers.IO) {
            database.getLabelDao().apply { insert((1..5).map { Label("Label$it", it) }) }
            preferences.labelsHidden.save(setOf("Label1", "Label4"))
        }
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Labels)
            }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            onView(isRoot())
                .captureRoboImage("${ScreenshotTests::class.java.simpleName}/labels/00_initial.png")

            // Edit Label
            // Rename, hide and delete are in the "more" menu of each row
            scenario.labelsFragment { it.onEdit(1) }
            R.id.EditText.byId()
                .inRoot(isDialog())
                .perform(replaceText(""), typeText("Label Foo"), closeSoftKeyboard())
            onView(isRoot())
                .inRoot(isDialog())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/01_edit_label_dialog.png"
                )
            CommonsR.string.save
                .byText(withId(android.R.id.button1))
                .inRoot(isDialog())
                .perform(scrollTo(), click())
            waitUntilSucceeds {
                R.id.MainListView.byId()
                    .onPositionView(1, withId(R.id.LabelText))
                    .check(matches(withText("Label Foo")))
            }
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/02_edit_label_saved.png"
                )

            // Toggle Visibilities
            scenario.labelsFragment { it.onToggleVisibility(1) }
            ShadowLooper.idleMainLooper()
            scenario.labelsFragment { it.onToggleVisibility(0) }
            ShadowLooper.idleMainLooper()
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/03_label_visibility_toggled.png"
                )

            // Delete Label
            scenario.labelsFragment { it.onDelete(2) }
            onView(isRoot())
                .inRoot(isDialog())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/04_delete_label_dialog.png"
                )
            CommonsR.string.delete
                .byText(withId(android.R.id.button1))
                .inRoot(isDialog())
                .perform(scrollTo(), click())
            waitUntilSucceeds {
                R.id.MainListView.byId()
                    .onPositionView(2, withId(R.id.LabelText))
                    .check(matches(withText("Label2")))
            }
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/05_deleted_label.png"
                )

            // Add Label
            R.string.add_label.byContentDescription().perform(click())
            R.id.EditText.byId()
                .inRoot(isDialog())
                .perform(typeText("Label New"), closeSoftKeyboard())
            onView(isRoot())
                .inRoot(isDialog())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/06_new_label_dialog.png"
                )
            CommonsR.string.save
                .byText(withId(android.R.id.button1))
                .inRoot(isDialog())
                .perform(scrollTo(), click())
            waitUntilSucceeds {
                R.id.MainListView.byId()
                    .onPositionView(0, withId(R.id.LabelText))
                    .check(matches(withText("Label New")))
            }
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/labels/07_label_added.png"
                )
        }
    }

    @Test
    fun reminders() {
        SystemClock.setCurrentTimeMillis(fixedTime.time)
        // 1. Insert notes with reminders: one elapsed (past, no repetition), one upcoming (future)
        runBlocking {
            val now = fixedTime.time
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(
                            title = "ElapsedNote",
                            body = "Body",
                            reminders =
                                listOf(
                                    Reminder(
                                        id = 1L,
                                        dateTime = Date(now - 24 * 60 * 60 * 1000),
                                        repetition = null,
                                    )
                                ),
                        ),
                        createBaseNote(
                            title = "FutureNote",
                            body = "Body",
                            reminders =
                                listOf(
                                    Reminder(
                                        id = 2L,
                                        dateTime = Date(now + 24 * 60 * 60 * 1000),
                                        repetition = null,
                                    )
                                ),
                        ),
                    )
                )
        }
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Reminders)
            }
        ActivityScenario.launch<MainActivity>(intent).use {
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/reminders/00_initial.png"
                )
            R.id.elapsed.byId().perform(click())
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/reminders/01_elapsed.png"
                )

            R.id.upcoming.byId().perform(click())
            onView(isRoot())
                .captureRoboImage(
                    "${ScreenshotTests::class.java.simpleName}/reminders/02_upcoming.png"
                )

            R.id.all.byId().perform(click())
            onView(isRoot())
                .captureRoboImage("${ScreenshotTests::class.java.simpleName}/reminders/03_all.png")
        }
    }

    @Test
    fun notesOverview() = runTest {
        withContext(Dispatchers.IO) {
            database.getBaseNoteDao().apply {
                insert(
                    (1..10).flatMap { idx ->
                        // TODO: add dummy images arbitrarly
                        generateNotes(idx, fixedTime)
                    }
                )
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // Get total count from adapter safely on the main thread
            scenario.scrollAndScreenshotRecyclerView(
                recyclerViewId = R.id.MainListView,
                {
                    "${ScreenshotTests::class.java.simpleName}/notesOverview/${"%02d".format(it)}_notes_overview_scroll.png"
                },
            )
        }
    }

    /**
     * The hidden notes, once unlocked with the screen lock of the phone: their own Notes / Lists
     * tabs below a regular top bar, then their chips (archived, deleted) when they have some. The
     * notes overview shows none of them.
     */
    @Test
    fun hiddenNotes() = runTest {
        withContext(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "Visible", body = "Une note de tous les jours"),
                        createBaseNote(title = "Code du portail", body = "4521B")
                            .copy(hidden = true),
                        createBaseNote(title = "Idées cadeaux", body = "Pour l'anniversaire")
                            .copy(hidden = true),
                        createBaseNote(
                                type = Type.LIST,
                                title = "Rendez-vous",
                                items =
                                    listOf(
                                        com.klaver.notes.test.createListItem("Médecin"),
                                        com.klaver.notes.test.createListItem("Banque"),
                                    ),
                            )
                            .copy(hidden = true),
                        createBaseNote(
                                title = "Ancienne note",
                                folder = com.klaver.notes.data.model.Folder.ARCHIVED,
                            )
                            .copy(hidden = true),
                    )
                )
            preferences.hiddenOverviewTab.save(Type.NOTE.name)
            // The preferences are shared between the tests of this class: redesignHome() leaves
            // the grid view behind, this test shows the default list view
            preferences.notesView.save(NotesView.LIST)
        }
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        val folder = "${ScreenshotTests::class.java.simpleName}/hiddenNotes"
        try {
            val intent =
                Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Hidden)
                }
            ActivityScenario.launch<MainActivity>(intent).use {
                waitUntilSucceeds {
                    onView(withText("Code du portail")).check(matches(isDisplayed()))
                }
                ShadowLooper.idleMainLooper()
                onView(isRoot()).captureRoboImage("$folder/00_notes.png")
                onView(withId(R.id.OverviewTabLists)).perform(click())
                waitUntilSucceeds { onView(withText("Rendez-vous")).check(matches(isDisplayed())) }
                ShadowLooper.idleMainLooper()
                onView(isRoot()).captureRoboImage("$folder/01_lists.png")
                onView(
                        allOf(
                            withText(R.string.archived_chip),
                            isDescendantOfA(withId(R.id.FilterChips)),
                        )
                    )
                    .perform(click())
                waitUntilSucceeds {
                    onView(withText("Ancienne note")).check(matches(isDisplayed()))
                }
                ShadowLooper.idleMainLooper()
                onView(isRoot()).captureRoboImage("$folder/02_archived.png")
            }
        } finally {
            AuthenticatorProvider.reset()
            HiddenNotes.lock()
        }
    }

    // ---------------------------------------------------------------------------------------
    // Redesign ("dark-first"): realistic data in dark and light mode
    // ---------------------------------------------------------------------------------------

    @Test @Config(qualifiers = "+night") fun redesignHomeDark() = redesignHome("dark")

    @Test fun redesignHomeLight() = redesignHome("light")

    @Test @Config(qualifiers = "+night") fun redesignEditorDark() = redesignEditor("dark")

    @Test fun redesignEditorLight() = redesignEditor("light")

    private fun redesignHome(variant: String) = runTest {
        SystemClock.setCurrentTimeMillis(fixedTime.time)
        withContext(Dispatchers.IO) {
            ShowcaseData.insert(showcaseTime)
            preferences.notesView.save(NotesView.GRID)
            // The selected tab is persisted between the tests of this class
            preferences.overviewTab.save(Type.NOTE.name)
        }
        val folder = "${ScreenshotTests::class.java.simpleName}/redesign_$variant"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/00_home_notes.png")

            scenario.onActivity { activity ->
                val listView = activity.findViewById<RecyclerView>(R.id.MainListView)
                // 0: "Pinned" header, 1: first pinned note, 7: "Pâte à crêpes"
                listView.findViewHolderForAdapterPosition(1)?.itemView?.performLongClick()
                listView.findViewHolderForAdapterPosition(7)?.itemView?.performClick()
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/01_selection.png")
            // Closes the selection
            pressBack()
            ShadowLooper.idleMainLooper()

            scenario.onActivity { activity ->
                activity.findViewById<MaterialButton>(R.id.OverviewTabLists).performClick()
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/02_home_lists.png")

            // "View" menu: layout and sort
            onView(withContentDescription(R.string.view_and_sort)).perform(click())
            ShadowLooper.idleMainLooper()
            captureScreenRoboImage("$folder/07_view_menu.png")
            pressBack()
            ShadowLooper.idleMainLooper()

            // Search: the search bar stays in place, its field becomes editable and the results
            // appear below it
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.EnterSearchKeyword).performClick()
            }
            waitUntilSucceeds { onView(withId(R.id.ChipGroup)).check(matches(isDisplayed())) }
            // The notes of the search are read on another thread: the clock of the test doesn't
            // make them come, they are waited for in real time
            val searchDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (true) {
                ShadowLooper.idleMainLooper()
                try {
                    onView(withText(SHOWCASE_FIRST_NOTE)).check(matches(isDisplayed()))
                    break
                } catch (e: Throwable) {
                    if (System.nanoTime() > searchDeadline) throw e
                    Thread.sleep(20)
                }
            }
            ShadowLooper.idleMainLooper(SEARCH_SETTLE_MS, TimeUnit.MILLISECONDS)
            onView(isRoot()).captureRoboImage("$folder/15_search.png")
            // Back to the overview
            pressBack()
            ShadowLooper.idleMainLooper(SEARCH_SETTLE_MS, TimeUnit.MILLISECONDS)
            waitUntilSucceeds { onView(withId(R.id.OverviewTabs)).check(matches(isDisplayed())) }

            // A filter of the overview: its chip is checked, the header stays in place
            onView(allOf(withText("Maison"), isDescendantOfA(withId(R.id.FilterChips))))
                .perform(scrollTo(), click())
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/03_filter.png")
        }
        val labelsIntent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Labels)
            }
        ActivityScenario.launch<MainActivity>(labelsIntent).use {
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/04_labels.png")
        }
        val settingsIntent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
            }
        ActivityScenario.launch<MainActivity>(settingsIntent).use {
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/05_settings.png")
        }
        val remindersIntent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Reminders)
            }
        ActivityScenario.launch<MainActivity>(remindersIntent).use {
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/06_reminders.png")
        }
    }

    private fun redesignEditor(variant: String) = runTest {
        SystemClock.setCurrentTimeMillis(fixedTime.time)
        val ids = withContext(Dispatchers.IO) { ShowcaseData.insert(showcaseTime) }
        val folder = "${ScreenshotTests::class.java.simpleName}/redesign_$variant"
        val noteIntent =
            Intent(context, EditNoteActivity::class.java).apply {
                putExtra(EXTRA_SELECTED_BASE_NOTE, ids[2])
            }
        ActivityScenario.launch<EditNoteActivity>(noteIntent).use {
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/10_editor_note.png")
            // Color row above the bottom bar, ending with "Other colors…"
            onView(withContentDescription(CommonsR.string.change_color)).perform(click())
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/13_editor_colors.png")
            // Touching anywhere else closes it
            onView(withId(R.id.EnterTitle)).perform(click())
            ShadowLooper.idleMainLooper()
            onView(withId(R.id.ColorPalette)).check(matches(not(isDisplayed())))
            // "Aa" panel, without selected text
            onView(withContentDescription(R.string.text_formatting)).perform(click())
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/14_editor_format_panel.png")
            onView(withContentDescription(R.string.text_formatting)).perform(click())
            ShadowLooper.idleMainLooper()
            // With the keyboard open the panel is a single row, the selected text stays visible
            it.onActivity { activity ->
                activity.findViewById<EditText>(R.id.EnterBody).apply {
                    requestFocus()
                    setSelection(0, 12)
                }
            }
            onView(withContentDescription(R.string.text_formatting)).perform(click())
            ShadowLooper.idleMainLooper()
            it.onActivity { activity -> activity.dispatchImeVisibility(visible = true) }
            ShadowLooper.idleMainLooper()
            onView(withId(R.id.FormatLinkIcon)).check(matches(isDisplayed()))
            onView(isRoot()).captureRoboImage("$folder/16_editor_format_panel_compact.png")
            onView(withContentDescription(R.string.text_formatting)).perform(click())
            it.onActivity { activity -> activity.dispatchImeVisibility(visible = false) }
            ShadowLooper.idleMainLooper()
            onView(withContentDescription(R.string.tap_for_more_options)).perform(click())
            ShadowLooper.idleMainLooper()
            onView(isRoot())
                .inRoot(isDialog())
                .captureRoboImage("$folder/12_editor_more_options.png")
        }
        val listIntent =
            Intent(context, EditListActivity::class.java).apply {
                putExtra(EXTRA_SELECTED_BASE_NOTE, ids[7])
            }
        ActivityScenario.launch<EditListActivity>(listIntent).use {
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/11_editor_list.png")
            // The focused item reveals its drag handle, left of its check box
            it.onActivity { activity ->
                activity
                    .findViewById<RecyclerView>(R.id.MainListView)
                    .getChildAt(1)
                    .findViewById<EditText>(R.id.EditText)
                    .requestFocus()
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/11_editor_list_focused.png")
            // A parent being dragged: lifted, its subtask folded under it and counted on a badge
            it.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.MainListView)
                (list.findViewHolderForAdapterPosition(3) as ListItemVH).apply {
                    itemView.elevation =
                        activity.resources.getDimension(CommonsR.dimen.ardoise_elevation_float)
                    onDragStarted()
                    showSubtaskBadge(true)
                }
                (list.findViewHolderForAdapterPosition(4) as ListItemVH).setCollapsed(true)
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$folder/11_editor_list_dragging.png")
        }
    }

    /** Simulates the keyboard opening or closing (Robolectric has no keyboard). */
    private fun Activity.dispatchImeVisibility(visible: Boolean) {
        val insets =
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)
                .setVisible(WindowInsetsCompat.Type.ime(), visible)
                .build()
        ViewCompat.dispatchApplyWindowInsets(findViewById(R.id.main_content_layout), insets)
    }

    private fun ActivityScenario<MainActivity>.labelsFragment(action: (LabelsFragment) -> Unit) {
        onActivity { activity ->
            val fragment =
                activity.supportFragmentManager
                    .findFragmentById(R.id.NavHostFragment)!!
                    .childFragmentManager
                    .fragments
                    .first() as LabelsFragment
            action(fragment)
        }
    }

    /**
     * Scrolls through a ScrollView or NestedScrollView in step increments equal to a fraction of
     * its visible height and captures a Roborazzi screenshot at each step.
     *
     * @param scrollViewId The resource ID of the ScrollView/NestedScrollView.
     * @param folderPath The directory/file prefix for saved screenshots (e.g.,
     *   "settings/overview").
     * @param stepRatio The percentage of visible height to scroll per step (default 0.8 = 80%).
     * @return The number of screenshots taken.
     */
    fun ActivityScenario<*>.scrollAndScreenshotScrollView(
        @IdRes scrollViewId: Int,
        screenshotNameFunction: (Int) -> String,
        stepRatio: Float = 0.8f,
    ): Int {
        var totalHeight = 0
        var viewportHeight = 0

        // Measure view dimensions on the main thread
        onActivity { activity ->
            val scrollView =
                activity.findViewById<View>(scrollViewId)
                    ?: throw IllegalArgumentException("View with ID $scrollViewId not found")

            val child =
                when (scrollView) {
                    is NestedScrollView -> scrollView.getChildAt(0)
                    is android.widget.ScrollView -> scrollView.getChildAt(0)
                    else ->
                        throw IllegalArgumentException(
                            "View with ID $scrollViewId must be a NestedScrollView or ScrollView"
                        )
                }

            totalHeight = child?.height ?: 0
            viewportHeight = scrollView.height
        }

        // Handle empty or zero-height views
        if (viewportHeight <= 0 || totalHeight <= viewportHeight) {
            onView(isRoot()).captureRoboImage(screenshotNameFunction(0))
            return 1
        }

        val stepPixels = (viewportHeight * stepRatio).toInt().coerceAtLeast(1)
        val maxScrollY = totalHeight - viewportHeight

        var currentY = 0
        var stepIndex = 0

        while (currentY < maxScrollY) {
            val scrollY = currentY
            onActivity { activity ->
                activity.findViewById<View>(scrollViewId)?.scrollTo(0, scrollY)
            }

            onView(isRoot()).captureRoboImage(screenshotNameFunction(stepIndex))

            currentY += stepPixels
            stepIndex++
        }

        // Capture the final bottom state if not reached exactly
        if ((currentY - stepPixels) < maxScrollY) {
            onActivity { activity ->
                activity.findViewById<View>(scrollViewId)?.scrollTo(0, maxScrollY)
            }
            onView(isRoot()).captureRoboImage(screenshotNameFunction(stepIndex))
        }
        return stepIndex + 1
    }

    private fun ActivityScenario<*>.scrollAndScreenshotRecyclerView(
        @IdRes recyclerViewId: Int = R.id.MainListView,
        screenshotNameFunction: (Int) -> String,
        step: Int = 4,
    ): Int {
        var totalItems = 0
        var screenshotCounter = 0

        onActivity { activity ->
            val recyclerView = activity.findViewById<RecyclerView>(recyclerViewId)
            totalItems = recyclerView.adapter?.itemCount ?: 0
        }

        // Process positions
        val positionsToCapture = (0 until totalItems step step).toMutableList()
        val lastIndex = totalItems - 1
        if (lastIndex > 0 && lastIndex % step != 0) {
            positionsToCapture.add(lastIndex)
        }

        for (position in positionsToCapture) {
            onActivity { activity ->
                val recyclerView = activity.findViewById<RecyclerView>(recyclerViewId)
                (recyclerView.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(
                    position,
                    0,
                )
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage(screenshotNameFunction(screenshotCounter++))
        }

        return screenshotCounter
    }
}
