package com.klaver.notes.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase.Companion.setupEncryption
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
}
