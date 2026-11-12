package com.klaver.notes.utils

import android.app.Application
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.test.UiTestBase
import com.klaver.notes.test.byId
import com.klaver.notes.test.byText
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.test.initFakeBiometric
import com.klaver.notes.test.navigateTo
import com.klaver.notes.test.onPositionView
import com.klaver.notes.test.waitUntil
import com.klaver.notes.test.waitUntilSucceeds
import com.klaver.notes.utils.security.encryptDatabase
import com.klaver.notes.utils.security.isEncryptedDatabase
import com.klaver.notes.utils.security.isUnencryptedDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder
class DataSchemaMigrationsTest : UiTestBase() {

    @Test
    fun migration3_whenBiometricLockDisabled_doesNotShowWarning() {
        preferences.setDataSchemaId(2)
        preferences.biometricLock.save(BiometricLock.DISABLED)
        preferences.biometricLockEncryptsDb.save(false)

        val app = context.applicationContext as Application
        val result = runBlocking { app.runMigrations() }

        assertTrue(result.didWork)
        assertFalse(result.showBiometricWarning)
        assertEquals(3, preferences.dataSchemaId.value)
        assertEquals(BiometricLock.DISABLED, preferences.biometricLock.value)
        assertFalse(preferences.biometricLockEncryptsDb.value)
    }

    @Test
    fun migration3_whenBiometricLockEnabledButDatabaseUnencrypted_doesNotShowWarning() {
        preferences.setDataSchemaId(2)
        preferences.biometricLock.save(BiometricLock.ENABLED)
        preferences.biometricLockEncryptsDb.save(false)

        val dbFile = NotesDatabase.getCurrentDatabaseFile(context)
        assertTrue(dbFile.isUnencryptedDatabase(context))

        val app = context.applicationContext as Application
        val result = runBlocking { app.runMigrations() }

        assertTrue(result.didWork)
        assertFalse(result.showBiometricWarning)
        assertEquals(3, preferences.dataSchemaId.value)
        assertEquals(BiometricLock.ENABLED, preferences.biometricLock.value)
        assertFalse(preferences.biometricLockEncryptsDb.value)
    }

    @Test
    fun migration3_withEncryptedDatabaseAndBiometricLock_showsWarningAndDecryptsWhenUserChoosesToDecrypt() {
        val fakeBiometric = initFakeBiometric()

        // 1. Seed note in database and configure schema ID 2 with encrypted database
        runBlocking {
            withContext(Dispatchers.Main) {
                database
                    .getBaseNoteDao()
                    .insert(
                        createBaseNote(title = "Migration Test Note", body = "Migration Test Body")
                    )
            }
            withContext(Dispatchers.IO) { database.checkpoint() }
            NotesDatabase.clearInstance()

            val dbFile = NotesDatabase.getCurrentDatabaseFile(context)
            val cipher = fakeBiometric.getEncryptionCipher()
            val passphrase = preferences.databaseEncryptionKey.init(cipher)
            preferences.iv.save(cipher.iv)
            fakeBiometric.iv = cipher.iv
            preferences.fallbackDatabaseEncryptionKey.save(passphrase)

            encryptDatabase(context, dbFile, passphrase)
            assertTrue(dbFile.isEncryptedDatabase(context))

            preferences.setDataSchemaId(2)
            preferences.biometricLock.save(BiometricLock.ENABLED)
            preferences.biometricLockEncryptsDb.save(false)
            // The work of the app at its start (the first backup) may have opened the database
            // again meanwhile, as a plain one: forgotten, the activity opens the encrypted file
            NotesDatabase.clearInstance()
        }

        // 2. Launch MainActivity to trigger DataSchemaMigrations (Migration 3)
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        // 3. Verify experimental warning dialog appears and click "Decrypt"
        R.string.decrypt.byText().perform(click())

        // 4. Assert migration complete, database decrypted, biometric lock stays ENABLED, and DB
        // encryption preference is FALSE
        waitUntil(15_000L) {
            preferences.dataSchemaId.value == 3 &&
                preferences.biometricLock.value == BiometricLock.ENABLED &&
                !preferences.biometricLockEncryptsDb.value &&
                NotesDatabase.getCurrentDatabaseFile(context).isUnencryptedDatabase(context)
        }

        // Navigate to Notes fragment to verify notes list
        navigateTo(R.id.Notes)

        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Migration Test Note")))
        }

        scenario.close()
    }

    @Test
    fun migration3_withEncryptedDatabaseAndBiometricLock_showsWarningAndKeepsEncryptedWhenUserDeclinesToDecrypt() {
        val fakeBiometric = initFakeBiometric()

        // 1. Seed note in database and configure schema ID 2 with encrypted database
        runBlocking {
            withContext(Dispatchers.Main) {
                database
                    .getBaseNoteDao()
                    .insert(
                        createBaseNote(title = "Migration Test Note", body = "Migration Test Body")
                    )
            }
            withContext(Dispatchers.IO) { database.checkpoint() }
            NotesDatabase.clearInstance()

            val dbFile = NotesDatabase.getCurrentDatabaseFile(context)
            val cipher = fakeBiometric.getEncryptionCipher()
            val passphrase = preferences.databaseEncryptionKey.init(cipher)
            preferences.iv.save(cipher.iv)
            fakeBiometric.iv = cipher.iv
            preferences.fallbackDatabaseEncryptionKey.save(passphrase)

            encryptDatabase(context, dbFile, passphrase)
            assertTrue(dbFile.isEncryptedDatabase(context))

            preferences.setDataSchemaId(2)
            preferences.biometricLock.save(BiometricLock.ENABLED)
            preferences.biometricLockEncryptsDb.save(false)
            // The work of the app at its start (the first backup) may have opened the database
            // again meanwhile, as a plain one: forgotten, the activity opens the encrypted file
            NotesDatabase.clearInstance()
        }

        // 2. Launch MainActivity to trigger DataSchemaMigrations (Migration 3)
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        // 3. Verify experimental warning dialog appears and click "OK" (decline decrypt)
        android.R.string.ok.byText().perform(click())

        // 4. Assert migration complete, biometric lock stays ENABLED, DB encryption preference is
        // TRUE, and DB remains ENCRYPTED
        waitUntil(15_000L) {
            preferences.dataSchemaId.value == 3 &&
                preferences.biometricLock.value == BiometricLock.ENABLED &&
                preferences.biometricLockEncryptsDb.value &&
                NotesDatabase.getCurrentDatabaseFile(context).isEncryptedDatabase(context)
        }

        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Migration Test Note")))
        }

        scenario.close()
    }
}
