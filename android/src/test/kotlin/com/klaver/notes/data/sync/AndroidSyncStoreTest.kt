package com.klaver.notes.data.sync

import android.app.AlarmManager
import android.app.Application
import android.os.Environment
import android.text.SpannableStringBuilder
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.createNoteUrl
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.engine.LocalNote
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.sync.engine.SyncStore
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.security.MessageDigest
import java.util.Date
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The synchronisation over the database of the app ([AndroidSyncStore]): the phone is the real
 * database (Room) and the real files, the computer a device in memory, and the two sessions talk as
 * on a channel, message by message.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class AndroidSyncStoreTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var phone: AndroidSyncStore
    private val computer = MemorySyncStore("computer-database", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()

    private val notes
        get() = database.getBaseNoteDao()

    private val sync
        get() = database.getSyncDao()

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        phone = AndroidSyncStore(application, database)
        connect()
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        listOf(
                application.getCurrentImagesDirectory(),
                application.getCurrentFilesDirectory(),
                application.getCurrentAudioDirectory(),
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        File(application.filesDir, "sync").deleteRecursively()
    }

    /** A new channel: what was on its way is lost. */
    private fun connect(store: SyncStore = phone) {
        toComputer.clear()
        toPhone.clear()
        phone.prepare()
        onPhone = SyncSession(store, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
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

    private fun assertSettled() {
        assertTrue("the phone is not settled", onPhone.isSettled)
        assertTrue("the computer is not settled", onComputer.isSettled)
    }

    private fun note(
        title: String,
        body: String = "",
        type: Type = Type.NOTE,
        folder: Folder = Folder.NOTES,
        labels: List<String> = emptyList(),
        items: List<ListItem> = emptyList(),
        images: List<FileAttachment> = emptyList(),
        spans: List<SpanRepresentation> = emptyList(),
        reminders: List<Reminder> = emptyList(),
        hidden: Boolean = false,
    ) =
        BaseNote(
            id = 0,
            type = type,
            folder = folder,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = labels,
            body = body,
            spans = spans,
            items = items,
            images = images,
            files = emptyList(),
            audios = emptyList(),
            reminders = reminders,
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = hidden,
        )

    private fun insert(note: BaseNote): Pair<Long, String> = runBlocking {
        val id = notes.insert(note)
        id to sync.getNoteSync(id)!!.syncId
    }

    private fun stored(identity: String): BaseNote? = runBlocking { sync.getNoteBySyncId(identity) }

    private fun labels(): List<String> = runBlocking { sync.getLabels().map { it.value } }

    @Test
    fun `first synchronisation gives each device the notes and the labels of the other`() {
        runBlocking { database.getLabelDao().insert(Label("Travail", 0)) }
        val (_, shopping) = insert(note("Courses", "Lait\nPain", labels = listOf("Travail")))
        val (_, hidden) = insert(note("Secret", "caché", hidden = true))
        val (_, binned) = insert(note("Vieille", folder = Folder.DELETED))
        computer.addLabel("label000000000000000000000000002", "Maison")
        computer.put(
            COMPUTER_NOTE,
            Note(
                type = NoteType.LIST,
                title = "Ménage",
                labels = listOf("Maison"),
                items =
                    listOf(
                        NoteItem("Cuisine", checked = true, checkedTimestamp = 7),
                        NoteItem("Évier", isChild = true),
                        NoteItem("Jardin"),
                    ),
                timestamp = 3_000,
                modifiedTimestamp = 4_000,
            ),
        )

        synchronise()

        assertSettled()
        assertEquals(setOf(shopping, hidden, binned, COMPUTER_NOTE), computer.notes.keys)
        assertEquals("Lait\nPain", computer.note(shopping)?.body)
        assertEquals(true, computer.note(hidden)?.hidden)
        assertEquals(NoteFolder.DELETED, computer.note(binned)?.folder)
        assertEquals(listOf("Maison", "Travail"), labels().sorted())
        assertEquals(listOf("Maison", "Travail"), computer.labelTexts.sorted())
        // The list of the computer, as the editor of the phone keeps a list
        val list = stored(COMPUTER_NOTE)!!
        assertEquals(Type.LIST, list.type)
        // (checked items at the bottom, the default setting: the checked task and its subtask
        // are kept last, their order tells where they are in the list)
        assertEquals(listOf("Jardin", "Cuisine", "Évier"), list.items.map { it.body })
        assertEquals(listOf(2, 0, 1), list.items.map { it.order })
        assertEquals(listOf("Cuisine", "Évier", "Jardin"), list.toNote().items.map { it.body })
        assertEquals(listOf(true, false, false), list.toNote().items.map { it.checked })
        assertEquals(listOf(false, true, false), list.toNote().items.map { it.isChild })
        assertEquals(listOf("Maison"), list.labels)
        // Received: not to send back, and the date of the synchronisation is kept
        runBlocking {
            assertEquals(COMPUTER, sync.getNoteSyncBySyncId(COMPUTER_NOTE)?.origin)
            assertEquals(5_000L, sync.getDevice(COMPUTER)?.lastSyncTimestamp)
            assertEquals(4, sync.countNoteBases(COMPUTER))
        }
        // Nothing more to say, in this session or in another one
        toComputer.clear()
        connect()
        val sent = ArrayList<String>()
        onPhone.localChanged()
        while (true) sent += (onPhone.nextOutgoing() ?: break).text
        assertTrue(sent.toString(), sent.none { "\"type\":\"changes\"" in it })
    }

    @Test
    fun `changes of both devices to the same note are merged`() {
        val (id, identity) = insert(note("Voyage", "Train\nHôtel\nValise"))
        synchronise()

        runBlocking {
            notes.insert(
                stored(identity)!!.copy(
                    body = "Train réservé\nHôtel\nValise",
                    modifiedTimestamp = 3_000,
                )
            )
        }
        computer.put(
            identity,
            computer.note(identity)!!.copy(body = "Train\nHôtel\nValise\nPasseport", pinned = true),
        )
        synchronise()

        assertSettled()
        val merged = stored(identity)!!
        assertEquals(id, merged.id)
        assertEquals("Train réservé\nHôtel\nValise\nPasseport", merged.body)
        assertTrue(merged.pinned)
        assertEquals(merged.body, computer.note(identity)?.body)
    }

    @Test
    fun `a note deleted on the computer is deleted on the phone with its files and its alarms`() {
        val image = File(application.getCurrentImagesDirectory(), "photo.jpg")
        image.writeBytes(ByteArray(40) { 3 })
        val reminder = Reminder(1, Date(System.currentTimeMillis() + 3_600_000), null)
        val (id, identity) =
            insert(
                note(
                    "À supprimer",
                    images = listOf(FileAttachment("photo.jpg", "Photo.jpg", "image/jpeg")),
                    reminders = listOf(reminder),
                )
            )
        synchronise()
        assertArrayEquals(
            ByteArray(40) { 3 },
            computer.attachment(AttachmentKind.IMAGE, "photo.jpg"),
        )

        computer.delete(identity)
        synchronise()

        assertSettled()
        assertNull(stored(identity))
        assertNull(notes.get(id))
        assertFalse(image.exists())
        runBlocking {
            // The deletion came from the computer: its trace is not sent back to it
            assertEquals(COMPUTER, sync.getDeletedNote(identity)?.origin)
            assertNull(sync.getNoteBase(COMPUTER, identity))
        }
    }

    @Test
    fun `reminders received are scheduled`() {
        val alarms = shadowOf(application.getSystemService(AlarmManager::class.java))
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        computer.put(
            COMPUTER_NOTE,
            Note(
                title = "Rappel",
                reminders = listOf(NoteReminder(1, System.currentTimeMillis() + 3_600_000)),
            ),
        )
        synchronise()
        assertEquals(1, alarms.scheduledAlarms.size)

        // Put in the bin on the computer: no alarm any more
        computer.put(
            COMPUTER_NOTE,
            computer.note(COMPUTER_NOTE)!!.copy(folder = NoteFolder.DELETED),
        )
        synchronise()
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun `a label renamed on the computer is renamed on the phone and in its notes`() {
        runBlocking { database.getLabelDao().insert(Label("Travail", 0)) }
        val (_, identity) = insert(note("Réunion", labels = listOf("Travail")))
        synchronise()
        val labelId = runBlocking { sync.getLabelSync("Travail")!!.syncId }

        computer.renameLabel("Travail", "Boulot")
        computer.addLabel("label000000000000000000000000009", "Nouveau")
        synchronise()

        assertSettled()
        assertEquals(listOf("Boulot", "Nouveau"), labels().sorted())
        assertEquals(listOf("Boulot"), stored(identity)!!.labels)
        runBlocking {
            assertEquals(labelId, sync.getLabelSync("Boulot")?.syncId)
            assertEquals("label000000000000000000000000009", sync.getLabelSync("Nouveau")?.syncId)
        }
        // And the other way
        runBlocking { database.getCommonDao().updateLabel("Nouveau", "Renommé") }
        synchronise()
        assertEquals(listOf("Boulot", "Renommé"), computer.labelTexts.sorted())
        assertSettled()
    }

    @Test
    fun `a file of a note of the computer is received and its fingerprint kept`() {
        val content = ByteArray(700_000) { (it * 7).toByte() }
        computer.addAttachment(AttachmentKind.IMAGE, "depuis-le-pc.png", content)
        computer.put(
            COMPUTER_NOTE,
            Note(
                title = "Image",
                images = listOf(NoteFile("depuis-le-pc.png", "Image.png", "image/png")),
            ),
        )
        synchronise()

        assertSettled()
        val file = File(application.getCurrentImagesDirectory(), "depuis-le-pc.png")
        assertArrayEquals(content, file.readBytes())
        runBlocking {
            assertEquals(
                sha256(content),
                sync.getAttachmentHash("Images", "depuis-le-pc.png")?.sha256,
            )
            assertEquals(emptyList<PendingAttachment>(), sync.getPendingAttachments())
        }
        assertEquals(
            emptyList<File>(),
            File(application.filesDir, "sync/partial").listFiles()!!.toList(),
        )
    }

    @Test
    fun `a file cut on its way is taken up where it stopped`() {
        val content = ByteArray(900_000) { (it * 5).toByte() }
        computer.addAttachment(AttachmentKind.FILE, "gros.bin", content)
        computer.put(COMPUTER_NOTE, Note(title = "Gros", files = listOf(NoteFile("gros.bin"))))
        // Until the first piece is on the phone
        onPhone.localChanged()
        onComputer.localChanged()
        var pieces = 0
        var steps = 0
        while (pieces < 1) {
            onPhone.nextOutgoing()?.let(toComputer::addLast)
            deliver(toComputer, onComputer)
            onComputer.nextOutgoing()?.let(toPhone::addLast)
            if (toPhone.firstOrNull()?.bytes != null) pieces++
            deliver(toPhone, onPhone)
            check(++steps < 1_000)
        }
        onPhone.close()
        runBlocking { assertEquals(1, sync.getPendingAttachments().size) }
        assertFalse(File(application.getCurrentFilesDirectory(), "gros.bin").exists())

        connect()
        synchronise()

        assertSettled()
        assertArrayEquals(
            content,
            File(application.getCurrentFilesDirectory(), "gros.bin").readBytes(),
        )
        runBlocking { assertEquals(emptyList<PendingAttachment>(), sync.getPendingAttachments()) }
    }

    @Test
    fun `a note open in the editor waits until it is closed`() {
        val (id, identity) = insert(note("Liste", "Un\nDeux"))
        synchronise()

        NotesBeingEdited.begin(id)
        try {
            computer.put(
                identity,
                computer.note(identity)!!.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000),
            )
            synchronise()
            // Not written under the editor
            assertEquals("Un\nDeux", stored(identity)!!.body)
            assertFalse(onPhone.isSettled)
            // The editor saves what was typed
            runBlocking {
                notes.insert(
                    stored(identity)!!.copy(body = "Zéro\nUn\nDeux", modifiedTimestamp = 3_001)
                )
            }
        } finally {
            NotesBeingEdited.end(id)
        }
        synchronise()

        assertSettled()
        assertEquals("Zéro\nUn\nDeux\nTrois", stored(identity)!!.body)
        assertEquals("Zéro\nUn\nDeux\nTrois", computer.note(identity)?.body)
    }

    /**
     * Review 22, anomaly 2 (`archive/app-linux-synchro/22-rapport-revue.md`), corrected by the
     * sous-étape
     * 23. The editor in its real order (`EditActivity.onCreate`): the note is read while the screen
     *     is made (`NoteModel.prefetch`), the editor is shown later (`NoteModel.setState`). The
     *     editor used to hold the note only then: what the computer sent in between was written,
     *     the editor didn't know it, and its save wrote over it (the line of the computer lost on
     *     both devices). It now holds the note before it reads it.
     */
    @Test
    fun `a note received while its editor opens is not written over`() {
        val (id, identity) = insert(note("Liste", "Un\nDeux"))
        synchronise()

        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        val editor = ViewModelStore().apply { put("editor", model) }
        // The editor opens: the note is read
        model.prefetch(id)
        assertTrue("the editor holds the note as soon as it reads it", id in NotesBeingEdited)
        // The change of the computer arrives while the screen of the editor is made
        computer.put(
            identity,
            computer.note(identity)!!.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000),
        )
        synchronise()
        // The editor is shown, the user types, the note is saved, the editor is closed
        runBlocking {
            model.setState(id)
            assertEquals("Un\nDeux", model.body.toString())
            model.body = SpannableStringBuilder("Zéro\nUn\nDeux")
            model.saveNote(checkBackupOnSave = false)
        }
        editor.clear()
        assertFalse("the editor gave the note back", id in NotesBeingEdited)
        synchronise()

        assertSettled()
        assertEquals("Zéro\nUn\nDeux\nTrois", stored(identity)!!.body)
        assertEquals("Zéro\nUn\nDeux\nTrois", computer.note(identity)!!.body)
    }

    /**
     * Review 24, remark 5: the same, when the editor reads the note in `setState` alone, without
     * `prefetch`: the screen made again (rotation, theme, process restored: `EditActivity` only
     * reads ahead the first time) and the screen of the reminders. No test told a note held too
     * late there. The change of the computer arrives right after the editor read the note, before
     * it goes on.
     */
    @Test
    fun `a note received while its editor made again reads it is not written over`() {
        val (id, identity) = insert(note("Liste", "Un\nDeux"))
        synchronise()

        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        val editor = ViewModelStore().apply { put("editor", model) }
        // The editor, one step at a time: what it does after each wait is run by the test
        val steps = LinkedBlockingQueue<Runnable>()
        val stepping =
            object : CoroutineDispatcher() {
                override fun dispatch(context: CoroutineContext, block: Runnable) {
                    steps += block
                }
            }
        fun step() = checkNotNull(steps.poll(10, TimeUnit.SECONDS)) { "the editor is stuck" }
        val opening = CoroutineScope(stepping).launch { model.setState(id) }
        // The editor opens without having read ahead: it asks for the note…
        step().run()
        // … which is read: the editor goes on at its next step
        val afterTheRead = step()
        // The change of the computer arrives in between
        computer.put(
            identity,
            computer.note(identity)!!.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000),
        )
        synchronise()
        afterTheRead.run()
        while (!opening.isCompleted) step().run()
        // The user types, the note is saved, the editor is closed
        runBlocking {
            assertEquals("Un\nDeux", model.body.toString())
            model.body = SpannableStringBuilder("Zéro\nUn\nDeux")
            model.saveNote(checkBackupOnSave = false)
        }
        editor.clear()
        assertFalse("the editor gave the note back", id in NotesBeingEdited)
        synchronise()

        assertSettled()
        assertEquals("Zéro\nUn\nDeux\nTrois", stored(identity)!!.body)
        assertEquals("Zéro\nUn\nDeux\nTrois", computer.note(identity)!!.body)
    }

    /**
     * Sous-étape 27: the editor gives the note back while it has nothing to save, and the
     * synchronisation writes a version received then. A save of what the editor showed before it
     * merged that version (a change typed in the same moment) is merged with it, never written over
     * it.
     */
    @Test
    fun `a save of the editor never writes over a version received while it did not hold the note`() {
        val (id, identity) = insert(note("Liste", "Un\nDeux"))
        synchronise()
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        val editor = ViewModelStore().apply { put("editor", model) }
        runBlocking { model.setState(id) }
        model.releaseIfSaved()
        assertFalse("nothing to save: given back", id in NotesBeingEdited)
        computer.put(
            identity,
            computer.note(identity)!!.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000),
        )
        synchronise()
        assertEquals("Un\nDeux\nTrois", stored(identity)!!.body)
        // Typed before the editor showed it
        runBlocking {
            model.holdWhileChanged()
            model.body = SpannableStringBuilder("Zéro\nUn\nDeux")
            model.saveNote(checkBackupOnSave = false)
        }
        assertEquals("Zéro\nUn\nDeux\nTrois", stored(identity)!!.body)
        // The editor then merges what it did not show, and has nothing left to save
        val change = runBlocking { model.storedChange() }!!
        val merged = model.merge(change.base, model.getBaseNote(), change.stored!!).note
        assertTrue(model.rebased(change))
        model.takeMerged(merged)
        assertFalse(model.isModified())
        editor.clear()
        synchronise()

        assertSettled()
        assertEquals("Zéro\nUn\nDeux\nTrois", computer.note(identity)!!.body)
    }

    /**
     * Sous-étape 27: a reminder added in the editor while the note was not held is added to the
     * reminders the database holds: one received meanwhile is kept.
     */
    @Test
    fun `a reminder added in the editor keeps one received while it did not hold the note`() {
        val (id, identity) = insert(note("Rendez-vous"))
        synchronise()
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        val editor = ViewModelStore().apply { put("editor", model) }
        runBlocking { model.setState(id) }
        model.releaseIfSaved()
        val inAnHour = System.currentTimeMillis() + 3_600_000
        computer.put(
            identity,
            computer
                .note(identity)!!
                .copy(reminders = listOf(NoteReminder(0, inAnHour)), modifiedTimestamp = 3_000),
        )
        synchronise()
        runBlocking { model.addReminder(Reminder(0, Date(inAnHour + 60_000), null)) }
        editor.clear()
        synchronise()

        assertSettled()
        val expected = listOf(inAnHour, inAnHour + 60_000)
        assertEquals(expected, stored(identity)!!.reminders.map { it.dateTime.time })
        assertEquals(expected, computer.note(identity)!!.reminders.map { it.dateTime })
    }

    /**
     * The second window of the anomaly 2: the session looks whether the note is open, computes the
     * merge of the whole message, then writes. An editor that opens the note in between holds the
     * version of before: the write is refused in its own transaction, and waits for the editor.
     */
    @Test
    fun `a note opened in its editor while its merge is computed is not written`() {
        val (id, identity) = insert(note("Liste", "Un\nDeux"))
        synchronise()
        var editorOpens = false
        // The phone, where the editor opens the note after the session looked whether it is open
        val racing =
            object : SyncStore by phone {
                override fun localNote(id: String): LocalNote? {
                    if (editorOpens && id == identity) {
                        editorOpens = false
                        NotesBeingEdited.begin(this@AndroidSyncStoreTest.noteId)
                    }
                    return phone.localNote(id)
                }
            }
        noteId = id
        connect(racing)
        synchronise()
        try {
            computer.put(
                identity,
                computer.note(identity)!!.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 3_000),
            )
            editorOpens = true
            synchronise()
            assertTrue("the editor holds the note", id in NotesBeingEdited)
            assertEquals("not written under the editor", "Un\nDeux", stored(identity)!!.body)
            assertFalse(onPhone.isSettled)
            // The editor saves what was typed over the version it read
            runBlocking {
                notes.insert(
                    stored(identity)!!.copy(body = "Zéro\nUn\nDeux", modifiedTimestamp = 3_001)
                )
            }
        } finally {
            NotesBeingEdited.end(id)
        }
        synchronise()

        assertSettled()
        assertEquals("Zéro\nUn\nDeux\nTrois", stored(identity)!!.body)
        assertEquals("Zéro\nUn\nDeux\nTrois", computer.note(identity)!!.body)
    }

    /**
     * Review 24, remark 6 (`archive/app-linux-synchro/25-evaluation.md`), corrected by the
     * sous-étape 25. A box checked in the widget of a list read the list, then wrote it whole,
     * outside of any transaction and without holding the note: a version received in between (the
     * job of the synchronisation runs while the app is closed) was written over, and the item added
     * on the computer was lost on both devices. The widget now reads and writes in one transaction:
     * the synchronisation writes before it or after it, and merges.
     */
    @Test
    fun `an item checked in a widget while the list is received loses nothing`() {
        val (id, identity) =
            insert(
                note(
                    "Courses",
                    type = Type.LIST,
                    items =
                        listOf(
                            ListItem("Lait", false, false, 0, mutableListOf()),
                            ListItem("Pain", false, false, 1, mutableListOf()),
                        ),
                )
            )
        synchronise()
        var reads = 0
        var receiving: Thread? = null
        val real = notes
        // The DAO of the widget, where the list of the computer arrives right after the widget
        // read the one it is about to write (the second read, the one of updateChecked): the
        // synchronisation is given a second to write, which it does unless it has to wait
        val dao =
            object : BaseNoteDao by real {
                override fun get(id: Long): BaseNote? {
                    val read = real.get(id)
                    if (++reads == 2) {
                        val list = computer.note(identity)!!
                        computer.put(
                            identity,
                            list.copy(
                                items = list.items + NoteItem("Confiture"),
                                modifiedTimestamp = 3_000,
                            ),
                        )
                        receiving = thread { synchronise() }.also { it.join(1_000) }
                    }
                    return read
                }

                override suspend fun updateChecked(id: Long, position: Int, checked: Boolean) =
                    super.updateChecked(id, position, checked)

                override suspend fun updateChecked(
                    id: Long,
                    positions: List<Int>,
                    checked: Boolean,
                    touched: Int?,
                    keepStarted: Int?,
                ) = super.updateChecked(id, positions, checked, touched, keepStarted)
            }

        runBlocking { assertTrue(WidgetProvider.checkItem(database, id, 0, true, dao)) }
        receiving!!.join()
        synchronise()

        assertSettled()
        // (in any order: the phone keeps the checked items after the others)
        val onPhone = stored(identity)!!.items.map { it.body to it.checked }.sortedBy { it.first }
        val onComputer =
            computer.note(identity)!!.items.map { it.body to it.checked }.sortedBy { it.first }
        val expected = listOf("Confiture" to false, "Lait" to true, "Pain" to false)
        assertEquals("phone / computer", "$expected / $expected", "$onPhone / $onComputer")
    }

    /** The note the editor of the test above opens. */
    private var noteId = 0L

    /**
     * Sous-étape 23 (review 22, remark 12): rows of the tracking without their note (never
     * expected, the tracking is repaired when the synchronisation starts) filled a whole page of
     * changes: the store said "more notes changed" and gave none, and the session failed for ever
     * (`notes.last()` of an empty list).
     */
    @Test
    fun `changes of notes that are gone never stop the notes after them`() {
        insert(note("Avant"))
        val since = runBlocking { sync.getRevision() }
        // Three rows of the tracking whose notes don't exist, then a real note
        val raw = database.openHelper.writableDatabase
        for (number in 1..3) {
            raw.execSQL(
                "INSERT INTO NoteSync (noteId, syncId, revision, origin) VALUES (?, ?, ?, NULL)",
                arrayOf<Any>(9_000 + number, "f".repeat(31) + number, since + number),
            )
        }
        raw.execSQL("UPDATE SyncState SET revision = ?", arrayOf<Any>(since + 3))
        val (_, real) = insert(note("Après"))

        val changes = phone.changesSince(COMPUTER, since, limit = 2)

        assertEquals(listOf(real), changes.notes.map { it.id })
        assertFalse(changes.moreNotes)
        // And a whole synchronisation goes to its end
        synchronise()
        assertSettled()
        assertEquals("Après", computer.note(real)?.title)
    }

    @Test
    fun `a link to another note names it by its identity for the other devices`() {
        val (targetId, target) = insert(note("Cible"))
        val link =
            SpanRepresentation(0, 4, link = true, linkData = targetId.createNoteUrl(Type.NOTE))
        val (_, source) = insert(note("Source", "Lien vers la cible", spans = listOf(link)))
        synchronise()

        assertEquals("note://$target/NOTE", computer.note(source)?.spans?.single()?.linkData)
        // The phone keeps its own form, and the note is not seen as changed by the exchange
        assertEquals("note://$targetId/NOTE", stored(source)!!.spans.single().linkData)
        assertSettled()

        // A link made on the computer comes with the identity of its note
        computer.put(
            COMPUTER_NOTE,
            Note(
                title = "Du PC",
                body = "Voir",
                spans =
                    listOf(
                        com.klaver.notes.shared.model.NoteSpan(
                            0,
                            4,
                            link = true,
                            linkData = "note://$target/NOTE",
                        )
                    ),
            ),
        )
        synchronise()
        assertEquals("note://$target/NOTE", stored(COMPUTER_NOTE)!!.spans.single().linkData)
    }

    @Test
    fun `forgetting the device forgets what was kept for it`() {
        val (_, identity) = insert(note("Gardée"))
        synchronise()
        runBlocking {
            assertNotNull(sync.getNoteBase(COMPUTER, identity))
            sync.retainDevices(emptySet())
            assertNull(sync.getDevice(COMPUTER))
            assertNull(sync.getNoteBase(COMPUTER, identity))
            assertNull(sync.getNoteSyncBySyncId(COMPUTER_NOTE))
        }
        assertNotNull(stored(identity))
    }

    /**
     * Sous-étape 28: the scenario `simultane` of `scripts/sync-e2e.sh` on the real database of the
     * phone, in any order: the note held on both devices, changed on both, given back by each one
     * at any moment, the messages moving in any order, the channel cut at any point (a new
     * session). Both changes are on both devices at the end.
     */
    @Test
    fun `a note held and changed on both devices then given back in any order loses nothing`() {
        val failures = ArrayList<String>()
        for (seed in 0 until 400) {
            val random = kotlin.random.Random(seed)
            connect()
            val (id, identity) = insert(note("S$seed", "milieu"))
            synchronise()
            NotesBeingEdited.begin(id)
            computer.editing += identity
            var phoneHeld = true
            var computerHeld = true
            var phoneWrote = false
            var computerWrote = false
            fun phoneWrites() {
                if (phoneWrote) return
                phoneWrote = true
                runBlocking {
                    notes.insert(
                        stored(identity)!!.copy(body = "milieu\nfin", modifiedTimestamp = 9_000)
                    )
                }
            }
            fun computerWrites() {
                if (computerWrote) return
                computerWrote = true
                computer.put(
                    identity,
                    computer.note(identity)!!.copy(body = "début\nmilieu", modifiedTimestamp = 11),
                )
            }
            var steps = 0
            while ((phoneHeld || computerHeld) && steps < 300) {
                steps++
                when (random.nextInt(12)) {
                    0 -> onPhone.localChanged()
                    1 -> onComputer.localChanged()
                    2 -> onPhone.nextOutgoing()?.let(toComputer::addLast)
                    3 -> onComputer.nextOutgoing()?.let(toPhone::addLast)
                    4 -> deliver(toPhone, onPhone)
                    5 -> deliver(toComputer, onComputer)
                    6 -> phoneWrites()
                    7 -> computerWrites()
                    8 ->
                        if (phoneWrote && phoneHeld && random.nextInt(4) == 0) {
                            phoneHeld = false
                            NotesBeingEdited.end(id)
                            onPhone.localChanged()
                        }
                    9 ->
                        if (computerWrote && computerHeld && random.nextInt(4) == 0) {
                            computerHeld = false
                            computer.editing -= identity
                            onComputer.localChanged()
                        }
                    10 -> if (random.nextInt(6) == 0) connect()
                    else -> Unit
                }
            }
            phoneWrites()
            computerWrites()
            if (phoneHeld) NotesBeingEdited.end(id)
            computer.editing -= identity
            if (random.nextBoolean()) connect()
            synchronise()
            synchronise()
            val onPhoneNow = stored(identity)?.body
            val onComputerNow = computer.note(identity)?.body
            val expected = "début\nmilieu\nfin"
            if (onPhoneNow != expected || onComputerNow != expected) {
                failures +=
                    "seed $seed: phone=${onPhoneNow?.replace("\n", "/")} " +
                        "computer=${onComputerNow?.replace("\n", "/")} " +
                        "settled=${onPhone.isSettled}/${onComputer.isSettled}"
            }
        }
        assertEquals("${failures.size} failures", emptyList<String>(), failures.take(10))
    }

    private companion object {
        const val PHONE = "phone000000000000000000000000001"
        const val COMPUTER = "computer000000000000000000000002"
        const val COMPUTER_NOTE = "computernote00000000000000000001"

        fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }
}
