package com.klaver.notes.presentation.activity.main.fragments

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withParent
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.Label
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.START_VIEW_UNLABELED
import com.klaver.notes.test.UiTestBase
import com.klaver.notes.test.byContentDescription
import com.klaver.notes.test.byId
import com.klaver.notes.test.byText
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.navigateTo
import com.klaver.notes.test.onDisplayView
import com.klaver.notes.test.onLabelItem
import com.klaver.notes.test.onPositionView
import com.klaver.notes.test.waitUntilSucceeds
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matchers.allOf
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder
class LabelsFragmentTest : UiTestBase() {

    @Test
    fun manageLabels() {
        // 1. Insert data
        runBlocking {
            database.getLabelDao().insert(listOf(Label("label", 0)))
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(
                            title = "Test",
                            body = "Body",
                            pinned = true,
                            labels = listOf("label"),
                        ),
                        createBaseNote(
                            title = "List",
                            pinned = true,
                            items =
                                listOf(createListItem("A"), createListItem("B", isChild = true)),
                        ),
                    )
                )
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        navigateTo(R.id.Labels)

        val labelListItem =
            onDisplayView(
                allOf(
                    withId(R.id.LabelText),
                    withText("label"),
                    withParent(withParent(withId(R.id.MainListView))),
                )
            )
        labelListItem.check(matches(withText("label")))

        // Rename and delete are in the "more" menu of each label
        R.id.MoreButton.byId().perform(click())
        onView(withText(CommonsR.string.rename)).inRoot(isPlatformPopup()).perform(click())
        R.id.EditText.byId(withText("label")).perform(replaceText("label1"))
        CommonsR.string.save.byText(withId(android.R.id.button1)).perform(scrollTo(), click())
        onLabelItem("label1").check(matches(withText("label1")))

        R.string.add_label.byContentDescription().perform(click())
        R.id.EditText.byId().perform(replaceText("label2"), closeSoftKeyboard())
        CommonsR.string.save.byText(withId(android.R.id.button1)).perform(scrollTo(), click())

        // TODO: drag and drop is flaky
        //                dragAndDrop(By.text("label2"), By.text("label1"))
        //        waitUntilSucceeds {    R.id.MainListView.byId().checkPositionHasText(1, "label2")
        // }
        waitUntilSucceeds {
            R.id.MainListView.byId().onPositionView(0, withId(R.id.MoreButton)).perform(click())
        }
        onView(withText(CommonsR.string.delete)).inRoot(isPlatformPopup()).perform(click())

        CommonsR.string.delete.byText(withId(android.R.id.button1)).perform(scrollTo(), click())

        scenario.close()
    }

    @Test
    fun unlabeledNotesFilter() {
        // 1. Insert unlabeled and labeled notes
        runBlocking {
            database.getLabelDao().insert(listOf(Label("Work", 0)))
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(
                            title = "Unlabeled Note",
                            body = "Unlabeled Body",
                            labels = emptyList(),
                        ),
                        createBaseNote(
                            title = "Labeled Note",
                            body = "Labeled Body",
                            labels = listOf("Work"),
                        ),
                    )
                )
        }
        // The notes without label are displayed when chosen as start view (no chip otherwise)
        preferences.startView.save(START_VIEW_UNLABELED)
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        waitUntilSucceeds { onView(withText("Unlabeled Note")).check(matches(isDisplayed())) }
        onView(withText("Labeled Note")).check(doesNotExist())

        scenario.close()
    }

    @Test
    fun labelsNavigationFilter() {
        // 1. Insert multiple notes with different labels
        runBlocking {
            database.getLabelDao().insert(listOf(Label("Work", 0), Label("Personal", 1)))
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(
                            title = "Work Note 1",
                            body = "Work Body 1",
                            labels = listOf("Work"),
                        ),
                        createBaseNote(
                            title = "Work Note 2",
                            body = "Work Body 2",
                            labels = listOf("Work"),
                        ),
                        createBaseNote(
                            title = "Personal Note 1",
                            body = "Personal Body 1",
                            labels = listOf("Personal"),
                        ),
                    )
                )
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        // Each label is a filter chip below the search bar
        onView(allOf(withText("Work"), isDescendantOfA(withId(R.id.FilterChips))))
            .perform(scrollTo())
            .check(matches(isDisplayed()))

        onView(allOf(withText("Personal"), isDescendantOfA(withId(R.id.FilterChips))))
            .perform(scrollTo())
            .check(matches(isDisplayed()))

        // Click on the "Work" chip
        onView(allOf(withText("Work"), isDescendantOfA(withId(R.id.FilterChips))))
            .perform(scrollTo(), click())

        waitUntilSucceeds { onView(withText("Work Note 1")).check(matches(isDisplayed())) }
        onView(withText("Work Note 2")).check(matches(isDisplayed()))
        onView(withText("Personal Note 1")).check(doesNotExist())

        // Then on the "Personal" chip, which replaces the "Work" filter
        onView(allOf(withText("Personal"), isDescendantOfA(withId(R.id.FilterChips))))
            .perform(scrollTo(), click())

        waitUntilSucceeds { onView(withText("Personal Note 1")).check(matches(isDisplayed())) }
        onView(withText("Work Note 1")).check(doesNotExist())
        onView(withText("Work Note 2")).check(doesNotExist())

        scenario.close()
    }
}
