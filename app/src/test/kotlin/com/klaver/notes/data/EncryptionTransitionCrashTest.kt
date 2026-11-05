package com.klaver.notes.data

import android.app.Application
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
import com.klaver.notes.utils.copyToLarge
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app killed in the middle of the encryption of the database
 * ([DatabaseTransitionActivity.enableBiometricsEncryption]): the database left must open on the
 * next start. SQLCipher has no native library on the JVM: its encryption is replaced by the copy of
 * an encrypted database (test resource).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class EncryptionTransitionCrashTest {

    /** The process killed: an [Error], not caught as an exception would be. */
    private class ProcessKilled : Error("process killed")

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        NotesDatabase.clearInstance()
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

    @Ignore(
        "BUG-1-07: tué pendant le chiffrement, la base chiffrée est ensuite ouverte en clair puis effacée"
    )
    @Test
    fun `killed while encrypting, the database opens on the next start`() {
        val databaseFile = NotesDatabase.getInternalDatabaseFile(application)
        mockkStatic("com.klaver.notes.utils.security.EncryptionUtilsKt")
        every { encryptDatabase(any(), any(), any()) } answers
            {
                encryptedDatabase.copyTo(secondArg(), overwrite = true)
            }
        mockkStatic("com.klaver.notes.utils.IOExtensionsKt")
        every { any<File>().copyToLarge(any(), any(), any(), any()) } answers
            {
                val copy = callOriginal()
                // Killed once the encrypted database replaced the plain one
                if (secondArg<File>() == databaseFile) throw ProcessKilled()
                copy
            }
        val cipher =
            Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                init(Cipher.ENCRYPT_MODE, KeyGenerator.getInstance("AES").generateKey())
            }

        try {
            runBlocking {
                DatabaseTransitionActivity.enableBiometricsEncryption(
                    application,
                    preferences,
                    cipher,
                )
            }
        } catch (killed: ProcessKilled) {}

        // On the next start (NotesDatabase.setupEncryption) the database is decrypted only if:
        val decryptedOnStart =
            preferences.biometricLockEncryptsDb.value ||
                preferences.biometricLock.value == BiometricLock.ENABLED
        assertTrue(databaseFile.isEncryptedDatabase(application))
        assertTrue(
            "the database is encrypted but will be opened as a plain one, then deleted as corrupted",
            decryptedOnStart,
        )
    }
}
