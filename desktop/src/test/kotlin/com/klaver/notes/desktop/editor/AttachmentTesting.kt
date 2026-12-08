package com.klaver.notes.desktop.editor

import com.klaver.notes.desktop.attachments.AudioDevices
import com.klaver.notes.desktop.attachments.FileOpener
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.attachments.audio.AudioCapture
import com.klaver.notes.desktop.attachments.audio.AudioOutput
import com.klaver.notes.desktop.attachments.audio.Ffmpeg
import com.klaver.notes.desktop.attachments.audio.SilentOutput
import com.klaver.notes.desktop.attachments.audio.SyntheticCapture
import com.klaver.notes.desktop.data.NotesStorage
import java.io.File

/**
 * The file dialogs of a test: the files [open] gives the next time (and where [save] saves), never
 * a dialog on the desktop.
 */
internal class FakeFilePicker : FilePicker {
    /** What the next "open" dialogs give, one list per dialog. */
    val open = ArrayDeque<List<File>>()

    /** What the next "save" dialogs give. */
    val save = ArrayDeque<File?>()

    val asked = mutableListOf<Pair<String, PickKind?>>()

    override suspend fun openFiles(title: String, kind: PickKind): List<File> {
        asked += title to kind
        return open.removeFirstOrNull().orEmpty()
    }

    override suspend fun saveFile(title: String, suggestedName: String): File? {
        asked += suggestedName to null
        return save.removeFirstOrNull()
    }

    /** What the next "folder" dialogs give. */
    val folders = ArrayDeque<File?>()

    override suspend fun chooseFolder(title: String): File? {
        asked += title to null
        return folders.removeFirstOrNull()
    }
}

/**
 * Opens nothing on the desktop: keeps the name and the content of each file asked to be opened (no
 * content for a folder).
 */
internal class FakeFileOpener(private val opens: Boolean = true) : FileOpener {
    val opened = mutableListOf<Pair<String, ByteArray>>()

    override suspend fun open(file: File): Boolean {
        opened += file.name to (if (file.isDirectory) ByteArray(0) else file.readBytes())
        return opens
    }
}

/**
 * Sound devices of a test: a made-up tone in place of the microphone, a silent output in place of
 * the speakers; `ffmpeg` of the computer if it is there ([ffmpeg]).
 */
internal class TestAudioDevices(
    override val ffmpeg: Ffmpeg? = Ffmpeg.find(),
    private val realTime: Boolean = true,
    private val speed: Double = 1.0,
) : AudioDevices {
    val outputs = mutableListOf<SilentOutput>()

    override fun capture(): AudioCapture = SyntheticCapture(realTime = realTime)

    override fun output(): AudioOutput = SilentOutput(speed).also { outputs += it }
}

/**
 * The attachments of [storage], their files in clear in a folder of its data folder (deleted with
 * it).
 */
internal fun testAttachments(storage: NotesStorage): NoteAttachments =
    NoteAttachments(
        storage.attachments,
        storage.database,
        PrivateTemp(File(storage.dataDir, "temp")),
    )

/** A small PNG image of [width] × [height] (a real image, read by Skia). */
internal fun pngFile(dir: File, name: String, width: Int = 64, height: Int = 48): File {
    val image =
        java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    graphics.color = java.awt.Color(0x3A7BD5)
    graphics.fillRect(0, 0, width, height)
    graphics.color = java.awt.Color(0xF4B400)
    graphics.fillOval(width / 4, height / 4, width / 2, height / 2)
    graphics.dispose()
    return File(dir, name).also { javax.imageio.ImageIO.write(image, "png", it) }
}
