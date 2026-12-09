package com.klaver.notes.desktop.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.document.PAGE_NUMBER_FIELD_TAG
import com.klaver.notes.desktop.editor.document.PAGE_NUMBER_TAG
import com.klaver.notes.desktop.editor.document.hoverTooltip
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the attachments in the editor (desktop/src/screenshots/Attachments_*), on a note of the
 * sample notes given images, files and a recording, in French, light and dark: `./gradlew
 * :desktop:recordRoborazziJvm` records them, `./gradlew :desktop:verifyRoborazziJvm` compares.
 */
@OptIn(ExperimentalTestApi::class)
class AttachmentsScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private val beach = MainTestData.id("Week-end à la mer")

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        // The note of the images gets the files and the recording of the sample notes too
        runBlocking {
            data.database.updateNotes(listOf(beach)) {
                it.copy(
                    files =
                        listOf(
                            NoteFile(SampleData.FILE_TEXT, "materiel.txt", "text/plain"),
                            NoteFile(SampleData.FILE_PDF, "reservation.pdf", "application/pdf"),
                        ),
                    audios =
                        listOf(
                            NoteAudio(
                                SampleData.AUDIO_MEMO,
                                duration = 2_000,
                                timestamp = SampleData.NOW - DAY,
                            )
                        ),
                )
            }
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    /** Images (the first one, "1/3"), files under the title, the recording at the end. */
    @Test fun noteLight() = capture("Attachments_note_light", dark = false)

    @Test fun noteDark() = capture("Attachments_note_dark", dark = true)

    /** The menu of "+": images, file, recording, link to a note. */
    @Test
    fun addMenuLight() =
        capture("Attachments_add_menu_light", dark = false) {
            onNodeWithTag(EDITOR_ADD_TAG).performClick()
            awaitText("Ajouter des images")
        }

    /** An image in the whole window ("Save as…": the icon of Android's, G4 of 21g). */
    @Test fun viewerDark() = captureViewer("Attachments_viewer_dark", dark = true)

    @Test fun viewerLight() = captureViewer("Attachments_viewer_light", dark = false)

    private fun captureViewer(name: String, dark: Boolean) =
        capture(name, dark) {
            onNodeWithTag(EDITOR_IMAGES_TAG).performClick()
            awaitTag(IMAGE_VIEWER_TAG)
            awaitText("1 / 3")
        }

    /** A PDF of the note in the viewer of Notes (P10 of 21c): its page, "Page 1 of 1". */
    @Test fun pdfViewerLight() = capturePdf("Attachments_pdf_viewer_light", dark = false)

    @Test fun pdfViewerDark() = capturePdf("Attachments_pdf_viewer_dark", dark = true)

    /** "Page 1 of 1" opened as a field (P13 of 21c), its number selected. */
    @Test
    fun pdfViewerGoToPageLight() =
        capturePdf("Attachments_pdf_viewer_go_to_page_light", dark = false, goToPage = true)

    @Test
    fun pdfViewerGoToPageDark() =
        capturePdf("Attachments_pdf_viewer_go_to_page_dark", dark = true, goToPage = true)

    /** The pointer on "Page 1 of 1": its tooltip above it (P17 of 21c). */
    @Test
    fun pdfViewerPageTooltipLight() =
        capturePdf("Attachments_pdf_viewer_page_tooltip_light", dark = false, tooltip = true)

    private fun capturePdf(
        name: String,
        dark: Boolean,
        goToPage: Boolean = false,
        tooltip: Boolean = false,
    ) =
        capture(name, dark) {
            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performClick()
            awaitTag(PDF_VIEWER_TAG)
            awaitText("Page 1 sur 1")
            // Its page drawn by PDFBox, off the thread of the interface
            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
            }
            if (goToPage) {
                onNodeWithText("Page 1 sur 1").performClick()
                awaitTag(PAGE_NUMBER_FIELD_TAG)
            }
            if (tooltip) hoverTooltip(PAGE_NUMBER_TAG, "Aller à la page (Ctrl+G)")
        }

    /** The recording before any click: its waveform, its date and length, its play button. */
    @Test
    fun recordingLight() =
        capture("Attachments_recording_light", dark = false) {
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO).performScrollTo()
        }

    @Test
    fun recordingDark() =
        capture("Attachments_recording_dark", dark = true) {
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO).performScrollTo()
        }

    /** The player of the recording, played to its end. */
    @Test
    fun playerLight() =
        capture("Attachments_player_light", dark = false) {
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO).performScrollTo().performClick()
            awaitTag(EDITOR_PLAYER_TAG)
            awaitText("0:02 / 0:02")
            onNodeWithTag(EDITOR_PLAYER_TAG).performScrollTo()
        }

    /** The dialog of a recording, before it starts. */
    @Test
    fun recordLight() =
        capture("Attachments_record_light", dark = false) {
            onNodeWithTag(EDITOR_ADD_TAG).performClick()
            awaitText("Enregistrer un audio")
            onNodeWithText("Enregistrer un audio").performClick()
            awaitTag(RECORD_DIALOG_TAG)
        }

    private fun capture(name: String, dark: Boolean, then: ComposeUiTest.() -> Unit = {}) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showEditorWindow(data, darkTheme = dark, devices = TestAudioDevices(speed = 8.0)) {
                it.openNote(runBlocking { data.database.note(beach) }!!)
            }
            awaitTag(EDITOR_TITLE_TAG)
            awaitTag(EDITOR_IMAGES_TAG)
            // The images are read off the thread of the interface
            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithContentDescription("plage.png").fetchSemanticsNodes().isNotEmpty()
            }
            then()
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
