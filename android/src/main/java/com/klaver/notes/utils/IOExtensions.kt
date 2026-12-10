package com.klaver.notes.utils

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.NotesDatabase.Companion.DATABASE_NAME
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.data.imports.NotesImporter
import com.klaver.notes.data.model.Attachment
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.progress.DeleteAttachmentProgress
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.attachmentKeys
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLConnection
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.CRC32
import kotlin.collections.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import net.lingala.zip4j.ZipFile
import org.json.JSONArray
import org.json.JSONException

private const val TAG = "IO"

const val SUBFOLDER_IMAGES = "Images"
const val SUBFOLDER_FILES = "Files"
const val SUBFOLDER_AUDIOS = "Audios"
const val SUBFOLDER_CRASHES = "Crashes"
const val SUBFOLDER_BACKUPS = "Backups"

private fun ContextWrapper.getExternalImagesDirectory() =
    getExternalMediaDirectory(SUBFOLDER_IMAGES)

private fun ContextWrapper.getExternalAudioDirectory() = getExternalMediaDirectory(SUBFOLDER_AUDIOS)

private fun ContextWrapper.getExternalFilesDirectory() = getExternalMediaDirectory(SUBFOLDER_FILES)

fun ContextWrapper.getExternalCrashesDirectory() = getExternalMediaDirectory(SUBFOLDER_CRASHES)

fun ContextWrapper.getExternalBackupsDirectory() = getExternalMediaDirectory(SUBFOLDER_BACKUPS)

// Private (internal) storage roots for attachments when biometric lock is enabled and
// dataInPublicFolder is disabled.
fun ContextWrapper.getPrivateAttachmentsRoot(): File {
    val root = File(filesDir, "attachments")
    if (!root.exists()) root.mkdir()
    return root
}

fun ContextWrapper.getPrivateImagesDirectory(): File {
    val dir = File(getPrivateAttachmentsRoot(), SUBFOLDER_IMAGES)
    if (!dir.exists()) dir.mkdir()
    return dir
}

fun ContextWrapper.getPrivateFilesDirectory(): File {
    val dir = File(getPrivateAttachmentsRoot(), SUBFOLDER_FILES)
    if (!dir.exists()) dir.mkdir()
    return dir
}

fun ContextWrapper.getPrivateAudioDirectory(): File {
    val dir = File(getPrivateAttachmentsRoot(), SUBFOLDER_AUDIOS)
    if (!dir.exists()) dir.mkdir()
    return dir
}

private fun ContextWrapper.isDataInPublicEnabled(): Boolean {
    return NotesPreferences.getInstance(this).dataInPublicFolder.value
}

fun ContextWrapper.getCurrentImagesDirectory(): File {
    return if (isDataInPublicEnabled()) getExternalImagesDirectory()
    else getPrivateImagesDirectory()
}

fun ContextWrapper.getCurrentFilesDirectory(): File {
    return if (isDataInPublicEnabled()) getExternalFilesDirectory() else getPrivateFilesDirectory()
}

fun ContextWrapper.getCurrentAudioDirectory(): File {
    return if (isDataInPublicEnabled()) getExternalAudioDirectory() else getPrivateAudioDirectory()
}

fun ContextWrapper.getCurrentMediaRoot(): File {
    return if (isDataInPublicEnabled()) getExternalMediaDirectory() else getPrivateAttachmentsRoot()
}

/**
 * The directory of the images in the storage that is not the current one: a file left there (by an
 * interrupted move between the storages) is still found. `null` when there is no public folder.
 */
fun ContextWrapper.getAlternateImagesDirectory(): File? {
    return if (isDataInPublicEnabled()) getPrivateImagesDirectory()
    else externalOrNull { getExternalImagesDirectory() }
}

fun ContextWrapper.getAlternateFilesDirectory(): File? {
    return if (isDataInPublicEnabled()) getPrivateFilesDirectory()
    else externalOrNull { getExternalFilesDirectory() }
}

fun ContextWrapper.getAlternateAudioDirectory(): File? {
    return if (isDataInPublicEnabled()) getPrivateAudioDirectory()
    else externalOrNull { getExternalAudioDirectory() }
}

private inline fun externalOrNull(directory: () -> File): File? =
    try {
        directory()
    } catch (_: IllegalArgumentException) {
        // No external media directory
        null
    }

/**
 * Whether this can name the file of an attachment: a plain file name, without any folder. The name
 * of an attachment comes from the database, where an import or a restored backup may have written
 * any path ('../../databases/x', '/data/...'): it must never reach a file outside of the folder of
 * the attachments. Pure string check, without any disk access (safe on the main thread).
 */
fun String.isAttachmentFileName(): Boolean =
    isNotEmpty() && this != "." && this != ".." && '/' !in this && '\u0000' !in this

/**
 * The file of the attachment [name] in this folder, `null` if [name] is not a plain file name
 * ([isAttachmentFileName]). Pure string check, for the views: see [attachmentFile] for any copy,
 * export or deletion.
 */
fun File.attachmentFileOrNull(name: String): File? =
    if (name.isAttachmentFileName()) File(this, name) else null

/**
 * The file of the attachment [name] in this folder, `null` if [name] is not a plain file name or if
 * its canonical path leaves this folder (through a link). Reads the disk.
 */
fun File.attachmentFile(name: String): File? {
    val file = attachmentFileOrNull(name) ?: return null
    return try {
        file.takeIf { it.canonicalFile.parentFile == canonicalFile }
    } catch (_: IOException) {
        null
    }
}

/**
 * Resolve an attachment file location by checking the current-mode directory first, then fallback.
 * `null` if [localName] can't name a file of the attachments ([attachmentFile]).
 */
fun ContextWrapper.resolveAttachmentFile(subfolder: String, localName: String): File? {
    val current =
        when (subfolder) {
            SUBFOLDER_IMAGES -> getCurrentImagesDirectory()
            SUBFOLDER_FILES -> getCurrentFilesDirectory()
            SUBFOLDER_AUDIOS -> getCurrentAudioDirectory()
            else -> null
        }
    val alt =
        when (subfolder) {
            SUBFOLDER_IMAGES -> getAlternateImagesDirectory()
            SUBFOLDER_FILES -> getAlternateFilesDirectory()
            SUBFOLDER_AUDIOS -> getAlternateAudioDirectory()
            else -> null
        }
    if (!localName.isAttachmentFileName()) {
        Log.w(TAG, "Not an attachment file name: '$localName'")
        return null
    }
    val inCurrent = current?.attachmentFile(localName)
    if (inCurrent != null && inCurrent.exists()) return inCurrent
    val inAlt = alt?.attachmentFile(localName)
    if (inAlt != null && inAlt.exists()) return inAlt
    return inCurrent ?: inAlt
}

/**
 * Move all attachment files between public and private storage to match current mode. If
 * [toPrivate] is true, move from external app media to private dirs; else the opposite.
 *
 * @return Pair of moved and failed file counts
 */
fun ContextWrapper.migrateAllAttachments(toPrivate: Boolean): Pair<Int, Int> {
    var moved = 0
    var failed = 0
    val sources = listOf(SUBFOLDER_IMAGES, SUBFOLDER_FILES, SUBFOLDER_AUDIOS)
    sources.forEach { sub ->
        val (srcRoot, dstRoot) =
            if (toPrivate) {
                val src =
                    when (sub) {
                        SUBFOLDER_IMAGES -> getExternalImagesDirectory()
                        SUBFOLDER_FILES -> getExternalFilesDirectory()
                        SUBFOLDER_AUDIOS -> getExternalAudioDirectory()
                        else -> null
                    }
                val dst =
                    when (sub) {
                        SUBFOLDER_IMAGES -> getPrivateImagesDirectory()
                        SUBFOLDER_FILES -> getPrivateFilesDirectory()
                        SUBFOLDER_AUDIOS -> getPrivateAudioDirectory()
                        else -> null
                    }
                Pair(src, dst)
            } else {
                val src =
                    when (sub) {
                        SUBFOLDER_IMAGES -> getPrivateImagesDirectory()
                        SUBFOLDER_FILES -> getPrivateFilesDirectory()
                        SUBFOLDER_AUDIOS -> getPrivateAudioDirectory()
                        else -> null
                    }
                val dst =
                    when (sub) {
                        SUBFOLDER_IMAGES -> getExternalImagesDirectory()
                        SUBFOLDER_FILES -> getExternalFilesDirectory()
                        SUBFOLDER_AUDIOS -> getExternalAudioDirectory()
                        else -> null
                    }
                Pair(src, dst)
            }
        if (srcRoot == null || dstRoot == null) return@forEach
        srcRoot.listFiles()?.forEach { file ->
            // The file of an import in progress, renamed to its attachment in this folder (found
            // there in both modes, see resolveAttachmentFile), or a file left by an import cut
            // short
            if (TemporaryFiles.isTemporary(file.name)) return@forEach
            // Never an attachment: a link restored from a backup by a version before BUG-9-07,
            // whose target (any file of the app, the database) the copy would write to the
            // public folder. Left where it is, read by nothing (see attachmentFile)
            if (file.isSymbolicLink()) {
                Log.w(TAG, "Not moving '${file.absolutePath}': a symbolic link")
                return@forEach
            }
            try {
                val target = File(dstRoot, file.name)
                file.copyTo(target, overwrite = true)
                if (file.delete()) {
                    moved++
                } else {
                    // try overwrite move on legacy devices
                    //                    if (file.renameTo(target)) moved++ else failed++
                    failed++
                }
            } catch (t: Throwable) {
                Log.e(
                    TAG,
                    "Failed to move '${file.absolutePath}' to ${if(toPrivate) "private" else "public"} folder '${dstRoot.absolutePath}'",
                    t,
                )
                failed++
            }
        }
    }
    return Pair(moved, failed)
}

fun Context.getTempAudioFile(): File {
    return File(externalCacheDir, "Temp.m4a")
}

fun Context.openExternalMediaFolder(folderFile: File) {
    if (!folderFile.exists()) {
        folderFile.mkdirs()
    }
    try {
        viewFile(getUriForFile(folderFile), "vnd.android.document/directory")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to open external media folder", e)
        showToast(com.klaver.notes.R.string.cant_open_link)
    }
}

/**
 * Copies this stream to [destination], replacing its contents, and closes both, even on failure.
 */
fun InputStream.copyToFile(destination: File) {
    use { input -> FileOutputStream(destination).use { output -> input.copyToLarge(output) } }
    Log.d(TAG, "Copied InputStream to '${destination.absolutePath}'")
}

fun File.write(bytes: ByteArray) {
    outputStream().use { outputStream -> outputStream.write(bytes) }
    Log.d(TAG, "Wrote ${bytes.size} bytes to '${this.absolutePath}'")
}

/**
 * Gives this file the name [newName] in its folder, in one step (a rename, never a copy: same
 * folder). Fails if a file [newName] already exists, which is left unchanged.
 */
fun File.rename(newName: String): Boolean {
    val source = toPath()
    Files.move(source, source.resolveSibling(newName))
    return true // If move failed, an exception would have been thrown
}

/**
 * Deletes everything this folder holds, keeping the folder: a symbolic link is deleted itself,
 * never what it names ([deleteRecursivelyNoFollow]).
 */
fun File.clearDirectory() {
    listFiles()?.forEach { file ->
        if (!file.deleteRecursivelyNoFollow()) {
            Log.w(TAG, "Deleting '${file.absolutePath}' failed")
        }
    }
}

fun File.decodeToBitmap(): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    return BitmapFactory.decodeFile(absolutePath, options)
}

fun File.isAudioFile(context: Context): Boolean {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, toUri()) // Try to set the file path
        val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
        mimeType != null && hasAudio != null ||
            duration != null // If it has audio metadata, it's a valid audio file
    } catch (e: Exception) {
        false // An exception means it’s not a valid audio file
    } finally {
        retriever.release() // Always release retriever to free resources
    }
}

fun File.toRelativePathFrom(baseFolderName: String): String {
    val parentFolderIndex = absolutePath.indexOf("/$baseFolderName/")
    if (parentFolderIndex == -1) {
        return name
    }
    val relativePath = absolutePath.substring(parentFolderIndex + baseFolderName.length + 2)
    return relativePath.trimStart(File.separatorChar)
}

fun File.recreateDir(): File {
    if (exists() || isSymbolicLink()) {
        deleteRecursivelyNoFollow()
    }
    mkdirs()
    return this
}

private const val BUFFER_SIZE = 512 * 1024

fun File.copyToLarge(
    target: File,
    overwrite: Boolean = false,
    bufferSize: Int = BUFFER_SIZE,
    deleteSourceFile: Boolean = false,
): File {
    return copyTo(target = target, overwrite = overwrite, bufferSize = bufferSize).also {
        if (deleteSourceFile) {
            try {
                if (!this.delete()) {
                    Log.w(
                        TAG,
                        "Failed to delete file: '${this.absolutePath}' after copying to '${target.absolutePath}'",
                    )
                }
            } catch (e: Exception) {
                Log.w(
                    TAG,
                    "Failed to delete file: '${this.absolutePath}' after copying to '${target.absolutePath}'",
                    e,
                )
            }
        }
    }
}

/** Writes this file to the storage device: once it returns, it survives the death of the app. */
fun File.sync() {
    FileOutputStream(this, true).use { it.fd.sync() }
}

/**
 * Renames this file to [target], replacing it in one step: at any moment [target] is the former
 * file or this one, never missing nor half written. Both must be in the same folder.
 *
 * @throws IOException if it fails: [target] is then unchanged.
 */
fun File.renameAtomicallyTo(target: File) {
    Files.move(
        toPath(),
        target.toPath(),
        StandardCopyOption.REPLACE_EXISTING,
        StandardCopyOption.ATOMIC_MOVE,
    )
}

fun File.moveAllFiles(to: File) {
    if (!exists() || !isDirectory) return

    if (!to.exists()) {
        to.mkdirs()
    }

    listFiles()?.forEach { file ->
        val targetFile = File(to, file.name)
        file.renameTo(targetFile)
    }
}

fun InputStream.copyToLarge(target: OutputStream, bufferSize: Int = BUFFER_SIZE): Long {
    return copyTo(out = target, bufferSize = bufferSize)
}

/**
 * The files the pages of documents name (the photo, the processed page, the PDF, the file of the
 * text), as attachments: what [deleteAttachments] takes. An image and a file are looked for in both
 * folders, their names are unique in both.
 */
fun List<NotePage>.asAttachments(): List<FileAttachment> =
    attachmentKeys().map { (_, name) -> FileAttachment(name, name, "") }

/** [asAttachments] for the pages of several notes as the database keeps them (JSON). */
fun List<String>.pagesAsAttachments(): List<FileAttachment> = flatMap {
    Converters.jsonToPages(it).asAttachments()
}

/**
 * The names of the files the pages of the notes of the database name ([BaseNoteDao.getAllPages]).
 */
fun BaseNoteDao.getAllPageFileNames(): Set<String> =
    getAllPages().flatMapTo(HashSet()) { json ->
        Converters.jsonToPages(json).attachmentKeys().map { it.second }
    }

fun ContextWrapper.deleteAttachments(
    notes: Collection<BaseNote>,
    progress: StateFlow<Progress?>? = null,
) {
    val attachments = ArrayList<Attachment>()
    notes.forEach { note ->
        attachments.addAll(note.images)
        attachments.addAll(note.files)
        attachments.addAll(note.audios)
        attachments.addAll(note.pages.asAttachments())
    }
    deleteAttachments(attachments, notes.map { it.id }.toLongArray(), progress)
}

/**
 * Deletes the files of [attachments], removed from their notes or whose notes are deleted forever,
 * in both storages (private and public folder).
 *
 * A file still referenced by a note of the database (in any folder, bin and archive included) is
 * kept: notes duplicated or split by older versions share the files of their attachments, and a
 * restored backup can reference the same file twice. Must be called after the notes (or the
 * attachments removed from them) are written to the database. Nothing is deleted if the database is
 * not available, as it can't tell which files are still in use.
 */
fun ContextWrapper.deleteAttachments(
    attachments: Collection<Attachment>,
    ids: LongArray? = null,
    progress: StateFlow<Progress?>? = null,
) {
    // While a backup is made, deleted once it is done ([BackupsInProgress])
    if (attachments.isNotEmpty() && !BackupsInProgress.hold(attachments)) {
        (progress as? MutableStateFlow<Progress?>)?.value =
            DeleteAttachmentProgress(0, attachments.size)
        val referenced = referencedAttachments()
        if (referenced == null) {
            log(
                TAG,
                "Database not available, the files of ${attachments.size} attachments are kept",
            )
        }
        attachments.forEachIndexed { index, attachment ->
            if (referenced != null && !referenced.contains(attachment)) {
                val (name, subfolders) =
                    when (attachment) {
                        is Audio -> attachment.name to listOf(SUBFOLDER_AUDIOS)
                        // An image can also be attached as a file: its name is unique in both
                        is FileAttachment ->
                            attachment.localName to listOf(SUBFOLDER_IMAGES, SUBFOLDER_FILES)
                    }
                subfolders
                    .flatMap { attachmentDirectories(it) }
                    // Never a file outside of the attachments ('../', link)
                    .mapNotNull { it.attachmentFile(name) }
                    .filter { it.isFile }
                    .forEach { file ->
                        if (!file.delete()) log(TAG, "Could not delete the attachment '$file'")
                    }
            }
            (progress as? MutableStateFlow<Progress?>)?.value =
                DeleteAttachmentProgress(index + 1, attachments.size)
        }
    }
    if (ids?.isNotEmpty() == true) {
        WidgetProvider.sendBroadcast(this, ids)
    }
    (progress as? MutableStateFlow<Progress?>)?.value = DeleteAttachmentProgress(inProgress = false)
}

/**
 * The backups being made, and the files of the attachments deleted meanwhile (P18 of 21c): a backup
 * copies the database, then the files its copy names. A file removed from its note in between (the
 * text of a page the OCR read again, a page removed, a note deleted forever) is still named by the
 * copy: [deleteAttachments] keeps it until no backup is being made any more, then deletes it if no
 * note names it by then. Kept in memory only: if the app stops first, the file stays (unused).
 */
object BackupsInProgress {
    private val lock = Any()
    private var running = 0
    private val held = ArrayList<Attachment>()

    internal fun begin() = synchronized(lock) { running++ }

    /** The attachments to delete now: those held, once the last backup is done. */
    internal fun end(): List<Attachment> =
        synchronized(lock) {
            running--
            if (running == 0) held.toList().also { held.clear() } else emptyList()
        }

    /** Keeps [attachments] to delete after the backups being made; false if there is none. */
    internal fun hold(attachments: Collection<Attachment>): Boolean =
        synchronized(lock) {
            if (running == 0) false
            else {
                held.addAll(attachments)
                true
            }
        }
}

/** Runs [block], a backup: the files deleted meanwhile are deleted once it is done. */
suspend fun <T> ContextWrapper.whileBackingUp(block: suspend () -> T): T {
    BackupsInProgress.begin()
    try {
        return block()
    } finally {
        val released = BackupsInProgress.end()
        if (released.isNotEmpty()) deleteAttachments(released)
    }
}

/** The directories of [subfolder] in both storages. */
private fun ContextWrapper.attachmentDirectories(subfolder: String): List<File> =
    listOfNotNull(
        File(getPrivateAttachmentsRoot(), subfolder),
        externalOrNull { File(getExternalMediaDirectory(), subfolder) },
    )

/** The attachments referenced by the notes of the database. */
private class AttachmentReferences(
    private val fileNames: Set<String>,
    private val audioNames: Set<String>,
    private val unreadableJson: List<String>,
) {
    fun contains(attachment: Attachment): Boolean {
        val name =
            when (attachment) {
                is Audio -> attachment.name
                is FileAttachment -> attachment.localName
            }
        val referenced =
            when (attachment) {
                is Audio -> name in audioNames
                is FileAttachment -> name in fileNames
            }
        // An attachment that can't be read still keeps the files it may name
        return referenced || unreadableJson.any { it.contains(name) }
    }
}

/** The attachments referenced by the notes of the database, `null` if it is not available. */
private fun ContextWrapper.referencedAttachments(): AttachmentReferences? {
    val dao = NotesDatabase.getDatabase(this).value?.getBaseNoteDao() ?: return null
    val unreadable = ArrayList<String>()
    fun <T> List<String>.readAll(read: (JSONArray) -> List<T>, name: (T) -> String) =
        flatMapTo(HashSet()) { json ->
            try {
                val array = JSONArray(json)
                val attachments = read(array)
                if (attachments.size != array.length()) unreadable.add(json)
                attachments.map(name)
            } catch (_: JSONException) {
                unreadable.add(json)
                emptyList()
            }
        }
    val fileNames =
        (dao.getAllImages() + dao.getAllFiles()).readAll(Converters::jsonToFiles) { it.localName }
    val audioNames = dao.getAllAudios().readAll(Converters::jsonToAudios) { it.name }
    // The files of the pages of the documents: named by a page, a file is never deleted. Pages
    // that can't be read still keep the files they may name
    val pages = dao.getAllPages()
    pages.forEach { json ->
        val read = Converters.jsonToPages(json)
        fileNames += read.attachmentKeys().map { it.second }
        val count =
            try {
                JSONArray(json).length()
            } catch (_: JSONException) {
                -1
            }
        if (count != read.size) unreadable.add(json)
    }
    return AttachmentReferences(fileNames, audioNames, unreadable)
}

/**
 * [note] with copies of the files of its attachments, under new names, for a duplicate of the note:
 * the duplicate and the original don't share any file, deleting one keeps the attachments of the
 * other. An attachment whose file is missing or can't be copied keeps its name.
 */
fun ContextWrapper.withCopiedAttachmentFiles(note: BaseNote): BaseNote {
    return note.copy(
        images =
            note.images.map {
                it.copy(localName = copyAttachmentFile(SUBFOLDER_IMAGES, it.localName))
            },
        files =
            note.files.map {
                it.copy(localName = copyAttachmentFile(SUBFOLDER_FILES, it.localName))
            },
        audios = note.audios.map { it.copy(name = copyAttachmentFile(SUBFOLDER_AUDIOS, it.name)) },
        pages = note.pages.map { withCopiedFiles(it) },
    )
}

/** [page] as an entry of its own (a new id), with copies of its files: see above. */
private fun ContextWrapper.withCopiedFiles(page: NotePage): NotePage {
    val before = page.fingerprint
    val originalFolder = if (page.kind == NotePageKind.PDF) SUBFOLDER_FILES else SUBFOLDER_IMAGES
    val copy =
        page.copy(
            id = newPageId(),
            original =
                page.original?.let {
                    it.copy(localName = copyAttachmentFile(originalFolder, it.localName))
                },
            processed = page.processed?.let { copyAttachmentFile(SUBFOLDER_IMAGES, it) },
        )
    val text = page.text ?: return copy
    return copy.copy(
        text =
            text.copy(
                file =
                    if (text.file.isEmpty()) "" else copyAttachmentFile(SUBFOLDER_FILES, text.file),
                // Still the text of the page: read from the copy of the same image
                source = if (text.source == before) copy.fingerprint else "",
            )
    )
}

/** A new identity for a page of a document: 128 random bits, 32 hexadecimal characters. */
fun newPageId(): String = UUID.randomUUID().toString().replace("-", "")

private fun ContextWrapper.copyAttachmentFile(subfolder: String, name: String): String {
    val source = resolveAttachmentFile(subfolder, name)
    if (source == null || !source.isFile) return name
    val extension = name.substringAfterLast('.', "")
    val newName = UUID.randomUUID().toString() + if (extension.isEmpty()) "" else ".$extension"
    val target = File(source.parentFile, newName)
    return try {
        source.copyTo(target)
        newName
    } catch (e: IOException) {
        log(TAG, "Could not copy the attachment '$source'", throwable = e)
        target.delete()
        name
    }
}

fun Context.getBackupDir() = getEmptyFolder(BACKUP_FOLDER)

/** The working folder of the restorations of backups ([getBackupDir]). */
private const val BACKUP_FOLDER = "backup"

/**
 * The folder of the PDF files being written by exports (see [TemporaryFiles]): never emptied while
 * the app runs, as several exports can write there at the same time (several notes exported at
 * once). The files left by an export cut short are deleted by [deleteOrphanTemporaryFiles].
 */
fun Context.getExportedPath(): File = File(cacheDir, EXPORTED_FOLDER).apply { mkdirs() }

private const val EXPORTED_FOLDER = "exported"

/** The working folders of the PDFs of the documents (`DocumentPdfs`). */
private const val PDF_SCRATCH_FOLDER = "pdf-scratch"

/** Name of the temporary file shared by all imports of a folder before BUG-8-01. */
private const val LEGACY_IMPORT_TEMP_FILE = "Temp"

/** Name of the temporary file shared by all exports to PDF before BUG-8-02. */
private const val LEGACY_PDF_TEMP_FILE = "temp.pdf"

/**
 * Age from which the working files of the cache left by an operation cut short are deleted: the
 * process of the crash screen can still be exporting a backup when the app starts again.
 */
private const val CACHE_LEFTOVER_AGE_MS = 24L * 60 * 60 * 1000

/**
 * Names of the working files and folders, directly in the cache, of backups, exports and imports of
 * notes: unique to each operation, and deleted when it ends, but not when the app is killed.
 */
private val CACHE_LEFTOVER_NAMES =
    listOf(
        // exportAsZip (File.createTempFile: a number between prefix and suffix)
        Regex("""export\d+tmp"""),
        // copyDocumentVerified
        Regex("""copy\d+\.zip"""),
        // autoBackupOnSave
        Regex("""auto_backup_[0-9a-f-]{36}"""),
        // NotesImporter
        Regex("""${NotesImporter.IMPORT_CACHE_FOLDER}_[0-9a-f-]{36}"""),
        // exportAsZip before BUG-8-03
        Regex("""appearance\.json"""),
    )

/**
 * Deletes the working files of backups, exports and imports of notes left in the cache, last
 * written before [olderThan] (BUG-8-04): several are plain copies of every note, even when the
 * database is encrypted (an export without password, a backup extracted, a database restored).
 */
private fun Context.deleteCacheLeftovers(olderThan: Long): Int {
    val inCache: List<File> =
        cacheDir.listFiles()?.filter { file -> CACHE_LEFTOVER_NAMES.any { it.matches(file.name) } }
            ?: emptyList()
    // Everything in the folder of the restorations: it is emptied before and after each one
    val restoring: List<File> = File(cacheDir, BACKUP_FOLDER).listFiles()?.toList() ?: emptyList()
    val leftovers = inCache + restoring
    var deleted = 0
    leftovers
        // The date of a link itself: File.lastModified gives the one of its target
        .filter { it.lastModifiedNoFollow() < olderThan }
        .forEach { file ->
            // Never what a link names: a link left there by a restore of a version before
            // BUG-9-02 to the attachments made it delete every attachment
            if (file.deleteRecursivelyNoFollow()) {
                deleted++
            } else {
                Log.w(TAG, "Deleting the working file left '${file.name}' failed")
            }
        }
    return deleted
}

/**
 * Deletes the temporary files left by imports of attachments and exports to PDF cut short (app
 * killed, device turned off): copies of the user's files, in clear even when the database is
 * encrypted. Only the files no operation of this process uses, written before it started (see
 * [TemporaryFiles.deleteOrphans]), in the folders of the images and of the files of both storages,
 * and in the folder of the exports.
 *
 * The temporary file of the imports of the versions before, "Temp", is deleted too: those versions
 * overwrote it at each import, so no attachment can be stored under this name.
 *
 * Also the working files of backups, exports and imports of notes left in the cache, once
 * [CACHE_LEFTOVER_AGE_MS] old ([deleteCacheLeftovers]).
 *
 * @return the number of files deleted
 */
fun ContextWrapper.deleteOrphanTemporaryFiles(
    startedBefore: Long = TemporaryFiles.processStartTime()
): Int {
    var deleted = 0
    (attachmentDirectories(SUBFOLDER_IMAGES) + attachmentDirectories(SUBFOLDER_FILES)).forEach {
        deleted += TemporaryFiles.deleteOrphans(it, startedBefore, setOf(LEGACY_IMPORT_TEMP_FILE))
    }
    deleted +=
        TemporaryFiles.deleteOrphans(
            File(cacheDir, EXPORTED_FOLDER),
            startedBefore,
            setOf(LEGACY_PDF_TEMP_FILE),
        )
    deleted +=
        deleteCacheLeftovers(
            minOf(startedBefore, System.currentTimeMillis() - CACHE_LEFTOVER_AGE_MS)
        )
    // The copies of documents shared or opened by an export (sous-étape 15 of
    // archive/document-scanning), and the working folders of their PDFs, left by the app stopped:
    // none of them is used by this process yet
    listOf(DocumentExports.sharedFolder(this), File(cacheDir, PDF_SCRATCH_FOLDER))
        .flatMap { it.listFiles()?.toList() ?: emptyList() }
        .filter { it.lastModifiedNoFollow() < startedBefore }
        .forEach { if (it.deleteRecursivelyNoFollow()) deleted++ }
    if (deleted > 0) {
        Log.i(TAG, "Deleted $deleted temporary files left")
    }
    return deleted
}

fun ContextWrapper.getLogsDir() =
    try {
        getExternalMediaDirectory("logs")
    } catch (_: Exception) {
        File(filesDir, "logs").also { it.mkdir() }
    }

const val APP_LOG_FILE_NAME = "notallyx-logs"

fun ContextWrapper.getLogFile(): File {
    return File(getLogsDir(), "$APP_LOG_FILE_NAME.txt")
}

fun ContextWrapper.getExternalMediaDirectory(name: String = ""): File {
    return getDirectory(
        requireNotNull(externalMediaDirs.firstOrNull()) {
            "External media directory does not exist"
        },
        name,
    )
}

fun ContextWrapper.keepOnlyNewest(parentDir: File, keepCount: Int) {
    if (!parentDir.exists() || !parentDir.isDirectory) return
    val folders = parentDir.listFiles()?.sortedByDescending { it.name } ?: return
    folders
        .drop(keepCount)
        .takeIf { it.isNotEmpty() }
        ?.let { foldersToDelete ->
            log(
                "IOExtensions",
                msg =
                    "Keeping only $keepCount latest in '${parentDir.name}', therefore deleting ${foldersToDelete.size} oldest: ${
                        foldersToDelete.joinToString("', '")
                    }",
            )
            foldersToDelete.forEach { it.deleteRecursivelyNoFollow() }
        }
}

private fun getDirectory(dir: File, name: String): File {
    val file = File(dir, name)
    if (file.exists()) {
        if (!file.isDirectory) {
            file.delete()
            file.createDirectory()
        }
    } else file.createDirectory()
    return file
}

private fun File.createDirectory() {
    try {
        Files.createDirectories(toPath())
    } catch (e: FileAlreadyExistsException) {
        if (!isDirectory)
            throw IOException(
                "Creating directory '${toPath()}' did not work because a file with that name already exists and was not properly deleted",
                e,
            )
    }
}

private fun Context.getEmptyFolder(name: String): File {
    val folder = File(cacheDir, name)
    if (folder.exists()) {
        folder.clearDirectory()
    } else folder.mkdir()
    return folder
}

fun String.mimeTypeToFileExtension(): String? {
    return when (this) {
        "image/png" -> "png"
        "image/jpeg" -> "jpg"
        "image/webp" -> "webp"
        else -> null
    }
}

fun String.getMimeType(): String? {
    return URLConnection.guessContentTypeFromName(this)
}

const val MIME_TYPE_ZIP = "application/zip"
const val MIME_TYPE_JSON = "application/json"

class ZipVerificationException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

fun ZipFile.verify(databaseFile: File) {
    if (!isValidZipFile) {
        throw ZipVerificationException("ZipFile '${file}' is not a valid ZIP!")
    }
    if (isEncrypted) {
        verifyEncryptedArchive()
    } else {
        verifyCrc(databaseFile)
    }
}

private fun ZipFile.verifyCrc(databaseFile: File) {
    val dbEntry =
        fileHeaders.find { it.fileName == DATABASE_NAME }
            ?: throw ZipVerificationException("Database file missing in ZipFile '${file}'")
    // Compare CRC
    val originalCrc = calculateCrc(File(databaseFile.path).inputStream()).value
    if (dbEntry.crc != originalCrc) {
        throw ZipVerificationException(
            "ZipFile '${file}' contains mismatched CRC for '${DATABASE_NAME}'!"
        )
    }

    for (fileHeader in fileHeaders) {
        // Directories have no CRC
        if (fileHeader.isDirectory || fileHeader == dbEntry) continue
        // Get expected CRC from ZIP metadata
        val expected = fileHeader.crc
        // Compute actual CRC
        val actual = calculateCrc(this.getInputStream(fileHeader)).value
        if (expected != actual) {
            throw ZipVerificationException(
                "ZipFile '${file}' contains mismatched CRC for '${fileHeader.fileName}'!"
            )
        }
    }
}

private fun calculateCrc(inputStream: InputStream): CRC32 =
    CRC32().apply {
        inputStream.use { input ->
            val buffer = ByteArray(1024 * 64)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                update(buffer, 0, read)
            }
        }
    }

private fun ZipFile.verifyEncryptedArchive() {
    for (fh in fileHeaders) {
        if (fh.isDirectory) continue
        try {
            getInputStream(fh).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break // fully read → MAC verified
                }
            }
        } catch (e: Exception) {
            throw ZipVerificationException(
                "ZipFile '${file}' contains corrupt encrypted files!",
                e,
            ) // wrong password or corrupted entry
        }
    }
}

fun Context.md5Hash(uri: Uri): ByteArray? {
    return contentResolver.openInputStream(uri)?.md5Hash()
}

fun File.md5Hash(): ByteArray {
    return inputStream().md5Hash()
}

fun InputStream.md5Hash(): ByteArray {
    val digest = MessageDigest.getInstance("MD5")
    use { fis ->
        val buffer = ByteArray(BUFFER_SIZE / 2)
        var bytes = fis.read(buffer)
        while (bytes != -1) {
            digest.update(buffer, 0, bytes)
            bytes = fis.read(buffer)
        }
    }
    return digest.digest()
}

/**
 * Writes [bytes] as the whole content of the document at [uri], nothing of its former content left
 * after them. Mode "w" does not truncate the file for every provider (the files of the storage of
 * the device since Android 10): a shorter text kept the end of the former one. Mode "wt" truncates
 * it; a provider that does not know "wt" gets "w", and its file is truncated after the writing when
 * it is a real file.
 */
fun ContentResolver.writeWhole(uri: Uri, bytes: ByteArray) = writeWhole(uri) { it.write(bytes) }

/**
 * Writes what [write] writes as the whole content of the document at [uri], as [writeWhole] does
 * for bytes: for a content too big to be read in memory at once (an image).
 *
 * @throws IOException if the document can't be opened or written (FileNotFoundException for a
 *   document that can't be opened)
 */
fun ContentResolver.writeWhole(uri: Uri, write: (OutputStream) -> Unit) {
    val outputStream =
        try {
            openOutputStream(uri, "wt")
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: FileNotFoundException) {
            // Some providers reject a mode they don't know so
            null
        } ?: openOutputStream(uri, "w")
    (outputStream ?: throw IOException("Failed to open output stream for URI: $uri")).use { output
        ->
        write(output)
        if (output is FileOutputStream) {
            output.flush()
            try {
                // Written from the start of the file: what is after its end is the former content
                val written = output.channel.position()
                if (output.channel.size() > written) output.channel.truncate(written)
            } catch (e: IOException) {
                // Not a file (a pipe to a provider): written as the provider does it
            }
        }
    }
}
