package com.klaver.notes.desktop.attachments

import androidx.compose.runtime.staticCompositionLocalOf
import com.klaver.notes.desktop.AppLog
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the user chooses files for. */
enum class PickKind {
    IMAGES,
    FILES,
    /** Images and PDFs, for a document (sous-étape 17 of `archive/document-scanning`). */
    DOCUMENTS,
}

/**
 * The file dialogs of the desktop: choose files to attach, choose where to save one. The tests have
 * their own ([LocalFilePicker]): they never open a dialog.
 */
interface FilePicker {
    /** The files chosen (none if the dialog was cancelled). */
    suspend fun openFiles(title: String, kind: PickKind): List<File>

    /** Where to save a file named [suggestedName], `null` if cancelled. */
    suspend fun saveFile(title: String, suggestedName: String): File?

    /** A folder (backups, notes exported or to import), `null` if cancelled. */
    suspend fun chooseFolder(title: String): File? = null
}

/** Opens a file with the application the desktop gives its type. */
fun interface FileOpener {
    /** Whether an application was started for [file]. */
    suspend fun open(file: File): Boolean
}

/** The file dialogs of the window; replaced in the tests. */
val LocalFilePicker = staticCompositionLocalOf<FilePicker> { SystemFilePicker() }

/** How files are opened with another application; replaced in the tests. */
val LocalFileOpener = staticCompositionLocalOf<FileOpener> { SystemFileOpener }

/**
 * The file dialogs of the desktop: the one of KDE (`kdialog`) on Plasma, of GNOME (`zenity`)
 * elsewhere, else the one of Java (Swing). Remembers the last folder.
 */
class SystemFilePicker(private val environment: Map<String, String> = System.getenv()) :
    FilePicker {
    private var lastFolder: File? = null

    private val home = File(System.getProperty("user.home"))

    private fun startFolder(kind: PickKind?): File =
        lastFolder?.takeIf { it.isDirectory }
            ?: (if (kind == PickKind.IMAGES) userFolder("PICTURES") else null)
            ?: home

    private fun userFolder(name: String): File? =
        try {
            val process = ProcessBuilder("xdg-user-dir", name).start()
            val path = process.inputStream.bufferedReader().readText().trim()
            process.waitFor(2, TimeUnit.SECONDS)
            File(path).takeIf { path.isNotEmpty() && it.isDirectory && it != home }
        } catch (_: IOException) {
            null
        }

    private fun tool(name: String): File? =
        environment["PATH"]
            ?.split(File.pathSeparatorChar)
            ?.map { File(it, name) }
            ?.firstOrNull { it.canExecute() }

    override suspend fun openFiles(title: String, kind: PickKind): List<File> =
        withContext(Dispatchers.IO) {
            val start = startFolder(kind)
            val kdialog = tool("kdialog")
            val zenity = tool("zenity")
            val files =
                when {
                    kdialog != null ->
                        run(
                            kdialog.path,
                            "--title",
                            title,
                            "--multiple",
                            "--separate-output",
                            "--getopenfilename",
                            start.path,
                            kdeFilter(kind),
                        )
                    zenity != null ->
                        run(
                            *listOfNotNull(
                                    zenity.path,
                                    "--file-selection",
                                    "--title=$title",
                                    "--multiple",
                                    "--separator=\n",
                                    "--filename=${start.path}/",
                                    gnomeFilter(kind),
                                )
                                .toTypedArray()
                        )
                    else -> withContext(Dispatchers.Main) { swingOpen(title, kind, start) }
                }
            files
                .map(::File)
                .filter { it.isFile }
                .also { chosen -> chosen.firstOrNull()?.parentFile?.let { lastFolder = it } }
        }

    override suspend fun saveFile(title: String, suggestedName: String): File? =
        withContext(Dispatchers.IO) {
            val start = File(startFolder(null), suggestedName)
            val kdialog = tool("kdialog")
            val zenity = tool("zenity")
            val chosen =
                when {
                    kdialog != null ->
                        run(kdialog.path, "--title", title, "--getsavefilename", start.path)
                    zenity != null ->
                        run(
                            zenity.path,
                            "--file-selection",
                            "--save",
                            "--confirm-overwrite",
                            "--title=$title",
                            "--filename=${start.path}",
                        )
                    else -> withContext(Dispatchers.Main) { listOfNotNull(swingSave(title, start)) }
                }
            chosen.firstOrNull()?.let(::File)?.also { lastFolder = it.parentFile }
        }

    override suspend fun chooseFolder(title: String): File? =
        withContext(Dispatchers.IO) {
            val start = startFolder(null)
            val kdialog = tool("kdialog")
            val zenity = tool("zenity")
            val chosen =
                when {
                    kdialog != null ->
                        run(kdialog.path, "--title", title, "--getexistingdirectory", start.path)
                    zenity != null ->
                        run(
                            zenity.path,
                            "--file-selection",
                            "--directory",
                            "--title=$title",
                            "--filename=${start.path}/",
                        )
                    else ->
                        withContext(Dispatchers.Main) { listOfNotNull(swingFolder(title, start)) }
                }
            chosen.firstOrNull()?.let(::File)?.takeIf { it.isDirectory }?.also { lastFolder = it }
        }

    private fun swingFolder(title: String, start: File): String? {
        val chooser = JFileChooser(start)
        chooser.dialogTitle = title
        chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile.path
        } else null
    }

    /** The lines the dialog prints (the paths chosen); none if it was cancelled. */
    private fun run(vararg command: String): List<String> =
        try {
            val process =
                ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            if (process.exitValue() == 0) output.lines().filter { it.isNotBlank() } else emptyList()
        } catch (e: IOException) {
            AppLog.warning("Dialogue de fichiers indisponible : ${e.message}")
            emptyList()
        }

    private fun swingOpen(title: String, kind: PickKind, start: File): List<String> {
        val chooser = JFileChooser(start)
        chooser.dialogTitle = title
        chooser.isMultiSelectionEnabled = true
        if (kind == PickKind.IMAGES) {
            chooser.fileFilter = FileNameExtensionFilter(title, "png", "jpg", "jpeg", "webp")
        } else if (kind == PickKind.DOCUMENTS) {
            chooser.fileFilter =
                FileNameExtensionFilter(title, "png", "jpg", "jpeg", "webp", "gif", "bmp", "pdf")
        }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFiles.map { it.path }
        } else emptyList()
    }

    private fun swingSave(title: String, start: File): String? {
        val chooser = JFileChooser(start.parentFile)
        chooser.dialogTitle = title
        chooser.selectedFile = start
        return if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile.path
        } else null
    }

    private companion object {
        const val KDE_IMAGE_FILTER = "image/png image/jpeg image/webp"
        const val KDE_DOCUMENT_FILTER =
            "image/png image/jpeg image/webp image/gif image/bmp application/pdf"
        const val GNOME_DOCUMENT_FILTER =
            "--file-filter=*.png *.jpg *.jpeg *.webp *.gif *.bmp *.pdf *.PNG *.JPG *.JPEG *.PDF"

        private fun kdeFilter(kind: PickKind): String =
            when (kind) {
                PickKind.IMAGES -> KDE_IMAGE_FILTER
                PickKind.DOCUMENTS -> KDE_DOCUMENT_FILTER
                PickKind.FILES -> ""
            }

        private fun gnomeFilter(kind: PickKind): String? =
            when (kind) {
                PickKind.IMAGES -> GNOME_IMAGE_FILTER
                PickKind.DOCUMENTS -> GNOME_DOCUMENT_FILTER
                PickKind.FILES -> null
            }

        const val GNOME_IMAGE_FILTER = "--file-filter=*.png *.jpg *.jpeg *.webp *.PNG *.JPG *.JPEG"
    }
}

/** `xdg-open` (the application the desktop gives the type of the file), else Java's. */
object SystemFileOpener : FileOpener {
    override suspend fun open(file: File): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val process =
                    ProcessBuilder("xdg-open", file.path)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                // xdg-open ends once the application is started (or not found)
                if (process.waitFor(OPEN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    process.exitValue() == 0
                } else true
            } catch (_: IOException) {
                try {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(file)
                        true
                    } else false
                } catch (e: IOException) {
                    AppLog.warning("Ouverture du fichier impossible : ${e.javaClass.simpleName}")
                    false
                }
            }
        }

    private const val OPEN_TIMEOUT_SECONDS = 20L
}
