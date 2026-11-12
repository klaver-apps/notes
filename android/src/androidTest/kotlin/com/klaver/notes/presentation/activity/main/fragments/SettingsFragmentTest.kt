package com.klaver.notes.presentation.activity.main.fragments

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions.actionOnItemAtPosition
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.note.refreshStatusBarPin
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup
import com.klaver.notes.test.UiTestBase
import com.klaver.notes.test.assertLogAppeared
import com.klaver.notes.test.byContentDescription
import com.klaver.notes.test.byId
import com.klaver.notes.test.byText
import com.klaver.notes.test.checkAndUpdateNoteTitle
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.disableBiometricLock
import com.klaver.notes.test.disableDataInPublic
import com.klaver.notes.test.enableBiometricLock
import com.klaver.notes.test.enableDataInPublic
import com.klaver.notes.test.initFakeBiometric
import com.klaver.notes.test.lockAndUnlockDevice
import com.klaver.notes.test.navigateTo
import com.klaver.notes.test.onDisplayView
import com.klaver.notes.test.onPositionView
import com.klaver.notes.test.waitUntil
import com.klaver.notes.test.waitUntilNoSnackbar
import com.klaver.notes.test.waitUntilSettingsSwitch
import com.klaver.notes.test.waitUntilSucceeds
import com.klaver.notes.utils.backup.ON_SAVE_BACKUP_FILE
import com.klaver.notes.utils.backup.PERIODIC_BACKUP_FILE_PREFIX
import com.klaver.notes.utils.getExternalBackupsDirectory
import com.klaver.notes.utils.getExternalMediaDirectory
import com.klaver.notes.utils.getUriForFile
import com.klaver.notes.utils.listZipFiles
import java.io.File
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.`is`
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder
class SettingsFragmentTest : UiTestBase() {

    @Test
    fun settings() {
        initFakeBiometric()
        Intents.init()
        val settingsExportFile =
            File(context.getExternalMediaDirectory(), "Notes_Settings.json").apply { delete() }
        var pinnedToStatusNote =
            createBaseNote(
                title = "Test",
                body = "Body",
                labels = listOf("label"),
                isPinnedToStatus = true,
            )
        runBlocking {
            pinnedToStatusNote =
                pinnedToStatusNote.copy(id = database.getBaseNoteDao().insert(pinnedToStatusNote))
            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(
                            `is`(Intent.EXTRA_INTENT),
                            hasAction(Intent.ACTION_CREATE_DOCUMENT),
                        ),
                    )
                )
                .respondWithFunction { intent ->
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = context.getUriForFile(settingsExportFile)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }
            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                    )
                )
                .respondWithFunction { intent ->
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = context.getUriForFile(settingsExportFile)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        scenario.onActivity { activity -> activity.refreshStatusBarPin(pinnedToStatusNote) }

        navigateTo(R.id.Settings)

        // The view, the sort and the dates of the cards are no longer settings (main screen, and
        // removed options): the secure flag is the boolean setting exported, reset and imported
        onView(withId(R.id.BackupPassword)).perform(scrollTo(), click())
        val backupPasswordInput =
            onDisplayView(allOf(withId(R.id.InputText), withContentDescription("Input")))
        backupPasswordInput.perform(replaceText("1234"), closeSoftKeyboard())
        val saveBackupPasswordButton =
            onDisplayView(allOf(withId(android.R.id.button1), withText(CommonsR.string.save)))
        saveBackupPasswordButton.perform(scrollTo(), click())

        onView(withId(R.id.SecureFlag)).perform(scrollTo(), click())
        waitUntilSettingsSwitch(R.id.SecureFlag, true)

        onView(withId(R.id.SecureFlag)).perform(scrollTo(), click())
        waitUntilSettingsSwitch(R.id.SecureFlag, false)

        onView(withId(R.id.SecureFlag)).perform(scrollTo(), click())
        waitUntilSettingsSwitch(R.id.SecureFlag, true)

        enableDataInPublic()

        enableBiometricLock()

        navigateTo(R.id.Notes)
        checkAndUpdateNoteTitle(0, "Test", " Foo")

        navigateTo(R.id.Settings)
        onView(withId(R.id.ExportSettingsHolder)).perform(scrollTo(), click())
        R.string.export.byText(withId(android.R.id.button1)).perform(click())
        waitUntil(10_000) { settingsExportFile.exists() }

        onView(withId(R.id.ResetSettingsHolder)).perform(scrollTo(), click())
        R.string.reset_settings.byText(withId(android.R.id.button1)).perform(click())
        waitUntilSettingsSwitch(R.id.SecureFlag, false)
        waitUntilSettingsSwitch(R.id.BiometricLock, false)
        waitUntilSettingsSwitch(R.id.DataInPublicFolder, false)

        onView(withId(R.id.ImportSettingsHolder)).perform(scrollTo(), click())
        R.string.import_action.byText(withId(android.R.id.button1)).perform(click())

        waitUntilSettingsSwitch(R.id.SecureFlag, true)
        waitUntilSettingsSwitch(R.id.DataInPublicFolder, false)
        waitUntilSettingsSwitch(R.id.BiometricLock, false)

        navigateTo(R.id.Notes)
        checkAndUpdateNoteTitle(0, "Test Foo", " Bar")

        Intents.release()
        scenario.close()
    }

    @Test
    fun periodicBackupCreatedAndImport() {
        Intents.init()
        val backupPath = context.getExternalBackupsDirectory().toUri()
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
            preferences.backupsFolder.save(backupPath.toString())
            preferences.periodicBackups.save(PeriodicBackup(1, 1))
            preferences.backupOnSave.save(false)
        }
        intending(
                allOf(
                    hasAction(Intent.ACTION_CHOOSER),
                    hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                )
            )
            .respondWithFunction { intent ->
                val periodicBackup =
                    DocumentFile.fromFile(File(backupPath.path!!))
                        .listZipFiles(PERIODIC_BACKUP_FILE_PREFIX)
                        .firstOrNull()
                        ?: throw IllegalStateException(
                            "No periodic backup zip found in $backupPath"
                        )
                Instrumentation.ActivityResult(
                    Activity.RESULT_OK,
                    Intent().apply {
                        data = context.getUriForFile(File(periodicBackup.uri.path!!))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                )
            }
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        waitUntil(10_000L) {
            DocumentFile.fromFile(File(backupPath.path!!))
                .listZipFiles(PERIODIC_BACKUP_FILE_PREFIX)
                .isNotEmpty()
        }

        // The editor moves the note to the bin, deleted for good from there
        R.id.MainListView.byId().perform(actionOnItemAtPosition<ViewHolder>(0, click()))
        R.string.tap_for_more_options.byContentDescription().perform(click())
        CommonsR.string.delete.byText().perform(click())
        "Test".byText(checkDisplayed = false).check(doesNotExist())
        navigateTo(R.id.Deleted)
        R.id.MainListView.byId().perform(actionOnItemAtPosition<ViewHolder>(0, longClick()))
        R.string.delete_forever.byContentDescription().perform(click())
        CommonsR.string.delete.byText(withId(android.R.id.button1)).perform(click())
        "Test".byText(checkDisplayed = false).check(doesNotExist())

        navigateTo(R.id.Settings)
        waitUntilNoSnackbar()
        R.id.ImportBackupHolder.byId(checkDisplayed = false).perform(scrollTo(), click())
        R.string.import_backup.byText(withId(android.R.id.button1)).perform(click())
        waitUntil(15_000L) {
            runBlocking {
                withContext(Dispatchers.IO) { database.getBaseNoteDao().getAll().isNotEmpty() }
            }
        }

        navigateTo(R.id.Notes)
        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Test")))
        }

        Intents.release()
        scenario.close()
    }

    @Test
    fun autoSaveBackupCreatedAndImport() {
        Intents.init()
        val backupPath = context.getExternalBackupsDirectory().toUri()
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
            preferences.backupsFolder.save(backupPath.toString())
            preferences.periodicBackups.save(PeriodicBackup(0, 0))
            preferences.backupOnSave.save(true)
        }
        intending(
                allOf(
                    hasAction(Intent.ACTION_CHOOSER),
                    hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                )
            )
            .respondWithFunction { intent ->
                val periodicBackup =
                    DocumentFile.fromFile(File(backupPath.path!!))
                        .listZipFiles(ON_SAVE_BACKUP_FILE)
                        .firstOrNull()
                        ?: throw IllegalStateException(
                            "No auto save backup zip found in $backupPath"
                        )
                Instrumentation.ActivityResult(
                    Activity.RESULT_OK,
                    Intent().apply {
                        data = context.getUriForFile(File(periodicBackup.uri.path!!))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                )
            }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        R.id.MainListView.byId().perform(actionOnItemAtPosition<ViewHolder>(0, click()))
        R.id.EnterTitle.byId().perform(typeText(" Foo"))
        R.id.EnterBody.byId().perform(typeText(" Foo"), closeSoftKeyboard())
        Espresso.pressBack()
        assertLogAppeared("ExportExtensions", "Finished backup ")

        R.id.MainListView.byId().perform(actionOnItemAtPosition<ViewHolder>(0, longClick()))
        CommonsR.string.delete.byContentDescription().perform(click())
        // Moving to the bin asks first
        CommonsR.string.delete.byText(withId(android.R.id.button1)).perform(click())
        onView(withText("Test Foo")).check(doesNotExist())
        navigateTo(R.id.Deleted)
        R.id.MainListView.byId().perform(actionOnItemAtPosition<ViewHolder>(0, longClick()))
        R.string.delete_forever.byContentDescription().perform(click())
        CommonsR.string.delete.byText(withId(android.R.id.button1)).perform(click())
        "Test".byText(checkDisplayed = false).check(doesNotExist())

        navigateTo(R.id.Settings)
        waitUntilNoSnackbar()
        R.id.ImportBackupHolder.byId(checkDisplayed = false).perform(scrollTo(), click())
        R.string.import_backup.byText(withId(android.R.id.button1)).perform(click())
        waitUntil(15_000L) {
            runBlocking {
                withContext(Dispatchers.IO) { database.getBaseNoteDao().getAll().isNotEmpty() }
            }
        }

        navigateTo(R.id.Notes)
        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Test Foo")))
        }

        Intents.release()
        scenario.close()
    }

    @Test
    fun biometricLock_no_encryption() {
        val fakeBiometricAuthenticator = initFakeBiometric()
        val pinnedToStatusNote = createBaseNote(title = "Pinned", isPinnedToStatus = true)
        runBlocking {
            withContext(Dispatchers.Main) {
                database.getBaseNoteDao().apply {
                    insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
                    insert(pinnedToStatusNote)
                }
            }
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        navigateTo(R.id.Settings)
        enableBiometricLock()

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Test", " Foo")

        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        device.sleep()
        SystemClock.sleep(2000)
        device.wakeUp()
        device.pressMenu()

        checkAndUpdateNoteTitle(0, "Test Foo", " Bar")

        assertFalse(preferences.biometricLockEncryptsDb.value)
        val expectedEncrypt = 0
        val expectedDecrypt1 = 0
        val expectedDecrypt2 = 0

        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt1, fakeBiometricAuthenticator.getDecryptionCounter())

        navigateTo(R.id.Settings)
        disableBiometricLock()
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Test Foo Bar", " 123")

        device.sleep()
        SystemClock.sleep(2000)
        device.wakeUp()
        device.pressMenu()

        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Test Foo Bar 123")))
        }
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())

        scenario.close()
    }

    @Test
    fun biometricLock_with_encryption() {
        val fakeBiometricAuthenticator = initFakeBiometric()
        val pinnedToStatusNote = createBaseNote(title = "Pinned", isPinnedToStatus = true)
        runBlocking {
            withContext(Dispatchers.Main) {
                database.getBaseNoteDao().apply {
                    insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
                    insert(pinnedToStatusNote)
                }
            }
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        navigateTo(R.id.Settings)
        enableBiometricLock(encryptDb = true)

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Test", " Foo")

        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        device.sleep()
        SystemClock.sleep(2000)
        device.wakeUp()
        device.pressMenu()

        checkAndUpdateNoteTitle(0, "Test Foo", " Bar")

        assertTrue(preferences.biometricLockEncryptsDb.value)
        val expectedEncrypt = 1
        val expectedDecrypt1 = 1
        val expectedDecrypt2 = 2

        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt1, fakeBiometricAuthenticator.getDecryptionCounter())

        navigateTo(R.id.Settings)
        disableBiometricLock()
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Test Foo Bar", " 123")

        device.sleep()
        SystemClock.sleep(2000)
        device.wakeUp()
        device.pressMenu()

        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Test Foo Bar 123")))
        }
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())

        scenario.close()
    }

    @Test
    fun dataInPublic() {
        initFakeBiometric()
        runBlocking {
            withContext(Dispatchers.Main) {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
            }
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        navigateTo(R.id.Settings)

        enableDataInPublic()
        navigateTo(R.id.Notes)
        checkAndUpdateNoteTitle(0, "Test", " Foo")

        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        device.sleep()
        SystemClock.sleep(2000)
        device.wakeUp()
        device.pressMenu()

        checkAndUpdateNoteTitle(0, "Test Foo", " Bar")

        navigateTo(R.id.Settings)
        disableDataInPublic()

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Test Foo Bar", " 123")

        device.sleep()
        SystemClock.sleep(2000)
        device.wakeUp()
        device.pressMenu()

        waitUntilSucceeds {
            R.id.MainListView.byId()
                .onPositionView(0, withId(R.id.Title))
                .check(matches(withText("Test Foo Bar 123")))
        }

        scenario.close()
    }

    @Test
    fun dataInPublicAndBiometric() {
        val fakeBiometricAuthenticator = initFakeBiometric()
        var pinnedToStatusNote =
            createBaseNote(
                title = "Text",
                body = "Body",
                labels = listOf("label"),
                isPinnedToStatus = true,
            )
        runBlocking {
            withContext(Dispatchers.Main) {
                database.getBaseNoteDao().apply {
                    insert(
                        createBaseNote(
                            title = "List",
                            timestamp = Date().time - 24 * 60 * 60 * 1000,
                            items = mutableListOf(createListItem(body = "Item1")),
                            labels = listOf("label"),
                        )
                    )
                    pinnedToStatusNote = pinnedToStatusNote.copy(id = insert(pinnedToStatusNote))
                }
            }
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        scenario.onActivity { activity -> activity.refreshStatusBarPin(pinnedToStatusNote) }

        checkAndUpdateNoteTitle(0, "Text", "")
        checkAndUpdateNoteTitle(1, "List", "")

        navigateTo(R.id.Settings)
        enableDataInPublic()

        navigateTo(R.id.Notes)
        checkAndUpdateNoteTitle(0, "Text", " Foo")
        checkAndUpdateNoteTitle(1, "List", " Foo")

        lockAndUnlockDevice()

        checkAndUpdateNoteTitle(0, "Text Foo", " Bar")
        checkAndUpdateNoteTitle(1, "List Foo", " Bar")

        navigateTo(R.id.Settings)
        enableBiometricLock()

        navigateTo(R.id.Notes)
        checkAndUpdateNoteTitle(0, "Text Foo Bar", " Bio")
        checkAndUpdateNoteTitle(1, "List Foo Bar", " Bio")

        lockAndUnlockDevice()

        checkAndUpdateNoteTitle(0, "Text Foo Bar Bio", " Lock")
        checkAndUpdateNoteTitle(1, "List Foo Bar Bio", " Lock")

        navigateTo(R.id.Settings)
        disableDataInPublic()

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Text Foo Bar Bio Lock", " Public")
        checkAndUpdateNoteTitle(1, "List Foo Bar Bio Lock", " Public")

        lockAndUnlockDevice()

        checkAndUpdateNoteTitle(0, "Text Foo Bar Bio Lock Public", " Lock")
        checkAndUpdateNoteTitle(1, "List Foo Bar Bio Lock Public", " Lock")

        navigateTo(R.id.Settings)
        disableBiometricLock()

        navigateTo(R.id.Notes)

        checkAndUpdateNoteTitle(0, "Text Foo Bar Bio Lock Public Lock", " BioDis")
        checkAndUpdateNoteTitle(1, "List Foo Bar Bio Lock Public Lock", " BioDis")

        lockAndUnlockDevice()

        checkAndUpdateNoteTitle(0, "Text Foo Bar Bio Lock Public Lock BioDis", " Lock")
        checkAndUpdateNoteTitle(1, "List Foo Bar Bio Lock Public Lock BioDis", " Lock")

        scenario.close()
    }
}
