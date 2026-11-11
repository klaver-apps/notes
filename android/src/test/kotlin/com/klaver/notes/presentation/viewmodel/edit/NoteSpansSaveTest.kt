package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The styles of a text note saved, then shown again. A text pasted from another app can bring a
 * bold italic span ([Typeface.BOLD_ITALIC], one span for both styles): the editor shows it bold and
 * italic, and so must the note once saved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class NoteSpansSaveTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    private fun model() =
        EditActivityViewModel(application, NotesPreferences.getInstance(application))

    /** The styles of each character of [text]: B for bold, I for italic. */
    private fun styles(text: Spanned) =
        (0 until text.length).map { index ->
            text.getSpans(index, index + 1, StyleSpan::class.java).fold("") { styles, span ->
                styles +
                    (if (span.style and Typeface.BOLD != 0) "B" else "") +
                    (if (span.style and Typeface.ITALIC != 0) "I" else "")
            }
        }

    // BUG-5-10 (suspicion 3 of the report of the iteration 5)

    @Test
    fun `a bold italic text pasted is saved bold and italic`() {
        val model = model()
        runBlocking { model.setState(0L) }
        model.body =
            SpannableStringBuilder("Gras italique, puis normal").apply {
                setSpan(StyleSpan(Typeface.BOLD_ITALIC), 0, 13, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(Typeface.BOLD), 21, 26, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        val shown = styles(model.body)
        runBlocking { model.saveNote(checkBackupOnSave = false) }

        val reopened = model()
        runBlocking { reopened.setState(model.id) }

        assertEquals(
            (0 until 26).map {
                when {
                    it < 13 -> "BI"
                    it >= 21 -> "B"
                    else -> ""
                }
            },
            shown,
        )
        assertEquals(shown, styles(reopened.body).map { it.toList().sorted().joinToString("") })
    }
}
