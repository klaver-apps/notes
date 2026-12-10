package com.klaver.notes.utils.backup

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.klaver.commons.extensions.baseConfig
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.NotesDatabase.Companion.DATABASE_NAME
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.imports.ImportProgress
import com.klaver.notes.data.imports.ImportResult
import com.klaver.notes.data.imports.ImportStage
import com.klaver.notes.data.imports.duplicateNotes
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ConverterErrorReporter
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.parseToColorString
import com.klaver.notes.data.sync.isSyncId
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.edit.NoteModel.FileType
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.StoredType
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.withFilesRenamed
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.utils.FileError
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.TemporaryFiles
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.clearDirectory
import com.klaver.notes.utils.copyToFile
import com.klaver.notes.utils.determineMimeTypeAndExtension
import com.klaver.notes.utils.extractEntryNoLinks
import com.klaver.notes.utils.getAllPageFileNames
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getFileName
import com.klaver.notes.utils.isAttachmentFileName
import com.klaver.notes.utils.log
import com.klaver.notes.utils.mimeTypeToFileExtension
import com.klaver.notes.utils.pinAndScheduleReminders
import com.klaver.notes.utils.rename
import com.klaver.notes.utils.resolveAttachmentFile
import com.klaver.notes.utils.security.SQLCipherUtils
import com.klaver.notes.utils.security.decryptDatabase
import com.klaver.notes.utils.toMessage
import com.klaver.notes.utils.toNotesReminder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ImportExtensions"

/** The size of the body in bytes, read with the notes: see [getOptionalColumns]. */
private const val BODY_BYTE_LENGTH = "bodyByteLength"

/**
 * The bodies up to this size in bytes are read with their note. A larger one is read by parts
 * ([readBodyByParts]): a row must fit in the CursorWindow (2 MiB).
 */
private const val MAX_INLINE_BODY_BYTES = 1024 * 1024

fun getOptionalColumns(db: SQLiteDatabase, tableName: String): Array<String> {
    val existingColumns = mutableSetOf<String>()

    // 1. Get the actual columns currently in the DB
    db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        while (cursor.moveToNext()) {
            existingColumns.add(cursor.getString(nameIndex))
        }
    }

    // 2. Map your targets to either the real column or a default value
    return existingColumns
        .flatMap { colName ->
            when (colName) {
                // The body is read as bytes, decoded in Kotlin: SQLite stops a text at its first
                // NUL character (SUBSTR(), and the reading of the text). A body too big for the
                // CursorWindow is left out (NULL), and read by parts with its size.
                "body" ->
                    listOf(
                        "CASE WHEN length(CAST(body AS BLOB)) <= $MAX_INLINE_BODY_BYTES" +
                            " THEN CAST(body AS BLOB) END AS body",
                        "length(CAST(body AS BLOB)) AS $BODY_BYTE_LENGTH",
                    )
                else -> listOf(colName)
            }
        }
        .toTypedArray()
}

/** The charset of the texts of [db], as SQLite gives them as bytes (`CAST(text AS BLOB)`). */
private fun databaseCharset(db: SQLiteDatabase): Charset =
    db.rawQuery("PRAGMA encoding", null).use { cursor ->
        when (if (cursor.moveToFirst()) cursor.getString(0) else null) {
            "UTF-16le" -> Charsets.UTF_16LE
            "UTF-16be" -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
    }

/**
 * The body of the note of the row, whole (NUL characters included), cut to the limit of the app
 * ([MAX_BODY_CHAR_LENGTH]) as before.
 */
private fun Cursor.readBody(sourceDb: SQLiteDatabase, id: Long, charset: Charset): String {
    val index = getColumnIndexOrThrow("body")
    val text =
        when (getType(index)) {
            Cursor.FIELD_TYPE_BLOB -> String(getBlob(index), charset)
            Cursor.FIELD_TYPE_NULL -> {
                val byteLengthIndex = getColumnIndex(BODY_BYTE_LENGTH)
                if (byteLengthIndex == -1 || isNull(byteLengthIndex)) {
                    getString(index)
                } else {
                    readBodyByParts(sourceDb, id, getLong(byteLengthIndex), charset)
                }
            }
            else -> getString(index)
        }
    return text.takeWithinLimit()
}

/**
 * Reads a body too big for the CursorWindow by parts of bytes (`substr()` of a BLOB counts bytes
 * and does not stop at a NUL character), up to the size that can hold [MAX_BODY_CHAR_LENGTH]
 * characters.
 */
private fun readBodyByParts(
    sourceDb: SQLiteDatabase,
    id: Long,
    byteLength: Long,
    charset: Charset,
): String {
    // At most 4 bytes for a character
    val toRead = minOf(byteLength, 4L * MAX_BODY_CHAR_LENGTH).toInt()
    val bytes = ByteArrayOutputStream(toRead)
    while (bytes.size() < toRead) {
        val part =
            sourceDb
                .rawQuery(
                    "SELECT substr(CAST(body AS BLOB), ?, ?) FROM BaseNote WHERE id = ?",
                    arrayOf(
                        (bytes.size() + 1).toString(),
                        minOf(MAX_INLINE_BODY_BYTES, toRead - bytes.size()).toString(),
                        id.toString(),
                    ),
                )
                .use { cursor -> if (cursor.moveToFirst()) cursor.getBlob(0) else null }
        if (part == null || part.isEmpty()) break
        bytes.write(part)
    }
    return String(bytes.toByteArray(), charset)
}

/** At most [MAX_BODY_CHAR_LENGTH] characters, without cutting a surrogate pair in two. */
private fun String?.takeWithinLimit(): String {
    if (this == null) return ""
    if (length <= MAX_BODY_CHAR_LENGTH) return this
    val end =
        if (Character.isHighSurrogate(this[MAX_BODY_CHAR_LENGTH - 1])) MAX_BODY_CHAR_LENGTH - 1
        else MAX_BODY_CHAR_LENGTH
    return substring(0, end)
}

suspend fun ContextWrapper.importRawDatabase(
    dbFileUri: Uri,
    checkDuplicates: Boolean,
    importProgress: MutableStateFlow<Progress?>? = null,
): ImportResult {
    val tempDbFile = File(cacheDir, DATABASE_NAME + "_IMPORT")
    try {
        requireNotNull(
                contentResolver.openInputStream(dbFileUri),
                { "InputStream for dbFileUri '$dbFileUri' is null" },
            )
            .use { inputStream ->
                inputStream.copyToFile(tempDbFile)
                val read = readBaseNotes(tempDbFile, importProgress)
                val import = import(read, checkDuplicates)
                importProgress?.value = ImportProgress(inProgress = false)
                return import
            }
    } finally {
        tempDbFile.delete()
    }
}

/**
 * The notes and the labels read from the database of a backup.
 *
 * @property syncIds the identity of each note for the synchronisation between devices, in the order
 *   of [baseNotes]: `null` for a note without one (a backup made before they existed)
 * @property labelSyncIds the identity of the labels that have one, by label
 */
data class BaseNotesImport(
    val baseNotes: List<BaseNote>,
    val originalIds: List<Long>,
    val labels: List<Label>,
    val corruptedNotes: Int,
    val syncIds: List<String?> = emptyList(),
    val labelSyncIds: Map<String, String> = emptyMap(),
)

fun ContextWrapper.readBaseNotes(
    dbFile: File,
    progress: MutableStateFlow<Progress?>? = null,
): BaseNotesImport {
    val database = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
    try {
        val labelCursor = database.query("Label", null, null, null, null, null, null)

        val safeColumns = getOptionalColumns(database, "BaseNote")

        val baseNoteCursor = database.query("BaseNote", safeColumns, null, null, null, null, null)
        // The lowest order first: numbered again in this order by the restore, they keep the order
        // the lists show (the highest first, then by text). Read in the order of their rows, a
        // phone given its own backup back showed its labels in another order (22b, L4)
        val labels =
            labelCursor
                .toList { cursor -> cursor.toLabel() }
                .first
                .sortedWith(compareBy<Label> { it.order }.thenByDescending { it.value })
        val charset = databaseCharset(database)

        val total = baseNoteCursor.count
        var counter = 1
        progress?.value = ImportProgress(0, total)
        val originalIds = ArrayList<Long>(baseNoteCursor.count)
        val (baseNotes, corrupted) =
            baseNoteCursor.toList { cursor ->
                val baseNote = cursor.toBaseNote(database, charset)
                val originalId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
                originalIds.add(originalId)
                progress?.value = ImportProgress(counter++, total)
                baseNote
            }
        val noteSyncIds = database.readSyncIds("NoteSync", "noteId") { it.getLong(0) }
        val labelSyncIds = database.readSyncIds("LabelSync", "value") { it.getString(0) }
        return BaseNotesImport(
            baseNotes,
            originalIds,
            labels,
            corrupted,
            syncIds = originalIds.map { noteSyncIds[it] },
            labelSyncIds = labelSyncIds,
        )
    } finally {
        database.close()
    }
}

/**
 * The identities for the synchronisation between devices kept in [table] of the database of a
 * backup, by the [key] of what they name (see [com.klaver.notes.data.sync.SyncTracking]). Empty if
 * the backup has none (made before they existed) or if they can't be read: the notes are restored
 * all the same, with new identities.
 */
private fun <K> SQLiteDatabase.readSyncIds(
    table: String,
    key: String,
    readKey: (Cursor) -> K,
): Map<K, String> =
    try {
        val hasTable =
            rawQuery(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                    arrayOf(table),
                )
                .use { it.moveToFirst() }
        if (!hasTable) emptyMap()
        else
            rawQuery("SELECT `$key`, syncId FROM `$table`", null).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        if (cursor.isNull(0) || cursor.getType(1) != Cursor.FIELD_TYPE_STRING) {
                            continue
                        }
                        val syncId = cursor.getString(1)
                        if (syncId.isSyncId()) put(readKey(cursor), syncId)
                    }
                }
            }
    } catch (e: Exception) {
        Log.e(TAG, "Could not read the identities of '$table'", e)
        emptyMap()
    }

/**
 * We only import the images/files referenced in notes. e.g If someone has added garbage to the ZIP
 * file, like a 100 MB image, ignore it.
 */
suspend fun ContextWrapper.importZip(
    zipFileUri: Uri,
    databaseFolder: File,
    zipPassword: String,
    checkDuplicates: Boolean,
    progress: MutableStateFlow<Progress?>? = null,
) {
    progress?.value = ImportProgress(indeterminate = true)
    // The files of the attachments extracted by this restore: those no note has at the end (the
    // notes skipped as duplicates, or all of them after a restore that failed) are deleted
    val extracted = Collections.synchronizedList(mutableListOf<File>())
    try {
        val result =
            withContext(Dispatchers.IO) {
                val stream =
                    requireNotNull(
                        contentResolver.openInputStream(zipFileUri),
                        { "InputStream for zipFileUri '$zipFileUri' is null" },
                    )
                val tempZipFile = File(databaseFolder, "TEMP.zip")
                stream.copyToFile(tempZipFile)
                val zipFile = ZipFile(tempZipFile)
                if (zipFile.isEncrypted) {
                    zipFile.setPassword(zipPassword.toCharArray())
                }
                // Never a symbolic link: left in the folder after a restore that failed, a link to
                // the attachments made the cleanup of the cache delete them (BUG-9-02)
                zipFile.extractEntryNoLinks(
                    NotesDatabase.DATABASE_NAME,
                    databaseFolder,
                    NotesDatabase.DATABASE_NAME,
                )
                // Applied only once the notes are restored: a restore that fails leaves the
                // appearance as it was (BUG-10-03)
                val appearance = readAppearance(zipFile)

                var dbFile = File(databaseFolder, NotesDatabase.DATABASE_NAME)
                val state = SQLCipherUtils.getDatabaseState(this@importZip, dbFile)
                if (state == SQLCipherUtils.State.ENCRYPTED) {
                    val fallbackEncryptionKey =
                        NotesPreferences.getInstance(this@importZip)
                            .fallbackDatabaseEncryptionKey
                            .value
                    if (fallbackEncryptionKey != null) {
                        val dbFileDecrypted =
                            File(databaseFolder, "${NotesDatabase.DATABASE_NAME}-decrypted")
                        decryptDatabase(
                            this@importZip,
                            fallbackEncryptionKey,
                            dbFile,
                            dbFileDecrypted,
                        )
                        dbFile = dbFileDecrypted
                    } else {
                        throw IllegalArgumentException(
                            "Backup contains encrypted database and 'fallbackDatabaseEncryptionKey' has no value!"
                        )
                    }
                }

                delay(1000)
                val read = readBaseNotes(dbFile, progress)
                val baseNotes = read.baseNotes
                val total =
                    baseNotes.fold(0) { acc, baseNote ->
                        acc +
                            baseNote.images.size +
                            baseNote.files.size +
                            baseNote.audios.size +
                            baseNote.pages.attachmentKeys().distinct().size
                    }
                progress?.value = ImportProgress(0, total, stage = ImportStage.IMPORT_FILES)

                val current = AtomicInteger(1)
                val imageRoot = getCurrentImagesDirectory()
                val fileRoot = getCurrentFilesDirectory()
                val audioRoot = getCurrentAudioDirectory()
                val keepsIdentity = keepsIdentity(read.syncIds, baseNotes.size)
                val restoredNotes = baseNotes.mapIndexed { index, baseNote ->
                    // A note that keeps its identity on every device keeps the names of its files
                    // too, as on the computer: else the other devices, which have the same note
                    // with the files under their names, end up with each file twice
                    val keepNames = keepsIdentity[index]
                    baseNote.copy(
                        images =
                            importFiles(
                                baseNote.images,
                                SUBFOLDER_IMAGES,
                                imageRoot,
                                zipFile,
                                current,
                                total,
                                progress,
                                extracted,
                                keepNames,
                            ),
                        files =
                            importFiles(
                                baseNote.files,
                                SUBFOLDER_FILES,
                                fileRoot,
                                zipFile,
                                current,
                                total,
                                progress,
                                extracted,
                                keepNames,
                            ),
                        audios =
                            baseNote.audios.mapNotNull { audio ->
                                try {
                                    restoreAttachment(SUBFOLDER_AUDIOS, audio.name, zipFile) {
                                        val name =
                                            restoredName(
                                                audio.name,
                                                audioRoot!!,
                                                keepNames,
                                            ) {
                                                "${UUID.randomUUID()}.m4a"
                                            }
                                        extracted.add(File(audioRoot, name))
                                        zipFile.extractEntryNoLinks(it, audioRoot, name)
                                        audio.copy(name = name)
                                    } ?: audio.takeIf { keptAttachment(SUBFOLDER_AUDIOS, it.name) }
                                } finally {
                                    progress?.value =
                                        ImportProgress(
                                            current.getAndIncrement(),
                                            total,
                                            stage = ImportStage.IMPORT_FILES,
                                        )
                                }
                            },
                        // The files of the pages of a document (the photo, the page made from
                        // it, the imported PDF, the file of the text read) are restored as the
                        // attachments are; a page keeps what the backup has of its files
                        pages =
                            baseNote.pages.withFilesRenamed { kind, name ->
                                val image = kind == AttachmentKind.IMAGE
                                importPageFile(
                                    name,
                                    if (image) SUBFOLDER_IMAGES else SUBFOLDER_FILES,
                                    if (image) imageRoot else fileRoot,
                                    zipFile,
                                    current,
                                    total,
                                    progress,
                                    extracted,
                                    keepNames,
                                )
                            },
                    )
                }
                val result = import(read.copy(baseNotes = restoredNotes), checkDuplicates)
                appearance?.let { applyAppearance(it) }
                result
            }
        showToast(toMessage(result))
    } catch (e: ZipException) {
        if (e.type == ZipException.Type.WRONG_PASSWORD) {
            log(TAG, throwable = e)
            showToast(R.string.wrong_password)
        } else {
            throw e
        }
    } finally {
        // Also after a restore that failed: the backup and its database, in clear even when the
        // backup has a password, are not left in the cache until the next restore (BUG-9-02)
        withContext(NonCancellable + Dispatchers.IO) {
            databaseFolder.clearDirectory()
            deleteUnreferencedAttachments(
                NotesDatabase.getDatabase(this@importZip).value?.getBaseNoteDao(),
                extracted,
            )
        }
        progress?.value = ImportProgress(inProgress = false)
    }
}

/** [value] stored with its type in the JSON. */
private fun SharedPreferences.Editor.putAsInJson(key: String, value: Any) {
    when (value) {
        is Int -> putInt(key, value)
        is Boolean -> putBoolean(key, value)
        is Double -> putFloat(key, value.toFloat())
        is Long -> putLong(key, value)
        is JSONArray -> {
            val set = (0 until value.length()).map { value.getString(it) }.toSet()
            putStringSet(key, set)
        }

        else -> putString(key, value.toString())
    }
}

private suspend fun ContextWrapper.import(
    read: BaseNotesImport,
    checkDuplicates: Boolean,
): ImportResult {
    val notesDatabase = NotesDatabase.getDatabase(this@import).value!!
    val duplicateNotes =
        if (checkDuplicates) duplicateNotes(notesDatabase.getBaseNoteDao()) else null
    val importResult =
        notesDatabase
            .getCommonDao()
            .importBackup(
                read.baseNotes,
                read.originalIds,
                read.labels,
                read.corruptedNotes,
                duplicateNotes,
                read.syncIds,
                read.labelSyncIds,
            )
    // The text of the pages of the documents restored is searched at once (the index is made
    // from the files of the texts, a backup doesn't bring it)
    if (read.baseNotes.any { it.pages.isNotEmpty() }) PageTexts.refresh(this)
    val notesToRemind = notesDatabase.getBaseNoteDao().getAllWithRemindersOrPinned()
    cancelPinAndReminders(notesToRemind)
    pinAndScheduleReminders(notesToRemind)
    return importResult
}

/**
 * The [files] of a restored note: each one extracted from [zipFile] under a new name, or kept as it
 * is if it has no entry (or can't be extracted) but its file is already on this device
 * ([keptAttachment]). The others are left out of the note: the name written in the backup could
 * name any file of the app ('../../databases/NotallyDatabase'), which deleting the note would then
 * delete.
 */
private fun ContextWrapper.importFiles(
    files: List<FileAttachment>,
    subFolder: String,
    localFolder: File?,
    zipFile: ZipFile,
    current: AtomicInteger,
    total: Int,
    importingBackup: MutableStateFlow<Progress?>?,
    extracted: MutableList<File>,
    keepNames: Boolean,
): List<FileAttachment> {
    return files.mapNotNull { file ->
        try {
            restoreAttachment(subFolder, file.localName, zipFile) { entryName ->
                val extension = file.localName.substringAfterLast(".")
                val name =
                    restoredName(file.localName, localFolder!!, keepNames) {
                        "${UUID.randomUUID()}.$extension"
                    }
                extracted.add(File(localFolder!!, name))
                zipFile.extractEntryNoLinks(entryName, localFolder, name)
                file.copy(localName = name)
            } ?: file.takeIf { keptAttachment(subFolder, it.localName) }
        } finally {
            importingBackup?.value =
                ImportProgress(current.getAndIncrement(), total, stage = ImportStage.IMPORT_FILES)
        }
    }
}

/**
 * The name on this device of the file [name] of a page of a restored document, as [importFiles]
 * gives it for an attachment: extracted from [zipFile], or kept as it is if the backup doesn't have
 * it but this device does; `null` if the page loses it.
 */
private fun ContextWrapper.importPageFile(
    name: String,
    subFolder: String,
    localFolder: File?,
    zipFile: ZipFile,
    current: AtomicInteger,
    total: Int,
    importingBackup: MutableStateFlow<Progress?>?,
    extracted: MutableList<File>,
    keepNames: Boolean,
): String? =
    try {
        restoreAttachment(subFolder, name, zipFile) { entryName ->
            val extension = name.substringAfterLast(".")
            val restored =
                restoredName(name, localFolder!!, keepNames) { "${UUID.randomUUID()}.$extension" }
            extracted.add(File(localFolder, restored))
            zipFile.extractEntryNoLinks(entryName, localFolder, restored)
            restored
        } ?: name.takeIf { keptAttachment(subFolder, it) }
    } finally {
        importingBackup?.value =
            ImportProgress(current.getAndIncrement(), total, stage = ImportStage.IMPORT_FILES)
    }

/**
 * For each of the [count] notes of a backup, whether it keeps the identity it has on the other
 * devices ([syncIds]): as `CommonDao.importBackup` decides, an identity that this device knows
 * neither as a note nor as a deleted one, and the first time the backup gives it.
 */
private suspend fun ContextWrapper.keepsIdentity(
    syncIds: List<String?>,
    count: Int,
): List<Boolean> {
    val dao = NotesDatabase.getDatabase(this).value?.getSyncDao() ?: return List(count) { false }
    val given = HashSet<String>()
    return List(count) { index ->
        val id = syncIds.getOrNull(index)
        id != null &&
            id.isSyncId() &&
            given.add(id) &&
            dao.getNoteSyncBySyncId(id) == null &&
            dao.getDeletedNote(id) == null
    }
}

/**
 * The name under which an attachment named [name] in the backup is restored in [folder]: [name]
 * itself if the note keeps it ([keepNames]) and no file of this device has it (a file is never
 * written over), else a new one.
 */
private fun restoredName(
    name: String,
    folder: File,
    keepNames: Boolean,
    newName: () -> String,
): String = if (keepNames && !File(folder, name).exists()) name else newName()

/**
 * The attachment [name] restored from its entry of [zipFile] by [extract], `null` if [name] is not
 * a plain file name, if it has no entry, or if it can't be extracted.
 */
private fun <T> ContextWrapper.restoreAttachment(
    subFolder: String,
    name: String,
    zipFile: ZipFile,
    extract: (entryName: String) -> T,
): T? {
    if (!name.isAttachmentFileName()) {
        log(TAG, "Not restoring the attachment '$name': not a file name")
        return null
    }
    val entryName = "$subFolder/$name"
    return try {
        if (zipFile.getFileHeader(entryName) != null) extract(entryName) else null
    } catch (e: Exception) {
        log(TAG, "Could not restore the attachment '$name'", throwable = e)
        null
    }
}

/**
 * Whether the attachment [name] of a restored note, missing from the backup, is kept: only if its
 * file is already on this device (a backup restored where it was made). Else the note would keep a
 * name without a file.
 */
private fun ContextWrapper.keptAttachment(subFolder: String, name: String): Boolean {
    val kept = resolveAttachmentFile(subFolder, name)?.isFile == true
    if (!kept) log(TAG, "Not restoring the attachment '$name': missing from the backup")
    return kept
}

private fun Cursor.toLabel(): Label {
    val value = this.getString(getColumnIndexOrThrow("value"))
    val orderIndex = getColumnIndex("order")
    val order = if (orderIndex != -1) getInt(orderIndex) else 0
    return Label(value, order)
}

private fun Cursor.toBaseNote(sourceDb: SQLiteDatabase, charset: Charset): BaseNote {
    val typeTmp = getString(getColumnIndexOrThrow("type"))
    val folderTmp = getString(getColumnIndexOrThrow("folder"))
    val color =
        getString(getColumnIndexOrThrow("color"))?.parseToColorString() ?: BaseNote.COLOR_DEFAULT
    val title = getString(getColumnIndexOrThrow("title"))
    val pinnedTmp = getInt(getColumnIndexOrThrow("pinned"))
    val timestamp = getLong(getColumnIndexOrThrow("timestamp"))
    val modifiedTimestampIndex = getColumnIndex("modifiedTimestamp")
    val modifiedTimestamp =
        if (
            modifiedTimestampIndex == -1 ||
                getType(modifiedTimestampIndex) != Cursor.FIELD_TYPE_INTEGER ||
                getLong(modifiedTimestampIndex) <= 0
        ) {
            // Missing, or the text 'timestamp' (read as 0) left by an older migration
            timestamp
        } else {
            getLong(modifiedTimestampIndex)
        }
    val labelsTmp = getString(getColumnIndexOrThrow("labels"))
    val id = getLong(getColumnIndexOrThrow("id"))
    val body = readBody(sourceDb, id, charset)
    val spansTmp = getString(getColumnIndexOrThrow("spans"))
    val itemsTmp = getString(getColumnIndexOrThrow("items"))

    val pinned =
        when (pinnedTmp) {
            0 -> false
            1 -> true
            else -> throw IllegalArgumentException("pinned must be 0 or 1")
        }

    val isPinnedToStatusColumn = getColumnIndex("isPinnedToStatus")
    val pinnedToStatusBar =
        if (isPinnedToStatusColumn != -1) {
            when (getInt(isPinnedToStatusColumn)) {
                0 -> false
                1 -> true
                else -> false
            }
        } else false

    val type = Type.valueOfOrDefault(typeTmp)
    val folder = Folder.valueOfOrDefault(folderTmp)

    val labels = Converters.jsonToLabels(labelsTmp)
    val spans = Converters.jsonToSpans(spansTmp).filter { it.isInsideBounds() }
    val items = Converters.jsonToItems(itemsTmp)

    val imagesIndex = getColumnIndex("images")
    val images =
        if (imagesIndex != -1) {
            Converters.jsonToFiles(getString(imagesIndex))
        } else emptyList()

    val filesIndex = getColumnIndex("files")
    val files =
        if (filesIndex != -1) {
            Converters.jsonToFiles(getString(filesIndex))
        } else emptyList()

    val audiosIndex = getColumnIndex("audios")
    val audios =
        if (audiosIndex != -1) {
            Converters.jsonToAudios(getString(audiosIndex))
        } else emptyList()

    val remindersIndex = getColumnIndex("reminders")
    val reminders =
        if (remindersIndex != -1) {
            Converters.jsonToReminders(getString(remindersIndex))
        } else {
            // Notally introduced "reminder" column
            val reminderIndex = getColumnIndex("reminder")
            if (reminderIndex != -1) {
                val reminder = getString(reminderIndex).toNotesReminder()
                reminder?.let { listOf(it) } ?: emptyList()
            } else emptyList()
        }

    val viewModeIndex = getColumnIndex("viewMode")
    val viewMode =
        if (viewModeIndex != -1) {
            NoteViewMode.valueOfOrDefault(getString(viewModeIndex))
        } else NoteViewMode.EDIT
    // A hidden note stays hidden once restored (backups made before: none)
    val hiddenIndex = getColumnIndex("hidden")
    val hidden = hiddenIndex != -1 && getInt(hiddenIndex) == 1
    // The pages of a document (backups made before the documents: none)
    val pagesIndex = getColumnIndex("pages")
    val pages =
        if (pagesIndex != -1 && getType(pagesIndex) == Cursor.FIELD_TYPE_STRING) {
            Converters.jsonToPages(getString(pagesIndex))
        } else emptyList()
    return BaseNote(
        0,
        type,
        folder,
        color,
        title,
        pinned,
        timestamp,
        modifiedTimestamp,
        labels,
        body,
        spans,
        items,
        images,
        files,
        audios,
        reminders,
        viewMode,
        pinnedToStatusBar,
        hidden,
        pages,
    )
}

private fun <T> Cursor.toList(convert: (cursor: Cursor) -> T): Pair<ArrayList<T>, Int> =
    try {
        ConverterErrorReporter.enabled.set(false)
        val list = ArrayList<T>(count)
        var corrupted = 0
        while (moveToNext()) {
            try {
                list.add(convert(this))
            } catch (e: Exception) {
                Log.e(TAG, "Error while converting DB cursor", e)
                corrupted++
            }
        }
        close()
        Pair(list, corrupted)
    } finally {
        ConverterErrorReporter.enabled.set(true)
    }

/**
 * Imports the settings of [jsonFile] to [to], except [ignore]. Each value is converted to the type
 * its setting is stored with ([storedType]): JSON doesn't keep the type of a number (a small Long
 * comes back as an Int), and a value that can't be converted (a file edited by hand, another
 * version) is left out, else the setting could no longer be read. A key that is not a setting of
 * the app keeps its type in the JSON.
 */
fun Context.importPreferences(
    jsonFile: Uri,
    to: SharedPreferences.Editor,
    ignore: Set<String>,
    storedType: (key: String) -> StoredType? = { null },
    bound: (key: String, value: Any) -> Any = { _, value -> value },
): Boolean {
    try {
        val inputStream: InputStream? = contentResolver.openInputStream(jsonFile)
        val jsonString = inputStream?.bufferedReader()?.use { it.readText() } ?: return false
        val jsonObject = JSONObject(jsonString)
        for (key in jsonObject.keys()) {
            if (key in ignore) {
                continue
            }
            val value = jsonObject.get(key)
            val type = storedType(key)
            if (type == null) {
                to.putAsInJson(key, value)
                continue
            }
            @Suppress("UNCHECKED_CAST")
            when (val converted = type.convert(value)?.let { bound(key, it) }) {
                null -> Log.w(TAG, "Not importing the setting '$key': not a $type")
                is Boolean -> to.putBoolean(key, converted)
                is Int -> to.putInt(key, converted)
                is Long -> to.putLong(key, converted)
                is Float -> to.putFloat(key, converted)
                is String -> to.putString(key, converted)
                is Set<*> -> to.putStringSet(key, converted as Set<String>)
            }
        }
        return to.commit()
    } catch (e: Exception) {
        if (this is ContextWrapper) {
            log(TAG, "Import preferences from '$jsonFile' failed", throwable = e)
        } else {
            Log.e(TAG, "Import preferences from '$jsonFile' failed", e)
        }
        return false
    }
}

suspend fun Context.importFile(
    uri: Uri,
    directory: File,
    fileType: FileType,
    errorWhileRenaming: Int = R.string.error_while_renaming_file,
    proposedMimeType: String? = null,
): Pair<FileAttachment?, FileError?> {
    return withContext(Dispatchers.IO) {
        val document =
            requireNotNull(
                DocumentFile.fromSingleUri(this@importFile, uri),
                { "importFile: could not read file from: '$uri'" },
            )
        val displayName = document.name ?: getString(R.string.unknown_name)
        // The file of this import only: imports of the same folder can run at the same time (an
        // import of notes from Settings while an image is added in an editor, an image shared to
        // Notes, two editors side by side), and a file shared by them mixed their bytes (BUG-8-01).
        // In the same folder, so that it gets its final name in one step (rename).
        var temp: File? = null
        try {
            temp = TemporaryFiles.create(directory)

            val inputStream =
                requireNotNull(
                    contentResolver.openInputStream(uri),
                    { "importFile: InputStream for '$uri' is null" },
                )
            inputStream.copyToFile(temp)

            val originalName = getFileName(uri)
            when (fileType) {
                FileType.IMAGE -> {
                    val options = BitmapFactory.Options()
                    options.inJustDecodeBounds = true
                    BitmapFactory.decodeFile(temp.path, options)
                    val mimeType = options.outMimeType ?: proposedMimeType

                    if (mimeType != null) {
                        val extension = mimeType.mimeTypeToFileExtension()
                        if (extension != null) {
                            val name = "${UUID.randomUUID()}.$extension"
                            if (temp.rename(name)) {
                                return@withContext Pair(
                                    FileAttachment(name, originalName ?: name, mimeType),
                                    null,
                                )
                            } else {
                                // I don't expect this error to ever happen but just in
                                // case
                                return@withContext Pair(
                                    null,
                                    FileError(displayName, getString(errorWhileRenaming), fileType),
                                )
                            }
                        } else
                            return@withContext Pair(
                                null,
                                FileError(
                                    displayName,
                                    getString(R.string.image_format_not_supported),
                                    fileType,
                                ),
                            )
                    } else
                        return@withContext Pair(
                            null,
                            FileError(displayName, getString(R.string.invalid_image), fileType),
                        )
                }

                FileType.ANY -> {
                    val (mimeType, fileExtension) =
                        contentResolver.determineMimeTypeAndExtension(uri, proposedMimeType)
                    val name = "${UUID.randomUUID()}${fileExtension}"
                    if (temp.rename(name)) {
                        return@withContext Pair(
                            FileAttachment(name, originalName ?: name, mimeType),
                            null,
                        )
                    } else {
                        // I don't expect this error to ever happen but just in case
                        return@withContext Pair(
                            null,
                            FileError(displayName, getString(errorWhileRenaming), fileType),
                        )
                    }
                }
            }
        } catch (e: Exception) {
            if (this is ContextWrapper) {
                log(TAG, throwable = e)
            } else {
                Log.e(TAG, "Import file failed", e)
            }
            return@withContext Pair(
                null,
                FileError(displayName, getString(R.string.unknown_error), fileType),
            )
        } finally {
            // Deleted unless renamed to the attachment
            temp?.let { TemporaryFiles.release(it) }
        }
    }
}

suspend fun ContextWrapper.importFile(
    uri: Uri,
    proposedMimeType: String? = null,
): Pair<FileAttachment?, FileError?> {
    val filesRoot = getCurrentFilesDirectory()
    requireNotNull(filesRoot) { "filesRoot is null" }
    return importFile(uri, filesRoot, FileType.ANY, proposedMimeType = proposedMimeType)
}

suspend fun ContextWrapper.importImage(
    uri: Uri,
    proposedMimeType: String? = null,
): Pair<FileAttachment?, FileError?> {
    val imagesRoot = getCurrentImagesDirectory()
    requireNotNull(imagesRoot) { "imagesRoot is null" }
    return importFile(uri, imagesRoot, FileType.IMAGE, proposedMimeType = proposedMimeType)
}

/**
 * Copies the audio [original] to the audios under a new name, with its duration. If it fails,
 * nothing is left in the audios, and [original] is kept.
 *
 * @throws IOException if [original] can't be copied (missing, storage full)
 * @throws RuntimeException if it is not an audio ([MediaMetadataRetriever])
 */
suspend fun ContextWrapper.importAudio(original: File, deleteOriginalFile: Boolean): Audio {
    return withContext(Dispatchers.IO) {
        /*
        Regenerate because the directory may have been deleted between the time of activity creation
        and audio recording
        */
        val audioRoot = getCurrentAudioDirectory()
        requireNotNull(audioRoot) { "audioRoot is null" }

        /*
        If we have reached this point, an SD card (emulated or real) exists and audioRoot
        is not null. audioRoot.exists() can be false if the folder `Audio` has been deleted after
        the previous line, but audioRoot itself can't be null
        */
        val name = "${UUID.randomUUID()}.m4a"
        val final = File(audioRoot, name)
        val duration =
            try {
                FileInputStream(original).copyToFile(final)
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(final.path)
                    retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLong()
                } finally {
                    retriever.release()
                }
            } catch (e: Exception) {
                // Nothing left in the audios: no note names this file (BUG-9-04)
                final.delete()
                throw e
            }

        // Only once added: an audio that can't be added is kept where it is
        if (deleteOriginalFile) {
            original.delete()
        }
        Audio(name, duration, System.currentTimeMillis())
    }
}

/**
 * The theme and the accent saved by [exportAsZip], `null` if the backup does not contain them (or
 * they can't be read). Applied by [applyAppearance], once the notes are restored.
 */
private fun ContextWrapper.readAppearance(zipFile: ZipFile): JSONObject? {
    return try {
        val header = zipFile.getFileHeader(APPEARANCE_FILE_NAME) ?: return null
        zipFile.getInputStream(header).use { JSONObject(it.bufferedReader().readText()) }
    } catch (e: Exception) {
        log(TAG, "Reading the theme of the backup failed", throwable = e)
        null
    }
}

/** Restores the theme and the accent [json] read by [readAppearance]. */
private fun ContextWrapper.applyAppearance(json: JSONObject) {
    try {
        NotesPreferences.getInstance(this)
            .applyAppearance(
                json.optInt(NotesPreferences.THEME_MODE_KEY, baseConfig.themeMode),
                json.optInt(NotesPreferences.ACCENT_CHOICE_KEY, baseConfig.accentChoice),
            )
    } catch (e: Exception) {
        log(TAG, "Restoring the theme of the backup failed", throwable = e)
    }
}

/**
 * Deletes the files of [created], attachments just written by a restore or an import, that no note
 * has: the notes skipped (duplicates, notes that could not be added), or all of them when the
 * restore failed. Without this, they stayed in the folders of the app for ever (BUG-10-05). Only
 * files of the operation are deleted, never one a note had before; when the notes can't be read,
 * none is.
 */
suspend fun ContextWrapper.deleteUnreferencedAttachments(
    dao: BaseNoteDao?,
    created: Collection<File>,
) {
    val files = synchronized(created) { created.toList() }
    if (files.isEmpty()) return
    withContext(Dispatchers.IO) {
        try {
            if (dao == null) {
                log(TAG, "Not deleting the attachments left: the notes can't be read")
                return@withContext
            }
            val referenced = HashSet<String>()
            dao.getAllImages().forEach { json ->
                Converters.jsonToFiles(json).mapTo(referenced) { it.localName }
            }
            dao.getAllFiles().forEach { json ->
                Converters.jsonToFiles(json).mapTo(referenced) { it.localName }
            }
            dao.getAllAudios().forEach { json ->
                Converters.jsonToAudios(json).mapTo(referenced) { it.name }
            }
            referenced += dao.getAllPageFileNames()
            files
                .filter { it.name !in referenced }
                .forEach { file ->
                    if (file.exists() && !file.delete()) {
                        log(TAG, "Could not delete the attachment left '${file.name}'")
                    }
                }
        } catch (e: Exception) {
            log(TAG, "Deleting the attachments left failed", throwable = e)
        }
    }
}
