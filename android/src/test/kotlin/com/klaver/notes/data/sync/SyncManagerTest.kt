package com.klaver.notes.data.sync

import android.app.Application
import android.os.Environment
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.transport.FakeDeviceDiscovery
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.data.sync.transport.TestComputer
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncDecoded
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncHello
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.SyncRunner
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.transport.Frame
import com.klaver.notes.shared.transport.PairedDevice
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * When the phone synchronises ([SyncManager]): the app on screen, the app left, and the jobs. The
 * phone is the real database of the app; the computer really listens on the loopback interface and
 * synchronises a device in memory.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class SyncManagerTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var devices: SyncDevices
    private lateinit var manager: SyncManager
    private val computer = TestComputer()
    private val computerStore = MemorySyncStore("computer-database", ::sha256)
    private val discovery = FakeDeviceDiscovery()
    private val sessions = CopyOnWriteArrayList<SyncRunner>()
    private val collector = CoroutineScope(Dispatchers.Unconfined)
    @Volatile private var stopped = false

    /**
     * When set, the app of the computer is of another format: it says this hello and nothing else,
     * and reads what the phone says until the phone closes ([toldByPhone]).
     */
    @Volatile private var computerHello: String? = null
    private val toldByPhone = CopyOnWriteArrayList<String>()
    private val channelsOfOtherFormat = java.util.concurrent.atomic.AtomicInteger()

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
        File(application.filesDir, "sync").deleteRecursively()
        devices = TestComputer.phoneDevices(application, discovery)
        manager = newManager()
        // The computer synchronises each phone that opens a channel, as the desktop app does
        thread(isDaemon = true) {
            while (!stopped) {
                val connection = computer.connections.poll(100, TimeUnit.MILLISECONDS) ?: continue
                val hello = computerHello
                if (hello != null) {
                    channelsOfOtherFormat.incrementAndGet()
                    thread(isDaemon = true) {
                        try {
                            connection.sendText(hello)
                            while (true) {
                                val frame = connection.receive(5_000) ?: break
                                if (frame is Frame.Text) toldByPhone += frame.text
                            }
                        } catch (_: java.io.IOException) {} finally {
                            connection.close()
                        }
                    }
                    continue
                }
                val session =
                    SyncSession(
                        computerStore,
                        computer.local.id,
                        connection.peer.id,
                        System::currentTimeMillis,
                    )
                val runner = SyncRunner(connection, session)
                sessions += runner
                thread(isDaemon = true) { runner.run() }
            }
        }
    }

    @After
    fun tearDown() {
        stopped = true
        collector.cancel()
        manager.close()
        computer.close()
        Thread.sleep(200)
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        File(application.filesDir, "sync").deleteRecursively()
        File(application.filesDir, "test-identity.p12").delete()
    }

    /** The manager of the app, as it is made at each start of the app. */
    private fun newManager() =
        SyncManager(
            application,
            devices,
            newDiscovery = { discovery },
            onLocalNetwork = { true },
            timings =
                SyncManager.Timings(
                    graceMillis = 1_500,
                    lingerMillis = 100,
                    retryMillis = 100,
                    retryMaxMillis = 300,
                    discoveryMillis = 800,
                    backgroundDebounceMillis = 50,
                ),
        )

    private val address
        get() = InetSocketAddress(InetAddress.getLoopbackAddress(), computer.server.port)

    private fun pair(): PairedDevice {
        computer.server.pairingOpen = true
        val onPhone = devices.client.pair(address)
        val onComputer = computer.nextPairing()
        onPhone.accept()
        onComputer.accept()
        assertEquals(PairingSession.Result.PAIRED, onPhone.await())
        assertEquals(PairingSession.Result.PAIRED, onComputer.await())
        computer.server.pairingOpen = false
        return devices.paired.all().single()
    }

    private fun await(what: String, timeoutMillis: Long = 15_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            ShadowLooper.idleMainLooper()
            check(System.currentTimeMillis() < end) { "$what: ${manager.status.value}" }
            Thread.sleep(20)
        }
    }

    private fun status() = manager.status.value.values.singleOrNull()

    private fun insert(title: String, body: String = ""): String = runBlocking {
        val id =
            database
                .getBaseNoteDao()
                .insert(
                    BaseNote(
                        0,
                        Type.NOTE,
                        Folder.NOTES,
                        BaseNote.COLOR_DEFAULT,
                        title,
                        false,
                        1,
                        2,
                        emptyList(),
                        body,
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        NoteViewMode.EDIT,
                        false,
                        false,
                    )
                )
        database.getSyncDao().getNoteSync(id)!!.syncId
    }

    private fun title(identity: String): String? = runBlocking {
        database.getSyncDao().getNoteBySyncId(identity)?.title
    }

    @Test
    fun `while the app is on screen changes go both ways at once`() {
        pair()
        val first = insert("Du téléphone")
        computerStore.put(COMPUTER_NOTE, Note(title = "Du PC"))
        manager.start()
        assertNull(status()?.takeIf { it.connected })

        manager.onForeground()
        await("connected and up to date") { status()?.upToDate == true }
        assertEquals("Du téléphone", computerStore.note(first)?.title)
        assertEquals("Du PC", title(COMPUTER_NOTE))
        await("date of the synchronisation") { status()?.lastSync != null }

        // Typed on the phone while the app is open: sent without anything to ask
        val second = insert("Pendant que l'app est ouverte")
        await("the note of the phone on the computer") { computerStore.note(second) != null }
        // Changed on the computer: pushed on the channel the phone keeps open
        computerStore.put(COMPUTER_NOTE, Note(title = "Du PC, modifiée"))
        sessions.forEach { it.localChanged() }
        await("the change of the computer on the phone") {
            title(COMPUTER_NOTE) == "Du PC, modifiée"
        }

        // The app is left: the channel is closed once everything is sent
        manager.onBackground()
        await("channel closed") { status()?.connected == false }
        assertTrue(computer.server.connections.isEmpty() || sessions.isNotEmpty())
        await("no channel on the computer") { computer.server.connections.isEmpty() }
    }

    /**
     * C1 of 21f of `archive/document-scanning`: the screen "Devices" shows how far the
     * synchronisation is over all the two devices exchange (notes and files both ways, bytes), not
     * only the file on its way.
     */
    @Test
    fun `a synchronisation tells how far it is over all it exchanges`() {
        pair()
        insert("Du téléphone, 1")
        insert("Du téléphone, 2")
        val film = ByteArray(6_000_000) { (it * 17).toByte() }
        computerStore.addAttachment(AttachmentKind.FILE, "film.bin", film)
        computerStore.put(COMPUTER_NOTE, Note(title = "Film", files = listOf(NoteFile("film.bin"))))
        computerStore.put(SECOND_COMPUTER_NOTE, Note(title = "Du PC"))
        val told = CopyOnWriteArrayList<DeviceSyncStatus>()
        collector.launch { manager.status.collect { now -> told += now.values } }
        manager.start()

        manager.onForeground()
        await("connected and up to date") { status()?.upToDate == true }
        // 2 notes one way, 2 notes and their file the other way; the file moved the bar as it came
        val amounts = told.mapNotNull { it.amount }
        assertEquals("$amounts", 5, amounts.maxOfOrNull { it.total })
        assertEquals("$amounts", 6_000_000L, amounts.maxOf { it.bytesTotal })
        assertTrue("$amounts", amounts.any { it.bytesDone in 1 until 6_000_000 })
        assertEquals(amounts.map { it.done }.sorted(), amounts.map { it.done })
        assertEquals(amounts.map { it.bytesDone }.sorted(), amounts.map { it.bytesDone })
        assertTrue(told.filter { it.amount != null }.all { it.connected && !it.upToDate })
        // Nothing left of it once the devices are up to date
        assertNull(status()?.amount)
        assertEquals("Film", title(COMPUTER_NOTE))
    }

    @Test
    fun `a change made just before the app is left still leaves`() {
        pair()
        manager.start()
        manager.onForeground()
        await("up to date") { status()?.upToDate == true }

        val last = insert("Juste avant de quitter")
        manager.onBackground()
        await("the last note on the computer") { computerStore.note(last) != null }
        await("channel closed") { status()?.connected == false }
    }

    @Test
    fun `a job synchronises once without the app on screen and closes the channel`() {
        pair()
        val mine = insert("Écrite hors ligne")
        computerStore.put(COMPUTER_NOTE, Note(title = "En attente sur le PC"))
        manager.start()

        assertTrue(runBlocking { manager.syncOnce(15_000) })

        assertEquals("Écrite hors ligne", computerStore.note(mine)?.title)
        assertEquals("En attente sur le PC", title(COMPUTER_NOTE))
        await("channel closed") { computer.server.connections.isEmpty() }
        await("status not connected") { status()?.connected != true }
        runBlocking {
            assertNotNull(database.getSyncDao().getDevice(computer.local.id)?.lastSyncTimestamp)
        }

        // The computer is switched off: the job gives up, nothing is lost
        computer.server.stop()
        insert("Pour la prochaine fois")
        assertFalse(runBlocking { manager.syncOnce(3_000) })
        assertEquals(SyncProblem.UNREACHABLE, status()?.problem)
    }

    /**
     * Sous-étape 23 (revue 22, remarque 12): a note deleted for good, the deletion synchronised
     * (its trace was then purged at once), then given back by "Annuler": it came back as another
     * note, under a new identity. Its trace is kept the time of an "Annuler".
     */
    @Test
    fun `a note given back by Undo after its deletion was synchronised is the same note`() {
        pair()
        val identity = insert("Supprimée puis rendue")
        manager.start()
        manager.onForeground()
        await("on the computer") { computerStore.note(identity) != null }
        val dao = database.getBaseNoteDao()
        val note = runBlocking { database.getSyncDao().getNoteBySyncId(identity)!! }

        runBlocking { dao.delete(note.id) }
        await("deleted on the computer") { computerStore.note(identity) == null }
        await("up to date") { status()?.upToDate == true }
        // (the time for the traces every device has got to be purged)
        Thread.sleep(500)
        // "Annuler": the note is inserted again with the id it had
        runBlocking { dao.insert(note) }

        assertEquals(identity, runBlocking { database.getSyncDao().getNoteSync(note.id)!!.syncId })
        await("back on the computer") { computerStore.note(identity) != null }
        assertEquals("Supprimée puis rendue", computerStore.note(identity)?.title)
    }

    /**
     * Sous-étape 23 (revue 22, remarque 8): what the phone keeps for a computer forgotten (where
     * the synchronisation stood, a copy of each note as a base) was kept for ever. It is erased
     * once the computer has been forgotten for three months, not before.
     */
    @Test
    fun `what is kept for a computer forgotten is erased after three months`() {
        val day = 24 * 60 * 60 * 1000L
        val now = System.currentTimeMillis()
        val recent = "recent00000000000000000000000001"
        val old = "old00000000000000000000000000002"
        val before = "before00000000000000000000000003"
        val dao = database.getSyncDao()
        runBlocking {
            for (device in listOf(recent, old, before)) {
                dao.putDevice(SyncDevice(device, "database-$device", 4, 2, 1_000, null))
                dao.putNoteBase(SyncNoteBase(device, "a".repeat(32), "{}"))
            }
        }
        // Forgotten ten days ago, and more than three months ago; the third one was kept by a
        // version that didn't note when a device is forgotten
        devices.paired.markForgotten(recent, now - 10 * day)
        devices.paired.markForgotten(old, now - 91 * day)

        manager.start()

        await("erased") { runBlocking { dao.getDevice(old) } == null }
        runBlocking {
            assertEquals(0, dao.countNoteBases(old))
            assertNotNull(dao.getDevice(recent))
            assertEquals(1, dao.countNoteBases(recent))
            assertNotNull(dao.getDevice(before))
        }
        await("noted as forgotten from now on") { before in devices.paired.forgotten() }
        assertEquals(setOf(recent, before), devices.paired.forgotten().keys)
    }

    /**
     * Sous-étape 23 (revue 22, remarque 12): the job and the app that comes on screen each opened a
     * channel at the same moment; the computer closed the first one, and its session was lost (a
     * job that says "not synchronised", a session that starts again). One session at a time with a
     * device: the job waits for the session of the app when it is being opened.
     */
    @Test
    fun `the job and the open app never synchronise with the same device at the same time`() {
        pair()
        manager.start()
        repeat(8) { round ->
            insert("À envoyer $round")
            manager.onForeground()
            assertTrue("round $round", runBlocking { manager.syncOnce(15_000) })
            manager.onBackground()
            await("channel closed") { status()?.connected == false }
        }
    }

    @Test
    fun `a computer that moved on the network is found again`() {
        val paired = pair()
        // Where it was last reached, nothing answers any more
        devices.paired.save(paired.copy(port = 1))
        insert("À envoyer")
        manager.start()
        discovery.found(computer.discovered)
        manager.onForeground()
        await("found and up to date") { status()?.upToDate == true }
        assertEquals(computer.server.port, devices.paired.all().single().port)
    }

    @Test
    fun `a computer that forgot the phone is removed from the paired devices`() {
        val paired = pair()
        val identity = insert("Reste sur le téléphone")
        manager.start()
        manager.onForeground()
        await("up to date") { status()?.upToDate == true }
        runBlocking { assertNotNull(database.getSyncDao().getDevice(paired.id)) }

        computer.devices.remove(devices.local.id)
        await("pairing removed") { devices.paired.all().isEmpty() }
        // Told on the open channel: the screen "Devices" says it (sous-étape 23)
        await("the user is to be told") { manager.forgottenBy.value == listOf(paired.name) }
        // Where the synchronisation stood is kept: paired again, it picks up there
        runBlocking { assertNotNull(database.getSyncDao().getDevice(paired.id)) }
        assertEquals("Reste sur le téléphone", title(identity))
        assertEquals(emptyMap<String, DeviceSyncStatus>(), manager.status.value)
    }

    /**
     * Revue 24, remark 3 (`archive/app-linux-synchro/24-rapport-revue.md`), corrected by the
     * sous-étape 25: the message "… has forgotten this phone" was an event that only the screen
     * "Devices" read while it was open. Learnt by a job while Notes is closed (or on any other
     * screen), the pairing was removed without a word, ever. It is now kept until a screen tells
     * it, also after the process of the job is gone.
     */
    @Test
    fun `a computer that forgot the phone while no screen was there is told once a screen is`() {
        pair()
        insert("Du téléphone")
        manager.start()
        assertTrue(runBlocking { manager.syncOnce(15_000) })
        // Forgotten on the computer; the next job of the phone is turned away, Notes closed
        computer.devices.remove(devices.local.id)
        runBlocking { manager.syncOnce(15_000) }
        await("pairing removed") { devices.paired.all().isEmpty() }

        assertEquals(listOf("Computer"), manager.forgottenBy.value)
        // Still to tell once the process of the job is gone
        manager.close()
        manager = newManager()
        assertEquals(listOf("Computer"), manager.forgottenBy.value)

        // Notes is opened: told on its screen, once
        application.tellForgottenBy(manager)
        ShadowLooper.idleMainLooper()
        assertEquals(
            "Computer has forgotten this phone: pair it again",
            ShadowToast.getTextOfLatestToast(),
        )
        assertEquals(emptyList<String>(), manager.forgottenBy.value)
        ShadowToast.reset()
        application.tellForgottenBy(manager)
        ShadowLooper.idleMainLooper()
        assertNull(ShadowToast.getLatestToast())
        manager.close()
        manager = newManager()
        assertEquals(emptyList<String>(), manager.forgottenBy.value)
    }

    /**
     * Revue 24, anomaly 2 (`archive/app-linux-synchro/24-rapport-revue.md`), corrected by the
     * sous-étape 25: the computer can't read the list of its paired devices when it starts (rights,
     * a failure of the disk). It used to answer "not paired": the phone removed the computer and
     * said it had been forgotten, while the computer still had the phone in its file. It now
     * answers that it can't tell: the phone keeps the pairing and tries again.
     */
    @Test
    fun `a computer that can't read its paired devices now is not taken for one that forgot the phone`() {
        val paired = pair()
        val identity = insert("Du téléphone")
        computer.devices.readable = false
        manager.start()
        manager.onForeground()

        assertEquals(Refusal.UNAVAILABLE, computer.refusals.poll(10, TimeUnit.SECONDS))
        await("said unreachable") { status()?.problem == SyncProblem.UNREACHABLE }
        assertEquals(listOf(paired.id), devices.paired.all().map { it.id })
        assertEquals(emptyList<String>(), manager.forgottenBy.value)

        // The list can be read again: the synchronisation goes on, nothing was to pair again
        computer.devices.readable = true
        await("up to date") { status()?.upToDate == true }
        assertEquals("Du téléphone", computerStore.note(identity)?.title)
    }

    /** What an app of the format [version] says first, as that app writes it. */
    private fun helloOfVersion(version: Int, readableSince: Int): String =
        """{"type":"hello","format":$version,"since":$readableSince,"device":"${computer.local.id}",""" +
            """"database":"computer-database","version":$version,"readableSince":$readableSince}"""

    /**
     * D15 of `archive/document-scanning`: the app of the computer is of before the documents
     * (format 2). The phone refuses the session and says "update Notes on the other device" on its
     * screen "Devices"; it says hello all the same, which the computer of before can't read
     * ("since" 3) and answers by saying it is to update. Nothing is exchanged, and it stays said
     * while the phone tries again (less and less often). Once the computer is updated, they
     * synchronise.
     */
    @Test
    fun `a computer whose app is of before the documents is refused and both are told`() {
        pair()
        val identity = insert("Du téléphone")
        computerHello = helloOfVersion(version = 2, readableSince = 1)
        manager.start()
        manager.onForeground()

        await("said to update the other app") { status()?.problem == SyncProblem.UPDATE_OTHER_APP }
        await("its hello") { toldByPhone.isNotEmpty() }
        assertTrue(toldByPhone[0], "\"type\":\"hello\"" in toldByPhone[0])
        assertTrue(toldByPhone[0], "\"since\":3" in toldByPhone[0])
        // The phone tries again: it stays said, whatever the channel does meanwhile
        val seen = CopyOnWriteArrayList<SyncProblem?>()
        collector.launch { manager.status.collect { seen += it.values.singleOrNull()?.problem } }
        await("tried again") { channelsOfOtherFormat.get() >= 3 }
        assertEquals(listOf(SyncProblem.UPDATE_OTHER_APP), seen.distinct())
        assertTrue("only hellos: $toldByPhone", toldByPhone.all { "\"type\":\"hello\"" in it })
        assertNull(computerStore.note(identity))

        // The computer is updated
        computerHello = null
        await("up to date") { status()?.upToDate == true }
        assertNull(status()?.problem)
        assertEquals("Du téléphone", computerStore.note(identity)?.title)
    }

    @Test
    fun `a computer whose app writes a newer format tells the phone to update`() {
        pair()
        insert("Du téléphone")
        val newer = SyncFormat.VERSION + 1
        computerHello = helloOfVersion(version = newer, readableSince = newer)
        manager.start()
        manager.onForeground()

        await("said to update this app") { status()?.problem == SyncProblem.UPDATE_THIS_APP }
        // Its hello: the newer app reads in it that the phone writes an older format
        await("its hello") { toldByPhone.isNotEmpty() }
        val hello = (SyncFormat.decode(toldByPhone[0]) as SyncDecoded.Message).message as SyncHello
        assertEquals(SyncFormat.VERSION, hello.version)
    }

    /**
     * The phone forgot the computer, a note was deleted for good on the phone meanwhile, then the
     * devices were paired again (review of the sous-étape 20, anomaly 6). The phone forgot all it
     * knew of the computer: both compared everything without a base, and the note came back from
     * the computer. Kept, the synchronisation picks up where it stood.
     */
    @Test
    fun `a computer forgotten then paired again picks up where it stood, nothing deleted comes back`() {
        val paired = pair()
        val deleted = insert("Supprimée pendant l'oubli")
        val kept = insert("Gardée")
        manager.start()
        manager.onForeground()
        await("up to date") { status()?.upToDate == true }
        assertEquals("Supprimée pendant l'oubli", computerStore.note(deleted)?.title)

        // "Forget" of the screen "Devices": the computer is told
        devices.client.forget(paired)
        await("the computer told") { computer.devices.all().isEmpty() }
        await("nothing shown for it") { manager.status.value.isEmpty() }
        // Deleted for good on the phone while they are apart, as the bin does
        val deletedId = runBlocking { database.getSyncDao().getNoteBySyncId(deleted)!!.id }
        runBlocking { database.getBaseNoteDao().delete(deletedId) }
        runBlocking { assertTrue(database.getSyncDao().getDeletedNote(deleted) != null) }
        // The app started again meanwhile, without a paired device (before the sous-étape 21 it
        // then purged every trace of deletion and forgot all it knew of the computer; since, both
        // are kept and the wait goes to its end)
        manager.close()
        manager = newManager()
        manager.start()
        val end = System.currentTimeMillis() + RESTART_WAIT_MILLIS
        while (
            runBlocking { database.getSyncDao().getDeletedNote(deleted) } != null &&
                System.currentTimeMillis() < end
        ) {
            Thread.sleep(20)
        }
        computerStore.put(kept, Note(title = "Gardée, changée sur le PC"))

        pair()
        manager.onForeground()
        await("up to date again") { status()?.upToDate == true }
        await("deleted on the computer too") { computerStore.note(deleted) == null }
        assertNull(title(deleted))
        await("the change of the computer") { title(kept) == "Gardée, changée sur le PC" }
    }

    private companion object {
        const val RESTART_WAIT_MILLIS = 3_000L
        const val COMPUTER_NOTE = "computernote00000000000000000001"
        const val SECOND_COMPUTER_NOTE = "computernote00000000000000000002"

        fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }
}
