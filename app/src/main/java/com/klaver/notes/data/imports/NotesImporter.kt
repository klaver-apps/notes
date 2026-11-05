package com.klaver.notes.data.imports

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.imports.evernote.EvernoteImporter
import com.klaver.notes.data.imports.google.GoogleKeepImporter
import com.klaver.notes.data.imports.json.JsonImporter
import com.klaver.notes.data.imports.quillpad.QuillpadImporter
import com.klaver.notes.data.imports.txt.PlainTextImporter
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.edit.NoteModel
import com.klaver.notes.utils.MIME_TYPE_ZIP
import com.klaver.notes.utils.NoteSplitUtils
import com.klaver.notes.utils.backup.deleteUnreferencedAttachments
import com.klaver.notes.utils.backup.importAudio
import com.klaver.notes.utils.backup.importFile
import com.klaver.notes.utils.backup.importImage
import com.klaver.notes.utils.deleteRecursivelyNoFollow
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class ImportResult(val inserted: Int, val duplicates: Int, val corruptedNotes: Int)

class NotesImporter(private val app: Application, private val database: NotesDatabase) {

    suspend fun import(
        uri: Uri,
        importSource: ImportSource,
        progress: MutableStateFlow<Progress?>? = null,
    ): ImportResult {
        val tempDir = File(app.cacheDir, "${IMPORT_CACHE_FOLDER}_${UUID.randomUUID()}")
        val imported = mutableListOf<File>()
        if (!tempDir.exists()) {
            tempDir.mkdirs()
        }
        try {
            val (parsedNotes, importDataFolder) =
                try {
                    when (importSource) {
                        ImportSource.GOOGLE_KEEP -> GoogleKeepImporter()
                        ImportSource.QUILLPAD -> QuillpadImporter()
                        ImportSource.EVERNOTE -> EvernoteImporter()
                        ImportSource.PLAIN_TEXT -> PlainTextImporter()
                        ImportSource.JSON -> JsonImporter()
                    }.import(app, uri, tempDir, progress)
                } catch (e: Exception) {
                    Log.e(TAG, "import: failed", e)
                    progress?.value = ImportProgress(inProgress = false)
                    throw e
                }
            val files = parsedNotes.flatMap { it.files }.distinct()
            val images = parsedNotes.flatMap { it.images }.distinct()
            val audios = parsedNotes.flatMap { it.audios }.distinct()
            val totalFiles = files.size + images.size + audios.size
            val counter = AtomicInteger(1)
            progress?.value = ImportProgress(total = totalFiles, stage = ImportStage.IMPORT_FILES)
            val dataFolder = importDataFolder
            // Each attachment imported once, then given to every note that has it. One that can't
            // be imported (missing from the export, or outside of it) is left out of its notes.
            val importedFiles = dataFolder?.let {
                importFiles(files, it, NoteModel.FileType.ANY, progress, totalFiles, counter)
            }
            val importedImages = dataFolder?.let {
                importFiles(images, it, NoteModel.FileType.IMAGE, progress, totalFiles, counter)
            }
            val importedAudios = dataFolder?.let {
                importAudios(audios, it, progress, totalFiles, counter)
            }
            // Files written by the import: those of the notes skipped are deleted at the end
            app.getCurrentImagesDirectory()?.let { folder ->
                importedImages?.values?.filterNotNull()?.mapTo(imported) {
                    File(folder, it.localName)
                }
            }
            app.getCurrentFilesDirectory()?.let { folder ->
                importedFiles?.values?.filterNotNull()?.mapTo(imported) {
                    File(folder, it.localName)
                }
            }
            app.getCurrentAudioDirectory()?.let { folder ->
                importedAudios?.values?.filterNotNull()?.mapTo(imported) { File(folder, it.name) }
            }
            // Without a folder of data (JSON, plain text), the files of the attachments don't come
            // with the notes: their names are left out, they could name any file of the app
            // ('../../databases/NotallyDatabase'), which deleting the note would then delete.
            if (dataFolder == null && totalFiles > 0) {
                Log.w(TAG, "Not importing $totalFiles attachments: their files are not imported")
            }
            val notes = parsedNotes.map { note ->
                note.copy(
                    files = note.files.mapNotNull { file -> importedFiles?.get(file) },
                    images = note.images.mapNotNull { image -> importedImages?.get(image) },
                    audios = note.audios.mapNotNull { audio -> importedAudios?.get(audio) },
                )
            }
            // Insert notes with split handling for oversized text notes, skipping duplicates
            val dao = database.getBaseNoteDao()
            // The notes of the app before the import: never those it adds (BUG-10-02)
            val duplicateNotes = app.duplicateNotes(dao).apply { load() }
            var insertedCount = 0
            var corruptedCount = 0
            val totalCandidates = notes.size
            notes.forEach { note ->
                val dup = duplicateNotes.claim(note)
                if (dup == null) {
                    try {
                        if (note.type == Type.NOTE && note.body.length > MAX_BODY_CHAR_LENGTH) {
                            // Split into parts, preserving spans and adding navigation links
                            NoteSplitUtils.splitAndInsertForImport(note, dao)
                        } else {
                            // Regular insert; ensure id is auto-generated
                            dao.insert(note.copy(id = 0))
                        }
                        insertedCount++
                    } catch (e: Exception) {
                        Log.e(
                            "Import",
                            "Failed to import note ${note.title} (id: ${note.id}), skipping it as corrupted",
                            e,
                        )
                        corruptedCount++
                    }
                }
            }
            // After the notes: an import that fails before leaves no label without notes
            val labelDao = database.getLabelDao()
            val maxOrder = labelDao.getMaxOrder() ?: -1
            labelDao.insert(
                notes
                    .flatMap { it.labels }
                    .distinct()
                    .sorted()
                    .mapIndexed { index, value -> Label(value, maxOrder + 1 + index) }
            )
            progress?.value = ImportProgress(inProgress = false)
            return ImportResult(
                inserted = insertedCount,
                duplicates = (totalCandidates - insertedCount - corruptedCount),
                corruptedNotes = corruptedCount,
            )
        } finally {
            tempDir.deleteRecursivelyNoFollow()
            withContext(NonCancellable) {
                app.deleteUnreferencedAttachments(database.getBaseNoteDao(), imported)
            }
        }
    }

    /**
     * Imports [files] from [sourceFolder]: each one mapped to the attachment imported, or to null
     * when it can't be (missing, unreadable, or outside of [sourceFolder]).
     */
    private suspend fun importFiles(
        files: List<FileAttachment>,
        sourceFolder: File,
        fileType: NoteModel.FileType,
        progress: MutableStateFlow<Progress?>?,
        total: Int?,
        counter: AtomicInteger?,
    ): Map<FileAttachment, FileAttachment?> {
        return files.associateWith { file ->
            val source = sourceFolder.fileInside(file.localName)
            val imported =
                if (source == null) {
                    Log.e(TAG, "Not importing '${file.localName}': outside of the imported data")
                    null
                } else {
                    val uri = source.toUri()
                    val (fileAttachment, error) =
                        if (fileType == NoteModel.FileType.IMAGE) {
                            app.importImage(uri, file.mimeType)
                        } else app.importFile(uri, file.mimeType)
                    error?.let { Log.e(TAG, "Failed to import: $error") }
                    fileAttachment
                }
            progress?.value =
                ImportProgress(
                    current = counter!!.getAndIncrement(),
                    total = total!!,
                    stage = ImportStage.IMPORT_FILES,
                )
            imported
        }
    }

    /** Imports [audios] from [sourceFolder], like [importFiles]. */
    private suspend fun importAudios(
        audios: List<Audio>,
        sourceFolder: File,
        progress: MutableStateFlow<Progress?>?,
        totalFiles: Int,
        counter: AtomicInteger,
    ): Map<Audio, Audio?> {
        return audios.associateWith { originalAudio ->
            val source = sourceFolder.fileInside(originalAudio.name)
            val imported =
                when {
                    source == null -> {
                        Log.e(TAG, "Not importing '${originalAudio.name}': outside of the data")
                        null
                    }
                    !source.isFile -> {
                        // Missing: a Takeout split in several archives
                        Log.e(TAG, "Not importing '${originalAudio.name}': missing")
                        null
                    }
                    else ->
                        try {
                            val audio = app.importAudio(source, false)
                            originalAudio.copy(
                                name = audio.name,
                                duration = if (audio.duration == 0L) null else audio.duration,
                                timestamp = audio.timestamp,
                            )
                        } catch (e: IOException) {
                            Log.e(TAG, "Failed to import '${originalAudio.name}'", e)
                            null
                        } catch (e: RuntimeException) {
                            // MediaMetadataRetriever on a file that is not an audio
                            Log.e(TAG, "Failed to import '${originalAudio.name}'", e)
                            null
                        }
                }
            progress?.value =
                ImportProgress(
                    current = counter.getAndIncrement(),
                    total = totalFiles,
                    stage = ImportStage.IMPORT_FILES,
                )
            imported
        }
    }

    companion object {
        private const val TAG = "NotesImporter"
        const val IMPORT_CACHE_FOLDER = "imports"

        /**
         * The file [path] of the imported data, null if it leaves this folder ('../', absolute
         * path): an attachment path comes from the imported file, it must not reach a private file
         * of the app.
         */
        fun File.fileInside(path: String): File? {
            val file = File(this, path)
            return if (file.canonicalPath.startsWith(canonicalPath + File.separator)) file else null
        }
    }
}

enum class ImportSource(
    val displayNameResId: Int,
    val mimeType: String,
    val helpTextResId: Int,
    val iconResId: Int,
) : Display {
    GOOGLE_KEEP(
        R.string.google_keep,
        MIME_TYPE_ZIP,
        R.string.google_keep_help,
        R.drawable.icon_google_keep,
    ),
    EVERNOTE(
        R.string.evernote,
        "*/*", // 'application/enex+xml' is not recognized
        R.string.evernote_help,
        R.drawable.icon_evernote,
    ),
    QUILLPAD(
        R.string.quillpad,
        MIME_TYPE_ZIP,
        R.string.quillpad_help,
        R.drawable.icon_quillpad,
    ),
    PLAIN_TEXT(
        R.string.plain_text_files,
        FOLDER_OR_FILE_MIMETYPE,
        R.string.plain_text_files_help,
        R.drawable.text_file,
    ),
    JSON(
        R.string.json_files,
        FOLDER_OR_FILE_MIMETYPE,
        R.string.json_files_help,
        R.drawable.file_json,
    );

    override fun getTextId(): Int {
        return displayNameResId
    }

    override fun getIconId(): Int {
        return iconResId
    }
}

interface Display {
    fun getTextId(): Int

    fun getIconId(): Int
}

const val FOLDER_OR_FILE_MIMETYPE = "FOLDER_OR_FILE"
