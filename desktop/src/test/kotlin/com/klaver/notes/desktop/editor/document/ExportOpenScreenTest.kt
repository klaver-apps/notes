package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.backup.BackupPasswordStore
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.backup.BackupTestDirs
import com.klaver.notes.desktop.backup.ExportFormat
import com.klaver.notes.desktop.backup.exportNotes
import com.klaver.notes.desktop.editor.FakeFileOpener
import com.klaver.notes.desktop.editor.FakeFilePicker
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.shared.model.NoteType
import io.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * B1 of 21f: the message that says where an export went has "Open", which opens what was exported
 * with the default application of the desktop: the PDF of a document, the folder of its pages as
 * JPEG, the file (one note) or the folder (several) of an export of notes. Image of the message:
 * `Export_open_light`, `Export_open_dark`.
 */
@OptIn(ExperimentalTestApi::class)
class ExportOpenScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var defaultZone: TimeZone
    private lateinit var data: MainTestData
    private val out: File = Files.createTempDirectory("notes-export-open").toFile()
    private val picker = FakeFilePicker()
    private val opener = FakeFileOpener()
    private val settings = SettingsStore.inMemory(DocumentSettings.AskQuality to false)

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        defaultZone = TimeZone.getDefault()
        Locale.setDefault(Locale.FRANCE)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        data.close()
        out.deleteRecursively()
    }

    private val lease = MainTestData.id("Bail de l'appartement")

    private fun ComposeUiTest.window(
        dark: Boolean = false,
        backups: BackupService? = null,
    ): MainModel {
        val exports = DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "temp")))
        val model =
            showMainWindow(
                data,
                darkTheme = dark,
                settings = settings,
                filePicker = picker,
                fileOpener = opener,
                documentExports = exports,
                backups = backups,
                setUp = { it.showType(NoteType.DOCUMENT) },
            )
        runOnIdle { runBlocking { model.openNote(lease) } }
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == lease }
        return model
    }

    private fun ComposeUiTest.exportPdf(model: MainModel) {
        picker.save += File(out, "bail.pdf")
        runOnIdle { model.editors.active.value!!.viewer!!.requestExport(picker, "Exporter en PDF") }
        awaitText("Exporté dans « bail.pdf »")
    }

    @Test
    fun aPdfExportedSaysWhereAndOpenOpensIt() = runDesktopComposeUiTest {
        val model = window()
        exportPdf(model)
        waitForIdle()
        onNodeWithTag(APP_ROOT_TAG).captureRoboImage("Export_open_light.png")

        onNodeWithText("Ouvrir").performClick()
        waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
        val (name, bytes) = opener.opened.single()
        assertEquals("bail.pdf", name)
        assertEquals("%PDF-", String(bytes, 0, 5))
    }

    @Test
    fun aPdfExportedSaysWhereAndOpenOpensItDark() = runDesktopComposeUiTest {
        exportPdf(window(dark = true))
        waitForIdle()
        onNodeWithTag(APP_ROOT_TAG).captureRoboImage("Export_open_dark.png")
    }

    @Test
    fun thePagesAsJpegOpenTheirFolder() = runDesktopComposeUiTest {
        val model = window()
        picker.folders += out
        runOnIdle {
            model.editors.active.value!!.viewer!!.exportJpegs(picker, "Enregistrer en JPEG")
        }
        awaitText("2 images enregistrées")
        onNodeWithText("Ouvrir").performClick()
        waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
        assertEquals(out.name, opener.opened.single().first)
    }

    @Test
    fun anExportOfNotesOpensItsFileOrItsFolder() {
        val dirs = BackupTestDirs()
        val backups =
            BackupService(
                data.storage,
                settings,
                dirs.temp,
                BackupPasswordStore.InMemory(),
                { data.now },
            )
        try {
            runDesktopComposeUiTest {
                val model = window(backups = backups)
                val note = runBlocking { data.database.note(lease)!!.note }
                picker.save += File(out, "bail.md")
                runOnIdle {
                    model.launch {
                        exportNotes(model, backups, picker, listOf(note), ExportFormat.MD, "Export")
                    }
                }
                awaitText("Ouvrir")
                onNodeWithText("Ouvrir").performClick()
                waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
                assertEquals("bail.md", opener.opened.removeFirst().first)

                val other = runBlocking {
                    data.database.note(MainTestData.id("Courses de la semaine"))!!.note
                }
                val folder = File(out, "notes").apply { mkdirs() }
                picker.folders += folder
                runOnIdle {
                    model.launch {
                        exportNotes(
                            model,
                            backups,
                            picker,
                            listOf(note, other),
                            ExportFormat.MD,
                            "Export",
                        )
                    }
                }
                awaitText("2 notes exportées", substring = true)
                onNodeWithText("Ouvrir").performClick()
                waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
                assertEquals("notes", opener.opened.single().first)
            }
        } finally {
            backups.close()
            dirs.close()
        }
    }
}
