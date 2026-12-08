package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.AndroidSyncStore
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.editor
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * B3 of 21f: a note, a list or a document in the bin that the user writes in, in its editor, leaves
 * the bin, and the computer gets it out of the bin too (the case of the user: put in the bin on the
 * computer, the phone got it there, then its title changed and text written on the phone). A note
 * written in and then put in the bin from its editor stays there.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorBinWriteTest {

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

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val database: NotesDatabase
        get() = com.klaver.notes.test.database

    private val images
        get() = appContext.getCurrentImagesDirectory()!!

    private lateinit var phone: AndroidSyncStore
    private val computer = MemorySyncStore("computer-database", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()
    private var editor: ActivityController<out EditActivity>? = null

    @Before
    fun setUp() {
        unstickComposeUiDispatchers()
        koinOnThisApplication()
        NotesBeingEdited.clear()
        phone = AndroidSyncStore(context, database)
        phone.prepare()
        onPhone = SyncSession(phone, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
        NotesBeingEdited.addListener(givenBack)
    }

    private val givenBack: () -> Unit = { onPhone.localChanged() }

    @After
    fun tearDown() {
        editor?.let { if (!it.get().isDestroyed) it.pause().stop().destroy() }
        idle()
        NotesBeingEdited.removeListener(givenBack)
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        images.listFiles()?.forEach { it.delete() }
    }

    /** Lets the editor run: its reads and saves on Dispatchers.IO, then the main thread. */
    private fun idle(times: Int = 4) {
        repeat(times) {
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            Thread.sleep(60)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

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

    private fun note(type: Type, title: String) =
        BaseNote(
            id = 0,
            type = type,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = emptyList(),
            body = "",
            spans = emptyList(),
            items =
                if (type == Type.LIST) listOf(ListItem("Lait", false, false, 0, mutableListOf()))
                else emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private fun create(type: Type, title: String): Long = runBlocking {
        if (type == Type.DOCUMENT) {
            File(images, "original1.jpg").writeBytes(ByteArray(3_000) { it.toByte() })
            File(images, "processed1.jpg").writeBytes(ByteArray(1_000) { (it + 1).toByte() })
            val page =
                NotePage(
                    id = "page1".padEnd(32, '0'),
                    original = NoteFile("original1.jpg", "IMG_1.jpg", "image/jpeg"),
                    processed = "processed1.jpg",
                )
            DocumentPages(appContext, database).create(note(type, title).copy(pages = listOf(page)))
        } else {
            database.getBaseNoteDao().insert(note(type, title))
        }
    }

    private fun stored(id: Long) =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }

    private fun identityOf(id: Long): String = runBlocking {
        database.getSyncDao().getNoteSync(id)!!.syncId
    }

    private fun open(id: Long, type: Type): EditActivity {
        val controller =
            Robolectric.buildActivity(
                    type.editor,
                    Intent(context, type.editor)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        editor = controller
        idle()
        return controller.get()
    }

    /** Saves the editor while it stays open, as when the app is left. */
    private fun saveWhileOpen() {
        editor!!.saveInstanceState(Bundle())
        idle()
    }

    private fun close() {
        editor!!.get().finish()
        idle()
        editor!!.pause().stop().destroy()
        idle()
    }

    private val EditActivity.titleField: EditText
        get() = findViewById(R.id.EnterTitle)

    @Test
    fun `a note, a list or a document of the bin written in leaves the bin on both devices`() {
        for (type in listOf(Type.NOTE, Type.LIST, Type.DOCUMENT)) {
            val id = create(type, "Assurance")
            val identity = identityOf(id)
            synchronise()
            // In the bin on the computer, then on the phone too
            computer.put(
                identity,
                computer
                    .note(identity)!!
                    .copy(folder = NoteFolder.DELETED, modifiedTimestamp = 3_000),
            )
            synchronise()
            assertEquals("$type", Folder.DELETED, stored(id).folder)

            // Its title changed, then written in again, in its editor on the phone
            val activity = open(id, type)
            activity.titleField.append(" habitation")
            saveWhileOpen()
            assertEquals(
                "$type",
                Folder.NOTES to "Assurance habitation",
                stored(id).let { it.folder to it.title },
            )
            activity.titleField.append(" 2026")
            close()
            synchronise()

            assertEquals("$type", Folder.NOTES, stored(id).folder)
            assertEquals("$type", NoteFolder.NOTES, computer.note(identity)!!.folder)
            assertEquals("$type", "Assurance habitation 2026", computer.note(identity)!!.title)
        }
    }

    @Test
    fun `a note of the bin only opened stays in it, and one written in then put in the bin too`() {
        val opened = create(Type.NOTE, "Ouverte")
        runBlocking(Dispatchers.IO) {
            database.getBaseNoteDao().move(longArrayOf(opened), Folder.DELETED, 3_000)
        }
        open(opened, Type.NOTE)
        close()
        assertEquals(Folder.DELETED, stored(opened).folder)

        val binned = create(Type.NOTE, "Changée")
        val activity = open(binned, Type.NOTE)
        activity.titleField.append(" puis jetée")
        activity.handler.handleAction(EditAction.DELETE)
        idle()
        editor!!.pause().stop().destroy()
        idle()
        assertEquals(
            Folder.DELETED to "Changée puis jetée",
            stored(binned).let { it.folder to it.title },
        )
    }

    private val EditActivity.handler: NoteActionHandler
        get() =
            EditActivity::class.java.getDeclaredMethod("getActionHandler").let {
                it.isAccessible = true
                it.invoke(this) as NoteActionHandler
            }
}
