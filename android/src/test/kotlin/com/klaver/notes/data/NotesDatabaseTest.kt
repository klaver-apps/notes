package com.klaver.notes.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase.Companion.setupEncryption
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesDatabaseTest {

    @Test
    fun biometricLockEncryptsDb_defaultIsFalse() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val preferences = NotesPreferences.getInstance(application)
        assertFalse(preferences.biometricLockEncryptsDb.value)
    }

    @Test
    fun setupEncryption_whenBiometricLockEncryptsDbIsFalse_doesNotEnableEncryptionOrModifyPreferences() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val preferences = NotesPreferences.getInstance(application)
        preferences.biometricLockEncryptsDb.save(false)
        preferences.biometricLock.save(BiometricLock.ENABLED)

        val builder = NotesDatabase.builder(application, false)
        builder.setupEncryption(application, preferences, BiometricLock.ENABLED)

        assertEquals(BiometricLock.ENABLED, preferences.biometricLock.value)
    }

    /**
     * The database the app takes in a test (in memory, shared by the tests of the JVM) is the one
     * the tests read, also when the app took it before any query. A Room database is not open
     * before its first query: taking it again then made a second one, and the notes an editor saved
     * were not found by the test (six tests of EditorFileLifecycleFuzzTest, 21b).
     */
    @Test
    fun theTestDatabaseTakenBeforeAnyQueryIsTheOneTheTestsRead() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        // As at the start of a JVM: no database taken, none made yet (the former one closed)
        NotesDatabase.clearInstance()
        NotesDatabase.getFreshDatabase(application, false, BiometricLock.DISABLED).close()

        val taken = NotesDatabase.getDatabase(application).value
        val read = NotesDatabase.getFreshDatabase(application, false, BiometricLock.DISABLED)

        assertSame(taken, read)
    }
}
