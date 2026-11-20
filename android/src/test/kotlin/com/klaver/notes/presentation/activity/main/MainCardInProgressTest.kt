package com.klaver.notes.presentation.activity.main

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.android.material.button.MaterialButton
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import com.klaver.notes.test.preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The card of a list on the main screen with items in progress: the half box, the text in bold, a
 * task shown in progress while one of its subtasks is (`design/listes-en-cours-plan.md`).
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
class MainCardInProgressTest {

    companion object {
        private const val FOLDER = "MainCardInProgressTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun item(
        body: String,
        order: Int,
        isChild: Boolean = false,
        checked: Boolean = false,
        started: Long? = null,
    ) =
        ListItem(
            body,
            checked,
            isChild,
            order,
            mutableListOf(),
            checkedTimestamp = if (checked) 1_000L + order else null,
            startedTimestamp = started,
        )

    private fun card(name: String) {
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Weekend",
                        items =
                            listOf(
                                item("Market", 0),
                                item("Milk", 1, isChild = true, started = 500),
                                item("Bread", 2, isChild = true),
                                item("Call the bank", 3, started = 0),
                                item("Water the plants", 4),
                                item("Pay the rent", 5, checked = true, started = 400),
                            ),
                    )
                )
            preferences.notesView.save(NotesView.LIST)
            preferences.overviewTab.save(Type.LIST.name)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<MaterialButton>(R.id.OverviewTabLists)?.performClick()
            }
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                // Every text shown (the tabs each have their own list)
                fun descendants(view: View): List<View> =
                    listOf(view) +
                        if (view is ViewGroup) view.children.flatMap { descendants(it) }.toList()
                        else emptyList()
                val texts =
                    descendants(activity.window.decorView).filterIsInstance<TextView>().associate {
                        it.text.toString() to it
                    }
                assertEquals("Market, in progress", texts.getValue("Market").contentDescription)
                assertEquals(600, texts.getValue("Milk").typeface.weight)
                assertEquals("Bread, not checked", texts.getValue("Bread").contentDescription)
                assertEquals(
                    "Call the bank, in progress",
                    texts.getValue("Call the bank").contentDescription,
                )
            }
        }
    }

    @Test fun cardLight() = card("00_card_light")

    @Test @Config(qualifiers = "+night") fun cardDark() = card("01_card_dark")
}
