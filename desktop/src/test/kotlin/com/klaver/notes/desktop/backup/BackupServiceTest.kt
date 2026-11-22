package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.ardoise.ArdoiseAccent
import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.ControlSocket
import com.klaver.notes.shared.model.Note
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The backups of the running app: back up now, restore, automatic backups, password. */
class BackupServiceTest {
    private val dirs = BackupTestDirs()
    private val storage: NotesStorage = dirs.storage("pc")
    private val folder = File(dirs.root, "backups").apply { mkdirs() }
    private var now = 1_794_000_000_000L
    private val settings = SettingsStore.inMemory()
    private val password = BackupPasswordStore.InMemory()
    private val service =
        BackupService(storage, settings, dirs.temp, password, { now }, onSaveDelayMillis = 50)

    @After
    fun close() {
        service.close()
        dirs.close()
    }

    private fun backups() = folder.list().orEmpty().sorted()

    private fun periodic(): File? = runBlocking {
        now += DAY
        service.runPeriodicBackup()
    }

    @Test
    fun periodicBackupsHaveTheNamesOfAndroidAndTheOldestOnesGo() {
        SampleData.fill(storage)
        settings.set(BackupSettings.Folder, folder.path)
        settings.set(BackupSettings.MaxBackups, 3)
        val first = periodic()!!
        assertTrue(
            Regex("""NotallyX_Backup_\d{4}-\d\d-\d\d_\d\d_\d\d_\d\d_\d{3}\.zip""")
                .matches(first.name)
        )
        assertEquals(now, settings[BackupSettings.LastExecution])
        val written = (1..4).map { periodic()!!.name }
        // The three newest, the one just written among them
        assertEquals(written.takeLast(3), backups())
        // Each one is a whole backup, restored by this app
        val other = dirs.storage("other")
        val (result, _) = dirs.archive(other).restore(File(folder, backups().last()))
        assertEquals(23, result.inserted)
        assertNull(service.activity.value.automaticFailure)
    }

    @Test
    fun whatIsNotAWholeBackupNeverPushesOutOne() {
        SampleData.fill(storage)
        settings.set(BackupSettings.Folder, folder.path)
        settings.set(BackupSettings.MaxBackups, 1)
        val good = periodic()!!
        // Left by an app killed as it wrote them: empty, or cut short; and a file of the user
        File(folder, "NotallyX_Backup_2099-01-01_00_00_00_000.zip").createNewFile()
        File(folder, "NotallyX_Backup_2099-01-02_00_00_00_000.zip")
            .writeBytes(good.readBytes().copyOf(1_000))
        File(folder, "Mes vacances.zip").writeText("pas une sauvegarde de Notes")
        val next = periodic()!!
        assertEquals(listOf("Mes vacances.zip", next.name), backups())
    }

    @Test
    fun anEmptyDatabaseKeepsTheBackupsOfTheNotesThereWere() {
        SampleData.fill(storage)
        settings.set(BackupSettings.Folder, folder.path)
        val kept = periodic()!!
        storage.database.writeBlocking { deleteNotes(allNotes().map { it.id }) }
        assertNull(periodic())
        assertEquals(listOf(kept.name), backups())
    }

    @Test
    fun aFolderThatIsGoneIsToldAndNothingIsLost() {
        SampleData.fill(storage)
        settings.set(BackupSettings.Folder, File(dirs.root, "parti").path)
        assertNull(periodic())
        assertNotNull(service.activity.value.automaticFailure)
        assertEquals(-1L, settings[BackupSettings.LastExecution])
        // Without a folder: nothing to do, nothing to tell
        settings.set(BackupSettings.Folder, "")
        assertNull(runBlocking { service.runOnSaveBackup() })
    }

    @Test
    fun leavingANoteWritesItsBackupAgainWhenSomethingChanged() {
        settings.set(BackupSettings.Folder, folder.path)
        settings.set(BackupSettings.OnSave, true)
        service.start()
        val id = storage.database.writeBlocking { createNote(Note(title = "Une", body = "a")).id }
        val target = File(folder, "NotallyX_AutoBackup.zip")
        // The editor that held the note lets it go
        storage.database.editing.begin(id)
        storage.database.editing.end(id)
        waitUntil { target.isFile }
        val first = target.readBytes()
        // Left again without any change: the backup is not written again
        assertEquals(target, runBlocking { service.runOnSaveBackup() })
        assertTrue(first.contentEquals(target.readBytes()))
        storage.database.writeBlocking { putNote(id, Note(title = "Une", body = "b")) }
        storage.database.editing.begin(id)
        storage.database.editing.end(id)
        waitUntil { !first.contentEquals(target.readBytes()) }
        assertEquals(listOf("NotallyX_AutoBackup.zip"), backups())
        val other = dirs.storage("other")
        dirs.archive(other).restore(target)
        assertEquals("b", other.notesById().getValue(id).body)

        // Off: leaving a note writes nothing
        settings.set(BackupSettings.OnSave, false)
        target.delete()
        storage.database.editing.begin(id)
        storage.database.editing.end(id)
        Thread.sleep(300)
        assertFalse(target.exists())
    }

    @Test
    fun backUpNowUsesThePasswordAndRestoreAppliesTheTheme() {
        SampleData.fill(storage)
        password.set("mot de passe")
        settings.set(AppSettings.ThemeMode, ArdoiseThemeMode.Dark)
        settings.set(AppSettings.Accent, ArdoiseAccent.Coral)
        val zip = File(dirs.out, "Notes Backup.zip")
        val stats = runBlocking { service.backupNow(zip) }
        assertEquals(23, stats.notes)
        assertTrue(runBlocking { service.asksPassword(zip) })

        val otherStorage = dirs.storage("other")
        val otherSettings = SettingsStore.inMemory()
        val other =
            BackupService(otherStorage, otherSettings, dirs.temp, BackupPasswordStore.InMemory())
        try {
            val result = runBlocking { other.restore(zip, "mot de passe", checkDuplicates = true) }
            assertEquals(23, result.inserted)
            assertEquals(storage.notesById(), otherStorage.notesById())
            // As Android: the theme and the accent of the backup come with the notes
            assertEquals(ArdoiseThemeMode.Dark, otherSettings[AppSettings.ThemeMode])
            assertEquals(ArdoiseAccent.Coral, otherSettings[AppSettings.Accent])
            assertFalse(other.activity.value.running)
        } finally {
            other.close()
        }
    }

    @Test
    fun aBareDatabaseAndAnXmlAreRestoredToo() {
        SampleData.fill(storage)
        val database = File(dirs.out, "NotallyDatabase")
        AndroidDatabase.write(
            database,
            storage.database.readBlocking { BackupSnapshot(allNotes(), labels()) },
        )
        assertEquals(BackupKind.DATABASE, BackupKind.of(database))
        val otherStorage = dirs.storage("other")
        val other =
            BackupService(
                otherStorage,
                SettingsStore.inMemory(),
                dirs.temp,
                BackupPasswordStore.InMemory(),
            )
        try {
            val result = runBlocking { other.restore(database, "", checkDuplicates = true) }
            assertEquals(23, result.inserted)
            // Without the files of the attachments: the notes lose them, nothing else
            assertTrue(
                otherStorage.notesById().values.all { it.images.isEmpty() && it.audios.isEmpty() }
            )
            assertEquals(
                storage.notesById().mapValues { it.value.title to it.value.body },
                otherStorage.notesById().mapValues { it.value.title to it.value.body },
            )
            // The file of the user is left as it was, nothing written next to it
            assertEquals(listOf("NotallyDatabase"), dirs.out.list().orEmpty().toList())
        } finally {
            other.close()
        }
    }

    @Test
    fun thePasswordIsKeptEncryptedOutOfTheSettings() {
        val store = storage.backupPassword()
        assertEquals("", store.get())
        store.set("s3cret ✓")
        val file = File(storage.dataDir, SealedBackupPassword.FILE)
        assertEquals(
            "rw-------",
            PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath())),
        )
        assertFalse("s3cret" in String(file.readBytes(), Charsets.ISO_8859_1))
        // Read back by the app at its next launch, with the key of the data
        assertEquals("s3cret ✓", storage.backupPassword().get())
        // Not a setting: neither exported nor written to settings.json
        assertFalse("s3cret" in settings.export(BackupSettings.exported))
        assertTrue(BackupSettings.exported.none { it.name.contains("assword") })
        // Another key (a file copied to another data folder): no password, no error
        val elsewhere = dirs.storage("other")
        file.copyTo(File(elsewhere.dataDir, SealedBackupPassword.FILE))
        assertEquals("", elsewhere.backupPassword().get())
        store.set("")
        assertFalse(file.exists())
    }

    @Test
    fun theSettingsHaveTheKeysOfAndroid() {
        val android =
            """{"autoBackupPeriodDays": 7, "maxBackups": 5, "backupOnSave": true, "autoBackup": "content://tree/primary%3ABackups", "maxBackups ": 99}"""
        assertTrue(settings.import(android, BackupSettings.exported))
        assertEquals(7, settings[BackupSettings.PeriodDays])
        assertEquals(5, settings[BackupSettings.MaxBackups])
        assertTrue(settings[BackupSettings.OnSave])
        // The folder of the phone means nothing here
        assertEquals("", settings[BackupSettings.Folder])
        // Out of the bounds of Android: not a value of the setting, which stays as it was
        settings.import(
            """{"autoBackupPeriodDays": 400, "maxBackups": 0}""",
            BackupSettings.exported,
        )
        assertEquals(7, settings[BackupSettings.PeriodDays])
        assertEquals(5, settings[BackupSettings.MaxBackups])
    }

    /** The commands of the trials (`--control "backup …"`), what a script does without a window. */
    @Test
    fun theCommandsOfTheTrials() {
        SampleData.fill(storage)
        val control = ControlSocket(storage.dataDir, null, storage, dirs.temp, null, service)
        val zip = File(dirs.out, "essai.zip")
        assertEquals("ok", control.execute("backup password s3cret"))
        assertEquals(
            "ok\n{\"notes\":23,\"attachments\":19,\"missing\":0}",
            control.execute("backup export ${zip.path}"),
        )
        assertEquals("error: wrong password", control.execute("backup restore ${zip.path}"))
        assertEquals(
            "ok\n{\"inserted\":0,\"duplicates\":23,\"corrupted\":0}",
            control.execute("backup restore ${zip.path}\ts3cret"),
        )
        assertEquals(
            "ok\n{\"inserted\":23,\"duplicates\":0,\"corrupted\":0}",
            control.execute("backup restore-all ${zip.path}\ts3cret"),
        )
        val takeout = File("../android/src/test/resources/imports/google_keep/Takeout.zip")
        assertTrue(
            control
                .execute("backup import google_keep ${takeout.absolutePath}")
                .startsWith("ok\n{\"inserted\":8,")
        )
        assertEquals("error: no backup made", control.execute("backup periodic"))
        assertEquals("ok", control.execute("backup folder ${folder.path}"))
        assertTrue(
            control.execute("backup periodic").startsWith("ok\n${folder.path}/NotallyX_Backup_")
        )
        assertEquals(
            "ok\n${folder.path}/NotallyX_AutoBackup.zip",
            control.execute("backup on-save"),
        )
        assertTrue(control.execute("backup restore /nowhere/x.zip").startsWith("error: "))
    }

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + 15_000_000_000L
        while (!condition()) {
            check(System.nanoTime() < end) { "Still not true after 15 s" }
            Thread.sleep(20)
        }
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
