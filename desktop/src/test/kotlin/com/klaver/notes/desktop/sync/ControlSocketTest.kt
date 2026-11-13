package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.LaunchOptions
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.backup.BackupPasswordStore
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.data.KeyStorePreference
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.integration.AppRequest
import com.klaver.notes.desktop.settings.SettingsStore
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

    private val backups =
        BackupService(
            storage,
            SettingsStore.inMemory(),
            PrivateTemp(File(dataDir, "clear")),
            BackupPasswordStore.InMemory(),
        )

    /** The window and the life of the app, as a fake: nothing opens, nothing stops. */
    private val app =
        object : AppCommands {
            override fun window(request: AppRequest) = false

            override fun quit() {}

            override fun statusJson() = "{}"

            override fun reminders(action: String) = "{}"
        }

    @After
    fun cleanUp() {
        backups.close()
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

    /**
     * Sous-étape 23 (revue 22, remarque 10): a folder was the one of a trial as soon as it was not
     * the default one, so real notes kept in a folder given by `--data-dir` were open to `data
     * dump`, hidden notes included. Only a folder marked for trials takes these commands.
     */
    @Test
    fun aFolderGivenByDataDirIsTheDataOfAUserUnlessItIsMarkedForTrials() {
        service.start()
        assertFalse(NotesStorage.isTrialDirectory(dataDir))
        // As the app makes it: nothing says more than where the folder is
        var control = ControlSocket(dataDir, service, storage)
        val dump = control.execute("data dump")
        assertFalse(dump, "Codes de la maison" in dump)
        assertEquals("error: not on the data of the user", dump)
        assertEquals("error: not on the data of the user", control.execute("pairing open"))
        assertEquals("error: not on the data of the user", control.execute("note get x"))
        // Real notes never become those of a trial: the mark is refused where there is a database
        assertFalse(NotesStorage.markTrialDirectory(dataDir))
        assertFalse(NotesStorage.isTrialDirectory(dataDir))

        // A folder marked when it was made (--trial, the scripts, the tests)
        File(dataDir, NotesStorage.TRIAL_MARK).writeText("")
        control = ControlSocket(dataDir, service, storage)
        assertTrue(control.execute("data dump").startsWith("ok\n"))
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

    /** A command of the list with values in place of its `<…>` and `[…]`. */
    private fun sample(syntax: String): String =
        syntax
            .replace("[<tab><password>]", "")
            .replace(Regex("\\[<[a-z]+>]"), "")
            .replace("<kind>", "IMAGE")
            .replace("<source>", "JSON")
            .replace("<seconds>", "0.05")
            .replace("<ms>", "1")
            .replace("<json>", "{}")
            .replace(Regex("<file>|<path>"), File(dataDir, "missing.zip").path)
            .replace(Regex("<[a-z]+>"), "x")
            .trim()

    @Test
    fun theHelpListsEveryCommandAndEveryCommandListedIsAnswered() {
        service.start()
        val control =
            ControlSocket(
                dataDir,
                service,
                storage,
                PrivateTemp(File(dataDir, "temp")),
                app,
                backups,
            )
        // The help of --control: each command, with its values
        for (syntax in ControlSocket.COMMANDS + ControlSocket.TRIAL_COMMANDS) {
            assertTrue("--help without \"$syntax\"", syntax in LaunchOptions.USAGE)
        }
        // Each one is a command of the app (answered, or refused for a reason of its own)
        for (syntax in ControlSocket.COMMANDS + ControlSocket.TRIAL_COMMANDS) {
            val command = sample(syntax)
            val answer =
                try {
                    control.execute(command)
                } catch (e: Exception) {
                    "${e.javaClass.simpleName}: ${e.message}"
                }
            assertFalse("$command: $answer", "unknown command" in answer)
        }
        // Any other is refused: none can be missing from the help
        for (command in listOf("dance", "window dance", "data foo", "pairing", "backup foo")) {
            val answer =
                try {
                    control.execute(command)
                } catch (e: IllegalArgumentException) {
                    e.message.orEmpty()
                }
            assertTrue("$command: $answer", answer.startsWith("unknown command"))
        }
    }
}
