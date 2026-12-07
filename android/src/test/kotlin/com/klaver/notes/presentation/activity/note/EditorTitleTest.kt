package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.content.Intent
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A1 of 21e (Q3, MA15, choice of the user: C): the title of the editor is bold (`.edt` of the
 * design, weight 700) for the three types, notes, lists and documents. It was of the weight of the
 * style `title` of Ardoise (650), drawn as a regular one.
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
class EditorTitleTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val BOLD = 700
    }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        koinOnThisApplication()
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun <T : Activity> titleWeight(type: Class<T>): Int {
        val controller = Robolectric.buildActivity(type, Intent(context, type)).setup()
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        val weight = controller.get().findViewById<EditText>(R.id.EnterTitle).typeface.weight
        controller.close()
        ShadowLooper.idleMainLooper()
        return weight
    }

    @Test
    fun theTitleOfANoteIsBold() {
        assertEquals(BOLD, titleWeight(EditNoteActivity::class.java))
    }

    @Test
    fun theTitleOfAListIsBold() {
        assertEquals(BOLD, titleWeight(EditListActivity::class.java))
    }

    @Test
    fun theTitleOfADocumentIsBold() {
        assertEquals(BOLD, titleWeight(EditDocumentActivity::class.java))
    }
}
