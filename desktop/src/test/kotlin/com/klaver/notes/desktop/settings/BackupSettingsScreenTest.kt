package com.klaver.notes.desktop.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.backup.BackupPasswordStore
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.backup.BackupSettings
import com.klaver.notes.desktop.backup.EXPORT_FORMAT_TAG
import com.klaver.notes.desktop.backup.ImportSource
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NOTE_CARD_TAG
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import io.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The backups in the window, with the mouse and the keyboard, rendered off screen: the section of
 * the settings (back up now, folder, automatic backups, password, restore, import from another app)
 * and "Export…" of a selection. The file dialogs are fakes: none opens on the desktop.
 */
@OptIn(ExperimentalTestApi::class)
class BackupSettingsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var backups: BackupService
    private val files: File = Files.createTempDirectory("notes-backup-screen").toFile()
    private val settings = SettingsStore.inMemory()
    private val password = BackupPasswordStore.InMemory()
    private val picker = Picker()

    /** File dialogs of a test: what each one gives next. */
    private class Picker : FilePicker {
        val open = ArrayDeque<List<File>>()
        val save = ArrayDeque<File?>()
        val folders = ArrayDeque<File?>()
        val suggested = mutableListOf<String>()

        override suspend fun openFiles(title: String, kind: PickKind) =
            open.removeFirstOrNull().orEmpty()

        override suspend fun saveFile(title: String, suggestedName: String): File? {
            suggested += suggestedName
            return save.removeFirstOrNull()
        }

        override suspend fun chooseFolder(title: String) = folders.removeFirstOrNull()
    }

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        backups =
            BackupService(
                data.storage,
                settings,
                PrivateTemp(File(files, "clear")),
                password,
                clock = { SampleData.NOW },
            )
    }

    @After
    fun tearDown() {
        backups.close()
        AppLanguage.apply("")
        Locale.setDefault(defaultLocale)
        data.close()
        check(files.deleteRecursively())
    }

    private fun ComposeUiTest.openSettings(): MainModel {
        val model =
            showMainWindow(data, settings = settings, filePicker = picker, backups = backups)
        runOnIdle { model.open(Screen.Settings) }
        onNodeWithTag(BACKUP_NOW_TAG).performScrollTo().assertIsDisplayed()
        return model
    }

    private fun notes() = data.database.readBlocking { allNotes() }

    @Test
    fun backUpNowThenRestoreWithItsPassword() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openSettings()
            // The password of the backups, typed in its dialog
            onNodeWithTag(BACKUP_PASSWORD_TAG).performScrollTo().performClick()
            onNodeWithTag(BACKUP_PASSWORD_FIELD_TAG).performTextInput("s3cret")
            onNodeWithText("Enregistrer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { password.get() == "s3cret" }
            awaitText("••••••••")

            // "Back up now": the name of Android proposed, the file written with the password
            val zip = File(files, "sauvegarde")
            picker.save += zip
            onNodeWithTag(BACKUP_NOW_TAG).performScrollTo().performClick()
            awaitText("Sauvegarde enregistrée", substring = true)
            assertTrue(picker.suggested.single().matches(Regex("""Notes Backup .*\.zip""")))
            val written = File(files, "sauvegarde.zip")
            assertTrue(runBlocking { backups.asksPassword(written) })

            // Restored on this very computer: every note is here already
            picker.open += listOf(written)
            onNodeWithTag(RESTORE_BACKUP_TAG).performScrollTo().performClick()
            // The dialog proposes the password of the backups and the check for duplicates
            onNodeWithTag(RESTORE_PASSWORD_FIELD_TAG).assertIsDisplayed()
            onNodeWithText("Vérifier s'il y a des doublons").assertIsDisplayed()
            onNodeWithText("Importer une sauvegarde").performClick()
            awaitText("0 note importée · 23 notes dupliquées")
            assertEquals(23, notes().size)

            // With another password: told, nothing restored
            password.set("autre")
            picker.open += listOf(written)
            onNodeWithTag(RESTORE_BACKUP_TAG).performScrollTo().performClick()
            onNodeWithTag(CHECK_DUPLICATES_TAG).performClick()
            onNodeWithText("Importer une sauvegarde").performClick()
            awaitText("Mot de passe incorrect")
            assertEquals(23, notes().size)

            // A file that is not a backup
            val other = File(files, "autre.zip").apply { writeText("rien") }
            picker.open += listOf(other)
            onNodeWithTag(RESTORE_BACKUP_TAG).performScrollTo().performClick()
            awaitText("Sauvegarde invalide")
        }

    @Test
    fun theAutomaticBackupsNeedAFolderThenFollowTheirOptions() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openSettings()
            // Without a folder: the switch is off and can't be turned on
            onNodeWithTag(AUTO_BACKUP_TAG).performScrollTo().assertIsNotEnabled()
            // (the folder and the password)
            assertEquals(
                2,
                onAllNodesWithText("Non défini", substring = true).fetchSemanticsNodes().size,
            )
            assertTrue(onAllNodesWithTag(BACKUP_FREQUENCY_TAG).fetchSemanticsNodes().isEmpty())

            val folder = File(files, "sauvegardes").apply { mkdirs() }
            picker.folders += folder
            onNodeWithTag(BACKUPS_FOLDER_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[BackupSettings.Folder] == folder.path }
            onNodeWithText(folder.path).assertIsDisplayed()

            onNodeWithTag(AUTO_BACKUP_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[BackupSettings.PeriodDays] == 1 }
            onNodeWithTag(BACKUP_FREQUENCY_TAG).performScrollTo().performClick()
            onNodeWithText("Chaque semaine").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[BackupSettings.PeriodDays] == 7 }
            onNodeWithTag(BACKUPS_TO_KEEP_TAG).performScrollTo().performClick()
            onNodeWithTag(BACKUP_OPTION_TAG + 5).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[BackupSettings.MaxBackups] == 5 }
            onNodeWithText("5 sauvegardes").assertIsDisplayed()
            onNodeWithTag(BACKUP_ON_SAVE_TAG).performScrollTo().performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[BackupSettings.OnSave] }

            // The automatic backup, made in this folder under the name of Android
            val made = runBlocking { backups.runPeriodicBackup() }
            assertTrue(made!!.name.startsWith("NotallyX_Backup_"))
            awaitText("Dernière sauvegarde", substring = true)

            // "Clear" the folder: no automatic backup any more
            onNodeWithTag(BACKUPS_FOLDER_TAG).performScrollTo().performClick()
            onNodeWithTag(BACKUP_OPTION_TAG + "clear").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[BackupSettings.Folder].isEmpty() }
            assertEquals(0, settings[BackupSettings.PeriodDays])
            assertFalse(settings[BackupSettings.OnSave])
            assertTrue(onAllNodesWithTag(BACKUP_FREQUENCY_TAG).fetchSemanticsNodes().isEmpty())
            // The settings of the backups are exported with the others, never the password
            val exported = settings.export(BackupSettingsSection.keys)
            assertTrue("autoBackupPeriodDays" in exported && "desktopBackupsFolder" in exported)
        }

    @Test
    fun notesImportedFromAnotherApp() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = openSettings()
            onNodeWithTag(IMPORT_OTHER_TAG).performScrollTo().performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                model.screen.value == Screen.SettingsPage(BackupSettingsSection.IMPORT_PAGE)
            }
            ImportSource.entries.forEach {
                onNodeWithTag(IMPORT_SOURCE_TAG + it.name).assertIsDisplayed()
            }
            // Google Keep: what to export there, then the file
            picker.open +=
                listOf(File("../android/src/test/resources/imports/google_keep/Takeout.zip"))
            onNodeWithTag(IMPORT_SOURCE_TAG + ImportSource.GOOGLE_KEEP.name).performClick()
            awaitText("Google Takeout", substring = true)
            onNodeWithText("Importer").performClick()
            awaitText("8 notes importées")
            assertEquals(31, notes().size)

            // Text files: a folder of them
            val folder = File(files, "textes").apply { mkdirs() }
            File(folder, "Une liste.md").writeText("- [ ] Un\n- [x] Deux\n")
            picker.folders += folder
            onNodeWithTag(IMPORT_SOURCE_TAG + ImportSource.PLAIN_TEXT.name).performClick()
            onNodeWithText("Importer un dossier").performClick()
            awaitText("1 note importée")
            assertTrue(notes().any { it.note.title == "Une liste" && it.note.items.size == 2 })

            // A file that is not an export of the app chosen
            picker.open += listOf(File(folder, "Une liste.md"))
            onNodeWithTag(IMPORT_SOURCE_TAG + ImportSource.EVERNOTE.name).performClick()
            onNodeWithText("Importer").performClick()
            awaitText("ENEX", substring = true)
            onNodeWithContentDescription("Retour").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
        }

    @Test
    fun theSelectionExportedToAFileOrAFolder() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model =
                showMainWindow(data, settings = settings, filePicker = picker, backups = backups)
            val first = SampleData.noteId(1)
            val second = SampleData.noteId(3)
            awaitCard(first)
            onNodeWithTag(NOTE_CARD_TAG + first).performMouseInput { rightClick() }
            waitUntil(timeoutMillis = TIMEOUT) { model.selection.value == setOf(first) }
            // One note: a file, named after its title
            val file = File(files, "note.md")
            picker.save += file
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Exporter…").performClick()
            onNodeWithTag(EXPORT_FORMAT_TAG + "MD").performClick()
            awaitText("1 note exportée")
            val title = SampleData.notes().first { it.first == first }.second.title
            assertEquals("$title.md", picker.suggested.single())
            assertTrue(file.readText().isNotEmpty())
            assertTrue(model.selection.value.isEmpty())

            // Several notes: a folder, one file each
            val folder = File(files, "export").apply { mkdirs() }
            picker.folders += folder
            runOnIdle {
                model.toggleSelection(first)
                model.toggleSelection(second)
            }
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Exporter…").performClick()
            onNodeWithTag(EXPORT_FORMAT_TAG + "JSON").performClick()
            awaitText("2 notes exportées")
            assertEquals(2, folder.list()!!.count { it.endsWith(".json") })
        }

    @Test fun backupsLight() = capture("Settings_backups_light", dark = false)

    /**
     * B2 of 21f, as Android: "Synchronisation" before "Backups" (image
     * Settings_sync_backups_light).
     */
    @Test
    fun theSynchronisationBeforeTheBackupsLight() {
        val syncDir = Files.createTempDirectory("notes-settings-sync").toFile()
        val sync = SyncService(syncDir, SyncOptions(port = 0, discovery = false))
        try {
            sync.start()
            runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
                val model =
                    showMainWindow(
                        data,
                        settings = settings,
                        filePicker = picker,
                        backups = backups,
                        sync = sync,
                    )
                runOnIdle { model.open(Screen.Settings) }
                awaitText("Aucun appareil appairé")
                onNodeWithTag(DEVICES_ROW_TAG).performScrollTo()
                waitForIdle()
                onNodeWithTag(APP_ROOT_TAG).captureRoboImage("Settings_sync_backups_light.png")
            }
        } finally {
            sync.close()
            syncDir.deleteRecursively()
        }
    }

    @Test fun backupsDark() = capture("Settings_backups_dark", dark = true)

    /** The sections "Backups" and "Restore", automatic backups on (images Settings_backups_*). */
    private fun capture(name: String, dark: Boolean) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            settings.edit {
                // A folder that exists on every computer, for a stable image
                put(BackupSettings.Folder, "/tmp")
                put(BackupSettings.PeriodDays, 7)
                put(BackupSettings.OnSave, true)
                put(BackupSettings.LastExecution, SampleData.NOW)
            }
            password.set("mot de passe")
            val model =
                showMainWindow(
                    data,
                    darkTheme = dark,
                    settings = settings,
                    filePicker = picker,
                    backups = backups,
                )
            runOnIdle { model.open(Screen.Settings) }
            onNodeWithTag(IMPORT_OTHER_TAG).performScrollTo()
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }
}
