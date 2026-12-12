package com.klaver.notes.desktop.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.ardoise.FocusRingShownKey
import com.klaver.notes.desktop.attachments.AudioDevices
import com.klaver.notes.desktop.attachments.audio.AudioCapture
import com.klaver.notes.desktop.attachments.audio.AudioUnavailableException
import com.klaver.notes.desktop.attachments.audio.Ffmpeg
import com.klaver.notes.desktop.attachments.audio.SyntheticCapture
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredAttachment
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The attachments in the editor, with the mouse and the keyboard, rendered off screen on the sample
 * notes, in French: images (add, show in the whole window, save elsewhere, delete), files (open,
 * save elsewhere, delete), recordings (play, record a made-up sound, never the microphone), a file
 * still expected from another device. The file dialogs, the applications of the desktop and the
 * sound devices are those of the test.
 */
@OptIn(ExperimentalTestApi::class)
class EditorAttachmentsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var dir: File
    private val picker = FakeFilePicker()
    private val opener = FakeFileOpener()

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        dir = Files.createTempDirectory("notes-editor-attachments").toFile()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        dir.deleteRecursively()
    }

    private fun note(id: String): StoredNote = runBlocking { data.database.note(id) }!!

    private fun ComposeUiTest.open(
        id: String?,
        devices: AudioDevices = TestAudioDevices(),
    ): MainModel {
        val model =
            showEditorWindow(data, picker = picker, opener = opener, devices = devices) {
                if (id == null) it.newNote(NoteType.NOTE) else it.openNote(note(id))
            }
        awaitTag(EDITOR_TITLE_TAG)
        return model
    }

    private fun ComposeUiTest.leave(model: MainModel) {
        closeShownTab()
        waitForIdle()
        assertTrue(model.writes.awaitAll(TIMEOUT))
    }

    private fun ComposeUiTest.addMenu(item: String) {
        onNodeWithTag(EDITOR_ADD_TAG).performClick()
        onNodeWithText(item).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.awaitGone(tag: String) =
        waitUntil(timeoutMillis = TIMEOUT) {
            onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

    @Test
    fun imagesChosenJoinTheNote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val meeting = MainTestData.id("Réunion d'équipe")
            val model = open(meeting)
            val first = pngFile(dir, "schéma.png")
            val second = pngFile(dir, "photo.png", 80, 60)
            picker.open += listOf(first, second)
            addMenu("Ajouter des images")
            awaitTag(EDITOR_IMAGES_TAG)
            awaitText("2 / 2")
            assertEquals(
                "Ajouter des images" to com.klaver.notes.desktop.attachments.PickKind.IMAGES,
                picker.asked.single(),
            )
            leave(model)
            val images = note(meeting).note.images
            assertEquals(listOf("schéma.png", "photo.png"), images.map { it.originalName })
            assertArrayEquals(
                first.readBytes(),
                data.storage.attachments.readBytes(AttachmentKind.IMAGE, images[0].localName),
            )
        }

    @Test
    fun imagesThatAreNotAddedAreTold() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val meeting = MainTestData.id("Réunion d'équipe")
            open(meeting)
            picker.open +=
                listOf(File(dir, "anim.gif").apply { writeBytes("GIF89a......".toByteArray()) })
            addMenu("Ajouter des images")
            awaitText("anim.gif")
            onNodeWithText("Format d'image non supporté").assertExists()
            onNodeWithText("Impossible d'ajouter 1 image").assertExists()
            onNodeWithText("Fermer").performClick()
            waitForIdle()
            assertEquals(0, onAllNodesWithText("anim.gif").fetchSemanticsNodes().size)
        }

    /**
     * G2 of 21g (the user: "dans une note avec plusieurs images, quand le curseur n'est pas sur
     * l'image on n'a aucune indication sur le fait qu'il y ait plusieurs images"): without the
     * pointer on the images, a dot per image under them, the one shown selected (in accent), and "1
     * / 3" in a corner; the arrows only under the pointer.
     */
    @Test
    fun severalImagesShowADotEachAndTheirPlaceWithoutThePointer() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            open(MainTestData.id("Week-end à la mer"))
            awaitTag(EDITOR_IMAGES_TAG)
            onNodeWithText("1 / 3").assertExists()
            val dots = onAllNodesWithTag(EDITOR_IMAGE_DOT_TAG, useUnmergedTree = true)
            dots.assertCountEquals(3)
            assertEquals(
                listOf(true, false, false),
                dots.fetchSemanticsNodes().map {
                    it.config.getOrNull(SemanticsProperties.Selected)
                },
            )
            onAllNodesWithContentDescription("Suivant").assertCountEquals(0)
            // Under the pointer, the arrows; the next image moves the dot and the place
            onNodeWithTag(EDITOR_IMAGES_TAG).performMouseInput { moveTo(center) }
            waitForIdle()
            onNodeWithContentDescription("Suivant").performClick()
            awaitText("2 / 3")
            assertEquals(
                listOf(false, true, false),
                onAllNodesWithTag(EDITOR_IMAGE_DOT_TAG, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .map { it.config.getOrNull(SemanticsProperties.Selected) },
            )
        }

    @Test
    fun aSingleImageShowsNeitherDotsNorItsPlace() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val beach = MainTestData.id("Week-end à la mer")
            runBlocking {
                data.database.updateNotes(listOf(beach)) { it.copy(images = it.images.take(1)) }
            }
            open(beach)
            awaitTag(EDITOR_IMAGES_TAG)
            onAllNodesWithTag(EDITOR_IMAGE_DOT_TAG, useUnmergedTree = true).assertCountEquals(0)
            onAllNodesWithText("1 / 1").assertCountEquals(0)
        }

    @Test
    fun anImageIsShownInTheWholeWindowSavedAndDeleted() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val beach = MainTestData.id("Week-end à la mer")
            val model = open(beach)
            awaitTag(EDITOR_IMAGES_TAG)
            onNodeWithTag(EDITOR_IMAGES_TAG).performClick()
            awaitTag(IMAGE_VIEWER_TAG)
            // The viewer's, not the badge of the images under it (G2 of 21g)
            onNode(hasText("1 / 3") and hasAnyAncestor(hasTestTag(IMAGE_VIEWER_TAG))).assertExists()
            onNodeWithTag(IMAGE_VIEWER_TAG).performKeyInput { pressKey(Key.DirectionRight) }
            awaitText("2 / 3")

            val target = File(dir, "carte.png")
            picker.save += target
            onNodeWithContentDescription("Enregistrer sous…").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { target.isFile }
            assertArrayEquals(
                data.storage.attachments.readBytes(AttachmentKind.IMAGE, SampleData.IMAGE_MAP),
                target.readBytes(),
            )
            assertEquals("carte.png", picker.asked.last().first)
            awaitText("Enregistré : carte.png")

            onNodeWithContentDescription("Supprimer").performClick()
            onNodeWithText("Supprimer l'image définitivement ?").assertExists()
            // The button of the question (the bar has only an icon)
            onNodeWithText("Supprimer").performClick()
            awaitText("2 / 2")
            onNodeWithTag(IMAGE_VIEWER_TAG).performKeyInput { pressKey(Key.Escape) }
            awaitGone(IMAGE_VIEWER_TAG)
            leave(model)
            assertEquals(
                listOf(SampleData.IMAGE_BEACH, SampleData.IMAGE_PHOTO),
                note(beach).note.images.map { it.localName },
            )
        }

    @Test
    fun filesOpenWithTheirApplicationAndAreSavedOrDeleted() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val camp = MainTestData.id("Bivouac : matériel")
            val model = open(camp)
            awaitTag(EDITOR_FILE_TAG + "materiel.txt")
            onNodeWithTag(EDITOR_FILE_TAG + "materiel.txt").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
            val (name, content) = opener.opened.single()
            assertEquals("materiel.txt", name)
            assertArrayEquals(
                data.storage.attachments.readBytes(AttachmentKind.FILE, SampleData.FILE_TEXT),
                content,
            )

            val target = File(dir, "copie.pdf")
            picker.save += target
            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performMouseInput { rightClick() }
            onNodeWithText("Enregistrer sous…").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { target.isFile }
            assertEquals("reservation.pdf", picker.asked.last().first)

            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performMouseInput { rightClick() }
            onNodeWithText("Supprimer").performClick()
            onNodeWithText("Supprimer le fichier 'reservation.pdf'?").assertExists()
            onNodeWithText("Supprimer").performClick()
            awaitGone(EDITOR_FILE_TAG + "reservation.pdf")
            leave(model)
            assertEquals(listOf("materiel.txt"), note(camp).note.files.map { it.originalName })
        }

    @Test
    fun aRecordingIsPlayedToItsEnd() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val memo = MainTestData.id("Mémo vocal")
            val devices = TestAudioDevices(speed = 2.0)
            open(memo, devices)
            onNodeWithText("Enregistrements audio").assertExists()
            // Its length, in the editor and on the pill of its card beside it
            assertEquals(2, onAllNodesWithText("0:02").fetchSemanticsNodes().size)
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO).performClick()
            awaitTag(EDITOR_PLAYER_TAG)
            // It plays at once, to its end
            awaitText("0:02 / 0:02")
            onNodeWithContentDescription("Lecture").assertExists()
            val output = devices.outputs.single()
            // 2 s of sound at the rate of the player (48 kHz)
            assertTrue("${output.totalFrames}", output.totalFrames in 90_000..100_000)
            onNodeWithContentDescription("Fermer").performClick()
            awaitGone(EDITOR_PLAYER_TAG)
        }

    /**
     * Before any click: a waveform and a play button in the box, then the click on the button
     * plays.
     */
    @Test
    fun aRecordingShowsAWaveformAndAPlayButtonBeforeItIsClicked() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val memo = MainTestData.id("Mémo vocal")
            val devices = TestAudioDevices(speed = 4.0)
            open(memo, devices)
            val row = hasAnyAncestor(hasTestTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO))
            onNode(hasTestTag(EDITOR_AUDIO_WAVEFORM_TAG) and row, useUnmergedTree = true)
                .assertIsDisplayed()
            onNode(hasTestTag(EDITOR_AUDIO_PLAY_TAG) and row, useUnmergedTree = true)
                .assertIsDisplayed()
            onNode(hasContentDescription("Lecture") and row, useUnmergedTree = true)
                .assertIsDisplayed()
            // No player yet, nothing played
            onAllNodesWithTag(EDITOR_PLAYER_TAG).assertCountEquals(0)
            assertTrue(devices.outputs.isEmpty())
            // The button plays at once, as a click on the row does
            onNode(hasTestTag(EDITOR_AUDIO_PLAY_TAG), useUnmergedTree = true).performClick()
            awaitTag(EDITOR_PLAYER_TAG)
            awaitText("0:02 / 0:02")
        }

    /**
     * The row of a recording has the focus ring of the design as the other elements: shown with the
     * keyboard, never after a click (11, rapport de revue, remark 7).
     */
    @Test
    fun theRowOfARecordingHasTheFocusRingOnlyWithTheKeyboard() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val memo = MainTestData.id("Mémo vocal")
            open(memo, TestAudioDevices(speed = 4.0))
            fun ring() =
                onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO)
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(FocusRingShownKey)
            // The keyboard is in use (Tab), then the row gets the focus: the ring
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO).performKeyInput {
                pressKey(Key.Tab)
            }
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO)
                .performSemanticsAction(SemanticsActions.RequestFocus)
            waitForIdle()
            assertEquals(true, ring())
        }

    @Test
    fun aRecordingIsDeletedFromItsPlayer() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val memo = MainTestData.id("Mémo vocal")
            val model = open(memo, TestAudioDevices(speed = 4.0))
            onNodeWithTag(EDITOR_AUDIO_TAG + SampleData.AUDIO_MEMO).performClick()
            awaitTag(EDITOR_PLAYER_TAG)
            // The menu of the player (the other one is the menu of the note)
            onAllNodesWithContentDescription("Plus d’options")[1].performClick()
            onNodeWithText("Supprimer").performClick()
            onNodeWithText("Supprimer définitivement l'enregistrement ?").assertExists()
            onNodeWithText("Supprimer").performClick()
            awaitGone(EDITOR_PLAYER_TAG)
            leave(model)
            assertEquals(emptyList<Any>(), note(memo).note.audios)
        }

    @Test
    fun aRecordingMadeJoinsTheNote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val meeting = MainTestData.id("Réunion d'équipe")
            val model = open(meeting)
            addMenu("Enregistrer un audio")
            awaitTag(RECORD_DIALOG_TAG)
            onNodeWithTag(RECORD_TIMER_TAG).assertExists()
            onNodeWithText("0:00").assertExists()
            onNodeWithText("Enregistrer").performClick()
            awaitText("Enregistrement en cours…")
            awaitText("0:01")
            onNodeWithText("Pause").performClick()
            awaitText("Reprendre")
            onNodeWithText("Arrêter").performClick()
            awaitGone(RECORD_DIALOG_TAG)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithText("Enregistrements audio").fetchSemanticsNodes().isNotEmpty()
            }
            leave(model)
            val audio = note(meeting).note.audios.single()
            assertTrue("${audio.duration}", audio.duration!! in 1_000..3_000)
            assertEquals(data.now, audio.timestamp)
            // The format of Android when ffmpeg is there
            val extension = if (Ffmpeg.find() != null) "m4a" else "wav"
            assertTrue(audio.name, audio.name.endsWith(".$extension"))
            assertNotNull(data.storage.attachments.info(AttachmentKind.AUDIO, audio.name))
        }

    @Test
    fun aRecordingLeftAsksWhetherToSaveIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val meeting = MainTestData.id("Réunion d'équipe")
            val model = open(meeting)
            addMenu("Enregistrer un audio")
            awaitTag(RECORD_DIALOG_TAG)
            onNodeWithText("Enregistrer").performClick()
            awaitText("Enregistrement en cours…")
            // Closed while recording ("Cancel" of the dialog)
            onNodeWithText("Annuler").performClick()
            awaitText("Sauvegarder l'enregistrement ?")
            // "Discard" ("Abandonner" in French)
            onNodeWithText("Abandonner").performClick()
            waitForIdle()
            leave(model)
            assertEquals(emptyList<Any>(), note(meeting).note.audios)
        }

    @Test
    fun withoutMicrophoneTheDialogSaysSo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val devices =
                object : AudioDevices by TestAudioDevices() {
                    override fun capture(): AudioCapture =
                        object : AudioCapture by SyntheticCapture() {
                            override fun open() = throw AudioUnavailableException("none")
                        }
                }
            open(MainTestData.id("Réunion d'équipe"), devices)
            addMenu("Enregistrer un audio")
            onNodeWithText("Enregistrer").performClick()
            awaitText("Aucun micro", substring = true)
        }

    @Test
    fun aNewNoteWithOnlyAnImageIsKept() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = open(null)
            picker.open += listOf(pngFile(dir, "seule.png"))
            addMenu("Ajouter des images")
            awaitTag(EDITOR_IMAGES_TAG)
            leave(model)
            val created = runBlocking {
                data.database.read { allNotes() }
            }
                .single { it.note.images.any { image -> image.originalName == "seule.png" } }
            assertEquals("", created.note.title)
        }

    @Test
    fun aFileStillExpectedSaysSoAndAnImageArrivingIsShown() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val png = pngFile(dir, "venue.png")
            val id = runBlocking {
                data.database
                    .createNote(
                        Note(
                            title = "En route",
                            images = listOf(NoteFile("arrive.png", "venue.png", "image/png")),
                            files = listOf(NoteFile("attendu.txt", "attendu.txt", "text/plain")),
                        )
                    )
                    .id
            }
            runBlocking {
                data.database.write {
                    putPendingAttachment(
                        StoredAttachment(AttachmentKind.FILE, "attendu.txt", "ab".repeat(32), 4)
                    )
                    putPendingAttachment(
                        StoredAttachment(AttachmentKind.IMAGE, "arrive.png", "cd".repeat(32), 4)
                    )
                }
            }
            open(id)
            awaitText("En attente de la synchronisation")
            onNodeWithTag(EDITOR_FILE_TAG + "attendu.txt").performClick()
            awaitText("En attente de la synchronisation")
            assertTrue(opener.opened.isEmpty())
            // The image arrives (as the synchronisation puts it)
            runBlocking {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    data.storage.attachments.add(AttachmentKind.IMAGE, "arrive.png", png)
                    data.database.writeBlocking {
                        removePendingAttachment(AttachmentKind.IMAGE, "arrive.png")
                    }
                }
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithContentDescription("venue.png").fetchSemanticsNodes().isNotEmpty()
            }
        }
}
