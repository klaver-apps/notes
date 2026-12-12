package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.graphics.Typeface
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.SuggestionSpan
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The marks of the spell checker (the red underlines of a misspelled word or a grammar error) show
 * in the title of the editors only while it has the focus. They stayed once the cursor had left it
 * (the framework leaves them), and came while it was elsewhere: the framework spell-checks the
 * whole text of a field when it is attached to the window, then what changes, and its results come
 * late. The text and the items of a list keep theirs, as before.
 *
 * The marks are set here as `android.widget.SpellChecker` sets them, a [SuggestionSpan] with
 * [SuggestionSpan.FLAG_MISSPELLED] or [SuggestionSpan.FLAG_GRAMMAR_ERROR]: Robolectric has no spell
 * checker service.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class TitleSpellCheckTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val MISSPELLED =
            SuggestionSpan.FLAG_EASY_CORRECT or SuggestionSpan.FLAG_MISSPELLED
        private const val GRAMMAR_ERROR =
            SuggestionSpan.FLAG_EASY_CORRECT or SuggestionSpan.FLAG_GRAMMAR_ERROR
    }

    private var editor: ActivityController<out EditActivity>? = null

    @After
    fun tearDown() {
        editor?.let { if (!it.get().isDestroyed) it.pause().stop().destroy() }
        idle()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        // The editor saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun insert(note: BaseNote): Long =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().insert(note) }

    private fun stored(id: Long) =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }

    private fun <T : EditActivity> open(type: Class<T>, id: Long): T {
        val intent = Intent(context, type).putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        val controller = Robolectric.buildActivity(type, intent).setup()
        editor = controller
        idle()
        return controller.get()
    }

    private fun close() {
        editor!!.get().finish()
        idle()
    }

    private val EditActivity.titleField: EditText
        get() = findViewById(R.id.EnterTitle)

    private val EditActivity.body: EditText
        get() = findViewById(R.id.EnterBody)

    /** [word] of this field marked by the spell checker, with [flags], as `SpellChecker` does. */
    private fun EditText.markBySpellChecker(word: String, flags: Int = MISSPELLED) {
        val text = text!!
        val start = text.indexOf(word)
        val span = SuggestionSpan(context, arrayOf("courses", "cornes"), flags)
        text.setSpan(span, start, start + word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** The words of this field marked by the spell checker (misspelled or grammar error). */
    private fun EditText.spellMarks(): List<String> {
        val text = text!!
        return text
            .getSpans(0, text.length, SuggestionSpan::class.java)
            .filter {
                it.flags and
                    (SuggestionSpan.FLAG_MISSPELLED or SuggestionSpan.FLAG_GRAMMAR_ERROR) != 0
            }
            .map { text.substring(text.getSpanStart(it), text.getSpanEnd(it)) }
    }

    /** The connection of the keyboard to this field, its cursor at [cursor]. */
    private fun EditText.keyboard(cursor: Int = length()): InputConnection {
        requestFocus()
        setSelection(cursor)
        return onCreateInputConnection(EditorInfo())!!
    }

    @Test
    fun `the marks of the title go away when the cursor leaves it`() {
        val note = createBaseNote(title = "Liste de corses", body = "Lait", modifiedTimestamp = 1)
        val id = insert(note)
        val activity = open(EditNoteActivity::class.java, id)
        val title = activity.titleField
        title.requestFocus()
        title.setSelection(5)
        title.markBySpellChecker("corses")
        title.markBySpellChecker("de", GRAMMAR_ERROR)
        idle()
        assertEquals(
            "marks of the title with the cursor in it",
            listOf("corses", "de"),
            title.spellMarks().sorted(),
        )

        activity.body.requestFocus()
        idle()
        assertEquals(
            "marks of the title once the cursor left it",
            listOf<String>(),
            title.spellMarks(),
        )
        // Only the marks: the text, its cursor, the history and the note stay as they are
        assertEquals("Liste de corses", title.text.toString())
        assertEquals(5, title.selectionStart)
        assertFalse(activity.changeHistory.canUndo.value)
        assertFalse(activity.noteModel.isModified())
        close()
        assertEquals(1L, stored(id).modifiedTimestamp)
    }

    @Test
    fun `a mark that comes while the title doesn't have the focus doesn't stay`() {
        val id = insert(createBaseNote(title = "Liste de corses", body = "Lait"))
        val activity = open(EditNoteActivity::class.java, id)
        val title = activity.titleField
        // The note just opened, nothing focused: the check of the whole title on its attach
        title.markBySpellChecker("corses")
        assertEquals("mark of the title opened", listOf<String>(), title.spellMarks())

        // A late result while the keyboard composes a word in the text
        val keyboard = activity.body.keyboard()
        keyboard.setComposingText(" Pai", 1)
        val history = activity.changeHistory.stackPointer.value
        title.markBySpellChecker("corses")
        title.markBySpellChecker("Liste", GRAMMAR_ERROR)
        assertEquals("marks of the title come late", listOf<String>(), title.spellMarks())
        val bodyText = activity.body.text!!
        assertEquals("Lait Pai" to 8, bodyText.toString() to activity.body.selectionStart)
        assertEquals(4, BaseInputConnection.getComposingSpanStart(bodyText))
        assertTrue(activity.body.hasFocus())
        assertEquals("Liste de corses", title.text.toString())
        assertEquals(history, activity.changeHistory.stackPointer.value)

        // A title set by the app (setText replaces its Editable), then checked
        title.setText("Liste de corses à faire")
        title.markBySpellChecker("corses")
        assertEquals("mark of a title set by the app", listOf<String>(), title.spellMarks())
        assertEquals(history, activity.changeHistory.stackPointer.value)
    }

    /**
     * A text that comes with its marks (the text of the history given back by "Undo" before the
     * title takes the focus, a text inserted) comes without them, and the other spans of a text
     * inserted are told as added all the same (removing a span while the Editable tells its span
     * watchers of those it added skips the next one).
     */
    @Test
    fun `a text given to the title without the focus comes without its marks`() {
        val id = insert(createBaseNote(title = "Liste", body = "Lait"))
        val activity = open(EditNoteActivity::class.java, id)
        val title = activity.titleField
        activity.body.requestFocus()
        val marked = SpannableStringBuilder("Liste de corses")
        marked.setSpan(SuggestionSpan(context, arrayOf("courses"), MISSPELLED), 9, 15, 0)
        marked.setSpan(SuggestionSpan(context, arrayOf("des"), GRAMMAR_ERROR), 6, 8, 0)
        title.setText(marked)
        assertEquals("marks of a text set", listOf<String>(), title.spellMarks())

        val added = mutableListOf<Any>()
        val watcher =
            object : SpanWatcher {
                override fun onSpanAdded(text: Spannable, what: Any, start: Int, end: Int) {
                    added += what
                }

                override fun onSpanRemoved(text: Spannable, what: Any, start: Int, end: Int) {}

                override fun onSpanChanged(
                    text: Spannable,
                    what: Any,
                    oldStart: Int,
                    oldEnd: Int,
                    newStart: Int,
                    newEnd: Int,
                ) {}
            }
        val text = title.text!!
        text.setSpan(watcher, 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        val inserted = SpannableStringBuilder(" et pian")
        val bold = StyleSpan(Typeface.BOLD)
        inserted.setSpan(SuggestionSpan(context, arrayOf("pain"), GRAMMAR_ERROR), 4, 8, 0)
        inserted.setSpan(bold, 4, 8, 0)
        text.append(inserted)
        assertEquals("Liste de corses et pian", title.text.toString())
        assertEquals("marks of a text inserted", listOf<String>(), title.spellMarks())
        assertTrue("bold of the text inserted told as added", bold in added)
    }

    @Test
    fun `back in the title, the spell checker marks it again`() {
        val id = insert(createBaseNote(title = "Liste de corses", body = "Lait"))
        val activity = open(EditNoteActivity::class.java, id)
        val title = activity.titleField
        activity.body.requestFocus()
        title.markBySpellChecker("corses")
        assertEquals(listOf<String>(), title.spellMarks())

        title.requestFocus()
        title.markBySpellChecker("corses")
        idle()
        assertEquals(
            "mark of the title with the cursor in it",
            listOf("corses"),
            title.spellMarks(),
        )
        title.setText("Liste de corses à faire")
        title.markBySpellChecker("corses")
        assertEquals(
            "mark of a title set by the app, the cursor in it",
            listOf("corses"),
            title.spellMarks(),
        )
    }

    /** The other suggestions (of the keyboard, `Editable.hasNotChanged` relies on them) stay. */
    @Test
    fun `the suggestions of the keyboard stay in the title`() {
        val id = insert(createBaseNote(title = "Liste de courses", body = "Lait"))
        val activity = open(EditNoteActivity::class.java, id)
        val title = activity.titleField
        title.requestFocus()
        val text = title.text!!
        val suggestion = SuggestionSpan(context, arrayOf("course"), 0)
        text.setSpan(suggestion, 9, 16, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val autoCorrection =
            SuggestionSpan(context, arrayOf("corses"), SuggestionSpan.FLAG_AUTO_CORRECTION)
        text.setSpan(autoCorrection, 9, 16, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        activity.body.requestFocus()
        idle()
        assertEquals(
            setOf(suggestion, autoCorrection),
            title.text!!.getSpans(0, text.length, SuggestionSpan::class.java).toSet(),
        )
    }

    @Test
    fun `the text of a note keeps its marks without the focus`() {
        val id = insert(createBaseNote(title = "Courses", body = "Lait et pian"))
        val activity = open(EditNoteActivity::class.java, id)
        activity.body.requestFocus()
        activity.body.markBySpellChecker("pian")
        activity.titleField.requestFocus()
        activity.body.markBySpellChecker("et", GRAMMAR_ERROR)
        idle()
        assertEquals(listOf("et", "pian"), activity.body.spellMarks().sorted())
    }

    @Test
    fun `the title of a list loses its marks when an item takes the focus`() {
        val id =
            insert(
                createBaseNote(
                    type = Type.LIST,
                    title = "Liste de corses",
                    items = listOf(createListItem("Pian", order = 0)),
                )
            )
        val activity = open(EditListActivity::class.java, id)
        val list = activity.findViewById<RecyclerView>(R.id.MainListView)
        list.measure(0, 0)
        list.layout(0, 0, 1080, 4000)
        val item = list.itemRow(0)!!.binding.EditText
        val title = activity.titleField
        title.requestFocus()
        title.markBySpellChecker("corses")
        assertEquals(listOf("corses"), title.spellMarks())

        item.requestFocus()
        item.markBySpellChecker("Pian")
        idle()
        assertTrue(item.hasFocus())
        assertEquals("marks of the title of a list", listOf<String>(), title.spellMarks())
        title.markBySpellChecker("corses")
        assertEquals("mark of the title of a list come late", listOf<String>(), title.spellMarks())

        // The item keeps its own, as before
        title.requestFocus()
        idle()
        assertEquals(listOf("Pian"), item.spellMarks())
    }

    @Test
    fun `the title of a document loses its marks when its text takes the focus`() {
        val id =
            insert(createBaseNote(type = Type.DOCUMENT, title = "Bail de locaton", body = "Loyer"))
        val activity = open(EditDocumentActivity::class.java, id)
        val title = activity.titleField
        title.requestFocus()
        title.markBySpellChecker("locaton")
        assertEquals(listOf("locaton"), title.spellMarks())

        activity.body.requestFocus()
        idle()
        assertEquals("marks of the title of a document", listOf<String>(), title.spellMarks())
    }
}
