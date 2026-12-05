package com.klaver.notes.desktop.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.AttachmentAvailability
import com.klaver.notes.desktop.attachments.AudioDevices
import com.klaver.notes.desktop.attachments.FileOpener
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.ImportError
import com.klaver.notes.desktop.attachments.ImportResult
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.attachments.audio.AudioRecorder
import com.klaver.notes.desktop.attachments.audio.Recording
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.Thumbnails
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Files that could not be added: the dialog of Android (`cant_add_images`, `cant_add_files`). */
data class ImportErrors(val images: Boolean, val errors: List<ImportError>)

/** An attachment to delete, once the user said yes (the questions of Android). */
sealed interface AttachmentDeletion {
    data class Image(val image: NoteFile) : AttachmentDeletion

    data class File(val file: NoteFile) : AttachmentDeletion

    data class Audio(val audio: NoteAudio) : AttachmentDeletion
}

/**
 * What the editor does with the attachments of its note (sous-étape 12), between the screen, the
 * note ([NoteEditorState]) and the files ([NoteAttachments]): add images and files (dialog, drop),
 * open, save elsewhere, delete (after a question), record, show an image in the whole window.
 *
 * Its functions are called on the thread of the interface; the files are read and written off it.
 */
@Stable
class AttachmentsController(
    private val state: NoteEditorState,
    private val attachments: NoteAttachments,
    private val scope: CoroutineScope,
    private val picker: FilePicker,
    private val opener: FileOpener,
    val devices: AudioDevices,
    private val clock: () -> Long,
    private val message: (FeedbackKind, String) -> Unit,
    /** The texts of the dialogs (titles of the file dialogs). */
    private val texts: Texts,
) {
    /** The titles of the file dialogs, in the language of the window. */
    class Texts(val addImages: String, val attachFile: String, val saveAs: String)

    /**
     * The images of the editor, bigger than those of the cards. Those of a hidden note are never
     * kept: nothing of them stays in memory but what is on screen (sous-étape 23).
     */
    val thumbnails =
        Thumbnails(
            attachments.store,
            maxWidth = Thumbnails.EDITOR_WIDTH,
            capacity = Thumbnails.EDITOR_CAPACITY,
            mayKeep = { !state.note.hidden },
        )

    /** The images shown alone in the whole window. */
    val bigImages =
        Thumbnails(
            attachments.store,
            maxWidth = Thumbnails.VIEWER_WIDTH,
            capacity = Thumbnails.VIEWER_CAPACITY,
            mayKeep = { !state.note.hidden },
        )

    /** Files being added: how many are done, of how many; `null` when none. */
    var importing: Pair<Int, Int>? by mutableStateOf(null)
        private set

    /** Files that could not be added, shown in a dialog until it is closed. */
    var importErrors: ImportErrors? by mutableStateOf(null)

    /** The attachment the question "Delete…?" is about. */
    var deletion: AttachmentDeletion? by mutableStateOf(null)

    /** The image shown in the whole window (its place among the images), `null` when none. */
    var viewedImage: Int? by mutableStateOf(null)

    /** The PDF of the note shown in the viewer of Notes (P10 of 21c), `null` when none. */
    var viewedPdf: NoteFile? by mutableStateOf(null)

    /** Where the files of the note are (the pages of a PDF shown are drawn from there). */
    internal val store
        get() = attachments.store

    /** Whether what is drawn of the files may be kept in memory: never for a hidden note. */
    internal val mayKeep: Boolean
        get() = !state.note.hidden

    /** Whether the dialog of a recording is open. */
    var recording by mutableStateOf(false)

    /** Whether files are dragged over the note. */
    var dropping by mutableStateOf(false)

    /** Whether the file of each attachment is here, or expected. */
    val availability: Flow<Map<Pair<AttachmentKind, String>, AttachmentAvailability>> =
        try {
            attachments.observeAvailability()
        } catch (_: IllegalStateException) {
            emptyFlow()
        }

    // --- Add ---

    /** "Add images": the file dialog, then the images chosen. */
    fun addImages() {
        scope.launch {
            val files = picker.openFiles(texts.addImages, PickKind.IMAGES)
            if (files.isNotEmpty()) importImages(files)
        }
    }

    /** "Attach file". */
    fun attachFiles() {
        scope.launch {
            val files = picker.openFiles(texts.attachFile, PickKind.FILES)
            if (files.isNotEmpty()) importFiles(files)
        }
    }

    suspend fun importImages(files: List<File>) {
        val result = withProgress(files.size) { attachments.addImages(files, it) }
        state.addImages(result.added)
        showErrors(images = true, result)
    }

    suspend fun importFiles(files: List<File>) {
        val result = withProgress(files.size) { attachments.addFiles(files, it) }
        state.addFiles(result.added)
        showErrors(images = false, result)
    }

    /** Files dropped on the note: images to the images, the rest to the files. */
    fun drop(files: List<File>) {
        if (files.isEmpty()) return
        scope.launch {
            val (images, others) = withProgress(files.size) { attachments.addDropped(files, it) }
            state.addImages(images.added)
            state.addFiles(others.added)
            showErrors(images = true, images)
            if (importErrors == null) showErrors(images = false, others)
        }
    }

    private suspend fun <T> withProgress(total: Int, block: suspend ((Int) -> Unit) -> T): T {
        importing = 0 to total
        try {
            return block { done -> importing = done to total }
        } finally {
            importing = null
        }
    }

    private fun showErrors(images: Boolean, result: ImportResult) {
        if (result.errors.isNotEmpty()) importErrors = ImportErrors(images, result.errors)
    }

    // --- Open, save ---

    /**
     * Opens [file] with the application of its type, as a touch on the file of Android; a PDF in
     * the viewer of Notes ([viewedPdf], P10 of 21c: the user asked for it).
     */
    fun openFile(file: NoteFile, availability: AttachmentAvailability) {
        if (!checkPresent(availability)) return
        if (file.isPdf) viewedPdf = file else openWithDefaultApp(file, availability)
    }

    /** Opens [file] with the application of its type ("Open with the default app" of a PDF). */
    fun openWithDefaultApp(file: NoteFile, availability: AttachmentAvailability) {
        if (!checkPresent(availability)) return
        scope.launch { if (!attachments.open(file, opener)) message(FeedbackKind.NO_APP_FOUND, "") }
    }

    /** "Save as…": the attachment [name] written in clear where the user chooses. */
    fun saveAs(
        kind: AttachmentKind,
        name: String,
        suggestedName: String,
        availability: AttachmentAvailability,
    ) {
        if (!checkPresent(availability)) return
        scope.launch {
            val target = picker.saveFile(texts.saveAs, suggestedName) ?: return@launch
            try {
                attachments.export(kind, name, target)
                message(FeedbackKind.FILE_SAVED, target.name)
            } catch (e: IOException) {
                AppLog.warning("Pièce jointe non enregistrée : ${e.javaClass.simpleName}")
                message(FeedbackKind.SOMETHING_WENT_WRONG, "")
            }
        }
    }

    /** Whether the file is here; else says why it can't be used. */
    fun checkPresent(availability: AttachmentAvailability): Boolean {
        when (availability) {
            AttachmentAvailability.PRESENT -> return true
            AttachmentAvailability.WAITING -> message(FeedbackKind.ATTACHMENT_WAITING, "")
            AttachmentAvailability.MISSING -> message(FeedbackKind.CANT_LOAD_FILE, "")
        }
        return false
    }

    // --- Delete ---

    /** The user said yes to [deletion]: the attachment leaves the note. */
    fun confirmDeletion() {
        when (val deletion = deletion ?: return) {
            is AttachmentDeletion.Image -> {
                val index = state.note.images.indexOf(deletion.image)
                state.removeImage(deletion.image)
                // As the viewer of Android: the next image, or closed after the last one
                viewedImage?.let { viewed ->
                    val left = state.note.images.size
                    viewedImage =
                        when {
                            left == 0 -> null
                            viewed >= left -> left - 1
                            index in 0 until viewed -> viewed - 1
                            else -> viewed
                        }
                }
            }
            is AttachmentDeletion.File -> {
                state.removeFile(deletion.file)
                if (viewedPdf == deletion.file) viewedPdf = null
            }
            is AttachmentDeletion.Audio -> state.removeAudio(deletion.audio)
        }
        this.deletion = null
    }

    // --- Recordings ---

    /**
     * "Stop": ends [recorder] off the thread of the interface (`ffmpeg` finishes the file) and adds
     * the recording to the note. Nothing recorded (stopped at once) or a file that could not be
     * made: "Something went wrong", as Android.
     */
    fun endRecording(recorder: AudioRecorder) {
        scope.launch {
            val recording =
                try {
                    withContext(Dispatchers.IO) { recorder.stop() }
                } catch (e: IOException) {
                    AppLog.warning("Enregistrement perdu : ${e.message}")
                    null
                }
            if (recording == null) {
                message(FeedbackKind.SOMETHING_WENT_WRONG, "")
                return@launch
            }
            addRecording(recording)
        }
    }

    /** A recording made joins the note. */
    suspend fun addRecording(recording: Recording) {
        try {
            state.addAudio(attachments.addRecording(recording, clock()))
        } catch (e: IOException) {
            AppLog.warning("Enregistrement non ajouté : ${e.javaClass.simpleName}")
            message(FeedbackKind.SOMETHING_WENT_WRONG, "")
        }
    }

    fun newRecorder() = attachments.newRecorder(devices)

    suspend fun player(audio: NoteAudio) = attachments.player(audio, devices)
}
