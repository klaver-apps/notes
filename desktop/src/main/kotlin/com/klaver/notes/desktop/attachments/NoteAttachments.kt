package com.klaver.notes.desktop.attachments

import androidx.compose.runtime.staticCompositionLocalOf
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.audio.AudioCapture
import com.klaver.notes.desktop.attachments.audio.AudioDecoder
import com.klaver.notes.desktop.attachments.audio.AudioEncoder
import com.klaver.notes.desktop.attachments.audio.AudioOutput
import com.klaver.notes.desktop.attachments.audio.AudioPlayer
import com.klaver.notes.desktop.attachments.audio.AudioRecorder
import com.klaver.notes.desktop.attachments.audio.Ffmpeg
import com.klaver.notes.desktop.attachments.audio.MicrophoneCapture
import com.klaver.notes.desktop.attachments.audio.Recording
import com.klaver.notes.desktop.attachments.audio.SpeakerOutput
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * The sound devices of the recordings: the microphone and the speakers of the computer, `ffmpeg`
 * for the format of Android. The tests have their own ([LocalAudioDevices]): a made-up sound, a
 * silent output; never the microphone nor the speakers.
 */
interface AudioDevices {
    /** `ffmpeg`, `null` without it (WAV only). */
    val ffmpeg: Ffmpeg?

    fun capture(): AudioCapture

    fun output(): AudioOutput
}

/** The microphone and the speakers of the computer. */
object SystemAudioDevices : AudioDevices {
    override val ffmpeg: Ffmpeg?
        get() = Ffmpeg.system

    override fun capture(): AudioCapture = MicrophoneCapture()

    override fun output(): AudioOutput = SpeakerOutput()
}

/** The sound devices of the window; replaced in the tests. */
val LocalAudioDevices = staticCompositionLocalOf<AudioDevices> { SystemAudioDevices }

/** Where an attachment of a note stands on this computer. */
enum class AttachmentAvailability {
    /** Its file is here. */
    PRESENT,
    /** Its file is expected from another device (the synchronisation will bring it). */
    WAITING,
    /** Its file is not here, and none is expected. */
    MISSING,
}

/**
 * What the editor does with the files of the attachments of its note ([AttachmentStore], encrypted
 * on the disk): add files of the computer, save one elsewhere, open one with another application,
 * record and play. The files in clear (a recording, a file opened elsewhere) live in [temp] only.
 *
 * The functions that read or write files are `suspend`: they run off the thread of the interface.
 */
class NoteAttachments(
    val store: AttachmentStore,
    private val database: NotesDatabase,
    val temp: PrivateTemp,
) {
    private val importer = AttachmentImporter(store)

    /** Adds [files] as images (see [AttachmentImporter.addImages]). */
    suspend fun addImages(files: List<File>, onProgress: (Int) -> Unit = {}): ImportResult =
        withContext(Dispatchers.IO) { importer.addImages(files, onProgress) }

    suspend fun addFiles(files: List<File>, onProgress: (Int) -> Unit = {}): ImportResult =
        withContext(Dispatchers.IO) { importer.addFiles(files, onProgress) }

    /** Adds files dropped on a note: images as images, the rest as files. */
    suspend fun addDropped(
        files: List<File>,
        onProgress: (Int) -> Unit = {},
    ): Pair<ImportResult, ImportResult> =
        withContext(Dispatchers.IO) { importer.addDropped(files, onProgress) }

    /**
     * Writes the attachment [name] in clear to [target] ("Save as…").
     *
     * @throws IOException if it can't be read or written
     */
    suspend fun export(kind: AttachmentKind, name: String, target: File) =
        withContext(Dispatchers.IO) { store.export(kind, name, target) }

    /**
     * Opens [file] with the application the desktop gives its type: a copy in clear, under its
     * original name, in [temp] (deleted when the app stops). Whether an application was started.
     */
    suspend fun open(file: NoteFile, opener: FileOpener): Boolean {
        val copy =
            try {
                withContext(Dispatchers.IO) {
                    val folder = temp.newDirectory()
                    val copy = File(folder, safeFileName(file.originalName, file.localName))
                    store.export(AttachmentKind.FILE, file.localName, copy)
                    copy
                }
            } catch (e: IOException) {
                AppLog.warning("Fichier joint illisible : ${e.javaClass.simpleName}")
                return false
            }
        return opener.open(copy)
    }

    /** The bytes of the image [name] (a thumbnail is made of them). */
    suspend fun readImage(name: String): ByteArray =
        withContext(Dispatchers.IO) { store.readBytes(AttachmentKind.IMAGE, name) }

    /** Whether the file of each attachment is here, again after each change of the attachments. */
    fun observeAvailability(): Flow<Map<Pair<AttachmentKind, String>, AttachmentAvailability>> =
        database.observe {
            val pending = pendingAttachments().map { it.kind to it.name }.toSet()
            val present = attachments().map { it.kind to it.name }.toSet()
            buildMap {
                pending.forEach { put(it, AttachmentAvailability.WAITING) }
                present.forEach { put(it, AttachmentAvailability.PRESENT) }
            }
        }

    // --- Recordings ---

    /** A recorder of [devices], into a file of [temp]: the format of Android with `ffmpeg`. */
    fun newRecorder(devices: AudioDevices): AudioRecorder =
        AudioRecorder(
            devices.capture(),
            AudioEncoder.preferred(devices.ffmpeg) { extension -> temp.newFile(".$extension") },
        )

    /**
     * Keeps [recording] as an attachment (encrypted) and returns the recording of the note, made at
     * [timestamp]; the file in clear is deleted.
     */
    suspend fun addRecording(recording: Recording, timestamp: Long): NoteAudio =
        withContext(Dispatchers.IO) {
            try {
                val name = AttachmentStore.newAttachmentName(recording.extension)
                store.add(AttachmentKind.AUDIO, name, recording.file)
                NoteAudio(name, recording.durationMillis, timestamp)
            } finally {
                recording.file.delete()
            }
        }

    /**
     * A player of [audio] on [devices]: its file in clear in [temp], deleted when the player is
     * closed ([PlayerHandle.close]).
     *
     * @throws IOException if its file is not here or can't be read
     */
    suspend fun player(audio: NoteAudio, devices: AudioDevices): PlayerHandle =
        withContext(Dispatchers.IO) {
            val extension = audio.name.substringAfterLast('.', "").take(MAX_EXTENSION)
            val file = temp.newFile(if (extension.isEmpty()) "" else ".$extension")
            try {
                store.export(AttachmentKind.AUDIO, audio.name, file)
            } catch (e: IOException) {
                file.delete()
                throw e
            }
            val ffmpeg = devices.ffmpeg
            PlayerHandle(
                AudioPlayer(file, audio.duration, devices.output()) { source, start ->
                    AudioDecoder.open(source, start, ffmpeg)
                },
                file,
            )
        }

    /** A player and its file in clear, deleted with it. */
    class PlayerHandle(val player: AudioPlayer, private val file: File) : AutoCloseable {
        override fun close() {
            try {
                player.close()
            } finally {
                file.delete()
            }
        }
    }

    companion object {
        private const val MAX_EXTENSION = 16
        private const val MAX_NAME_CHARS = 120

        /**
         * A name for the copy in clear of a file: its original name without what could lead out of
         * the folder, else [fallback].
         */
        fun safeFileName(original: String, fallback: String): String {
            val clean =
                original
                    .replace('/', '_')
                    .replace('\\', '_')
                    .filter { it.code >= CONTROL_CHARACTERS }
                    .trim()
                    .take(MAX_NAME_CHARS)
            return if (clean.isEmpty() || clean == "." || clean == "..") fallback else clean
        }

        private const val CONTROL_CHARACTERS = 0x20
    }
}
