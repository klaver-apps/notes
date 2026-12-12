package com.klaver.notes.desktop.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import com.klaver.notes.desktop.AppShortcuts
import com.klaver.notes.desktop.NotesWindow
import com.klaver.notes.desktop.UiScale
import com.klaver.notes.desktop.attachments.FileOpener
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.LocalFileOpener
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.settings.DesktopIntegration
import com.klaver.notes.desktop.settings.LocalBackups
import com.klaver.notes.desktop.settings.LocalDesktopIntegration
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.SyncService
import com.klaver.notes.shared.model.PageTextFile
import java.io.File

/**
 * Shows the main window on [data] (rendered off screen) and returns its model, once the notes of
 * the first screen are displayed.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showMainWindow(
    data: MainTestData,
    /** The theme; `null`: the one of the [settings]. */
    darkTheme: Boolean? = false,
    shortcuts: AppShortcuts? = null,
    lock: NotesLock = NotesLock.unavailable(),
    settings: SettingsStore = SettingsStore.inMemory(),
    /** The file dialogs (settings: export, import); none by default. */
    filePicker: FilePicker? = null,
    sync: SyncService? = null,
    /** The data folder the settings show: a fixed one (stable images). */
    dataDir: File = SHOWN_DATA_DIR,
    /** The desktop of the settings (sous-étape 16): no tray, the app not installed by default. */
    desktop: DesktopIntegration = DesktopIntegration.detached(),
    /** The backups (sous-étape 15): none by default, their section and "Export…" are hidden. */
    backups: BackupService? = null,
    /** The images of the cards. */
    thumbnails: Thumbnails = data.thumbnails(),
    /** The imports into the documents (sous-étape 17): none by default. */
    documentImporter: DocumentImporter? = null,
    /** The exports of the documents and the files of their viewer (sous-étape 18): none. */
    documentExports: DocumentExports? = null,
    /** The pages worked again (sous-étape 19): none by default, their tools do nothing. */
    documentReworks: DocumentReworks? = null,
    /** The files of the texts of the pages (their words: the readable lines of the cards). */
    pageTextFiles: ((String) -> PageTextFile?)? = data.storage.pageTexts::read,
    /** How files are opened with another application: never a real one. */
    fileOpener: FileOpener = NoFileOpener,
    /** The clipboard (a fake, never the one of the session); `null`: the window's own. */
    clipboard: Clipboard? = null,
    /** The scale of the desktop the window applies to its content (`UiScale`, as `Main.kt`). */
    uiScale: Float = 1f,
    setUp: (MainModel) -> Unit = {},
): MainModel {
    lateinit var model: MainModel
    setContent {
        val scope = rememberCoroutineScope()
        model = remember {
            MainModel(
                    data.database,
                    scope,
                    clock = { data.now },
                    lock = lock,
                    settings = settings,
                    documentImporter = documentImporter,
                    documentExports = documentExports,
                    documentReworks = documentReworks,
                    pageTextFiles = pageTextFiles,
                )
                .also(setUp)
        }
        CompositionLocalProvider(
            LocalFilePicker provides (filePicker ?: NoFilePicker),
            LocalFileOpener provides fileOpener,
            LocalDesktopIntegration provides desktop,
            LocalBackups provides backups,
        ) {
            val window: @Composable () -> Unit = {
                NotesWindow(
                    darkTheme,
                    model,
                    thumbnails,
                    sync = sync,
                    shortcuts = shortcuts,
                    dataDir = dataDir,
                )
            }
            UiScale(uiScale) {
                if (clipboard == null) window()
                else CompositionLocalProvider(LocalClipboard provides clipboard) { window() }
            }
        }
    }
    waitUntil(timeoutMillis = TIMEOUT) { model.notes.value != null }
    waitForIdle()
    return model
}

/** Waits until a card of the note [id] is displayed. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitCard(id: String) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithTag(NOTE_CARD_TAG + id).fetchSemanticsNodes().isNotEmpty()
    }

/** Waits until no card of the note [id] is displayed. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitNoCard(id: String) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithTag(NOTE_CARD_TAG + id).fetchSemanticsNodes().isEmpty()
    }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitText(text: String, substring: Boolean = false) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    }

internal const val TIMEOUT = 10_000L

/** The data folder the settings show in the tests (the real one changes each time). */
internal val SHOWN_DATA_DIR = File("/home/utilisateur/.local/share/com.klaver.notes")

/** Never opens a file with another application: a test that needs one gives its own. */
private object NoFileOpener : FileOpener {
    override suspend fun open(file: File): Boolean = error("Application inattendue : ${file.name}")
}

/** File dialogs that never open: a test that needs one gives its own. */
private object NoFilePicker : FilePicker {
    override suspend fun openFiles(title: String, kind: PickKind): List<File> =
        error("Dialogue de fichiers inattendu : $title")

    override suspend fun saveFile(title: String, suggestedName: String): File? =
        error("Dialogue de fichiers inattendu : $title")
}

/** The size of the window of the app when it opens (`Main.kt`). */
internal const val WINDOW_WIDTH = 1280
internal const val WINDOW_HEIGHT = 680
