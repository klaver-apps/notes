package com.klaver.notes.presentation.activity.note

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.URLSpan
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
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRow
import com.klaver.notes.test.itemsAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The aliases of the arrows typed in the editors become their arrow (`->` gives `→`, `<->` gives
 * `↔`…, `TypedArrows` of :shared): in the title, the text of a note and of a document, the items of
 * a list. Typed through the input connection, as the keyboard does. Undo gives back what was typed;
 * nothing changes in monospace text, in a paste, or in a text the editor opens.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class TypedArrowsEditorTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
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

    private fun <T : EditActivity> open(type: Class<T>, id: Long?): T {
        val intent = Intent(context, type)
        id?.let { intent.putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, it) }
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

    /** The connection of the keyboard to [this] field, its cursor at [cursor]. */
    private fun EditText.keyboard(cursor: Int = length()): InputConnection {
        requestFocus()
        setSelection(cursor)
        return onCreateInputConnection(EditorInfo())!!
    }

    /** [text] typed one character after the other, as the keyboard commits them. */
    private fun InputConnection.type(text: String) {
        for (char in text) {
            commitText(char.toString(), 1)
            ShadowLooper.idleMainLooper()
        }
    }

    private fun EditText.shown() = text.toString() to selectionStart

    @Test
    fun `an alias typed in the text of a note becomes its arrow, undo gives it back`() {
        val id = insert(createBaseNote(title = "Trajet", body = "Paris"))
        val activity = open(EditNoteActivity::class.java, id)
        val keyboard = activity.body.keyboard()

        keyboard.type(" -")
        assertEquals("Paris -" to 7, activity.body.shown())
        keyboard.type(">")
        assertEquals("Paris →" to 7, activity.body.shown())
        keyboard.type(" Lyon")
        assertEquals("Paris → Lyon" to 12, activity.body.shown())

        // Each alias, the longest one winning: "<-" is "←" once "-" is typed, then "←>" is "↔";
        // "<=" has no arrow, then "<=>" is "⇔" (not "<⇒")
        keyboard.type(" <-")
        assertEquals("Paris → Lyon ←" to 14, activity.body.shown())
        keyboard.type("> a=> b<=> c")
        assertEquals("Paris → Lyon ↔ a⇒ b⇔ c", activity.body.text.toString())

        close()
        assertEquals("Paris → Lyon ↔ a⇒ b⇔ c", stored(id).body)
    }

    @Test
    fun `undo right after the arrow gives back the alias typed, then the character`() {
        val id = insert(createBaseNote(title = "Trajet", body = "Paris"))
        val activity = open(EditNoteActivity::class.java, id)
        activity.body.keyboard().type(" ->")
        assertEquals("Paris →" to 7, activity.body.shown())

        activity.changeHistory.undo()
        idle()
        assertEquals("Paris ->" to 8, activity.body.shown())
        activity.changeHistory.undo()
        idle()
        assertEquals("Paris -" to 7, activity.body.shown())
        activity.changeHistory.redo()
        activity.changeHistory.redo()
        idle()
        assertEquals("Paris →" to 7, activity.body.shown())

        close()
        assertEquals("Paris →", stored(id).body)
    }

    @Test
    fun `the spans around the arrow stay, monospace text keeps its aliases`() {
        val body = "Paris Lyon code"
        val id =
            insert(
                createBaseNote(
                    body = body,
                    spans =
                        listOf(
                            SpanRepresentation(0, 10, bold = true),
                            SpanRepresentation(6, 10, link = true, linkData = "https://lyon.fr"),
                            SpanRepresentation(11, 15, monospace = true),
                        ),
                )
            )
        val activity = open(EditNoteActivity::class.java, id)
        // Inside the bold text, before the link
        activity.body.keyboard(cursor = 5).type(" ->")
        assertEquals("Paris → Lyon code" to 7, activity.body.shown())
        val text = activity.body.text as Spanned
        val bold = text.getSpans(0, text.length, StyleSpan::class.java).single()
        assertEquals(Typeface.BOLD, bold.style)
        assertEquals(0 to 12, text.getSpanStart(bold) to text.getSpanEnd(bold))
        val link = text.getSpans(0, text.length, URLSpan::class.java).single()
        assertEquals(8 to 12, text.getSpanStart(link) to text.getSpanEnd(link))

        // Inside the monospace text: the alias stays as typed
        activity.body.keyboard(cursor = 15).type("->")
        assertEquals("Paris → Lyon co->de" to 17, activity.body.shown())

        close()
        assertEquals("Paris → Lyon co->de", stored(id).body)
    }

    @Test
    fun `an alias typed in the title becomes its arrow`() {
        val activity = open(EditNoteActivity::class.java, null)
        val keyboard = activity.titleField.keyboard()
        keyboard.type("Aller ->")
        assertEquals("Aller →" to 7, activity.titleField.shown())
        activity.changeHistory.undo()
        idle()
        assertEquals("Aller ->" to 8, activity.titleField.shown())
        activity.titleField.keyboard().type(" retour <=>")
        assertEquals("Aller -> retour ⇔", activity.titleField.text.toString())
        close()
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }.single()
        assertEquals("Aller -> retour ⇔", saved.title)
    }

    @Test
    fun `an alias typed in the text of a document becomes its arrow`() {
        val id = insert(createBaseNote(type = Type.DOCUMENT, title = "Bail", body = "Loyer"))
        val activity = open(EditDocumentActivity::class.java, id)
        activity.body.keyboard().type(" => payé")
        assertEquals("Loyer ⇒ payé", activity.body.text.toString())
        activity.titleField.keyboard().type(" <-")
        assertEquals("Bail ←", activity.titleField.text.toString())
        close()
        assertEquals("Bail ←" to "Loyer ⇒ payé", stored(id).let { it.title to it.body })
    }

    /**
     * The keyboard composing a word (its composing region, Gboard) when the arrow comes: the word
     * is finished at the arrow, so that what the keyboard composes next goes after it, never over
     * it.
     */
    @Test
    fun `an alias completed in the word being composed ends the composition`() {
        val id = insert(createBaseNote(title = "Trajet", body = "x "))
        val activity = open(EditNoteActivity::class.java, id)
        val keyboard = activity.body.keyboard()
        keyboard.setComposingText("a-", 1)
        keyboard.setComposingText("a->", 1)
        assertEquals("x a→" to 4, activity.body.shown())
        val text = activity.body.text!!
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(text))
        keyboard.setComposingText("b", 1)
        keyboard.finishComposingText()
        idle()
        assertEquals("x a→b" to 5, activity.body.shown())
    }

    @Test
    fun `a paste and a text opened keep their aliases`() {
        val id = insert(createBaseNote(title = "x -> y", body = "Paris -> Lyon, a-"))
        val activity = open(EditNoteActivity::class.java, id)
        assertEquals("x -> y", activity.titleField.text.toString())
        assertEquals("Paris -> Lyon, a-", activity.body.text.toString())
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        // One character pasted after "-"
        activity.body.keyboard()
        clipboard.setPrimaryClip(ClipData.newPlainText("", ">"))
        activity.body.onTextContextMenuItem(android.R.id.paste)
        idle()
        assertEquals("Paris -> Lyon, a->", activity.body.text.toString())
        // An alias pasted whole
        clipboard.setPrimaryClip(ClipData.newPlainText("", " <=> b"))
        activity.body.onTextContextMenuItem(android.R.id.paste)
        idle()
        assertEquals("Paris -> Lyon, a-> <=> b", activity.body.text.toString())
        close()
        assertEquals("Paris -> Lyon, a-> <=> b", stored(id).body)
    }

    private fun openList(vararg bodies: String): Pair<Long, RecyclerView> {
        val id =
            insert(
                createBaseNote(
                    type = Type.LIST,
                    items =
                        bodies.mapIndexed { index, body -> createListItem(body, order = index) },
                )
            )
        val activity = open(EditListActivity::class.java, id)
        val list = activity.findViewById<RecyclerView>(R.id.MainListView)
        list.measure(0, 0)
        list.layout(0, 0, 1080, 4000)
        return id to list
    }

    private fun RecyclerView.item(position: Int): EditText {
        measure(0, 0)
        layout(0, 0, 1080, 4000)
        return itemRow(position)!!.binding.EditText
    }

    @Test
    fun `an alias typed in an item of a list becomes its arrow, undo gives it back`() {
        val (id, list) = openList("Pain", "Lait")
        list.item(0).keyboard().type(" ->")
        idle()
        assertEquals("Pain →" to 6, list.item(0).shown())
        assertEquals(listOf("Pain →", "Lait"), list.itemsAdapter.items.map { it.body })

        val history = editor!!.get().changeHistory
        history.undo()
        idle()
        assertEquals("Pain ->" to 7, list.item(0).shown())
        assertEquals("Pain ->", list.itemsAdapter.items[0].body)
        history.undo()
        idle()
        assertEquals("Pain -" to 6, list.item(0).shown())
        history.redo()
        history.redo()
        idle()
        assertEquals("Pain →", list.itemsAdapter.items[0].body)

        list.item(1).keyboard().type(" <-> <=>")
        idle()
        assertEquals("Lait ↔ ⇔", list.item(1).text.toString())
        close()
        assertEquals(listOf("Pain →", "Lait ↔ ⇔"), stored(id).items.map { it.body })
    }

    @Test
    fun `a paste in an item of a list keeps its aliases`() {
        val (id, list) = openList("Pain -")
        list.item(0).keyboard()
        context
            .getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("", ">"))
        list.item(0).onTextContextMenuItem(android.R.id.paste)
        idle()
        assertEquals("Pain ->", list.itemsAdapter.items[0].body)
        close()
        assertEquals(listOf("Pain ->"), stored(id).items.map { it.body })
    }
}
