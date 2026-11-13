package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.data.KeyStorePreference
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The commands of the trials are refused on the real data folder of the user (review of the
 * sous-étape 20, anomaly 2): `data dump` gave every note, hidden ones included, without the
 * password of the session, and `pairing open` / `accept` paired a device without the screen
 * "Devices".
 */
class ControlSocketTest {
    private val dataDir: File = Files.createTempDirectory("notes-control-test").toFile()
    private val storage = NotesStorage.open(dataDir, KeyStorePreference.FILE, isUserDataDir = false)
    private val service = SyncService(dataDir, SyncOptions(port = 0, discovery = false))

    init {
        SampleData.fill(storage)
    }

    @After
    fun cleanUp() {
        service.close()
        storage.close()
        check(dataDir.deleteRecursively())
    }

    private fun control(userData: Boolean) =
        ControlSocket(dataDir, service, storage, userData = userData)

    @Test
    fun onTheDataOfTheUserNothingOfTheHiddenNotesNorAPairingGoesThroughACommand() {
        service.start()
        val control = control(userData = true)
        val dump = control.execute("data dump")
        assertFalse(dump, "Codes de la maison" in dump)
        assertEquals("error: not on the data of the user", dump)
        assertEquals("error: not on the data of the user", control.execute("pairing open"))
        assertFalse(service.state.value.pairingOpen)
        assertEquals("error: not on the data of the user", control.execute("pairing accept 123456"))
        // What tells nothing of the notes, or only takes something back, is still answered
        assertTrue(control.execute("data status").startsWith("ok\n"))
        assertTrue(control.execute("status").startsWith("ok\n"))
        assertEquals("ok", control.execute("pairing close"))
        assertEquals("error: no pairing", control.execute("pairing reject"))
    }

    @Test
    fun onATrialFolderTheScriptsKeepTheirCommands() {
        service.start()
        val control = control(userData = false)
        val dump = control.execute("data dump")
        assertTrue(dump.startsWith("ok\n"))
        assertTrue("Codes de la maison" in dump)
        assertEquals("ok", control.execute("pairing open"))
        assertTrue(service.state.value.pairingOpen)
        assertEquals("error: no pairing with this code", control.execute("pairing accept 123456"))
        assertEquals("ok", control.execute("pairing close"))
    }
}
