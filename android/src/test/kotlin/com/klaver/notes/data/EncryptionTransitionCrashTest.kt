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
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.copyToLarge
import com.klaver.notes.utils.renameAtomicallyTo
import com.klaver.notes.utils.security.encryptDatabase
import com.klaver.notes.utils.security.isEncryptedDatabase
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app killed at any moment of the encryption of the database
 * ([DatabaseTransitionActivity.enableBiometricsEncryption]): the database left is whole and opens
 * on the next start, decrypted if it is encrypted ([NotesDatabase.shouldDecrypt]). SQLCipher has no
 * native library on the JVM: its encryption is replaced by the copy of an encrypted database (test
 * resource).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class EncryptionTransitionCrashTest {

    /** The process killed: an [Error], not caught as an exception would be. */
    private class ProcessKilled : Error("process killed")

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences

    /** Where the process is killed: the n-th step of a file operation, -1 for never. */
    private var killAt = -1
    private var steps = 0

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        mockkStatic("com.klaver.notes.utils.security.EncryptionUtilsKt")
        every { encryptDatabase(any(), any(), any()) } answers
            {
                encryptedDatabase.copyTo(secondArg(), overwrite = true)
            }
        mockkStatic("com.klaver.notes.utils.IOExtensionsKt")
        // Each copy can be killed before, in the middle (half written) or after it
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

    /** Counts a step, the process killed if it is the one. */
    private fun step() {
        if (steps++ == killAt) throw ProcessKilled()
    }

    /** A database with a note, as the app has it before enabling the encryption. */
    private fun prepare() {
        NotesDatabase.clearInstance()
        NotesDatabase.endReplacement()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        Room.databaseBuilder(application, NotesDatabase::class.java, NotesDatabase.DATABASE_NAME)
            .allowMainThreadQueries()
            .build()
            .also { NotesDatabase.postInstance(it) }
            .apply {
                runBlocking {
                    getBaseNoteDao()
                        .insert(
                            BaseNote(
                                0,
                                Type.NOTE,
                                Folder.NOTES,
                                BaseNote.COLOR_DEFAULT,
                                "Title",
                                false,
                                0L,
                                0L,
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
                        )
                }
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

    private val encryptedDatabase: File
        get() =
            File(application.cacheDir, "encrypted-resource").also { file ->
                javaClass.classLoader!!
                    .getResourceAsStream("database/encrypted/NotallyDatabase")
                    .use { input -> file.outputStream().use { input.copyTo(it) } }
            }

    /** Enables the encryption, killed at the step [killAt]: true if it was killed. */
    private fun encrypt(killAt: Int): Boolean {
        prepare()
        this.killAt = killAt
        steps = 0
        val cipher =
            Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                init(Cipher.ENCRYPT_MODE, KeyGenerator.getInstance("AES").generateKey())
            }
        return try {
            runBlocking {
                DatabaseTransitionActivity.enableBiometricsEncryption(
                    application,
                    preferences,
                    cipher,
                )
            }
            false
        } catch (killed: ProcessKilled) {
            true
        } finally {
            this.killAt = -1
        }
    }

    @Test
    fun `killed at any moment while encrypting, the database opens on the next start`() {
        var killAt = 0
        while (encrypt(killAt)) {
            // The next start
            NotesDatabase.clearInstance()
            NotesDatabase.endReplacement()
            NotesPreferences.clearInstance()
            preferences = NotesPreferences.getInstance(application)
            val databaseFile = NotesDatabase.getInternalDatabaseFile(application)

            assertTrue("killed at $killAt: no database", databaseFile.exists())
            if (databaseFile.isEncryptedDatabase(application)) {
                assertEquals(
                    "killed at $killAt: encrypted database not whole",
                    encryptedDatabase.length(),
                    databaseFile.length(),
                )
                assertTrue(
                    "killed at $killAt: encrypted database opened as a plain one, then deleted",
                    NotesDatabase.shouldDecrypt(application, preferences),
                )
                assertTrue(preferences.biometricLockEncryptsDb.value)
            } else {
                assertFalse(
                    "killed at $killAt: plain database opened as an encrypted one",
                    NotesDatabase.shouldDecrypt(application, preferences),
                )
                SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY)
                    .use { db ->
                        db.rawQuery("SELECT COUNT(*) FROM BaseNote", null).use { cursor ->
                            cursor.moveToFirst()
                            assertEquals("killed at $killAt: notes", 1, cursor.getInt(0))
                        }
                    }
            }
            killAt++
        }
        assertTrue("never killed", killAt > 0)
        // Not killed: encrypted, opened decrypted
        assertTrue(NotesDatabase.getInternalDatabaseFile(application).isEncryptedDatabase(null))
        assertTrue(NotesDatabase.shouldDecrypt(application, preferences))
    }
}
