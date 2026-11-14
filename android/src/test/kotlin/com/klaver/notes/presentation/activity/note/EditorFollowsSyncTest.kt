package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.AndroidSyncStore
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Sous-étape 27: a note open in its editor shows what another device changed, without being closed
 * and opened again, and nothing typed on either side is lost. The phone is the real editor over the
 * real database ([AndroidSyncStore]), the computer a device in memory; both sessions talk message
 * by message, as on a channel.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorFollowsSyncTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val PHONE = "phone000000000000000000000000001"
        private const val COMPUTER = "computer000000000000000000000002"

        private fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }

    private lateinit var database: NotesDatabase
    private lateinit var phone: AndroidSyncStore
    private val computer = MemorySyncStore("computer-database", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()
    private var editor: ActivityController<out EditActivity>? = null

    @Before
    fun setUp() {
        // An editor of a test before, its model never cleared, may still hold a note of the same id
        NotesBeingEdited.clear()
        database = com.klaver.notes.test.database
        phone = AndroidSyncStore(context, database)
        phone.prepare()
        onPhone = SyncSession(phone, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
    }

    @After
    fun tearDown() {
        editor?.let { if (!it.get().isDestroyed) it.pause().stop().destroy() }
        idle()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    /** Lets the editor run: its reads and saves on Dispatchers.IO, then the main thread. */
    private fun idle(times: Int = 4) {
        repeat(times) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(60)
        }
        ShadowLooper.idleMainLooper()
    }

    /** Lets [millis] of the clock of the main thread pass (the save a moment after a change). */
    private fun later(millis: Long) {
        ShadowLooper.idleMainLooper(millis, java.util.concurrent.TimeUnit.MILLISECONDS)
        idle()
    }

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

    /** Both devices say something changed, then talk until neither has anything to say. */
    private fun synchronise() {
        onPhone.localChanged()
        onComputer.localChanged()
        var steps = 0
        while (true) {
            var moved = false
            while (true) toComputer.addLast(onPhone.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toComputer, onComputer)) moved = true
            while (true) toPhone.addLast(onComputer.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toPhone, onPhone)) moved = true
            if (!moved) break
            check(++steps < 10_000) { "The devices never stop talking" }
        }
        assertNull(onPhone.failure)
        assertNull(onComputer.failure)
    }

    private fun note(title: String, body: String = "", items: List<ListItem> = emptyList()) =
        BaseNote(
            id = 0,
            type = if (items.isEmpty()) Type.NOTE else Type.LIST,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = emptyList(),
            body = body,
            spans = emptyList(),
            items = items,
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = false,
        )

    private fun item(body: String, order: Int, checked: Boolean = false) =
        ListItem(body, checked, false, order, mutableListOf())

    /** Inserts [note] on the phone, synchronises: returns its id and its identity. */
    private fun insert(note: BaseNote): Pair<Long, String> {
        val id = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().insert(note) }
        synchronise()
        return id to runBlocking(Dispatchers.IO) { database.getSyncDao().getNoteSync(id)!!.syncId }
    }

    private fun stored(id: Long) =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }

    private fun <A : EditActivity> open(activity: Class<A>, id: Long): A {
        val controller =
            Robolectric.buildActivity(
                    activity,
                    Intent(context, activity).putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        editor = controller
        idle()
        return controller.get()
    }

    /** The computer changes the note [identity]. */
    private fun onComputer(identity: String, change: (Note) -> Note) {
        computer.put(identity, change(computer.note(identity)!!))
    }

    private val EditActivity.body: EditText
        get() = findViewById(R.id.EnterBody)

    private fun EditListActivity.items(): List<String> {
        val adapter =
            findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.MainListView).adapter
                as ListItemAdapter
        return adapter.items.map { (if (it.checked) "x " else "") + it.body }
    }

    @Test
    fun `a note open without a change of its own shows at once what the computer changed`() {
        val (id, identity) = insert(note("Courses", "Un\nDeux"))
        val activity = open(EditNoteActivity::class.java, id)
        assertFalse("nothing to save: not held", id in NotesBeingEdited)
        // The cursor after "Un"
        activity.body.requestFocus()
        activity.body.setSelection(2)

        onComputer(identity) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000) }
        synchronise()
        idle()

        assertEquals("Un\nDeux\nTrois", activity.body.text.toString())
        assertEquals(2, activity.body.selectionStart)
        assertEquals("Un\nDeux\nTrois", stored(id).body)
        // Closed, nothing written: the note is the one of the computer
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertEquals("Un\nDeux\nTrois", computer.note(identity)!!.body)
        assertTrue(onPhone.isSettled && onComputer.isSettled)
    }

    @Test
    fun `a list open without a change of its own shows at once what the computer changed`() {
        val (id, identity) =
            insert(note("Courses", items = listOf(item("Lait", 0), item("Pain", 1))))
        val activity = open(EditListActivity::class.java, id)
        assertEquals(listOf("Lait", "Pain"), activity.items())

        onComputer(identity) {
            it.copy(
                items = listOf(NoteItem("Lait"), NoteItem("Pain"), NoteItem("Sel")),
                modifiedTimestamp = 3_000,
            )
        }
        synchronise()
        idle()

        assertEquals(listOf("Lait", "Pain", "Sel"), activity.items())
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertEquals(
            listOf("Lait", "Pain", "Sel"),
            computer.note(identity)!!.items.map { it.body },
        )
    }

    @Test
    fun `a note changed on both sides while open loses nothing`() {
        val (id, identity) = insert(note("Courses", "Un\nDeux"))
        val activity = open(EditNoteActivity::class.java, id)
        // Typed on the phone, not saved yet: held, what the computer sends waits
        activity.body.requestFocus()
        activity.body.setSelection(0)
        activity.body.text.insert(0, "Zéro\n")
        idle()
        assertTrue("changed: held until saved", id in NotesBeingEdited)
        onComputer(identity) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000) }
        synchronise()
        idle()
        assertEquals("Zéro\nUn\nDeux", activity.body.text.toString())

        // Saved a moment later: given back, what the computer sent is written and shown
        later(6_000)
        synchronise()
        idle()
        assertEquals("Zéro\nUn\nDeux\nTrois", activity.body.text.toString())
        assertEquals("the cursor stays after what was typed", 5, activity.body.selectionStart)
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertEquals("Zéro\nUn\nDeux\nTrois", stored(id).body)
        assertEquals("Zéro\nUn\nDeux\nTrois", computer.note(identity)!!.body)
    }

    @Test
    fun `a list changed on both sides while open loses nothing`() {
        val (id, identity) =
            insert(note("Courses", items = listOf(item("Lait", 0), item("Pain", 1))))
        val activity = open(EditListActivity::class.java, id)
        // "Lait" checked on the phone, not saved yet: what the computer sends waits
        val list =
            activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.MainListView)
        (list.findViewHolderForAdapterPosition(0) as ListItemVH).binding.CheckBox.performClick()
        idle()
        assertTrue("changed: held until saved", id in NotesBeingEdited)
        onComputer(identity) {
            it.copy(items = it.items + NoteItem("Sel"), modifiedTimestamp = 3_000)
        }
        synchronise()
        idle()
        assertEquals(listOf("Pain"), activity.items())

        later(6_000)
        synchronise()
        idle()
        assertEquals(listOf("Pain", "Sel"), activity.items())
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        val expected = listOf("Pain", "Sel", "x Lait")
        fun Note.shown() = items.map { (if (it.checked) "x " else "") + it.body }.sorted()
        assertEquals(expected, computer.note(identity)!!.shown())
        assertEquals(
            expected,
            stored(id).items.map { (if (it.checked) "x " else "") + it.body }.sorted(),
        )
    }
}
