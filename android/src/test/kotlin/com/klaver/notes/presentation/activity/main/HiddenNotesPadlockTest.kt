package com.klaver.notes.presentation.activity.main

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.view.menu.ActionMenuItemView
import androidx.core.view.children
import androidx.navigation.findNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A2 of 21e (Q7, MA22, design M11 1): the top bar of the hidden notes has a padlock after the
 * search, which locks them at once and leaves them.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class HiddenNotesPadlockTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @Before
    fun setUp() {
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(title = "Code du portail").copy(hidden = true))
        }
    }

    @After
    fun tearDown() {
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun descendants(view: View): List<View> =
        listOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) }.toList()
            else emptyList()

    /** The icon of the top bar said [description], shown. */
    private fun MainActivity.topBarIcon(description: String): ActionMenuItemView? =
        descendants(window.decorView).filterIsInstance<ActionMenuItemView>().firstOrNull {
            it.isShown && it.contentDescription?.toString() == description
        }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
    }

    @Test
    fun thePadlockOfTheHiddenNotesLocksThemAndLeavesThem() {
        val intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Hidden)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                assertFalse("unlocked", HiddenNotes.locked.value)
                val navController = activity.findNavController(R.id.NavHostFragment)
                assertEquals(R.id.Hidden, navController.currentDestination?.id)
                // After the search, as the design: back, search, padlock
                val search =
                    activity.topBarIcon(context.getString(com.klaver.commons.R.string.search))
                val padlock = activity.topBarIcon(context.getString(R.string.lock_hidden_notes))
                assertNotNull("no padlock in the top bar of the hidden notes", padlock)
                assertNotNull("no search in the top bar of the hidden notes", search)
                assertTrue("the padlock after the search", padlock!!.x > search!!.x)
                padlock.performClick()
            }
            idle()
            scenario.onActivity { activity ->
                assertTrue("locked again", HiddenNotes.locked.value)
                val navController = activity.findNavController(R.id.NavHostFragment)
                assertFalse(
                    "still in the hidden notes",
                    navController.currentDestination?.id in
                        setOf(R.id.Hidden, R.id.HiddenArchived, R.id.HiddenDeleted),
                )
                // Never in the overview: no padlock there
                assertEquals(
                    null,
                    activity.topBarIcon(context.getString(R.string.lock_hidden_notes)),
                )
            }
        }
    }
}
