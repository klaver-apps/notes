package com.klaver.notes.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.DatabaseTransitionActivity
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.copyDatabase
import com.klaver.notes.utils.copyToLarge
import com.klaver.notes.utils.renameAtomicallyTo
import com.klaver.notes.utils.security.decryptDatabase
import com.klaver.notes.utils.security.encryptDatabase
import com.klaver.notes.utils.security.getInitializedCipherForDecryption
import com.klaver.notes.utils.security.getInitializedCipherForEncryption
import com.klaver.notes.utils.security.isEncryptedDatabase
import com.klaver.notes.utils.security.isUnencryptedDatabase
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app killed at any step of the file operations of the encryption flows: disabling the
 * encryption, and enabling it again after it was enabled then disabled (double toggle). On the next
 * start, the database is whole, opened decrypted if and only if its file is encrypted, with keys
 * that open it, and no plain copy of the notes is left next to an encrypted database. SQLCipher has
 * no native library on the JVM: encrypting copies an encrypted database (test resource), decrypting
 * copies a plain one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class EncryptionToggleCrashTest {

    private class ProcessKilled : Error("process killed")

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences

    private var killAt = -1
    private var steps = 0

    /** The passphrase the database file was last encrypted with. */
    private var encryptedWith: ByteArray? = null

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        mockkStatic("com.klaver.notes.utils.security.EncryptionUtilsKt")
        every { encryptDatabase(any(), any(), any()) } answers
            {
                encryptedWith = thirdArg<ByteArray>().copyOf()
                encryptedDatabase.copyTo(secondArg(), overwrite = true)
            }
        every { decryptDatabase(any(), any<File>(), any<ByteArray>()) } answers
            {
                assertArrayEquals("decrypted with another key", encryptedWith, thirdArg())
                plainDatabase.copyTo(secondArg(), overwrite = true)
            }
        mockkStatic("com.klaver.notes.utils.IOExtensionsKt")
        every { any<File>().copyToLarge(any(), any(), any(), any()) } answers
            {
                val source = firstArg<File>()
                val target = secondArg<File>()
                step()
                if (steps++ == killAt) {
                    target.writeBytes(source.readBytes().copyOf((source.length() / 2).toInt()))
                    throw ProcessKilled()
                }
                callOriginal().also { step() }
            }
        every { any<File>().renameAtomicallyTo(any()) } answers
            {
                step()
                callOriginal().also { step() }
            }
    }

    @After
    fun tearDown() {
        unmockkAll()
        NotesDatabase.clearInstance()
        NotesDatabase.endReplacement()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
    }

    private fun step() {
        if (steps++ == killAt) throw ProcessKilled()
    }

    private val encryptedDatabase: File
        get() =
            File(application.filesDir, "encrypted-resource").also { file ->
                if (!file.exists()) {
                    javaClass.classLoader!!
                        .getResourceAsStream("database/encrypted/NotallyDatabase")
                        .use { input -> file.outputStream().use { input.copyTo(it) } }
                }
            }

    /** A plain database with [NOTES] notes, what decrypting gives. */
    private val plainDatabase: File by lazy {
        val file = File(application.filesDir, "plain-resource/${NotesDatabase.DATABASE_NAME}")
        file.parentFile!!.mkdirs()
        Room.databaseBuilder(application, NotesDatabase::class.java, file.path)
            .allowMainThreadQueries()
            .build()
            .apply {
                runBlocking { repeat(NOTES) { getBaseNoteDao().insert(note()) } }
                checkpoint()
                close()
            }
        file
    }

    private fun note() =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            "Title",
            false,
            1L,
            1L,
            listOf(),
            "Body",
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    /** An open database instance, as the app has one before a transition. */
    private fun postOpenInstance() {
        NotesDatabase.postInstance(
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        )
    }

    /** A fresh installation: the plain database of [NOTES] notes, default preferences. */
    private fun install() {
        NotesDatabase.clearInstance()
        NotesDatabase.endReplacement()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        preferences.fallbackDatabaseEncryptionKey.save(ByteArray(0))
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        val databaseFile = NotesDatabase.getInternalDatabaseFile(application)
        databaseFile.parentFile!!.mkdirs()
        plainDatabase.copyTo(databaseFile, overwrite = true)
        encryptedWith = null
    }

    private fun enable() = runBlocking {
        postOpenInstance()
        DatabaseTransitionActivity.enableBiometricsEncryption(
            application,
            preferences,
            getInitializedCipherForEncryption(),
        )
    }

    private fun disable(keepLock: Boolean = false) = runBlocking {
        postOpenInstance()
        DatabaseTransitionActivity.disableBiometricsEncryption(
            application,
            preferences,
            keepBiometricLockEnabled = keepLock,
        )
    }

    /** Runs [flow] killed at the step [killAt]: true if it was killed. */
    private fun killedAt(killAt: Int, flow: () -> Unit): Boolean {
        this.killAt = killAt
        steps = 0
        return try {
            flow()
            false
        } catch (killed: ProcessKilled) {
            true
        } finally {
            this.killAt = -1
        }
    }

    /** The checks of the next start of the app, killed at [killAt] of [flow]. */
    private fun checkNextStart(flow: String, killAt: Int) {
        val context = "$flow, killed at $killAt"
        NotesDatabase.clearInstance()
        NotesDatabase.endReplacement()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        val databaseFile = NotesDatabase.getInternalDatabaseFile(application)
        assertTrue("$context: no database", databaseFile.exists())
        if (databaseFile.isEncryptedDatabase(application)) {
            assertEquals(
                "$context: encrypted database not whole",
                encryptedDatabase.length(),
                databaseFile.length(),
            )
            assertTrue(
                "$context: encrypted database opened as a plain one",
                NotesDatabase.shouldDecrypt(application, preferences),
            )
            // The keys saved open it
            val passphrase =
                getInitializedCipherForDecryption(iv = preferences.iv.value!!)
                    .doFinal(preferences.databaseEncryptionKey.value)
            assertArrayEquals("$context: key of the database", encryptedWith, passphrase)
            assertArrayEquals(
                "$context: fallback key of the database",
                encryptedWith,
                preferences.fallbackDatabaseEncryptionKey.value,
            )
            assertTrue(preferences.biometricLockEncryptsDb.value)
            assertEquals(BiometricLock.ENABLED, preferences.biometricLock.value)
        } else {
            assertFalse(
                "$context: plain database opened as an encrypted one",
                NotesDatabase.shouldDecrypt(application, preferences),
            )
            assertFalse(preferences.biometricLockEncryptsDb.value)
            SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY)
                .use { db ->
                    db.rawQuery("SELECT COUNT(*) FROM BaseNote", null).use { cursor ->
                        cursor.moveToFirst()
                        assertEquals("$context: notes", NOTES, cursor.getInt(0))
                    }
                }
        }
    }

    /** Plain copies of the notes left in the cache or next to the database. */
    private fun plainCopiesLeft(): List<String> =
        (application.cacheDir.walkTopDown() +
                NotesDatabase.getInternalDatabaseFile(application).parentFile!!.walkTopDown())
            .filter { it.isFile && it != NotesDatabase.getInternalDatabaseFile(application) }
            .filter { it.length() >= 16 && it.isUnencryptedDatabase(null) }
            .map { it.name }
            .toList()

    private fun fuzzKills(flow: String, before: () -> Unit, killed: () -> Unit) {
        var killAt = 0
        while (true) {
            install()
            before()
            if (!killedAt(killAt, killed)) break
            checkNextStart(flow, killAt)
            killAt++
        }
        assertTrue("$flow: never killed", killAt > 3)
        // Not killed: the end state
        checkNextStart(flow, -1)
    }

    @Test
    fun `killed at any moment while disabling the encryption, the database opens on the next start`() {
        fuzzKills("disable", before = { enable() }, killed = { disable() })
        assertTrue(NotesDatabase.getInternalDatabaseFile(application).isUnencryptedDatabase(null))
    }

    @Test
    fun `killed at any moment while disabling and keeping the lock, the database opens on the next start`() {
        fuzzKills("disable keeping lock", before = { enable() }, killed = { disable(true) })
    }

    @Test
    fun `killed at any moment while enabling the encryption again, the database opens on the next start`() {
        fuzzKills(
            "enable, disable, enable",
            before = {
                enable()
                disable()
            },
            killed = { enable() },
        )
        assertTrue(NotesDatabase.getInternalDatabaseFile(application).isEncryptedDatabase(null))
    }

    @Test
    fun `killed at any moment while disabling a second time, the database opens on the next start`() {
        fuzzKills(
            "enable, disable, enable, disable",
            before = {
                enable()
                disable()
                enable()
            },
            killed = { disable() },
        )
    }

    // BUG-2-06

    /**
     * Kills [killed] at every step, the app started again (which removes the copies left, see
     * [NotesDatabase.removeLeftoverCopies]), then the user goes on until the database is encrypted:
     * the plain copies of the notes left, by step. A copy exists on the disk when the app is
     * killed: only the next start can delete it.
     */
    private fun plainCopiesLeftAfterKills(
        before: () -> Unit,
        killed: () -> Unit,
        after: () -> Unit,
    ): List<String> {
        var killAt = 0
        val leaks = mutableListOf<String>()
        while (true) {
            install()
            before()
            if (!killedAt(killAt, killed)) break
            NotesDatabase.clearInstance()
            NotesDatabase.endReplacement()
            NotesPreferences.clearInstance()
            preferences = NotesPreferences.getInstance(application)
            // The next start, before the database is opened
            NotesDatabase.removeLeftoverCopies(application, preferences)
            if (!NotesDatabase.getInternalDatabaseFile(application).isEncryptedDatabase(null)) {
                after()
            }
            plainCopiesLeft().takeIf { it.isNotEmpty() }?.let { leaks += "killed at $killAt: $it" }
            killAt++
        }
        return leaks
    }

    @Test
    fun `killed while enabling the encryption, no plain copy of the notes is left`() {
        val leaks =
            plainCopiesLeftAfterKills(before = {}, killed = { enable() }, after = { enable() })

        assertEquals(listOf<String>(), leaks)
    }

    @Test
    fun `killed while disabling the encryption, no plain copy of the notes is left`() {
        val leaks =
            plainCopiesLeftAfterKills(
                before = { enable() },
                killed = { disable() },
                after = { enable() },
            )

        assertEquals(listOf<String>(), leaks)
    }

    @Test
    fun `the copies left are kept when the database is not usable`() {
        install()
        val databaseFile = NotesDatabase.getInternalDatabaseFile(application)
        val copy = File(application.cacheDir, "${NotesDatabase.DATABASE_NAME}123-encrypt-backup")
        val replacement =
            File(databaseFile.parentFile, "${databaseFile.name}${NotesDatabase.REPLACEMENT_SUFFIX}")

        // Encrypted, but no key to open it: the plain copy may be all that is left of the notes
        encryptedDatabase.copyTo(databaseFile, overwrite = true)
        plainDatabase.copyTo(copy, overwrite = true)
        plainDatabase.copyTo(replacement, overwrite = true)
        NotesDatabase.removeLeftoverCopies(application, preferences)
        assertTrue(copy.exists() && replacement.exists())

        // Not a database
        databaseFile.writeText("SQLite format 3\u0000 but cut short")
        NotesDatabase.removeLeftoverCopies(application, preferences)
        assertTrue(copy.exists() && replacement.exists())

        // A whole plain database: the copies go
        plainDatabase.copyTo(databaseFile, overwrite = true)
        NotesDatabase.removeLeftoverCopies(application, preferences)
        assertFalse(copy.exists() || replacement.exists())
    }

    // BUG-3-09

    /**
     * A backup (periodic, on save, export) copies the database to the cache, then zips the copy:
     * the end of an encryption flow running meanwhile must not delete it, else the backup fails.
     */
    @Test
    fun `the end of an encryption flow keeps the copy of a backup running at the same time`() {
        install()
        postOpenInstance()
        val (_, backupCopy) = runBlocking { application.copyDatabase() }

        enable()
        assertTrue("deleted by enabling", backupCopy.exists())
        disable()
        assertTrue("deleted by disabling", backupCopy.exists())

        // Left by a backup killed meanwhile: deleted on the next start
        NotesDatabase.clearInstance()
        NotesDatabase.endReplacement()
        NotesDatabase.removeLeftoverCopies(application, preferences)
        assertFalse(backupCopy.exists())
    }

    @Test
    fun `the temporary files of SQLCipherUtils are deleted on the next start`() {
        install()
        // Killed while decrypting in place: a plain copy of the notes
        val temp = File(application.cacheDir, "sqlcipherutils123tmp")
        plainDatabase.copyTo(temp, overwrite = true)

        NotesDatabase.removeLeftoverCopies(application, preferences)

        assertFalse(temp.exists())
    }

    companion object {
        private const val NOTES = 3
    }
}
