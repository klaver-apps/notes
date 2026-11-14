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
        // As SyncManager does: the session looks again when an editor gives a note back
        NotesBeingEdited.addListener(givenBack)
    }

    private val givenBack: () -> Unit = { onPhone.localChanged() }

    @After
    fun tearDown() {
        editor?.let { if (!it.get().isDestroyed) it.pause().stop().destroy() }
        idle()
        NotesBeingEdited.removeListener(givenBack)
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

    /** The items of the editor, the checked ones (in their own list) after the others. */
    private fun EditListActivity.shownItems(): List<String> {
        updateModel()
        return noteModel.items.map {
            (if (it.isChild) ">" else "") + (if (it.checked) "x " else "") + it.body
        }
    }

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

    // --- Sous-étape 28 (relecture) ---

    /** The date the computer gave the note, and whether the phone still has to send it. */
    private fun assertNotWrittenByThePhone(id: Long, identity: String, date: Long) {
        assertFalse("nothing to save: not held", id in NotesBeingEdited)
        assertEquals("the date on the phone", date, stored(id).modifiedTimestamp)
        assertEquals("the date on the computer", date, computer.note(identity)!!.modifiedTimestamp)
        val sync = runBlocking(Dispatchers.IO) { database.getSyncDao().getNoteSync(id)!! }
        assertEquals(
            "the version shown is the one received, not one to send",
            COMPUTER,
            sync.origin,
        )
    }

    @Test
    fun `a note that only shows what the computer changed is not saved by the phone`() {
        val (id, identity) = insert(note("Courses", "Un\nDeux"))
        open(EditNoteActivity::class.java, id)
        onComputer(identity) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000) }
        synchronise()
        idle()
        // Long after: the save of a moment later has nothing to write
        later(6_000)
        synchronise()
        idle()
        assertNotWrittenByThePhone(id, identity, 3_000)
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertNotWrittenByThePhone(id, identity, 3_000)
    }

    @Test
    fun `a list that only shows what the computer changed is not saved by the phone`() {
        val (id, identity) =
            insert(
                note(
                    "Courses",
                    // As the editor saves them: the checked ones after the others
                    items =
                        listOf(item("Lait", 0), item("Sel", 2), item("Pain", 1, checked = true)),
                )
            )
        open(EditListActivity::class.java, id)
        // (a list with checked items tells a change of its history when it opens: held for a
        // moment, then given back as nothing is to save)
        later(300)
        assertFalse("nothing to save: not held", id in NotesBeingEdited)
        onComputer(identity) {
            it.copy(
                items =
                    listOf(
                        NoteItem("Beurre"),
                        NoteItem("Doux", isChild = true),
                        NoteItem("Lait", checked = true, checkedTimestamp = 2_500),
                        NoteItem("Pain", checked = true),
                        NoteItem("Sel"),
                    ),
                modifiedTimestamp = 3_000,
            )
        }
        synchronise()
        idle()
        assertEquals(
            listOf("Beurre", ">Doux", "Sel", "x Lait", "x Pain"),
            (editor!!.get() as EditListActivity).shownItems(),
        )
        later(6_000)
        synchronise()
        idle()
        assertNotWrittenByThePhone(id, identity, 3_000)
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertNotWrittenByThePhone(id, identity, 3_000)
    }

    @Test
    fun `the empty item being written stays when the computer changes the list`() {
        val (id, identity) =
            insert(note("Courses", items = listOf(item("Lait", 0), item("Pain", 1))))
        val activity = open(EditListActivity::class.java, id)
        // "Add an item": a new item at the end, empty, with the cursor in it
        activity.findViewById<android.view.View>(R.id.AddItem).performClick()
        idle()
        assertEquals(listOf("Lait", "Pain", ""), activity.items())
        // An empty item is nothing to save: the note is given back a moment later
        later(300)
        assertFalse("nothing to save: not held", id in NotesBeingEdited)

        onComputer(identity) {
            it.copy(items = listOf(NoteItem("Beurre")) + it.items, modifiedTimestamp = 3_000)
        }
        synchronise()
        idle()

        // What the computer added is shown, and the item the user is about to write is still
        // there, where it was
        assertEquals(listOf("Beurre", "Lait", "Pain", ""), activity.items())
        // Written then: saved with the rest, on both devices
        val list =
            activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.MainListView)
        (list.findViewHolderForAdapterPosition(3) as ListItemVH)
            .binding
            .EditText
            .text!!
            .append("Sel")
        idle()
        later(6_000)
        synchronise()
        idle()
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertEquals(
            listOf("Beurre", "Lait", "Pain", "Sel"),
            computer.note(identity)!!.items.map { it.body },
        )
        assertEquals(listOf("Beurre", "Lait", "Pain", "Sel"), stored(id).items.map { it.body })
    }

    /**
     * Lines written on both devices in any order, the editor of the phone open, saving a moment
     * after each change, closed and opened again at any time, the messages moving whole or in part:
     * at the end both devices hold the same text, with each line written once.
     */
    @Test
    fun `lines written on both devices with the editor open are all there once`() {
        val failures = ArrayList<String>()
        for (seed in 0 until 24) {
            val random = kotlin.random.Random(seed)
            val (id, identity) = insert(note("N$seed", "début\nfin"))
            var activity = open(EditNoteActivity::class.java, id)
            val written = ArrayList<String>()
            fun phoneWrites() {
                val line = "t${seed}n${written.size}"
                val text = activity.body.text
                val starts = listOf(0) + text.indices.filter { text[it] == '\n' }.map { it + 1 }
                // (the cursor where the user writes)
                val at = starts.random(random)
                activity.body.requestFocus()
                activity.body.setSelection(at)
                text.insert(at, line + "\n")
                written += line
                idle(1)
            }
            fun computerWrites() {
                val line = "c${seed}n${written.size}"
                onComputer(identity) {
                    val lines = it.body.split("\n").toMutableList()
                    lines.add(random.nextInt(lines.size + 1), line)
                    it.copy(
                        body = lines.joinToString("\n"),
                        modifiedTimestamp = it.modifiedTimestamp + 1,
                    )
                }
                written += line
            }
            repeat(random.nextInt(8, 28)) {
                when (random.nextInt(12)) {
                    0,
                    1,
                    2 -> phoneWrites()
                    3,
                    4 -> computerWrites()
                    5,
                    6 -> {
                        synchronise()
                        idle(1)
                    }
                    7 -> later(random.nextLong(100, 3_000))
                    8 -> later(6_000)
                    9 -> {
                        // Some messages only, each way
                        onPhone.localChanged()
                        onComputer.localChanged()
                        repeat(random.nextInt(1, 4)) {
                            onPhone.nextOutgoing()?.let(toComputer::addLast)
                            deliver(toComputer, onComputer)
                            onComputer.nextOutgoing()?.let(toPhone::addLast)
                            deliver(toPhone, onPhone)
                        }
                        idle(1)
                    }
                    10 -> {
                        // Closed as the user does ("Back": saved), or left as the system does
                        // (its state saved, then destroyed), and opened again
                        if (random.nextBoolean()) {
                            activity.finish()
                            idle()
                            editor!!.pause().stop().destroy()
                        } else {
                            editor!!.pause().stop().saveInstanceState(android.os.Bundle()).destroy()
                        }
                        idle()
                        activity = open(EditNoteActivity::class.java, id)
                    }
                    else -> idle(1)
                }
            }
            repeat(2) {
                later(6_000)
                synchronise()
                idle()
            }
            val shown = activity.body.text.toString()
            editor!!.pause().stop().destroy()
            idle()
            synchronise()
            val onPhoneNow = stored(id).body
            val onComputerNow = computer.note(identity)!!.body
            val lines = onPhoneNow.split("\n")
            val wrong =
                (written + listOf("début", "fin")).filter { line ->
                    lines.count { it == line } != 1
                }
            if (onPhoneNow != onComputerNow || wrong.isNotEmpty() || shown != onPhoneNow) {
                failures +=
                    "seed $seed: not once: $wrong\n  phone:    ${onPhoneNow.replace("\n", "/")}" +
                        "\n  computer: ${onComputerNow.replace("\n", "/")}" +
                        "\n  shown:    ${shown.replace("\n", "/")}"
            }
        }
        assertEquals("${failures.size} failures", emptyList<String>(), failures.take(5))
    }

    /**
     * A line added by the computer at the end of the text is written in the database at the very
     * moment the user presses Enter there (the note is held from that key on, too late for this
     * version). The new line of the user stays, with the cursor: what is typed next is a line of
     * its own, not the end of the line of the computer.
     */
    @Test
    fun `a new line started where the computer adds a line stays, with the cursor`() {
        val (id, identity) = insert(note("Courses", "début\nfin"))
        val activity = open(EditNoteActivity::class.java, id)
        activity.body.requestFocus()
        activity.body.setSelection(9)
        onComputer(identity) { it.copy(body = "début\nfin\nPC", modifiedTimestamp = 3_000) }
        // Written on the phone; the editor is not told yet
        synchronise()
        activity.body.text.insert(9, "\n")
        idle()
        activity.body.text.insert(activity.body.selectionStart, "moi")
        idle()
        assertEquals("début\nfin\nmoi\nPC", activity.body.text.toString())
        later(6_000)
        synchronise()
        idle()
        editor!!.pause().stop().destroy()
        idle()
        synchronise()
        assertEquals("début\nfin\nmoi\nPC", stored(id).body)
        assertEquals("début\nfin\nmoi\nPC", computer.note(identity)!!.body)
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
