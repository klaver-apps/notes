package com.klaver.notes.desktop.sync

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.backup.BackupArchive
import com.klaver.notes.desktop.backup.NotesImportResult
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.desktop.data.containsPlainText
import com.klaver.notes.desktop.editor.EditorStore
import com.klaver.notes.desktop.editor.EditorTab
import com.klaver.notes.desktop.editor.NoteEditorState
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.sync_update_other_device
import com.klaver.notes.desktop.resources.sync_update_this_device
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.pageCount
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncDecoded
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncHello
import com.klaver.notes.shared.sync.engine.SyncAmount
import com.klaver.notes.shared.sync.engine.SyncEnd
import com.klaver.notes.shared.sync.engine.SyncRunner
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.transport.DeviceIdentity
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.Frame
import com.klaver.notes.shared.transport.LocalDevice
import com.klaver.notes.shared.transport.MemoryPairedDeviceStore
import com.klaver.notes.shared.transport.PairedDevice
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.SelfSignedCertificate
import com.klaver.notes.shared.transport.SyncClient
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The synchronisation of the app, with its real data on both sides: the computer is the service of
 * the app over its encrypted database; the phone is played by a second data folder of the app,
 * which calls the computer as a phone does ([SyncClient], [SyncRunner]).
 */
class SyncSynchronisationTest {
    private val computerDir = TestDataDir("notes-sync-computer")
    private val phoneDir = TestDataDir("notes-sync-phone")
    private val computer: NotesStorage = computerDir.open()
    private val phone: NotesStorage = phoneDir.open()
    /** The clock of the service: when a device is forgotten, when what is kept for it expires. */
    @Volatile private var now = System.currentTimeMillis()
    private val service =
        SyncService(
            computerDir.dir,
            SyncOptions(port = 0, discovery = false),
            computer.identityStore(),
            computer,
            clock = { now },
        )
    private val control = ControlSocket(computerDir.dir, service, computer)
    private val phoneDevice = newPhone("Pixel")
    private val phoneDevices = MemoryPairedDeviceStore()
    private val client = SyncClient(phoneDevice, phoneDevices)
    private val phoneStore = DesktopSyncStore(phone)
    private val sessions = ArrayList<Session>()

    private class Session(val runner: SyncRunner) {
        val ended = LinkedBlockingQueue<SyncEnd>()
    }

    @After
    fun cleanUp() {
        uiScope.cancel()
        ui.close()
        sessions.forEach { it.runner.close() }
        control.close()
        service.close()
        computer.close()
        phone.close()
        computerDir.delete()
        phoneDir.delete()
    }

    private val address: InetSocketAddress
        get() = InetSocketAddress(InetAddress.getLoopbackAddress(), service.state.value.port!!)

    private fun pair(): PairedDevice {
        service.start()
        return pairAgain()
    }

    /** Pairs the phone with the computer that runs already. */
    private fun pairAgain(): PairedDevice {
        assertEquals("ok", control.execute("pairing open"))
        val session = client.pair(address)
        session.accept()
        // (the phone has its code a moment before the computer shows the request)
        waitUntil { service.state.value.pairing != null }
        assertEquals("ok", control.execute("pairing accept ${session.code}"))
        assertEquals(PairingSession.Result.PAIRED, session.await())
        waitUntil {
            service.state.value.devices.isNotEmpty() && service.state.value.pairing == null
        }
        assertEquals("ok", control.execute("pairing close"))
        return phoneDevices.all().single()
    }

    /** The phone opens a channel and synchronises on it until the channel is closed. */
    private fun connect(computer: PairedDevice, store: DesktopSyncStore = phoneStore): Session {
        val connection = client.connect(computer)
        val runner =
            SyncRunner(
                connection,
                SyncSession(store, phoneDevice.id, computer.id, System::currentTimeMillis),
            )
        val session = Session(runner)
        sessions += session
        thread(isDaemon = true) { session.ended += runner.run() }
        return session
    }

    private fun Session.settle() {
        // What the test has just written is looked at first: a session not told yet of the last
        // change would still say "up to date" (seen once in a full run, sous-étape 23)
        runner.localChanged()
        assertTrue("the phone is not up to date", runner.awaitSettled(20_000))
        assertTrue("the computer is not up to date", service.awaitSettled(20_000))
    }

    private fun NotesStorage.notes() =
        database.readBlocking { allNotes() }.associate { it.id to it.note }

    private fun NotesStorage.labels() =
        database.readBlocking { labels() }.map { Triple(it.id, it.value, it.order) }

    @Test
    fun firstSynchronisationGivesEachDeviceEverythingOfTheOther() {
        SampleData.fill(computer)
        val written =
            phone.database.writeBlocking {
                addLabel("Du téléphone")
                createNote(
                    Note(
                        title = "Note du téléphone",
                        body = "texte",
                        labels = listOf("Du téléphone"),
                    )
                )
            }
        val paired = pair()
        val session = connect(paired)
        session.settle()

        assertEquals(computer.notes(), phone.notes())
        assertEquals(24, phone.notes().size)
        assertEquals(computer.labels(), phone.labels())
        assertNotNull(computer.notes()[written.id])
        // Hidden notes, the bin and the archive are synchronised like the rest
        assertEquals(5, phone.notes().values.count { it.hidden })
        assertTrue(phone.notes().values.any { it.folder == NoteFolder.DELETED })
        // The files of the notes came, with the same content, and are encrypted on the phone too
        val files = computer.database.readBlocking { attachments() }
        assertEquals(19, files.size)
        for (file in files) {
            assertArrayEquals(
                file.name,
                computer.attachments.readBytes(file.kind, file.name),
                phone.attachments.readBytes(file.kind, file.name),
            )
        }
        assertEquals(emptyList<Any>(), phoneStore.pendingAttachments())
        // The screen is told
        val row = service.state.value.devices.single()
        assertTrue(row.connected)
        assertTrue(row.upToDate)
        assertNotNull(row.lastSync)
        assertNull(row.problem)
        // Nothing of the notes is readable in the folder of the phone
        assertFalse(containsPlainText(phoneDir.dir, "Note du téléphone"))
    }

    @Test
    fun changesMadeWhileConnectedGoBothWaysAtOnce() {
        val paired = pair()
        val session = connect(paired)
        session.settle()

        // On the computer, as its window does (suspend functions of the database)
        val id =
            computer.database.writeBlocking {
                createNote(Note(title = "Courses", body = "Lait")).id
            }
        waitUntil { phone.notes()[id]?.body == "Lait" }
        // On the phone
        phone.database.writeBlocking { putNote(id, Note(title = "Courses", body = "Lait\nPain")) }
        session.runner.localChanged()
        waitUntil { computer.notes()[id]?.body == "Lait\nPain" }
        // Put in the bin on the computer, then deleted for good
        computer.database.writeBlocking { updateNote(id) { it.copy(folder = NoteFolder.DELETED) } }
        waitUntil { phone.notes()[id]?.folder == NoteFolder.DELETED }
        computer.database.writeBlocking { deleteNote(id) }
        waitUntil { id !in phone.notes() }
        session.settle()
        // Its trace is not needed any more once the phone has got it
        waitUntil { computer.database.readBlocking { deletedNote(id) } == null }
    }

    @Test
    fun noteChangedOnBothDevicesWhileApartIsMerged() {
        val paired = pair()
        val id =
            computer.database.writeBlocking {
                createNote(
                        Note(
                            title = "Voyage",
                            body = "Train\nHôtel\nValise",
                            modifiedTimestamp = 10,
                        )
                    )
                    .id
            }
        connect(paired).also { it.settle() }.runner.close()
        waitUntil { !service.state.value.devices.single().connected }

        computer.database.writeBlocking {
            putNote(
                id,
                Note(
                    title = "Voyage",
                    body = "Train réservé\nHôtel\nValise",
                    modifiedTimestamp = 20,
                ),
            )
        }
        phone.database.writeBlocking {
            putNote(
                id,
                Note(
                    title = "Voyage",
                    body = "Train\nHôtel\nValise\nPasseport",
                    modifiedTimestamp = 21,
                ),
            )
        }
        connect(paired).settle()

        assertEquals("Train réservé\nHôtel\nValise\nPasseport", computer.notes()[id]?.body)
        assertEquals(computer.notes(), phone.notes())
    }

    /**
     * Sous-étape 23 (revue 22, anomalie 1): the data folder of a device is put back as it was
     * earlier (a backup of the system), then written so much that its revisions pass those the
     * other device had got. What it wrote since must reach the other device, and stay.
     */
    @Test
    fun anOlderCopyOfTheDataFolderPutBackAndWrittenSinceLosesNothing() {
        val paired = pair()
        val id =
            phone.database.writeBlocking {
                createNote(Note(title = "Courses", body = "Lait\nPain", modifiedTimestamp = 10)).id
            }
        connect(paired).also { it.settle() }.runner.close()
        waitUntil { !service.state.value.devices.single().connected }
        // The copy: the folder as it is now
        phone.database.checkpoint()
        val copyDir = TestDataDir("notes-sync-copy")
        assertTrue(phoneDir.dir.copyRecursively(copyDir.dir, overwrite = true))
        // What happens after the copy, and reaches the computer
        val draft = phone.database.writeBlocking { createNote(Note(title = "Brouillon 0")).id }
        repeat(4) { phone.database.writeBlocking { putNote(draft, Note(title = "Brouillon $it")) } }
        connect(paired).also { it.settle() }.runner.close()
        waitUntil { !service.state.value.devices.single().connected }

        // The copy is put back, and the user writes more than there was since the copy
        val copy = copyDir.open()
        try {
            copy.database.writeBlocking {
                putNote(
                    id,
                    Note(title = "Courses", body = "Lait\nPain\nThé", modifiedTimestamp = 20),
                )
            }
            repeat(8) { copy.database.writeBlocking { createNote(Note(title = "Nouvelle $it")) } }
            assertTrue(
                "the revisions passed those of before",
                copy.database.readBlocking { revision() } >
                    phone.database.readBlocking { revision() },
            )
            val session = connect(paired, DesktopSyncStore(copy))
            session.settle()
            assertEquals("Lait\nPain\nThé", computer.notes()[id]?.body)

            computer.database.writeBlocking {
                putNote(
                    id,
                    Note(
                        title = "Courses",
                        body = "Lait\nPain\nThé\nConfiture",
                        modifiedTimestamp = 30,
                    ),
                )
            }
            waitUntil { copy.notes()[id]?.body == "Lait\nPain\nThé\nConfiture" }
            session.settle()
            assertEquals(computer.notes(), copy.notes())
            session.runner.close()
        } finally {
            copy.close()
            copyDir.delete()
        }
    }

    @Test
    fun labelRenamedOnTheComputerIsRenamedOnThePhone() {
        val paired = pair()
        computer.database.writeBlocking {
            addLabel("Travail")
            createNote(Note(title = "Réunion", labels = listOf("Travail")))
        }
        val session = connect(paired)
        session.settle()
        assertEquals(listOf("Travail"), phone.labels().map { it.second })

        computer.database.writeBlocking { renameLabel("Travail", "Boulot") }
        waitUntil { phone.labels().map { it.second } == listOf("Boulot") }
        session.settle()
        assertEquals(listOf("Boulot"), phone.notes().values.single().labels)
        assertEquals(computer.labels(), phone.labels())
    }

    @Test
    fun noteOpenInTheEditorOfTheComputerIsMergedOnceClosed() {
        val paired = pair()
        val id =
            computer.database.writeBlocking {
                createNote(Note(title = "Liste", body = "Un\nDeux", modifiedTimestamp = 10)).id
            }
        val session = connect(paired)
        session.settle()

        assertEquals("ok", control.execute("edit begin $id"))
        phone.database.writeBlocking {
            putNote(id, Note(title = "Liste", body = "Un\nDeux\nTrois", modifiedTimestamp = 20))
        }
        session.runner.localChanged()
        Thread.sleep(500)
        // Not written under the editor, and the computer doesn't say it is up to date
        assertEquals("Un\nDeux", computer.notes()[id]?.body)
        assertFalse(service.state.value.devices.single().upToDate)

        // The editor saves what was typed, then closes
        computer.database.writeBlocking {
            putNote(id, Note(title = "Liste", body = "Zéro\nUn\nDeux", modifiedTimestamp = 21))
        }
        assertEquals("ok", control.execute("edit end $id"))
        waitUntil { computer.notes()[id]?.body == "Zéro\nUn\nDeux\nTrois" }
        session.settle()
        assertEquals(computer.notes(), phone.notes())
    }

    /** The thread of the interface of the editors these tests open, as the window's. */
    private val ui = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val uiScope = CoroutineScope(SupervisorJob() + ui)

    /** Opens the note [id] in an editor of the computer, as its window does (`NoteEditor`). */
    private fun openEditor(id: String): NoteEditorState {
        val store = EditorStore(computer.database)
        val editor = onUi { NoteEditorState(store, uiScope, id, computer.notes().getValue(id)) }
        uiScope.launch { store.observe(id).collect { editor.onStored(it) } }
        return editor
    }

    private fun <T> onUi(block: suspend () -> T): T = runBlocking(ui) { block() }

    /** Closes [editor] and waits for its last save. */
    private fun close(editor: NoteEditorState) {
        onUi { editor.close() }
        Thread.sleep(200)
        onUi {}
    }

    /**
     * Sous-étape 27: a note open in the editor of the computer, without a change of its own, shows
     * at once what the phone changed, text then list (before: it was held while open, and changed
     * once closed and opened again).
     */
    @Test
    fun aNoteOpenInTheEditorOfTheComputerShowsAChangeOfThePhoneAtOnce() {
        val paired = pair()
        val (text, list) =
            computer.database.writeBlocking {
                createNote(Note(title = "Texte", body = "Un\nDeux", modifiedTimestamp = 10)).id to
                    createNote(
                            Note(
                                type = NoteType.LIST,
                                title = "Liste",
                                items = listOf(NoteItem("Lait"), NoteItem("Pain")),
                                modifiedTimestamp = 10,
                            )
                        )
                        .id
            }
        val session = connect(paired)
        session.settle()
        val textEditor = openEditor(text)
        val listEditor = openEditor(list)

        phone.database.writeBlocking {
            updateNote(text) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 20) }
            updateNote(list) {
                it.copy(
                    items =
                        listOf(NoteItem("Lait", checked = true), NoteItem("Pain"), NoteItem("Sel")),
                    modifiedTimestamp = 20,
                )
            }
        }
        session.runner.localChanged()
        waitUntil { onUi { textEditor.body.text } == "Un\nDeux\nTrois" }
        waitUntil {
            onUi { listEditor.note.items } ==
                listOf(NoteItem("Lait", checked = true), NoteItem("Pain"), NoteItem("Sel"))
        }
        session.settle()
        assertEquals(computer.notes(), phone.notes())
        // Nothing to save: closed, they write nothing
        val revision = computer.database.readBlocking { revision() }
        close(textEditor)
        close(listEditor)
        assertEquals(revision, computer.database.readBlocking { revision() })
    }

    /**
     * Sous-étape 27: changes on both sides while the note is open on the computer, the computer's
     * not saved yet: nothing is lost, the editor ends up with both.
     */
    @Test
    fun aNoteChangedOnBothSidesWhileOpenOnTheComputerLosesNothing() {
        val paired = pair()
        val id =
            computer.database.writeBlocking {
                createNote(Note(title = "Liste", body = "Un\nDeux", modifiedTimestamp = 10)).id
            }
        val session = connect(paired)
        session.settle()
        val editor = openEditor(id)

        // Typed on the computer, not saved yet (a second later)
        onUi { editor.onBodyChange(TextFieldValue("Zéro\nUn\nDeux", TextRange(5))) }
        phone.database.writeBlocking {
            updateNote(id) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 20) }
        }
        session.runner.localChanged()
        waitUntil { onUi { editor.body.text } == "Zéro\nUn\nDeux\nTrois" }
        // The cursor stays after what was typed
        assertEquals(TextRange(5), onUi { editor.body.selection })
        session.settle()
        waitUntil { computer.notes()[id]?.body == "Zéro\nUn\nDeux\nTrois" }
        session.settle()
        assertEquals("Zéro\nUn\nDeux\nTrois", phone.notes()[id]?.body)
        close(editor)
        session.settle()
        assertEquals(computer.notes(), phone.notes())
    }

    /** The main window of the computer with its tabs, on the thread of its interface. */
    private val writes = PendingWrites()

    private fun mainModel(): MainModel = onUi {
        MainModel(computer.database, uiScope, writes = writes)
    }

    /** Opens the notes [ids] in tabs of [model], the last one shown; returns their tabs. */
    private fun openTabs(model: MainModel, vararg ids: String): List<EditorTab> = onUi {
        val stored = computer.database.read { allNotes() }.associateBy { it.id }
        ids.map { id ->
            model.openNote(stored.getValue(id))
            model.editors.tabOf(id)!!
        }
    }

    /** Closes the tabs of [model] and waits for their last saves, as the app quit does. */
    private fun closeTabs(model: MainModel) {
        onUi { model.closeEditors() }
        assertTrue(writes.awaitAll(10_000))
        onUi {}
    }

    /**
     * Nouveau design, sous-étape 03: several notes open at once, one a tab. A note in a tab that is
     * not shown, without a change of its own, shows what the phone changed at once, as the note of
     * the tab shown (before: only the editor on screen followed its note).
     */
    @Test
    fun aNoteInATabNotShownShowsAChangeOfThePhoneAtOnce() {
        val paired = pair()
        val (first, second) =
            computer.database.writeBlocking {
                createNote(Note(title = "Un", body = "Un\nDeux", modifiedTimestamp = 10)).id to
                    createNote(Note(title = "Deux", body = "Rien", modifiedTimestamp = 10)).id
            }
        val session = connect(paired)
        session.settle()
        val model = mainModel()
        val (hiddenTab, shownTab) = openTabs(model, first, second)
        assertEquals(second, model.editors.activeNoteId.value)

        phone.database.writeBlocking {
            updateNote(first) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 20) }
            updateNote(second) { it.copy(title = "Deux !", modifiedTimestamp = 20) }
        }
        session.runner.localChanged()
        waitUntil { onUi { hiddenTab.state.body.text } == "Un\nDeux\nTrois" }
        waitUntil { onUi { shownTab.note.title } == "Deux !" }
        session.settle()
        assertEquals(computer.notes(), phone.notes())
        // Nothing to save: closed, the tabs write nothing
        val revision = computer.database.readBlocking { revision() }
        closeTabs(model)
        assertEquals(revision, computer.database.readBlocking { revision() })
    }

    /**
     * Nouveau design, sous-étape 03: a note changed on both sides while it is in a tab that is not
     * shown, the change of the computer not saved yet (typed just as the tab was left): held, it is
     * saved a moment later, then what the phone sent is merged into it. Nothing is lost.
     */
    @Test
    fun aNoteInATabNotShownChangedOnBothSidesLosesNothing() {
        val paired = pair()
        val (first, second) =
            computer.database.writeBlocking {
                createNote(Note(title = "Liste", body = "Un\nDeux", modifiedTimestamp = 10)).id to
                    createNote(Note(title = "Autre", body = "Rien", modifiedTimestamp = 10)).id
            }
        val session = connect(paired)
        session.settle()
        val model = mainModel()
        val (tab) = openTabs(model, first, second)

        onUi { tab.state.onBodyChange(TextFieldValue("Zéro\nUn\nDeux", TextRange(5))) }
        assertTrue(first in computer.database.editing)
        phone.database.writeBlocking {
            updateNote(first) { it.copy(body = "Un\nDeux\nTrois", modifiedTimestamp = 20) }
        }
        session.runner.localChanged()
        waitUntil { onUi { tab.state.body.text } == "Zéro\nUn\nDeux\nTrois" }
        session.settle()
        waitUntil { computer.notes()[first]?.body == "Zéro\nUn\nDeux\nTrois" }
        session.settle()
        assertEquals("Zéro\nUn\nDeux\nTrois", phone.notes()[first]?.body)
        // The tab is still open, on the note both devices have
        assertEquals(listOf(first, second), onUi { model.editors.tabs.value.map { it.noteId } })
        closeTabs(model)
        session.settle()
        assertEquals(computer.notes(), phone.notes())
        assertFalse(first in computer.database.editing)
    }

    /**
     * Nouveau design, sous-étape 03: a note deleted for good on the phone closes its tab on the
     * computer, shown or not, and is never written again by it.
     */
    @Test
    fun aNoteDeletedOnThePhoneClosesItsTab() {
        val paired = pair()
        val (first, second) =
            computer.database.writeBlocking {
                createNote(Note(title = "Un", body = "Un", modifiedTimestamp = 10)).id to
                    createNote(Note(title = "Deux", body = "Deux", modifiedTimestamp = 10)).id
            }
        val session = connect(paired)
        session.settle()
        val model = mainModel()
        openTabs(model, first, second)

        phone.database.writeBlocking { deleteNote(first) }
        session.runner.localChanged()
        waitUntil { onUi { model.editors.tabs.value.map { it.noteId } } == listOf(second) }
        phone.database.writeBlocking { deleteNote(second) }
        session.runner.localChanged()
        waitUntil { onUi { model.editors.tabs.value.isEmpty() } }
        assertNull(onUi { model.editors.active.value })
        session.settle()
        closeTabs(model)
        session.settle()
        assertTrue(computer.notes().isEmpty())
        assertEquals(computer.notes(), phone.notes())
    }

    /**
     * Nouveau design, sous-étape 08, through a real synchronisation: the counts and the labels of
     * the menu, the label shown, and the row of the phone follow what the phone does, with nobody
     * touching the window.
     */
    @Test
    fun theMenuFollowsWhatThePhoneDoesThroughARealSynchronisation() {
        val paired = pair()
        val session = connect(paired)
        session.settle()
        val model = mainModel()
        // The row of the phone in the menu is built from this state: connected, up to date
        val row = service.state.value.devices.single()
        assertTrue(row.connected && row.upToDate)

        phone.database.writeBlocking {
            addLabel("Du téléphone")
            createNote(
                Note(
                    type = NoteType.LIST,
                    title = "Courses",
                    labels = listOf("Du téléphone"),
                    reminders = listOf(NoteReminder(id = 0, dateTime = now + 3_600_000)),
                    modifiedTimestamp = 10,
                )
            )
        }
        session.runner.localChanged()
        waitUntil {
            val summary = onUi { model.overview.value }
            onUi { model.labels.value }.any { it.value == "Du téléphone" } &&
                summary.counts[NoteType.LIST] == 1 &&
                summary.labelCounts["Du téléphone"] == 1 &&
                summary.reminderCount == 1
        }

        // The label shown is renamed on the phone: the window follows it; deleted there, it leaves
        onUi { model.navigate(Screen.LabelNotes("Du téléphone")) }
        phone.database.writeBlocking { renameLabel("Du téléphone", "Du portable") }
        session.runner.localChanged()
        waitUntil { onUi { model.screen.value } == Screen.LabelNotes("Du portable") }
        assertEquals(listOf("Du portable"), onUi { model.overview.value.labelCounts.keys.toList() })
        phone.database.writeBlocking { deleteLabel("Du portable") }
        session.runner.localChanged()
        waitUntil { onUi { model.screen.value } == Screen.Overview }
        waitUntil { onUi { model.labels.value }.none { it.value.startsWith("Du ") } }
        session.settle()

        // The channel lost: the row says it is not connected
        session.runner.close()
        waitUntil { !service.state.value.devices.single().connected }
        assertEquals(computer.notes(), phone.notes())
    }

    @Test
    fun fileAddedOnThePhoneComesWithItsNote() {
        val paired = pair()
        val session = connect(paired)
        session.settle()

        val content = ByteArray(700_000) { (it * 11).toByte() }
        val source = File(phoneDir.dir, "source.bin").apply { writeBytes(content) }
        phone.attachments.add(AttachmentKind.FILE, "rapport.pdf", source)
        source.delete()
        val id =
            phone.database.writeBlocking {
                createNote(
                        Note(
                            title = "Rapport",
                            files = listOf(NoteFile("rapport.pdf", "Rapport.pdf")),
                        )
                    )
                    .id
            }
        session.runner.localChanged()
        waitUntil { computer.notes()[id] != null }
        session.settle()
        assertArrayEquals(
            content,
            computer.attachments.readBytes(AttachmentKind.FILE, "rapport.pdf"),
        )
    }

    /**
     * C1 of 21f of `archive/document-scanning`: the screens of the computer (devices, menu, system
     * tray) show how far the synchronisation is over all the two devices exchange, not only the
     * file on its way: the note and its file of the phone, with their bytes.
     */
    @Test
    fun aSynchronisationShowsHowFarItIsOverAllItExchanges() {
        val paired = pair()
        val session = connect(paired)
        session.settle()
        val shown = CopyOnWriteArrayList<SyncAmount>()
        val watcher =
            CoroutineScope(Dispatchers.Unconfined).launch {
                service.state.collect { state ->
                    state.devices.singleOrNull()?.amount?.let { shown += it }
                }
            }

        val content = ByteArray(6_000_000) { (it * 11).toByte() }
        val source = File(phoneDir.dir, "source.bin").apply { writeBytes(content) }
        phone.attachments.add(AttachmentKind.FILE, "film.bin", source)
        source.delete()
        val id =
            phone.database.writeBlocking {
                createNote(Note(title = "Film", files = listOf(NoteFile("film.bin", "Film.bin"))))
                    .id
            }
        session.runner.localChanged()
        waitUntil { computer.notes()[id] != null }
        session.settle()
        waitUntil { service.state.value.devices.single().upToDate }
        watcher.cancel()

        // 1 note and its file of 6 MB; the file moved the bar as it came; nothing left of it after
        assertEquals("$shown", 2, shown.maxOfOrNull { it.total })
        assertEquals("$shown", 6_000_000L, shown.maxOf { it.bytesTotal })
        assertTrue("$shown", shown.any { it.bytesDone in 1 until 6_000_000 })
        assertEquals(shown.map { it.bytesDone }.sorted(), shown.map { it.bytesDone })
        assertNull(service.state.value.devices.single().amount)
    }

    /**
     * A device forgotten then paired again picks up where it stood (review of the sous-étape 20,
     * anomaly 6): what was deleted for good meanwhile, on either side, is deleted on the other one
     * too, and never comes back; what changed meanwhile arrives. The computer used to forget
     * everything of the phone: paired again, both compared everything without a base, and a note
     * deleted while they were apart came back.
     */
    @Test
    fun aForgottenPhonePairedAgainPicksUpWhereItStoodAndNothingDeletedComesBack() {
        val paired = pair()
        val (deletedHere, deletedThere, changed) =
            computer.database.writeBlocking {
                Triple(
                    createNote(Note(title = "Supprimée sur l'ordinateur")).id,
                    createNote(Note(title = "Supprimée sur le téléphone")).id,
                    createNote(Note(title = "Changée", body = "avant")).id,
                )
            }
        val session = connect(paired)
        session.settle()
        assertNotNull(computer.database.readBlocking { noteBase(phoneDevice.id, changed) })

        assertTrue(service.forget(phoneDevice.id))
        session.ended.poll(10, TimeUnit.SECONDS) ?: error("The session goes on")
        waitUntil { phoneDevices.all().isEmpty() }
        // The notes stay on both devices; what the computer knows of the phone is kept
        assertEquals(3, phone.notes().size)
        assertNotNull(computer.database.readBlocking { noteBase(phoneDevice.id, changed) })

        // Apart
        computer.database.writeBlocking { deleteNote(deletedHere) }
        phone.database.writeBlocking { deleteNote(deletedThere) }
        computer.database.writeBlocking { updateNote(changed) { it.copy(body = "après") } }

        val again = connect(pairAgain())
        again.settle()
        assertEquals(setOf(changed), computer.notes().keys)
        assertEquals(setOf(changed), phone.notes().keys)
        assertEquals("après", phone.notes().getValue(changed).body)
    }

    /**
     * Sous-étape 23 (revue 22, remarque 8): what is kept for a forgotten phone (where the
     * synchronisation stood, a copy of each note as a base, the traces of deletion held back for
     * it) was kept for ever. It is erased once the phone has been forgotten for three months.
     */
    @Test
    fun whatIsKeptForAForgottenPhoneIsErasedAfterThreeMonths() {
        val paired = pair()
        val kept = computer.database.writeBlocking { createNote(Note(title = "Gardée")).id }
        val deleted = computer.database.writeBlocking { createNote(Note(title = "Supprimée")).id }
        connect(paired).also { it.settle() }.runner.close()
        waitUntil { !service.state.value.devices.single().connected }
        assertEquals("ok", control.execute("forget ${phoneDevice.id}"))
        // Deleted for good while the phone is forgotten: its trace waits for the phone
        computer.database.writeBlocking { deleteNote(deleted) }
        fun state() = computer.database.readBlocking { device(phoneDevice.id) }
        fun base(id: String) = computer.database.readBlocking { noteBase(phoneDevice.id, id) }
        fun trace() = computer.database.readBlocking { deletedNote(deleted) }

        val day = 24 * 60 * 60 * 1000L
        now += 89 * day
        service.purgeTraces()
        assertNotNull("kept for a phone that may come back", state())
        assertNotNull(base(kept))
        assertNotNull("the base of a note deleted since is kept with it", base(deleted))
        assertNotNull(trace())

        now += 2 * day
        service.purgeTraces()
        assertNull("erased after three months", state())
        assertNull(base(kept))
        assertNull(base(deleted))
        assertNull("nobody waits for the trace any more", trace())
        // The notes themselves are untouched
        assertEquals("Gardée", computer.notes()[kept]?.title)

        // Paired again after that: everything is compared again, nothing is lost
        val again = pairAgain()
        connect(again).settle()
        assertEquals(computer.notes(), phone.notes())
        assertEquals("Gardée", phone.notes()[kept]?.title)
    }

    @Test
    fun commandsOfTheTrialsDoWhatAUserWould() {
        service.start()
        val created = control.execute("""note create {"title":"Par commande","body":"Texte"}""")
        assertTrue(created, created.startsWith("ok\n"))
        val id = created.removePrefix("ok\n")
        assertEquals("Texte", computer.notes()[id]?.body)
        assertEquals(
            "ok",
            control.execute("""note update $id {"title":"Par commande","body":"Autre"}"""),
        )
        assertTrue("Autre" in control.execute("note get $id"))
        assertEquals("ok", control.execute("label add À faire"))
        assertEquals("ok", control.execute("""label rename ["À faire", "Fait"]"""))
        assertEquals(listOf("Fait"), computer.labels().map { it.second })
        assertEquals("ok", control.execute("label delete Fait"))
        val file = File(computerDir.dir, "image.png").apply { writeBytes(ByteArray(10) { 7 }) }
        val added = control.execute("attachment add image ${file.path}")
        assertTrue(added, added.startsWith("ok\n") && added.endsWith(".png"))
        assertTrue(
            "\"size\":10" in control.execute("attachment info IMAGE ${added.removePrefix("ok\n")}")
        )
        assertEquals("ok", control.execute("note delete $id"))
        assertEquals("error: unknown note", control.execute("note delete $id"))
        assertEquals(
            "not the JSON of a note",
            assertThrows(IllegalArgumentException::class.java) {
                    control.execute("note create nothing")
                }
                .message,
        )
        assertEquals("error: not up to date", control.execute("sync wait 10"))
    }

    // --- Backups and synchronisation (sous-étape 15) ---

    private fun archive(storage: NotesStorage, dir: TestDataDir) =
        BackupArchive(storage, PrivateTemp(File(dir.dir, "tmp-clear")))

    /**
     * A backup restored on a computer that synchronises: nothing is deleted on the phone, nothing
     * is doubled; only the notes changed or deleted since the backup come back, as other notes.
     */
    @Test
    fun aBackupRestoredOnASynchronisedComputerDeletesAndDoublesNothingOnThePhone() {
        SampleData.fill(computer)
        val paired = pair()
        val session = connect(paired)
        session.settle()
        val backup = File(computerDir.dir, "backup.zip")
        archive(computer, computerDir).export(backup)

        // Since the backup: a note changed on the phone, one deleted for good on the computer,
        // one written on the phone
        val changed = SampleData.noteId(1)
        val deleted = SampleData.noteId(2)
        phone.database.writeBlocking { updateNote(changed) { it.copy(body = it.body + "\nsuite") } }
        computer.database.writeBlocking { deleteNote(deleted) }
        val written = phone.database.writeBlocking { createNote(Note(title = "Nouvelle")).id }
        session.settle()
        assertEquals(computer.notes(), phone.notes())
        val before = phone.notes()
        assertEquals(23, before.size)

        val (result, _) = archive(computer, computerDir).restore(backup)
        assertEquals(NotesImportResult(inserted = 2, duplicates = 21, corrupted = 0), result)
        session.settle()

        val after = phone.notes()
        assertEquals(computer.notes(), after)
        // Every note the phone had is still there, as it was: nothing deleted, nothing replaced
        assertEquals(before, after.filterKeys { it in before })
        assertNotNull(after[written])
        // The two notes of the backup that differ came back as other notes
        val added = after.filterKeys { it !in before }
        assertEquals(2, added.size)
        // (the note deleted on both devices, its trace forgotten once both knew, is free to come
        // back as the note it was; the note changed is restored next to itself, as another one)
        assertFalse(changed in added)
        assertEquals(
            setOf(
                SampleData.notes().first { it.first == changed }.second.title,
                SampleData.notes().first { it.first == deleted }.second.title,
            ),
            added.values.map { it.title }.toSet(),
        )
        // The files of the notes restored reached the phone too
        assertEquals(emptyList<Any>(), phoneStore.pendingAttachments())
        assertTrue(service.state.value.devices.single().upToDate)

        // Restored once more: nothing more, on either device
        val (again, _) = archive(computer, computerDir).restore(backup)
        assertEquals(0, again.inserted)
        session.settle()
        assertEquals(after, phone.notes())
    }

    /**
     * The backup of a device restored on a computer made anew, then paired with that device: the
     * notes are the same notes on both (same identities, same files), nothing is doubled.
     */
    @Test
    fun aBackupRestoredOnAComputerMadeAnewIsTheSameNotesForThePhone() {
        SampleData.fill(phone)
        val backup = File(phoneDir.dir, "backup.zip")
        archive(phone, phoneDir).export(backup)
        // Meanwhile the phone goes on: a note changed, a note written
        val changed = SampleData.noteId(3)
        phone.database.writeBlocking {
            updateNote(changed) { it.copy(title = it.title + " (suite)") }
        }
        phone.database.writeBlocking { createNote(Note(title = "Depuis la sauvegarde")) }

        val (result, _) = archive(computer, computerDir).restore(backup)
        assertEquals(23, result.inserted)
        val paired = pair()
        val session = connect(paired)
        session.settle()

        assertEquals(phone.notes(), computer.notes())
        assertEquals(24, computer.notes().size)
        assertEquals(
            phone.labels().map { it.first to it.second }.toSet(),
            computer.labels().map { it.first to it.second }.toSet(),
        )
        // No attachment twice in a note: the files kept their names
        val attachments = computer.notes().values.flatMap { it.images + it.files }
        assertEquals(6, attachments.size)
        assertEquals(19, computer.database.readBlocking { referencedAttachments() }.size)
        assertEquals(emptyList<Any>(), phoneStore.pendingAttachments())
    }

    // --- Documents (archive/document-scanning, sous-étape 06) ---

    private fun NotesStorage.image(name: String, content: ByteArray) =
        attachments.add(AttachmentKind.IMAGE, name, content.inputStream())

    /** A page scanned on [storage]: its photo and the page made from it. */
    private fun scan(storage: NotesStorage, number: Int): NotePage {
        storage.image("original$number.jpg", ByteArray(300_000) { (it * number).toByte() })
        storage.image("processed$number.jpg", ByteArray(120_000) { (it + number).toByte() })
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "processed$number.jpg",
            settings = PageSettings(rotation = 90),
        )
    }

    private fun text(words: String) =
        PageTextFile(engine = "test", pages = listOf(PageTextContent(text = words)))

    private fun NotesStorage.search(keyword: String) =
        database.readBlocking { notes(NoteQuery(keyword = keyword)) }.map { it.note.title }

    private fun NotesStorage.pagesOf(id: String) = database.readBlocking { note(id) }!!.note.pages

    @Test
    fun aDocumentGoesBothWaysWithTheFilesOfItsPagesAndIsFoundByItsText() {
        val paired = pair()
        // Scanned on the phone, one page read by its OCR
        val scanned =
            phone.documents
                .create(Note(title = "Assurance", pages = listOf(scan(phone, 1), scan(phone, 2))))
                .id
        assertEquals(
            PageTextWrite.WRITTEN,
            phone.documents.writeText(
                scanned,
                "page1".padEnd(32, '0'),
                "processed1.jpg",
                text("Contrat d'assurance"),
            ),
        )
        // Imported on the computer: a PDF kept as it is, its own text, pages without any
        computer.attachments.add(
            AttachmentKind.FILE,
            "facture.pdf",
            ByteArray(400_000) { (it * 3).toByte() }.inputStream(),
        )
        val imported =
            computer.documents
                .create(
                    Note(
                        title = "Facture",
                        pages =
                            listOf(
                                NotePage(
                                    id = "pdf".padEnd(32, '0'),
                                    kind = NotePageKind.PDF,
                                    original =
                                        NoteFile("facture.pdf", "Facture.pdf", "application/pdf"),
                                    pageCount = 3,
                                )
                            ),
                    )
                )
                .id
        computer.documents.writeText(
            imported,
            "pdf".padEnd(32, '0'),
            "facture.pdf",
            text("Total à payer"),
            partial = true,
        )

        val session = connect(paired)
        session.settle()

        assertEquals(computer.notes(), phone.notes())
        assertEquals(NoteType.DOCUMENT, computer.notes()[scanned]?.type)
        for (name in listOf("original1.jpg", "processed1.jpg", "original2.jpg", "processed2.jpg")) {
            assertArrayEquals(
                name,
                phone.attachments.readBytes(AttachmentKind.IMAGE, name),
                computer.attachments.readBytes(AttachmentKind.IMAGE, name),
            )
        }
        assertArrayEquals(
            computer.attachments.readBytes(AttachmentKind.FILE, "facture.pdf"),
            phone.attachments.readBytes(AttachmentKind.FILE, "facture.pdf"),
        )
        // The text read on a device is searched on the other one
        assertEquals(listOf("Assurance"), computer.search("contrat"))
        assertEquals(listOf("Facture"), phone.search("payer"))
        assertFalse(computer.pagesOf(scanned)[0].needsText)
        assertTrue(computer.pagesOf(scanned)[1].needsText)
        assertTrue("pages of the PDF to read by the phone", phone.pagesOf(imported)[0].needsText)
        assertEquals(3, phone.notes()[imported]?.pageCount)
        // Nothing of a page is left in clear in the data folder of the computer
        assertFalse(containsPlainText(computerDir.dir, "Contrat d'assurance"))
    }

    /**
     * D25: a page worked again on the computer keeps its text (still searched there) and is to read
     * again; the phone reads it and its text comes back to the computer.
     */
    @Test
    fun aPageWorkedAgainOnTheComputerIsReadAgainByThePhoneAndItsTextComesBack() {
        val paired = pair()
        val id =
            phone.documents.create(Note(title = "Assurance", pages = listOf(scan(phone, 1)))).id
        val pageId = "page1".padEnd(32, '0')
        phone.documents.writeText(id, pageId, "processed1.jpg", text("Contrat d'assurance"))
        val session = connect(paired)
        session.settle()
        assertEquals(listOf("Assurance"), computer.search("contrat"))

        // The computer crops the page: a new file
        computer.image("cropped.jpg", ByteArray(90_000) { (it * 11).toByte() })
        assertTrue(
            computer.documents.replaceProcessed(
                id,
                pageId,
                "cropped.jpg",
                PageSettings(rotation = 180),
            )
        )
        assertTrue(computer.pagesOf(id)[0].needsText)
        assertEquals("still searched", listOf("Assurance"), computer.search("contrat"))
        waitUntil { phone.pagesOf(id)[0].processed == "cropped.jpg" }
        session.settle()
        val received = phone.pagesOf(id)[0]
        assertTrue(received.needsText)
        assertEquals("processed1.jpg", received.text?.source)
        assertTrue(phone.attachments.exists(AttachmentKind.IMAGE, "cropped.jpg"))

        // An OCR started on the image of before ends now: thrown away. Then the page as it is
        assertEquals(
            PageTextWrite.CHANGED,
            phone.documents.writeText(id, pageId, "processed1.jpg", text("Trop tard")),
        )
        assertEquals(
            PageTextWrite.WRITTEN,
            phone.documents.writeText(id, pageId, "cropped.jpg", text("Contrat recadré")),
        )
        session.runner.localChanged()
        waitUntil { !computer.pagesOf(id)[0].needsText }
        session.settle()

        assertEquals(computer.notes(), phone.notes())
        assertEquals("cropped.jpg", computer.pagesOf(id)[0].text?.source)
        assertEquals(listOf("Assurance"), computer.search("recadré"))
    }

    @Test
    fun pagesChangedOnBothDevicesWhileApartAreMerged() {
        val paired = pair()
        val id =
            phone.documents
                .create(Note(title = "Assurance", pages = (1..3).map { scan(phone, it) }))
                .id
        val first = connect(paired)
        first.settle()
        first.runner.close()
        first.ended.poll(10, TimeUnit.SECONDS)
        fun id(number: Int) = "page$number".padEnd(32, '0')

        // The phone scans a fourth page, puts the third one first and turns the second one
        phone.image("turned.jpg", ByteArray(50_000) { (it * 5).toByte() })
        phone.documents.add(id, listOf(scan(phone, 4)))
        phone.documents.move(id, id(3), 0)
        phone.documents.replaceProcessed(id, id(2), "turned.jpg", PageSettings(rotation = 270))
        // The computer removes the first page, then crops the second one: the most recent image
        computerDir.now = phoneDir.now + 60_000
        computer.image("cropped.jpg", ByteArray(60_000) { (it * 7).toByte() })
        computer.documents.remove(id, listOf(id(1)))
        computer.documents.replaceProcessed(id, id(2), "cropped.jpg", PageSettings(rotation = 180))

        val second = connect(paired)
        second.settle()

        assertEquals(computer.notes(), phone.notes())
        val images = computer.pagesOf(id).map { it.processed }
        // Of the two images of the second page, the most recent one only (C1 of 21e)
        assertEquals(listOf("processed3.jpg", "cropped.jpg", "processed4.jpg"), images)
        for (storage in listOf(phone, computer)) {
            for (name in images) assertTrue(
                name,
                storage.attachments.exists(AttachmentKind.IMAGE, name!!),
            )
        }
    }

    /**
     * C2 of 21e of `archive/document-scanning` (06.7, the choice of the user): a document in the
     * bin here that the user changes on the other device (its title, its text, its pages) leaves
     * the bin; the text read by the OCR of the phone alone doesn't take it out.
     */
    @Test
    fun aDocumentInTheBinLeavesItWhenTheUserChangesItOnTheOtherDeviceNotForATextRead() {
        val paired = pair()
        val id =
            phone.documents.create(Note(title = "Assurance", pages = listOf(scan(phone, 1)))).id
        val pageId = "page1".padEnd(32, '0')
        /** What [change] does on both devices while they are apart, then synchronised. */
        fun apart(change: () -> Unit = {}) {
            change()
            val session = connect(paired)
            session.settle()
            session.runner.close()
            session.ended.poll(10, TimeUnit.SECONDS)
        }
        apart()

        // In the bin on the computer while the phone reads the page in the background
        apart {
            computer.database.writeBlocking {
                updateNote(id) { it.copy(folder = NoteFolder.DELETED) }
            }
            phone.documents.writeText(id, pageId, "processed1.jpg", text("Contrat"))
        }
        assertEquals(computer.notes(), phone.notes())
        assertEquals(NoteFolder.DELETED, computer.notes()[id]?.folder)
        assertEquals("processed1.jpg", computer.pagesOf(id)[0].text?.source)

        phone.image("added.jpg", ByteArray(40_000) { (it * 3).toByte() })
        val added = NotePage(id = "added".padEnd(32, '0'), original = NoteFile("added.jpg"))
        val changes =
            listOf<Pair<String, () -> Unit>>(
                "title" to
                    {
                        phone.database.writeBlocking {
                            updateNote(id) { it.copy(title = "Assurance habitation") }
                        }
                    },
                "text" to
                    {
                        phone.database.writeBlocking { updateNote(id) { it.copy(body = "Signée") } }
                    },
                "pages" to { phone.documents.add(id, listOf(added)) },
            )
        for ((what, change) in changes) {
            // Out of the bin on both, then in the bin on the computer while the user changes it on
            // the phone
            apart {
                computer.database.writeBlocking {
                    updateNote(id) { it.copy(folder = NoteFolder.NOTES) }
                }
            }
            apart {
                computer.database.writeBlocking {
                    updateNote(id) { it.copy(folder = NoteFolder.DELETED) }
                }
                change()
            }
            assertEquals(what, computer.notes(), phone.notes())
            assertEquals(what, NoteFolder.NOTES, computer.notes()[id]?.folder)
        }
    }

    /**
     * B3 of 21f, the case of the user: a document and a list put in the bin on the phone, their
     * title changed then text written in the editor of the computer, the two devices apart (Wi-Fi
     * of the phone cut) or not. Once synchronised, they are out of the bin on both.
     */
    @Test
    fun aDocumentAndAListInTheBinOnThePhoneLeaveItWhenTheComputerEditorChangesThem() {
        for (apart in listOf(true, false)) {
            val paired = if (apart) pair() else phoneDevices.all().single()
            val document =
                phone.documents
                    .create(Note(title = "Assurance $apart", pages = listOf(scan(phone, 1))))
                    .id
            val list =
                phone.database
                    .writeBlocking {
                        createNote(
                            Note(
                                type = NoteType.LIST,
                                title = "Courses $apart",
                                items = listOf(NoteItem("Lait")),
                            )
                        )
                    }
                    .id
            var session = connect(paired)
            session.settle()
            val editors = listOf(document, list).map { openEditor(it) }

            if (apart) {
                session.runner.close()
                session.ended.poll(10, TimeUnit.SECONDS)
            }
            phone.database.writeBlocking {
                for (id in listOf(document, list)) {
                    updateNote(id) {
                        it.copy(folder = NoteFolder.DELETED, modifiedTimestamp = now + 1_000)
                    }
                }
            }
            if (!apart) {
                session.settle()
                waitUntil { editors.all { onUi { it.note.folder } == NoteFolder.DELETED } }
            }
            for (editor in editors) {
                onUi { editor.onTitleChange(TextFieldValue(editor.title.text + " (modifié)")) }
                onUi { editor.save() }
                onUi {
                    if (editor.note.type == NoteType.LIST) {
                        editor.onTitleChange(TextFieldValue(editor.title.text + " !"))
                    } else editor.onBodyChange(TextFieldValue("Signée"))
                }
                onUi { editor.save() }
            }
            if (apart) session = connect(paired)
            session.settle()
            session.settle()

            for (id in listOf(document, list)) {
                assertEquals("apart: $apart", NoteFolder.NOTES, computer.notes()[id]?.folder)
                assertEquals("apart: $apart", NoteFolder.NOTES, phone.notes()[id]?.folder)
            }
            assertEquals(computer.notes(), phone.notes())
            editors.forEach(::close)
        }
    }

    @Test
    fun commandsOfTheTrialsMakeAndChangeDocuments() {
        service.start()
        fun image(name: String): String {
            val file = File(computerDir.dir, name).apply { writeBytes(name.toByteArray()) }
            return control.execute("attachment add image ${file.path}").removePrefix("ok\n")
        }
        fun page(number: Int) =
            """{"id":"${"page$number".padEnd(32, '0')}","original":{"localName":"${image("o$number.jpg")}"},"processed":"${image("p$number.jpg")}"}"""
        fun id(number: Int) = "page$number".padEnd(32, '0')
        val created =
            control.execute(
                """note create {"type":"DOCUMENT","title":"Scan","pages":[${page(1)}]}"""
            )
        val document = created.removePrefix("ok\n")
        assertEquals(NoteType.DOCUMENT, computer.notes()[document]?.type)

        assertEquals("ok", control.execute("page add $document [${page(2)},${page(3)}]"))
        assertEquals(listOf(id(1), id(2), id(3)), computer.pagesOf(document).map { it.id })
        assertEquals("ok", control.execute("page move $document ${id(3)} 0"))
        assertEquals("ok", control.execute("page remove $document ${id(2)}"))
        assertEquals(listOf(id(3), id(1)), computer.pagesOf(document).map { it.id })

        assertEquals("ok\nWRITTEN", control.execute("page text $document ${id(1)} Contrat signé"))
        assertFalse(computer.pagesOf(document)[1].needsText)
        assertEquals("ok\n[\"Scan\"]", control.execute("data search contrat"))
        assertEquals("ok\n[]", control.execute("data search facture"))

        val cropped = image("cropped.jpg")
        assertEquals("ok", control.execute("page rework $document ${id(1)} $cropped 90"))
        val worked = computer.pagesOf(document)[1]
        assertEquals(cropped, worked.processed)
        assertEquals(PageSettings(rotation = 90), worked.settings)
        assertTrue("its text is of the image of before", worked.needsText)
        assertEquals("ok\nWRITTEN", control.execute("page text $document ${id(1)} Relu"))
        assertEquals("ok", control.execute("page stale $document ${id(1)}"))
        assertTrue(computer.pagesOf(document)[1].needsText)

        assertEquals(
            "error: no such image",
            control.execute("page rework $document ${id(1)} nothing.jpg"),
        )
        assertEquals("error: unknown page", control.execute("page text $document ${id(9)} x"))
        assertEquals(
            "error: unknown document or page",
            control.execute("page remove ${"f".repeat(32)} ${id(1)}"),
        )
    }

    /** What an app of the format [version] says first, as that app writes it. */
    private fun helloOfVersion(version: Int, readableSince: Int): String =
        """{"type":"hello","format":$version,"since":$readableSince,"device":"${phoneDevice.id}",""" +
            """"database":"phone-database","version":$version,"readableSince":$readableSince}"""

    private fun row() = service.state.value.devices.single()

    /**
     * D15: a phone whose app is of before the documents (format 2). The computer refuses the
     * session, says on its screen "Devices" that the other app is to update, and still says hello:
     * the phone of before can't read it ("since" 3) and says that it is to update. Nothing is
     * exchanged. Once the phone is updated, they synchronise and nothing more is said.
     */
    @Test
    fun aPhoneOfBeforeTheDocumentsIsRefusedAndBothAreTold() {
        val paired = pair()
        computer.documents.create(Note(title = "Facture", pages = listOf(scan(computer, 1))))
        phone.database.writeBlocking { createNote(Note(title = "Du téléphone")) }

        val old = client.connect(paired)
        old.sendText(helloOfVersion(version = 2, readableSince = 1))
        val told = ArrayList<String>()
        while (true) told += (old.receive(10_000) as? Frame.Text ?: break).text
        old.close()

        assertEquals("its hello, nothing else", 1, told.size)
        assertTrue(told[0], "\"type\":\"hello\"" in told[0] && "\"since\":3" in told[0])
        // (what the app of before makes of it: this very code, with its VERSION at 2)
        assertTrue(SyncFormat.decode(told[0]) is SyncDecoded.Message)
        waitUntil { row().problem == SyncProblem.UPDATE_OTHER_APP }
        assertEquals(
            listOf(Res.string.sync_update_other_device),
            deviceStatusParts(row()).map { it.text },
        )
        assertEquals(1, computer.notes().size)

        // It tries again: still said while its channel is open, never "connected"
        val again = client.connect(paired)
        waitUntil { row().connected }
        assertEquals(
            listOf(Res.string.sync_update_other_device),
            deviceStatusParts(row()).map { it.text },
        )
        again.close()

        // The phone is updated: they synchronise, and nothing is said any more
        val session = connect(paired)
        session.settle()
        assertNull(row().problem)
        assertEquals(computer.notes(), phone.notes())
        assertEquals(2, phone.notes().size)
    }

    @Test
    fun aPhoneOfANewerFormatTellsTheComputerToUpdate() {
        val paired = pair()
        computer.database.writeBlocking { createNote(Note(title = "Du PC")) }

        val newer = client.connect(paired)
        val version = SyncFormat.VERSION + 1
        newer.sendText(helloOfVersion(version, readableSince = version))
        val told = ArrayList<String>()
        while (true) told += (newer.receive(10_000) as? Frame.Text ?: break).text
        newer.close()

        // Its hello only: the newer app reads in it that this one writes an older format
        assertEquals(1, told.size)
        val hello = (SyncFormat.decode(told[0]) as SyncDecoded.Message).message as SyncHello
        assertEquals(SyncFormat.VERSION, hello.version)
        waitUntil { row().problem == SyncProblem.UPDATE_THIS_APP }
        assertEquals(
            listOf(Res.string.sync_update_this_device),
            deviceStatusParts(row()).map { it.text },
        )
    }

    private fun newPhone(name: String): LocalDevice {
        val keyPair = SelfSignedCertificate.generateKeyPair()
        val identity =
            DeviceIdentity(keyPair.private, SelfSignedCertificate.generate(keyPair, "Notes test"))
        return LocalDevice(identity, name, DeviceKind.PHONE)
    }
}
