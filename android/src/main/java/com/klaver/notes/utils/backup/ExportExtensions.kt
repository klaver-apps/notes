package com.klaver.notes.utils.backup

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.print.PdfPrintListener
import android.print.printPdf
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker.Result
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.baseConfig
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.NotesDatabase.Companion.DATABASE_NAME
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.pdf.DocumentPdfs
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.toHtml
import com.klaver.notes.data.model.toJson
import com.klaver.notes.data.model.toMarkdown
import com.klaver.notes.data.model.toTxt
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.documentpdf.UnreadablePageException
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.main.fragment.settings.SettingsFragment
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.showSnackbar
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.edit.BackupFile
import com.klaver.notes.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.EMPTY_PATH
import com.klaver.notes.presentation.viewmodel.progress.BackupProgress
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.textsByPage
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.utils.MIME_TYPE_ZIP
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.TemporaryFiles
import com.klaver.notes.utils.ZipVerificationException
import com.klaver.notes.utils.copyRecursivelyNoFollow
import com.klaver.notes.utils.copyToLarge
import com.klaver.notes.utils.createChannelIfNotExists
import com.klaver.notes.utils.createFileSafe
import com.klaver.notes.utils.deleteRecursivelyNoFollow
import com.klaver.notes.utils.extractAllNoLinks
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getCurrentMediaRoot
import com.klaver.notes.utils.getDocumentFolder
import com.klaver.notes.utils.getExportedPath
import com.klaver.notes.utils.getExternalCrashesDirectory
import com.klaver.notes.utils.getLogFileUri
import com.klaver.notes.utils.isAttachmentFileName
import com.klaver.notes.utils.keepOnlyNewest
import com.klaver.notes.utils.listZipFiles
import com.klaver.notes.utils.log
import com.klaver.notes.utils.md5Hash
import com.klaver.notes.utils.resolveAttachmentFile
import com.klaver.notes.utils.security.decryptDatabase
import com.klaver.notes.utils.security.getInitializedCipherForDecryption
import com.klaver.notes.utils.verify
import com.klaver.notes.utils.whileBackingUp
import com.klaver.notes.utils.wrapWithChooser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.File.createTempFile
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.json.JSONObject

private const val TAG = "ExportExtensions"
private const val NOTIFICATION_CHANNEL_ID = "AutoBackups"
private const val NOTIFICATION_ID = 123412
private const val OUTPUT_DATA_BACKUP_URI = "backupUri"

const val AUTO_BACKUP_WORK_NAME = "com.philkes.notallyx.AutoBackupWork"
const val OUTPUT_DATA_EXCEPTION = "exception"

val FILE_TIMESTAMP_FORMAT = SimpleDateFormat("yyyy-MM-dd_HH_mm_ss_SSS", Locale.ENGLISH)
val LOG_DATE_FORMATTER = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH)

const val ON_SAVE_BACKUP_FILE = "NotallyX_AutoBackup"
const val PERIODIC_BACKUP_FILE_PREFIX = "NotallyX_Backup_"
const val ON_SAVE_BACKUP_TEMP_FILE = "${ON_SAVE_BACKUP_FILE}_tmp"
const val ON_SAVE_BACKUP_PREVIOUS_FILE = "${ON_SAVE_BACKUP_FILE}_previous"
private val ON_SAVE_BACKUP_LEFTOVER_FILES =
    listOf(ON_SAVE_BACKUP_TEMP_FILE, ON_SAVE_BACKUP_PREVIOUS_FILE)

private val periodicBackupMutex = Mutex()

/** Size of the end of central directory record of a ZIP file, without its comment. */
private const val ZIP_END_RECORD_SIZE = 22
private const val ZIP_MAX_COMMENT_SIZE = 0xFFFF
private const val ZIP_TAIL_SIZE = ZIP_END_RECORD_SIZE + ZIP_MAX_COMMENT_SIZE

/** Size of the ZIP64 end of central directory locator, just before the end record. */
private const val ZIP64_LOCATOR_SIZE = 20
private const val ZIP64_END_RECORD_MIN_SIZE = 56

/**
 * Whether the ZIP file [document] is complete: it ends with its end of central directory record,
 * written last, and this record is the one of the file (its central directory ends just before it,
 * its comment ends the file). A ZIP cut short (the app killed while writing it) doesn't, even when
 * it was cut just after an attachment that is itself a ZIP (docx, odt...) with its own end record.
 *
 * The size the provider gives is only a hint: a provider can give 0 (unknown) or an outdated size,
 * then the file is read whole. Null if it can't be read: then nothing is known.
 */
internal fun ContextWrapper.isCompleteZip(document: DocumentFile): Boolean? {
    return try {
        val length = document.length()
        val tail =
            if (length > 0) {
                contentResolver.openInputStream(document.uri)?.use { it.readTail(length) }
            } else null
        val (bytes, tailStart) =
            tail
                ?: contentResolver.openInputStream(document.uri)?.use { it.readWholeTail() }
                ?: return null
        bytes.endsWithZipEndRecord(tailStart)
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }
}

/**
 * The last bytes of a stream of [length] bytes and their position, by skipping the beginning. Null
 * when the stream is not of that length.
 */
private fun InputStream.readTail(length: Long): Pair<ByteArray, Long>? {
    val tailSize = minOf(length, ZIP_TAIL_SIZE.toLong())
    var toSkip = length - tailSize
    while (toSkip > 0) {
        val skipped = skip(toSkip)
        if (skipped <= 0) return null
        toSkip -= skipped
    }
    val tail = readNBytes(tailSize.toInt())
    if (tail.size.toLong() != tailSize || read() != -1) return null
    return tail to length - tailSize
}

/** The last bytes of the stream and their position, by reading it whole. */
private fun InputStream.readWholeTail(): Pair<ByteArray, Long> {
    val tail = ByteArray(ZIP_TAIL_SIZE)
    var filled = 0
    var total = 0L
    val chunk = ByteArray(64 * 1024)
    while (true) {
        val read = read(chunk)
        if (read < 0) break
        total += read
        if (read >= ZIP_TAIL_SIZE) {
            System.arraycopy(chunk, read - ZIP_TAIL_SIZE, tail, 0, ZIP_TAIL_SIZE)
            filled = ZIP_TAIL_SIZE
        } else {
            val kept = minOf(filled, ZIP_TAIL_SIZE - read)
            System.arraycopy(tail, filled - kept, tail, 0, kept)
            System.arraycopy(chunk, 0, tail, kept, read)
            filled = kept + read
        }
    }
    return tail.copyOf(filled) to total - filled
}

/** Whether these last bytes of a file, from the position [tailStart], end a whole ZIP file. */
private fun ByteArray.endsWithZipEndRecord(tailStart: Long): Boolean {
    for (index in size - ZIP_END_RECORD_SIZE downTo 0) {
        if (!hasSignature(index, 0x05, 0x06)) continue
        // The comment of the record ends the file
        if (index + ZIP_END_RECORD_SIZE + uint(index + 20, 2) != size.toLong()) continue
        val position = tailStart + index
        // The central directory ends just before the record
        if (uint(index + 16, 4) + uint(index + 12, 4) == position) return true
        // ZIP64: its own end record, pointed to by the locator just before, does it
        val locator = index - ZIP64_LOCATOR_SIZE
        if (locator >= 0 && hasSignature(locator, 0x06, 0x07)) {
            val endRecordPosition = uint(locator + 8, 8)
            val endRecord = endRecordPosition - tailStart
            if (
                endRecord in 0..(locator - ZIP64_END_RECORD_MIN_SIZE).toLong() &&
                    hasSignature(endRecord.toInt(), 0x06, 0x06) &&
                    uint(endRecord.toInt() + 48, 8) + uint(endRecord.toInt() + 40, 8) ==
                        endRecordPosition
            ) {
                return true
            }
        }
    }
    return false
}

/** Whether a ZIP signature `PK` [third] [fourth] starts at [index]. */
private fun ByteArray.hasSignature(index: Int, third: Int, fourth: Int) =
    this[index] == 0x50.toByte() &&
        this[index + 1] == 0x4B.toByte() &&
        this[index + 2] == third.toByte() &&
        this[index + 3] == fourth.toByte()

/** The unsigned little endian integer of [bytes] bytes at [index]. */
private fun ByteArray.uint(index: Int, bytes: Int): Long {
    var value = 0L
    for (i in bytes - 1 downTo 0) value = (value shl 8) or (this[index + i].toLong() and 0xFF)
    return value
}

/**
 * Whether [document] is empty. The size the provider gives is only a hint (0 when unknown): the
 * file is read when it says 0.
 */
private fun ContextWrapper.isEmptyDocument(document: DocumentFile): Boolean {
    if (document.length() > 0) return false
    return try {
        contentResolver.openInputStream(document.uri)?.use { it.read() == -1 } ?: false
    } catch (e: IOException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

suspend fun ContextWrapper.createBackup(): Result {
    return periodicBackupMutex.withLock {
        val app = applicationContext as Application
        val preferences = NotesPreferences.getInstance(app)
        val (_, maxBackups) = preferences.periodicBackups.value
        val path = preferences.backupsFolder.value

        if (path != EMPTY_PATH) {
            val uri = path.toUri()
            val folder =
                requireBackupFolder(
                    path,
                    "Periodic Backup failed, because auto-backup path '$path' is invalid",
                ) ?: return@withLock Result.success()
            var zipDocument: DocumentFile? = null
            try {
                val backupFilePrefix = PERIODIC_BACKUP_FILE_PREFIX
                folder.listZipFiles(backupFilePrefix).forEach {
                    if (app.isEmptyDocument(it)) {
                        log(TAG, msg = "Deleting empty backup leftover '${it.name}'")
                        it.delete()
                    }
                }
                val previousBackups = folder.listZipFiles(backupFilePrefix)
                val name =
                    "$backupFilePrefix${FILE_TIMESTAMP_FORMAT.format(System.currentTimeMillis())}"
                log(TAG, msg = "Creating '$uri/$name.zip'...")
                zipDocument = folder.createFileSafe(MIME_TYPE_ZIP, name, ".zip")
                val (exportedNotes, exportedAttachments) =
                    app.exportAsZip(zipDocument.uri, password = preferences.backupPassword.value)
                log(TAG, msg = "Exported $exportedNotes notes and $exportedAttachments attachments")

                if (exportedNotes == 0 && previousBackups.isNotEmpty()) {
                    log(
                        TAG,
                        msg =
                            "Backup contains no notes and previous backups exist, skipping backup",
                    )
                    zipDocument.delete()
                    return@withLock Result.success()
                }

                val (incompleteBackups, backupFiles) =
                    folder
                        .listZipFiles(backupFilePrefix)
                        .sortedByDescending { it.name.orEmpty() }
                        .partition { app.isCompleteZip(it) == false }
                // Cut short, the app killed while writing them: not backups, they would push out
                // valid ones from the rotation
                incompleteBackups.forEach {
                    log(TAG, msg = "Deleting incomplete backup '${it.name}'")
                    it.delete()
                }
                log(TAG, msg = "Found ${backupFiles.size} backups")
                // Never the backup just written (whatever the order of the names, even if the
                // setting is out of its bounds): it is one of the backups kept
                val olderBackups = backupFiles.filterNot {
                    it.uri == zipDocument.uri || it.name == zipDocument.name
                }
                val olderBackupsToKeep =
                    if (olderBackups.size < backupFiles.size) maxBackups - 1 else maxBackups
                val backupsToBeDeleted = olderBackups.drop(olderBackupsToKeep.coerceAtLeast(0))
                if (backupsToBeDeleted.isNotEmpty()) {
                    log(
                        TAG,
                        msg =
                            "Deleting ${backupsToBeDeleted.size} oldest backups (maxBackups: $maxBackups): ${backupsToBeDeleted.joinToString { "'${it.name.toString()}'" }}",
                    )
                }
                backupsToBeDeleted.forEach {
                    if (it.exists()) {
                        it.delete()
                    }
                }
                log(TAG, msg = "Finished backup to '${zipDocument.uri}'")
                preferences.periodicBackupLastExecution.save(Date().time)
                return@withLock Result.success(
                    Data.Builder().putString(OUTPUT_DATA_BACKUP_URI, zipDocument.uri.path!!).build()
                )
            } catch (e: Exception) {
                // Stopped while it runs (its work by WorkManager, its scope): not a failure, there
                // is nothing to notify, and the cancellation goes on
                val cancelled = e is CancellationException
                if (cancelled) log(TAG, msg = "Backup to '$path' cancelled")
                else log(TAG, msg = "Failed creating backup to '$path'", throwable = e)
                try {
                    zipDocument?.takeIf { it.exists() }?.delete()
                } catch (deleteException: Exception) {
                    log(
                        TAG,
                        msg = "Failed to delete incomplete backup '${zipDocument?.uri}'",
                        throwable = deleteException,
                    )
                }
                if (cancelled) throw e
                tryPostErrorNotification(e)
                return Result.success(
                    Data.Builder().putString(OUTPUT_DATA_EXCEPTION, e.message).build()
                )
            }
        }
        return@withLock Result.success()
    }
}

fun ContextWrapper.autoBackupOnSaveFileExists(backupPath: String): Boolean {
    val backupFolderFile = getDocumentFolder(backupPath.toUri())
    return backupFolderFile?.let {
        val autoBackupFile = it.findFile("$ON_SAVE_BACKUP_FILE.zip")
        autoBackupFile != null && autoBackupFile.exists()
    } ?: false
}

private val autoBackupOnSaveMutex = Mutex()

suspend fun ContextWrapper.autoBackupOnSave(
    backupPath: String,
    password: String,
    savedNote: BaseNote?,
    previousPassword: String = password,
) {
    return autoBackupOnSaveMutex.withLock {
        Log.d(
            TAG,
            "Starting Auto Backup${savedNote?.let { " for Note id: ${it.id} title: ${it.title}" } ?: ""}...",
        )
        val folder =
            requireBackupFolder(
                backupPath,
                "Auto backup on note save (${savedNote?.let { "id: '${savedNote.id}, title: '${savedNote.title}'" }}) failed, because auto-backup path '$backupPath' is invalid",
            ) ?: return@withLock
        val workDir = File(cacheDir, "auto_backup_${UUID.randomUUID()}")
        try {
            val previousDir = File(workDir, "previous").apply { mkdirs() }
            val newDir = File(workDir, "new").apply { mkdirs() }

            recoverInterruptedReplace(folder)
            val existingBackup =
                folder.findFile("$ON_SAVE_BACKUP_FILE.zip")?.takeIf {
                    it.exists() && it.length() > 0
                }
            val hasPrevious =
                existingBackup != null &&
                    try {
                        extractBackupWithAnyPassword(
                            existingBackup.uri,
                            previousDir,
                            listOf(previousPassword, password).distinct(),
                        )
                        true
                    } catch (e: ZipException) {
                        preserveUnreadableBackup(folder, existingBackup, e)
                        previousDir.deleteRecursivelyNoFollow()
                        previousDir.mkdirs()
                        false
                    }

            val resultZip = File(workDir, "result.zip")
            if (savedNote == null || !hasPrevious) {
                if (savedNote != null) {
                    log(TAG, msg = "Creating full backup since no readable auto backup ZIP exists")
                }
                Log.d(TAG, "Creating full auto backup")
                val (exportedNotes, _) = exportAsZip(Uri.fromFile(resultZip), password = password)
                if (hasPrevious && exportedNotes == 0) {
                    log(TAG, msg = "Database contains no notes, keeping the existing auto backup")
                    return@withLock
                }
            } else {
                Log.d(TAG, "Creating partial auto backup for Note ${savedNote.id}")
                previousDir.copyRecursivelyNoFollow(newDir)
                // The appearance of now, as a full backup holds it, not the one of the previous
                // backup (BUG-9-05). In the folder of this backup only: no file shared with
                // another one (BUG-8-03)
                File(newDir, APPEARANCE_FILE_NAME).writeBytes(appearanceJson())
                // The files deleted meanwhile are kept until the copy is done (P18 of 21c)
                whileBackingUp {
                    val (_, databaseFile) = copyDatabaseForBackup()
                    try {
                        toBackupFiles(savedNote, databaseFile, newDir).forEach { backupFile ->
                            if (backupFile.file.exists()) {
                                backupFile.file.copyToLarge(
                                    File(newDir, backupFile.targetPath),
                                    overwrite = true,
                                )
                            }
                        }
                    } finally {
                        try {
                            databaseFile.delete()
                        } catch (e: Exception) {
                            log(
                                TAG,
                                msg =
                                    "Failed to delete temp db copy file: '${databaseFile.absolutePath}'",
                                throwable = e,
                            )
                        }
                    }
                }
                zipDirectory(newDir, resultZip, password)
            }

            replaceFileSafely(
                folder,
                ON_SAVE_BACKUP_FILE,
                ON_SAVE_BACKUP_TEMP_FILE,
                ON_SAVE_BACKUP_PREVIOUS_FILE,
                resultZip,
            )
            Log.d(TAG, "Finished auto backup")
        } catch (e: Exception) {
            // Stopped while it runs (its scope cancelled): not a failure, there is nothing to
            // notify, and the cancellation goes on. The work folder is deleted below
            if (e is CancellationException) {
                log(TAG, msg = "Auto backup on note save cancelled")
                throw e
            }
            try {
                log(
                    TAG,
                    "Auto backup on note save (${savedNote?.let { "id: '${savedNote.id}, title: '${savedNote.title}'" }}) failed",
                    e,
                )
            } catch (logException: Exception) {
                tryPostErrorNotification(logException)
                return@withLock
            }
            tryPostErrorNotification(e)
        } finally {
            // Never what a link names (BUG-9-01): none is extracted, but a folder of the cache
            workDir.deleteRecursivelyNoFollow()
        }
    }
}

/** The theme and the accent of now, as a backup holds them ([APPEARANCE_FILE_NAME]). */
private fun ContextWrapper.appearanceJson(): ByteArray =
    JSONObject()
        .put(NotesPreferences.THEME_MODE_KEY, baseConfig.themeMode)
        .put(NotesPreferences.ACCENT_CHOICE_KEY, baseConfig.accentChoice)
        .toString()
        .toByteArray()

private fun isBackupPasswordSet(password: String?): Boolean =
    !password.isNullOrBlank() && password != PASSWORD_EMPTY

/**
 * The files written over the previous backup ([backupDir]) by a partial backup on save: the
 * database, the files of [note], and the file of every other attachment of the database missing
 * from the previous backup. Attachments are also added outside of the editor, without any backup: a
 * note duplicated from the list of notes, imported, or restored from a backup has its own files.
 * Each file is looked for in both storages.
 */
private fun ContextWrapper.toBackupFiles(
    note: BaseNote,
    databaseFile: File,
    backupDir: File,
): List<BackupFile> {
    fun backupFile(subfolder: String, name: String) =
        resolveAttachmentFile(subfolder, name)?.let { BackupFile("$subfolder/$name", it) }
    val ofNote =
        note.images.mapNotNull { backupFile(SUBFOLDER_IMAGES, it.localName) } +
            note.files.mapNotNull { backupFile(SUBFOLDER_FILES, it.localName) } +
            note.audios.mapNotNull { backupFile(SUBFOLDER_AUDIOS, it.name) } +
            note.pages.attachmentKeys().mapNotNull { (kind, name) ->
                backupFile(kind.backupSubfolder, name)
            }
    val missing =
        referencedAttachmentNames()
            .filter { (subfolder, name) ->
                name.isAttachmentFileName() && !File(backupDir, "$subfolder/$name").exists()
            }
            .mapNotNull { (subfolder, name) -> backupFile(subfolder, name) }
    return (ofNote + missing).distinctBy { it.targetPath } + BackupFile(DATABASE_NAME, databaseFile)
}

/** The subfolder and name of the file of every attachment of the database. */
private fun ContextWrapper.referencedAttachmentNames(): List<Pair<String, String>> {
    val dao = NotesDatabase.getDatabase(this).value?.getBaseNoteDao() ?: return listOf()
    return dao.getAllImages().flatMap { json ->
        Converters.jsonToFiles(json).map { SUBFOLDER_IMAGES to it.localName }
    } +
        dao.getAllFiles().flatMap { json ->
            Converters.jsonToFiles(json).map { SUBFOLDER_FILES to it.localName }
        } +
        dao.getAllAudios().flatMap { json ->
            Converters.jsonToAudios(json).map { SUBFOLDER_AUDIOS to it.name }
        } +
        dao.pageFilesForBackup()
}

/** The folder of the files of this kind, on the phone and in a backup. */
private val AttachmentKind.backupSubfolder: String
    get() =
        when (this) {
            AttachmentKind.IMAGE -> SUBFOLDER_IMAGES
            AttachmentKind.FILE -> SUBFOLDER_FILES
            AttachmentKind.AUDIO -> SUBFOLDER_AUDIOS
        }

/**
 * The subfolder and name of every file the pages of the documents name, each one once: what a
 * backup takes with the attachments. A name that is not a plain file name is left out (it would
 * name another file of the app).
 */
private fun BaseNoteDao.pageFilesForBackup(): List<Pair<String, String>> =
    getAllPages().pageFilesForBackup()

/** [BaseNoteDao.pageFilesForBackup] for the pages of the notes as a database keeps them (JSON). */
private fun List<String>.pageFilesForBackup(): List<Pair<String, String>> =
    this.flatMap { json -> Converters.jsonToPages(json).attachmentKeys() }
        .filter { (_, name) -> name.isAttachmentFileName() }
        .map { (kind, name) -> kind.backupSubfolder to name }
        .distinct()

private fun ContextWrapper.extractBackupWithAnyPassword(
    uri: Uri,
    outputDir: File,
    passwords: List<String>,
) {
    val tempZipFile = createTempFile("previous", ".zip", outputDir.parentFile ?: cacheDir)
    try {
        val inputStream =
            contentResolver.openInputStream(uri) ?: throw IOException("Can not open '$uri'")
        inputStream.use { input -> tempZipFile.outputStream().use { input.copyToLarge(it) } }
        val passwordsToTry =
            passwords.filter { isBackupPasswordSet(it) }.distinct() + PASSWORD_EMPTY
        var lastException: Exception? = null
        for (candidate in passwordsToTry) {
            try {
                extractZipToDirectory(tempZipFile, outputDir, candidate)
                return
            } catch (e: ZipException) {
                lastException = e
                outputDir.deleteRecursivelyNoFollow()
                outputDir.mkdirs()
            }
        }
        throw lastException ?: IOException("No password to extract '$uri'")
    } finally {
        tempZipFile.delete()
    }
}

private fun ContextWrapper.recoverInterruptedReplace(folder: DocumentFile) {
    if (folder.findFile("$ON_SAVE_BACKUP_FILE.zip")?.exists() == true) {
        return
    }
    val leftover =
        ON_SAVE_BACKUP_LEFTOVER_FILES.firstNotNullOfOrNull { name ->
            folder.findFile("$name.zip")?.takeIf { it.exists() && it.length() > 0 }
        } ?: return
    log(TAG, msg = "Restoring interrupted auto backup '${leftover.name}'")
    if (!leftover.renameTo("$ON_SAVE_BACKUP_FILE.zip")) {
        val target = folder.createFileSafe(MIME_TYPE_ZIP, ON_SAVE_BACKUP_FILE, ".zip")
        copyDocumentVerified(leftover.uri, target.uri)
        leftover.delete()
    }
}

private fun ContextWrapper.preserveUnreadableBackup(
    folder: DocumentFile,
    backup: DocumentFile,
    cause: Exception,
) {
    val newName =
        "${ON_SAVE_BACKUP_FILE}_unreadable_${FILE_TIMESTAMP_FORMAT.format(System.currentTimeMillis())}"
    log(
        TAG,
        msg = "Existing auto backup '${backup.name}' can not be read, keeping it as '$newName.zip'",
        throwable = cause,
    )
    if (!backup.renameTo("$newName.zip")) {
        val copy = folder.createFileSafe(MIME_TYPE_ZIP, newName, ".zip")
        copyDocumentVerified(backup.uri, copy.uri)
        backup.delete()
    }
}

private fun ContextWrapper.replaceFileSafely(
    folder: DocumentFile,
    fileName: String,
    tempFileName: String,
    previousFileName: String,
    source: File,
) {
    folder.findFile("$tempFileName.zip")?.delete()
    val temp = folder.createFileSafe(MIME_TYPE_ZIP, tempFileName, ".zip")
    try {
        writeFileVerified(source, temp.uri)
    } catch (e: Exception) {
        runCatching { temp.delete() }
        throw e
    }
    val old = folder.findFile("$fileName.zip")?.takeIf { it.exists() }
    if (old == null) {
        if (temp.renameTo("$fileName.zip")) {
            return
        }
    } else {
        folder.findFile("$previousFileName.zip")?.delete()
        if (old.renameTo("$previousFileName.zip")) {
            if (temp.renameTo("$fileName.zip")) {
                old.delete()
                return
            }
            if (!old.renameTo("$fileName.zip")) {
                throw IOException(
                    "Replacing '$fileName.zip' failed, the old and new ZIP are kept as '$previousFileName.zip' and '$tempFileName.zip'"
                )
            }
            runCatching { temp.delete() }
            throw IOException("Replacing '$fileName.zip' failed, the old ZIP was kept")
        }
        if (!old.delete()) {
            runCatching { temp.delete() }
            throw IOException("Could not delete old backup '${old.uri}'")
        }
    }
    log(TAG, msg = "Renaming '${temp.uri}' failed, writing '$fileName.zip' directly")
    val target = folder.createFileSafe(MIME_TYPE_ZIP, fileName, ".zip")
    try {
        writeFileVerified(source, target.uri)
    } catch (e: Exception) {
        runCatching { target.delete() }
        throw e
    }
    temp.delete()
}

private fun ContextWrapper.writeFileVerified(source: File, target: Uri) {
    val outputStream =
        contentResolver.openOutputStream(target)
            ?: throw IOException("Could not open output stream for '$target'")
    outputStream.use { out ->
        (out as? FileOutputStream)?.channel?.truncate(0)
        FileInputStream(source).use { input -> input.copyToLarge(out) }
        out.flush()
    }
    val targetMd5 = runCatching { md5Hash(target) }.getOrNull()
    if (targetMd5 == null || !targetMd5.contentEquals(source.md5Hash())) {
        throw IOException("Writing '$target' failed, its content does not match '${source.name}'")
    }
}

private fun ContextWrapper.copyDocumentVerified(source: Uri, target: Uri) {
    val tempFile = createTempFile("copy", ".zip", cacheDir)
    try {
        val inputStream =
            contentResolver.openInputStream(source) ?: throw IOException("Can not open '$source'")
        inputStream.use { input -> tempFile.outputStream().use { input.copyToLarge(it) } }
        writeFileVerified(tempFile, target)
    } finally {
        tempFile.delete()
    }
}

private fun zipDirectory(sourceDir: File, zip: File, password: String) {
    val isEncrypted = isBackupPasswordSet(password)
    val zipFile = ZipFile(zip, if (isEncrypted) password.toCharArray() else null)
    val zipParameters =
        ZipParameters().apply {
            isEncryptFiles = isEncrypted
            compressionLevel = CompressionLevel.NO_COMPRESSION
            if (isEncryptFiles) {
                encryptionMethod = EncryptionMethod.AES
            }
            isIncludeRootFolder = false
        }
    zipFile.addFolder(sourceDir, zipParameters)
    zipFile.verify(File(sourceDir, DATABASE_NAME))
}

private fun extractZipToDirectory(zip: File, outputDir: File, password: String) {
    val zipFile = ZipFile(zip, if (isBackupPasswordSet(password)) password.toCharArray() else null)
    // Without the symbolic links: a link to the attachments in the previous backup (a file put in
    // the folder of the backups) made the deletion of the working folder delete them (BUG-9-01)
    zipFile.extractAllNoLinks(outputDir)
}

private fun ContextWrapper.requireBackupFolder(path: String, msg: String): DocumentFile? {
    return try {
        val uri = path.toUri()
        val folder = getDocumentFolder(uri)
        if (folder == null || !folder.exists()) {
            log(TAG, msg = msg)
            tryPostErrorNotification(BackupFolderNotExistsException(path))
            return null
        }
        folder
    } catch (e: Exception) {
        log(TAG, msg = msg, throwable = e)
        tryPostErrorNotification(BackupFolderNotExistsException(path, e))
        return null
    }
}

suspend fun ContextWrapper.checkBackupOnSave(
    preferences: NotesPreferences,
    note: BaseNote? = null,
    forceFullBackup: Boolean = false,
) {
    if (preferences.backupOnSave.value) {
        val backupPath = preferences.backupsFolder.value
        if (backupPath != EMPTY_PATH) {
            val savedNote = if (forceFullBackup) null else note
            MainScope().launch {
                withContext(Dispatchers.IO) {
                    autoBackupOnSave(backupPath, preferences.backupPassword.value, savedNote)
                }
            }
        }
    }
}

fun ContextWrapper.deleteModifiedNoteBackup(backupPath: String) {
    getDocumentFolder(backupPath.toUri())?.findFile("$ON_SAVE_BACKUP_FILE.zip")?.delete()
}

fun ContextWrapper.modifiedNoteBackupExists(backupPath: String): Boolean {
    return getDocumentFolder(backupPath.toUri())?.findFile("$ON_SAVE_BACKUP_FILE.zip")?.exists()
        ?: false
}

typealias NotesAndAttachments = Pair<Int, Int>

/**
 * Exports the database alone, from the screen of errors: the last resort when the app can't start.
 *
 * As a backup, without what is kept for the paired devices ([copyDatabaseForBackup]). A database
 * damaged in part can't be prepared so (emptying these tables then rewrites the whole file): it is
 * then exported as it is, which is what this export is for (sous-étape 25).
 */
suspend fun ContextWrapper.exportRawDatabase(fileUri: Uri) {
    val databaseCopy =
        try {
            copyDatabaseForBackup().second
        } catch (e: IOException) {
            log(TAG, "Database not prepared for the export, exported as it is", throwable = e)
            copyDatabase().second
        }
    val database =
        SQLiteDatabase.openDatabase(databaseCopy.path, null, SQLiteDatabase.OPEN_READONLY)
    database
        .rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
            arrayOf("BaseNote"),
        )
        .use { cursor ->
            if (cursor.count < 1) {
                throw IOException("Database does not contain 'BaseNote' table!")
            }
        }
    val outputStream =
        contentResolver.openOutputStream(fileUri)
            ?: throw IOException("Failed to open output stream for $fileUri")
    outputStream.use { outputStream ->
        (outputStream as? FileOutputStream)?.channel?.truncate(0)
        FileInputStream(databaseCopy).use { inputStream ->
            inputStream.copyToLarge(outputStream)
            outputStream.flush()
        }
    }
    try {
        databaseCopy.delete()
    } catch (e: Exception) {
        log(
            TAG,
            msg = "Failed to delete raw db copy file: '${databaseCopy.absolutePath}'",
            throwable = e,
        )
    }
    contentResolver.query(fileUri, null, null, null, null)?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            if (cursor.getLong(sizeIndex) <= 0) {
                throw IOException("Exported Raw Database file is empty!")
            }
        }
    }
}

/**
 * Writes a backup to [fileUri]: the copy of the database and the files it names, the files of the
 * attachments deleted meanwhile being kept until it is done ([whileBackingUp]).
 *
 * @param afterDatabaseCopy for the tests: run once the database is copied, before its files are
 */
suspend fun ContextWrapper.exportAsZip(
    fileUri: Uri,
    compress: Boolean = false,
    password: String = PASSWORD_EMPTY,
    backupProgress: MutableStateFlow<Progress?>? = null,
    retryOnFail: Boolean = true,
    afterDatabaseCopy: suspend () -> Unit = {},
): NotesAndAttachments = whileBackingUp {
    writeBackupZip(fileUri, compress, password, backupProgress, retryOnFail, afterDatabaseCopy)
}

private suspend fun ContextWrapper.writeBackupZip(
    fileUri: Uri,
    compress: Boolean,
    password: String,
    backupProgress: MutableStateFlow<Progress?>?,
    retryOnFail: Boolean,
    afterDatabaseCopy: suspend () -> Unit,
): NotesAndAttachments {
    backupProgress?.value = BackupProgress(indeterminate = true)
    val tempFile = createTempFile("export", "tmp", cacheDir)
    try {
        val isEncrypted = isBackupPasswordSet(password)
        val zipFile = ZipFile(tempFile, if (isEncrypted) password.toCharArray() else null)
        val zipParameters =
            ZipParameters().apply {
                isEncryptFiles = isEncrypted
                if (!compress) {
                    compressionLevel = CompressionLevel.NO_COMPRESSION
                }
                if (isEncryptFiles) {
                    encryptionMethod = EncryptionMethod.AES
                }
            }

        val (_, databaseCopy) = copyDatabaseForBackup()
        // What the copy names, and not the database of the app, which can have changed since (the
        // OCR wrote the text of a page, P18 of 21c)
        val named = withContext(Dispatchers.IO) { readBackupAttachments(databaseCopy) }
        zipFile.addFile(databaseCopy, zipParameters.copy(DATABASE_NAME))
        afterDatabaseCopy()

        // Thème et accent de Commons (Réglages › Apparence), restaurés avec la sauvegarde. Écrits
        // directement dans le ZIP : un fichier du cache au nom fixe était partagé par les
        // sauvegardes qui tournent en même temps (périodique, à l'enregistrement, export), et
        // l'une supprimait ou vidait celui de l'autre (BUG-8-03)
        val appearance = appearanceJson()
        zipFile.addStream(
            ByteArrayInputStream(appearance),
            zipParameters.copy(APPEARANCE_FILE_NAME).apply {
                // Required by zip4j for a stream stored without compression
                entrySize = appearance.size.toLong()
            },
        )

        val totalNotes = named.notes
        val images = named.images.toFileAttachments()
        val files = named.files.toFileAttachments()
        val audios = named.audios
        // The files of the pages of the documents (the photo, the page made from it, the imported
        // PDF, the file of the text read), in the folders of the attachments, each one once (two
        // pages can share a photo)
        val pageFiles = named.pages.pageFilesForBackup()
        val totalAttachments = images.count() + files.count() + audios.size + pageFiles.size
        backupProgress?.value =
            BackupProgress(
                0,
                totalAttachments,
                countSuffix = getQuantityString(R.plurals.attachments, totalAttachments),
            )

        val counter = AtomicInteger(0)
        val missingAttachments = ArrayList<String>()
        images.export(
            zipFile,
            zipParameters,
            SUBFOLDER_IMAGES,
            this,
            backupProgress,
            totalAttachments,
            counter,
            missingAttachments,
        )
        files.export(
            zipFile,
            zipParameters,
            SUBFOLDER_FILES,
            this,
            backupProgress,
            totalAttachments,
            counter,
            missingAttachments,
        )
        audios
            .asSequence()
            .flatMap { string -> Converters.jsonToAudios(string) }
            .forEach { audio ->
                try {
                    if (
                        !backupAttachmentFile(
                            this,
                            zipFile,
                            zipParameters,
                            SUBFOLDER_AUDIOS,
                            audio.name,
                        )
                    ) {
                        missingAttachments.add("Audio: ${audio.name}")
                    }
                } catch (exception: Exception) {
                    log(TAG, throwable = exception)
                } finally {
                    backupProgress?.value =
                        BackupProgress(
                            counter.incrementAndGet(),
                            totalAttachments,
                            countSuffix =
                                getQuantityString(R.plurals.attachments, totalAttachments),
                        )
                }
            }
        pageFiles.forEach { (subfolder, name) ->
            try {
                if (!backupAttachmentFile(this, zipFile, zipParameters, subfolder, name)) {
                    missingAttachments.add("Page: $name")
                }
            } catch (exception: Exception) {
                log(TAG, throwable = exception)
            } finally {
                backupProgress?.value =
                    BackupProgress(
                        counter.incrementAndGet(),
                        totalAttachments,
                        countSuffix = getQuantityString(R.plurals.attachments, totalAttachments),
                    )
            }
        }
        try {
            zipFile.verify(databaseCopy)
        } catch (e: ZipVerificationException) {
            log(TAG, throwable = e)
            if (retryOnFail) {
                zipFile.file.delete()
                log(TAG, stackTrace = "Retrying to export ZIP to $fileUri...")
                return writeBackupZip(fileUri, compress, password, backupProgress, false) {}
            } else {
                throw IOException(
                    "exportAsZip failed because created '${zipFile.file}' is not a valid ZIP!"
                )
            }
        }
        contentResolver.openOutputStream(fileUri)?.use { outputStream ->
            (outputStream as? FileOutputStream)?.channel?.truncate(0)
            FileInputStream(zipFile.file).use { inputStream ->
                inputStream.copyToLarge(outputStream)
                outputStream.flush()
            }
        }
        // Guard against null/IO issues when immediately reopening fileUri via SAF
        val sourceMd5 = runCatching { zipFile.file.md5Hash() }.getOrNull()
        val targetMd5 = runCatching { md5Hash(fileUri) }.getOrNull()
        if (sourceMd5 == null || targetMd5 == null || !targetMd5.contentEquals(sourceMd5)) {
            log(TAG, stackTrace = "Exported zipFile '$fileUri' has wrong MD5 hash!")
            if (retryOnFail) {
                try {
                    contentResolver.delete(fileUri, null)
                } catch (e: Exception) {
                    log(TAG, msg = "Deleting $fileUri failed", throwable = e)
                }
                zipFile.file.delete()
                log(TAG, stackTrace = "Retrying to export ZIP to $fileUri...")
                return writeBackupZip(fileUri, compress, password, backupProgress, false) {}
            } else {
                throw IOException(
                    "exportAsZip failed because created '$fileUri' has wrong or unverifiable MD5 hash!"
                )
            }
        }
        zipFile.file.delete()
        try {
            databaseCopy.delete()
        } catch (e: Exception) {
            log(
                TAG,
                msg = "Failed to delete db copy file: '${databaseCopy.absolutePath}'",
                throwable = e,
            )
        }
        backupProgress?.value = BackupProgress(inProgress = false)
        // Post skipped attachments notification if any were missing
        if (missingAttachments.isNotEmpty()) {
            postSkippedAttachmentsNotification(missingAttachments)
        }
        return Pair(totalNotes, totalAttachments)
    } finally {
        tempFile.delete()
    }
}

suspend fun ContextWrapper.copyDatabase(
    decrypt: Boolean = true,
    suffix: String = "",
): Pair<NotesDatabase, File> {
    val database = NotesDatabase.getDatabase(this@copyDatabase).value
    database!!.checkpoint()
    val preferences = NotesPreferences.getInstance(this)
    val databaseFile = NotesDatabase.getCurrentDatabaseFile(this)
    return if (decrypt && preferences.biometricLockEncryptsDb.value && preferences.isLockEnabled) {
        val initializationVector =
            requireNotNull(preferences.iv.value) {
                "IV cannot be null when decrypting database for backup export"
            }
        val cipher = getInitializedCipherForDecryption(iv = initializationVector)
        val passphrase = cipher.doFinal(preferences.databaseEncryptionKey.value)
        val decryptedFile =
            withContext(Dispatchers.IO) { createTempFile(DATABASE_NAME, suffix, cacheDir) }
        decryptDatabase(this, passphrase, databaseFile, decryptedFile)
        Pair(database, decryptedFile)
    } else {
        val dbFile = withContext(Dispatchers.IO) { createTempFile(DATABASE_NAME, suffix, cacheDir) }
        databaseFile.copyToLarge(dbFile, overwrite = true)
        Pair(database, dbFile)
    }
}

/**
 * A copy of the database for a backup or an export ([copyDatabase], in clear), without what is only
 * about this phone and the devices it is paired with ([DEVICE_STATE_TABLES]).
 */
suspend fun ContextWrapper.copyDatabaseForBackup(): Pair<NotesDatabase, File> {
    val (database, copy) = copyDatabase()
    try {
        withContext(Dispatchers.IO) { removeDeviceState(copy) }
    } catch (e: Exception) {
        copy.delete()
        // A cancellation is not a failure of the copy: it goes on as it is
        if (e is CancellationException) throw e
        throw IOException("The copy of the database could not be prepared for the backup", e)
    }
    return database to copy
}

/**
 * What a backup doesn't take: where the synchronisation stands with each paired device, the bases
 * of the merges (a copy of each note for each device, of notes deleted since too) and the files
 * awaited. A restore never reads them, and a backup can go anywhere, in clear when it has no
 * password (sous-étape 23). The identities of the notes and of the labels stay: restored, a note is
 * still the same note for the other devices.
 */
internal val DEVICE_STATE_TABLES = listOf("SyncDevice", "SyncNoteBase", "PendingAttachment")

/** What the notes of a copy of the database name, as the columns of [BaseNoteDao] give them. */
private class BackupAttachments(
    val notes: Int,
    val images: List<String>,
    val files: List<String>,
    val audios: List<String>,
    val pages: List<String>,
)

/**
 * The attachments the notes of [databaseCopy] name, a copy in clear nobody else has open: the files
 * a backup takes with that copy ([copyDatabaseForBackup]).
 */
private fun readBackupAttachments(databaseCopy: File): BackupAttachments {
    val attachments =
        SQLiteDatabase.openDatabase(databaseCopy.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            copy ->
            fun column(sql: String): List<String> =
                copy.rawQuery(sql, null).use { cursor ->
                    buildList { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) }
                }
            BackupAttachments(
                notes =
                    copy.rawQuery("SELECT COUNT(*) FROM BaseNote", null).use {
                        if (it.moveToFirst()) it.getInt(0) else 0
                    },
                images = column("SELECT images FROM BaseNote"),
                files = column("SELECT files FROM BaseNote"),
                audios = column("SELECT audios FROM BaseNote"),
                pages = column("SELECT pages FROM BaseNote WHERE pages != '[]'"),
            )
        }
    // Left by the system beside a database it opened, when it leaves any
    for (suffix in listOf("-wal", "-shm", "-journal")) File(databaseCopy.path + suffix).delete()
    return attachments
}

/** Empties [DEVICE_STATE_TABLES] in [databaseCopy], a database in clear nobody else has open. */
internal fun removeDeviceState(databaseCopy: File) {
    SQLiteDatabase.openDatabase(databaseCopy.path, null, SQLiteDatabase.OPEN_READWRITE).use { copy
        ->
        var removed = false
        for (table in DEVICE_STATE_TABLES) {
            val rows =
                copy
                    .rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                        arrayOf(table),
                    )
                    .use { it.count }
            if (rows == 0) continue
            if (copy.delete(table, null, null) > 0) removed = true
        }
        // What was deleted doesn't stay in the free pages of the file
        if (removed) copy.execSQL("VACUUM")
    }
    // Left by the system beside a database it opened, when it leaves any
    for (suffix in listOf("-wal", "-shm", "-journal")) File(databaseCopy.path + suffix).delete()
}

private fun List<String>.toFileAttachments(): Sequence<FileAttachment> {
    return asSequence().flatMap { string -> Converters.jsonToFiles(string) }
}

private fun Sequence<FileAttachment>.export(
    zipFile: ZipFile,
    zipParameters: ZipParameters,
    subfolder: String,
    context: ContextWrapper,
    backupProgress: MutableStateFlow<Progress?>?,
    total: Int,
    counter: AtomicInteger,
    missingDisplayNames: MutableList<String>,
) {
    forEach { file ->
        try {
            if (!backupAttachmentFile(context, zipFile, zipParameters, subfolder, file.localName)) {
                val typePrefix =
                    when (subfolder) {
                        SUBFOLDER_IMAGES -> "Image"
                        SUBFOLDER_FILES -> "File"
                        else -> subfolder
                    }
                val display = file.originalName.ifBlank { file.localName }
                missingDisplayNames.add("$typePrefix: $display")
            }
        } catch (exception: Exception) {
            context.log(TAG, throwable = exception)
        } finally {
            backupProgress?.value =
                BackupProgress(
                    counter.incrementAndGet(),
                    total,
                    countSuffix = context.getQuantityString(R.plurals.attachments, total),
                )
        }
    }
}

fun WorkInfo.PeriodicityInfo.isEqualTo(value: Long, unit: TimeUnit): Boolean {
    return repeatIntervalMillis == unit.toMillis(value)
}

fun List<WorkInfo>.containsNonCancelled(): Boolean = any { it.state != WorkInfo.State.CANCELLED }

fun WorkManager.cancelAutoBackup() {
    Log.d(TAG, "Cancelling auto backup work")
    cancelUniqueWork(AUTO_BACKUP_WORK_NAME)
}

fun WorkManager.updateAutoBackup(workInfos: List<WorkInfo>, autoBackPeriodInDays: Long) {
    Log.d(TAG, "Updating auto backup schedule for period: $autoBackPeriodInDays days")
    val workInfoId = workInfos.first().id
    val updatedWorkRequest =
        PeriodicWorkRequest.Builder(
                AutoBackupWorker::class.java,
                autoBackPeriodInDays.toLong(),
                TimeUnit.DAYS,
            )
            .setId(workInfoId)
            .build()
    updateWork(updatedWorkRequest)
}

fun WorkManager.scheduleAutoBackup(context: ContextWrapper, periodInDays: Long) {
    Log.d(TAG, "Scheduling auto backup for period: $periodInDays days")
    val request =
        PeriodicWorkRequest.Builder(AutoBackupWorker::class.java, periodInDays, TimeUnit.DAYS)
            .build()
    try {
        enqueueUniquePeriodicWork(AUTO_BACKUP_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    } catch (e: IllegalStateException) {
        // only happens in Unit-Tests
        context.log(TAG, "Scheduling auto backup failed", throwable = e)
    }
}

// Try to backup attachment by resolving it according to current/private/public directories.
// Returns true if the file was found and added to the zip, false if missing.
private fun backupAttachmentFile(
    context: ContextWrapper,
    zipFile: ZipFile,
    zipParameters: ZipParameters,
    folder: String,
    name: String,
): Boolean {
    val file = context.resolveAttachmentFile(folder, name)
    return if (file != null && file.exists()) {
        zipFile.addFile(file, zipParameters.copy("$folder/$name"))
        true
    } else {
        false
    }
}

private fun ContextWrapper.postSkippedAttachmentsNotification(missingAttachments: List<String>) {
    getSystemService<NotificationManager>()?.let { manager ->
        manager.createChannelIfNotExists(NOTIFICATION_CHANNEL_ID)
        val maxToShow = 10
        val lines = missingAttachments.take(maxToShow)
        val more = missingAttachments.size - lines.size
        val bigText = buildString {
            append(getString(R.string.auto_backup_skipped_files, missingAttachments.size))
            append(" (${getCurrentMediaRoot()})")
            append('\n')
            lines.forEachIndexed { idx, name ->
                if (idx > 0) append('\n')
                append("• ")
                append(name)
            }
            if (more > 0) {
                append('\n')
                append("+")
                append(more)
                append(" …")
            }
        }

        val cleanupIntent =
            Intent(this, CleanupMissingAttachmentsReceiver::class.java).apply {
                action = CleanupMissingAttachmentsReceiver.ACTION_CLEANUP_MISSING_ATTACHMENTS
            }
        val cleanupPendingIntent =
            PendingIntent.getBroadcast(
                this,
                0,
                cleanupIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.export)
                .setContentTitle(getString(R.string.backup))
                .setContentText(
                    getString(R.string.auto_backup_skipped_files, missingAttachments.size) +
                        " (${getCurrentMediaRoot()})"
                )
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .addAction(R.drawable.delete, getString(R.string.clean_up), cleanupPendingIntent)
                .build()
        manager.notify(NOTIFICATION_ID + 1, notification)
    }
}

private fun ZipParameters.copy(fileNameInZip: String? = this.fileNameInZip): ZipParameters {
    return ZipParameters(this).apply { this@apply.fileNameInZip = fileNameInZip }
}

/**
 * Exports [note] to a new PDF file of [folder], named after [fileName]. Never throws: the export
 * ends through [pdfPrintListener], as [exportPdfFile] (the file created is deleted if it fails).
 */
fun exportPdfFileFolder(
    app: ContextWrapper,
    note: BaseNote,
    folder: DocumentFile,
    fileName: String = note.title,
    pdfPrintListener: PdfPrintListener? = null,
    progress: MutableStateFlow<Progress?>? = null,
    counter: AtomicInteger? = null,
    total: Int? = null,
    duplicateFileCount: Int = 1,
    failed: AtomicInteger? = null,
    scope: CoroutineScope? = null,
    documentFailures: AtomicInteger? = null,
) {
    val outputFile =
        try {
            val validFileName = fileName.ifBlank { app.untitledExportName(note) }
            val filePath = "$validFileName.${ExportMimeType.PDF.fileExtension}"
            if (folder.findFile(filePath)?.exists() == true) {
                val duplicateFileName =
                    findFreeDuplicateFileName(
                        folder,
                        validFileName,
                        ExportMimeType.PDF.fileExtension,
                    )
                return exportPdfFileFolder(
                    app,
                    note,
                    folder,
                    duplicateFileName,
                    pdfPrintListener,
                    progress,
                    counter,
                    total,
                    duplicateFileCount + 1,
                    failed,
                    scope,
                    documentFailures,
                )
            }
            folder.createFileSafe(
                ExportMimeType.PDF.mimeType,
                validFileName,
                ".${ExportMimeType.PDF.fileExtension}",
            )
        } catch (e: Exception) {
            // Folder deleted, storage removed, document provider that refuses
            Log.e(TAG, "Creating the PDF file in '${folder.uri}' failed", e)
            endPdfExportOfNote(
                null,
                e.toFailureMessage(),
                progress,
                counter,
                total,
                failed,
                pdfPrintListener,
                documentFailures,
            )
            return
        }
    exportPdfFile(
        app,
        note,
        outputFile,
        progress,
        counter,
        total,
        pdfPrintListener,
        failed,
        // Created for this export: no empty or partial PDF left in the folder (BUG-9-08)
        deleteOnFailure = true,
        scope = scope,
        documentFailures = documentFailures,
    )
}

/**
 * Exports [note] to [outputFile] as PDF. The print is asynchronous: the export ends later, once,
 * through [pdfPrintListener], called on the main thread. Never throws: an error ends the export as
 * failed ([PdfPrintListener.onFailure]).
 *
 * Several notes exported at once share [progress], [counter], [total] and [failed]: the export ends
 * once the last note ends, as [endPdfExportOfNote] tells.
 *
 * The PDF of a document is the one made of its pages (D3, sous-étape 15 of
 * `archive/document-scanning`), in the quality of the export by default (D31), never its text
 * printed: made in [scope] (the one of the screen that asks, else a scope of its own).
 *
 * A PDF of a document that can't be made ends the export with a [DocumentPdfFailure], counted in
 * [documentFailures] too: the user is told why, as the screen "Export" of the document tells it.
 *
 * @param deleteOnFailure whether [outputFile], created for this export (by the picker of the system
 *   too), is deleted if it fails
 */
fun exportPdfFile(
    app: ContextWrapper,
    note: BaseNote,
    outputFile: DocumentFile,
    progress: MutableStateFlow<Progress?>? = null,
    counter: AtomicInteger? = null,
    total: Int? = null,
    pdfPrintListener: PdfPrintListener? = null,
    failed: AtomicInteger? = null,
    deleteOnFailure: Boolean = false,
    scope: CoroutineScope? = null,
    documentFailures: AtomicInteger? = null,
) {
    val ended = AtomicBoolean(false)
    // Once: an error thrown while the export ends must not end it a second time
    fun end(error: CharSequence?) {
        if (!ended.compareAndSet(false, true)) return
        if (error != null && deleteOnFailure) {
            try {
                outputFile.delete()
            } catch (e: Exception) {
                Log.w(TAG, "Deleting the PDF file not written '${outputFile.uri}' failed", e)
            }
        }
        endPdfExportOfNote(
            outputFile,
            error,
            progress,
            counter,
            total,
            failed,
            pdfPrintListener,
            documentFailures,
        )
    }

    if (note.type == Type.DOCUMENT) {
        (scope ?: MainScope()).launch {
            end(
                try {
                    writeDocumentPdf(app, note, outputFile.uri)
                    null
                } catch (e: CancellationException) {
                    end(e.toFailureMessage())
                    throw e
                } catch (e: Exception) {
                    // Files of pages not received yet, a page that can't be read, a document
                    // without page, a document provider that refuses
                    Log.e(TAG, "Writing the PDF of the document to '${outputFile.uri}' failed", e)
                    e.toDocumentPdfFailure()
                }
            )
        }
        return
    }

    // The PDF of this export only: the print is asynchronous, so the notes exported at once (or
    // two exports side by side) are printed at the same time, and a file shared by them gave a note
    // the PDF of another one, or a mix of both (BUG-8-02)
    val tempFile =
        try {
            TemporaryFiles.create(app.getExportedPath(), ".pdf")
        } catch (e: IOException) {
            Log.e(TAG, "Creating the temporary PDF file failed", e)
            end(e.toFailureMessage())
            return
        }
    try {
        val html =
            note.toHtml(
                NotesPreferences.getInstance(app).showDateCreated(),
                app.getCurrentImagesDirectory(),
            )
        app.printPdf(
            DocumentFile.fromFile(tempFile),
            html,
            object : PdfPrintListener {
                override fun onSuccess(file: DocumentFile) {
                    // Called by the WebView on the main thread, out of any exception handler: an
                    // error thrown out of here crashed the app (BUG-9-03)
                    val error =
                        try {
                            copyPdf(app, file, outputFile)
                            null
                        } catch (e: Exception) {
                            // Document or folder deleted meanwhile, storage full or removed,
                            // document provider that refuses
                            Log.e(TAG, "Writing the PDF to '${outputFile.uri}' failed", e)
                            e.toFailureMessage()
                        } finally {
                            TemporaryFiles.release(tempFile)
                        }
                    end(error)
                }

                override fun onFailure(message: CharSequence?) {
                    TemporaryFiles.release(tempFile)
                    end(message ?: "Printing the PDF failed")
                }
            },
        )
    } catch (e: Exception) {
        Log.e(TAG, "Printing the PDF failed", e)
        TemporaryFiles.release(tempFile)
        end(e.toFailureMessage())
    }
}

/** Copies the PDF printed [printed] to [outputFile], replacing what it holds. */
private fun copyPdf(app: ContextWrapper, printed: DocumentFile, outputFile: DocumentFile) {
    val output =
        app.contentResolver.openOutputStream(outputFile.uri)
            ?: throw IOException("Can not open '${outputFile.uri}'")
    output.use { outStream ->
        val input =
            app.contentResolver.openInputStream(printed.uri)
                ?: throw IOException("Can not open '${printed.uri}'")
        input.use { it.copyTo(outStream) }
    }
}

private fun Exception.toFailureMessage(): String = message ?: javaClass.name

/**
 * The end of an export to PDF of a document whose PDF can't be made: [text] for the log, and the
 * message the user is told ([userMessage]), the one of the screen "Export" of the document.
 */
class DocumentPdfFailure(private val text: String, @param:StringRes val userMessage: Int) :
    CharSequence by text {
    override fun toString() = text
}

/** What the user is told when the export of one note to PDF ends with [message]. */
@StringRes
fun pdfExportFailureMessage(message: CharSequence?): Int =
    (message as? DocumentPdfFailure)?.userMessage ?: R.string.something_went_wrong

/**
 * The name of the files exported of [note] without title: "Document" for a document, as on its
 * screen "Export" (A6 of sous-étape 21b), else "Note".
 */
fun Context.untitledExportName(note: BaseNote): String =
    getString(if (note.type == Type.DOCUMENT) R.string.document_file_name else R.string.note)

/**
 * The snackbar of an export ([exported]; `null` when nothing was) and of the [pdfsNotMade]
 * documents whose PDF could not be made, in one message: a toast of these, over the snackbar, was
 * cut (A8 of sous-étape 21b of `archive/document-scanning`).
 */
fun View.showExportedSnackbar(exported: String?, pdfsNotMade: Int) {
    val notMade =
        if (pdfsNotMade > 0) {
            context.getQuantityString(R.plurals.document_pdfs_not_made, pdfsNotMade)
        } else null
    showSnackbar(
        listOfNotNull(exported, notMade).joinToString("\n"),
        maxLines = if (notMade != null) EXPORT_SNACKBAR_LINES else null,
    )
}

/** Lines of the snackbar of an export with the documents left out: none of them cut. */
private const val EXPORT_SNACKBAR_LINES = 6

/** The failure of the PDF of a document, as the screen "Export" tells it. */
private fun Exception.toDocumentPdfFailure(): CharSequence =
    when (this) {
        // Files of pages not received yet
        is MissingPageFilesException ->
            DocumentPdfFailure(toFailureMessage(), R.string.export_missing_files)
        is UnreadablePageException ->
            DocumentPdfFailure(toFailureMessage(), R.string.export_unreadable_page)
        // A document without page
        is IllegalArgumentException ->
            DocumentPdfFailure(toFailureMessage(), R.string.export_no_pages)
        // A document provider that refuses, storage full
        else -> toFailureMessage()
    }

/**
 * The end of the export of one note to PDF, printed (no [error]) or failed. Exported alone, it ends
 * the export, through [listener].
 *
 * Several notes exported at once share [progress] (a dialog that can't be cancelled), [counter]
 * (the notes ended, printed or failed), [total] and [failed] (the notes failed): each end is
 * counted, and the last one ends the export, through [PdfPrintListener.onSuccess] if every note was
 * printed, else [PdfPrintListener.onFailure]. Only the prints that succeeded were counted: once one
 * failed, the last end never came, and the dialog stayed open for ever (BUG-9-06).
 */
private fun endPdfExportOfNote(
    outputFile: DocumentFile?,
    error: CharSequence?,
    progress: MutableStateFlow<Progress?>?,
    counter: AtomicInteger?,
    total: Int?,
    failed: AtomicInteger?,
    listener: PdfPrintListener?,
    documentFailures: AtomicInteger? = null,
) {
    if (error is DocumentPdfFailure) documentFailures?.incrementAndGet()
    if (progress == null || counter == null || total == null) {
        if (error == null && outputFile != null) {
            listener?.onSuccess(outputFile)
        } else {
            listener?.onFailure(error)
        }
        return
    }
    if (error != null) failed?.incrementAndGet()
    val ended = counter.incrementAndGet()
    if (ended < total) {
        progress.value = BackupProgress(current = ended, total = total)
        return
    }
    if (ended > total) return
    val failures = failed?.get() ?: if (error != null) 1 else 0
    if (failures == 0 && outputFile != null) {
        listener?.onSuccess(outputFile)
    } else {
        listener?.onFailure(error ?: "$failures of $total notes not exported to PDF")
    }
}

suspend fun exportPlainTextFileFolder(
    app: ContextWrapper,
    note: BaseNote,
    exportType: ExportMimeType,
    folder: DocumentFile,
    fileName: String = note.title,
    progress: MutableStateFlow<Progress?>? = null,
    counter: AtomicInteger? = null,
    total: Int? = null,
    duplicateFileCount: Int = 1,
    pdfFailures: AtomicInteger? = null,
): DocumentFile? {
    val validFileName = fileName.ifBlank { app.untitledExportName(note) }
    // A document has its PDF beside its file, under the same name: both names free
    val extensions =
        if (note.type == Type.DOCUMENT)
            listOf(exportType.fileExtension, ExportMimeType.PDF.fileExtension)
        else listOf(exportType.fileExtension)
    if (extensions.any { folder.findFile("$validFileName.$it")?.exists() == true }) {
        val duplicateFileName = findFreeDuplicateFileName(folder, validFileName, extensions)
        return exportPlainTextFileFolder(
            app,
            note,
            exportType,
            folder,
            duplicateFileName,
            progress,
            counter,
            total,
            duplicateFileCount + 1,
            pdfFailures,
        )
    }
    return withContext(Dispatchers.IO) {
        val file =
            folder
                .createFileSafe(exportType.mimeType, validFileName, ".${exportType.fileExtension}")
                .let {
                    exportPlainTextFile(app, note, it, exportType)
                    it
                }
        if (
            note.type == Type.DOCUMENT && !exportDocumentPdfBeside(app, note, folder, validFileName)
        ) {
            pdfFailures?.incrementAndGet()
        }
        progress?.value = BackupProgress(current = counter!!.incrementAndGet(), total = total!!)
        return@withContext file
    }
}

/**
 * The PDF of the document [note] beside its file exported to [folder] as [fileName] (D29):
 * `<fileName>.pdf`, made of its pages in the quality of the export by default (D31). A PDF that
 * can't be made (files of pages not received yet, a page that can't be read, no page) is left out,
 * nothing of it in the folder: the text of the document is exported all the same.
 *
 * @return whether the PDF was written
 */
internal suspend fun exportDocumentPdfBeside(
    app: ContextWrapper,
    note: BaseNote,
    folder: DocumentFile,
    fileName: String,
): Boolean {
    if (note.pages.isEmpty()) return true
    val file =
        try {
            withContext(Dispatchers.IO) {
                folder.createFileSafe(
                    ExportMimeType.PDF.mimeType,
                    fileName,
                    ".${ExportMimeType.PDF.fileExtension}",
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Creating the PDF of the document in '${folder.uri}' failed", e)
            return false
        }
    return try {
        writeDocumentPdf(app, note, file.uri)
        true
    } catch (e: CancellationException) {
        withContext(Dispatchers.IO + NonCancellable) { file.delete() }
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Writing the PDF of the document beside its export failed", e)
        withContext(Dispatchers.IO) {
            try {
                file.delete()
            } catch (_: Exception) {}
        }
        false
    }
}

/**
 * Writes the PDF of the document [note] to [uri], in the quality of the export by default (D31).
 * See `DocumentPdfs.write` for what it throws.
 */
internal suspend fun writeDocumentPdf(app: ContextWrapper, note: BaseNote, uri: Uri) {
    val quality = NotesPreferences.getInstance(app).documentExportQuality.value.scanQuality
    withContext(Dispatchers.IO) {
        (app.contentResolver.openOutputStream(uri) ?: throw IOException("Can not open '$uri'"))
            .use { output -> DocumentPdfs(app).write(note.pages, note.title, quality, output) }
    }
}

fun exportPlainTextFile(
    app: ContextWrapper,
    note: BaseNote,
    outputFile: DocumentFile,
    exportType: ExportMimeType,
) {
    // The text read from each page of a document, from the files of the texts (D29)
    val pageTexts =
        if (note.type == Type.DOCUMENT) note.pages.textsByPage { PageTexts.read(app, it) }
        else emptyList()
    app.contentResolver.openOutputStream(outputFile.uri)?.use { stream ->
        OutputStreamWriter(stream).use { writer ->
            writer.write(
                when (exportType) {
                    ExportMimeType.TXT ->
                        note.toTxt(
                            includeTitle = false,
                            includeCreationDate = false,
                            pageTexts = pageTexts,
                        )

                    ExportMimeType.JSON -> note.toJson(pageTexts)
                    ExportMimeType.HTML ->
                        note.toHtml(
                            NotesPreferences.getInstance(app).showDateCreated(),
                            app.getCurrentImagesDirectory(),
                            pageTexts,
                        )

                    ExportMimeType.MD -> note.toMarkdown(pageTexts)
                    else -> TODO("Unsupported MimeType for Export: $exportType")
                }
            )
        }
    }
}

private fun findFreeDuplicateFileName(
    folder: DocumentFile,
    fileName: String,
    fileExtension: String,
): String = findFreeDuplicateFileName(folder, fileName, listOf(fileExtension))

/** The first of [fileName], "[fileName] (1)"… free in [folder] with each of [fileExtensions]. */
private fun findFreeDuplicateFileName(
    folder: DocumentFile,
    fileName: String,
    fileExtensions: List<String>,
): String {
    val existingNames = folder.listFiles().mapNotNull { it.name }.toSet()
    fun free(name: String) = fileExtensions.none { "$name.$it" in existingNames }
    if (free(fileName)) return fileName

    var index = 0
    do {
        index++
    } while (!free("$fileName ($index)"))

    return "$fileName ($index)"
}

fun Context.exportPreferences(preferences: NotesPreferences, uri: Uri): Boolean {
    try {
        contentResolver.openOutputStream(uri)?.use {
            it.write(preferences.toJsonString().toByteArray())
        } ?: return false
        return true
    } catch (e: IOException) {
        if (this is ContextWrapper) {
            log(TAG, throwable = e)
        } else {
            Log.e(TAG, "Export preferences failed", e)
        }
        return false
    }
}

private fun ContextWrapper.tryPostErrorNotification(e: Throwable) {
    fun postErrorNotification(e: Throwable) {
        getSystemService<NotificationManager>()?.let { manager ->
            manager.createChannelIfNotExists(NOTIFICATION_CHANNEL_ID)
            val notificationBuilder =
                NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                    .setSmallIcon(R.drawable.error)
                    .setContentTitle(getString(R.string.auto_backup_failed))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .bigText(
                                getString(
                                    R.string.auto_backup_error_message,
                                    "${e.javaClass.simpleName}: ${e.localizedMessage}",
                                )
                            )
                    )
                    .addAction(
                        R.drawable.settings,
                        getString(CommonsR.string.settings),
                        PendingIntent.getActivity(
                            this,
                            0,
                            Intent(this, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
                            },
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                    .addAction(
                        R.drawable.text_file,
                        getString(R.string.view_logs),
                        PendingIntent.getActivity(
                            this,
                            0,
                            Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(getLogFileUri(), "text/plain")
                                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                            },
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )

            // Add a "Select Folder" button if the error is about a missing folder
            if (e is BackupFolderNotExistsException) {
                notificationBuilder.addAction(
                    R.drawable.settings,
                    getString(R.string.choose_folder),
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java).apply {
                            putExtra(MainActivity.EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
                            putExtra(SettingsFragment.EXTRA_SHOW_IMPORT_BACKUPS_FOLDER, true)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }

            manager.notify(NOTIFICATION_ID, notificationBuilder.build())
        }
    }
    if (
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    ) {
        try {
            postErrorNotification(e)
        } catch (notificationException: Exception) {
            log(TAG, msg = "Failed to post error notification", throwable = notificationException)
        }
    }
}

fun MainActivity.exportNotes(
    notes: Collection<BaseNote>,
    mimeType: ExportMimeType,
    exportToFileResultLauncher: ActivityResultLauncher<Intent>,
    exportToFolderResultLauncher: ActivityResultLauncher<Intent>,
) {
    if (!mimeType.needsFolder(notes)) {
        exportNote(notes.first(), mimeType, exportToFileResultLauncher)
    } else {
        lifecycleScope.launch { exportToFolder(exportToFolderResultLauncher) }
    }
}

/** Opens the selector of a folder of the system, for an export to [launcher]. */
fun Activity.exportToFolder(launcher: ActivityResultLauncher<Intent>) {
    val intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .apply { addCategory(Intent.CATEGORY_DEFAULT) }
            .wrapWithChooser(this)
    launcher.launch(intent)
}

fun Activity.exportNote(
    note: BaseNote,
    mimeType: ExportMimeType,
    exportToFileResultLauncher: ActivityResultLauncher<Intent>,
) {
    val suggestedName =
        note.title.ifBlank { untitledExportName(note) } + "." + mimeType.fileExtension
    val intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .apply {
                type = mimeType.mimeType
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_TITLE, suggestedName)
            }
            .wrapWithChooser(this)
    exportToFileResultLauncher.launch(intent)
}

fun ContextWrapper.backupDatabaseFiles(date: Date = Date()): File? {
    val timestamp = FILE_TIMESTAMP_FORMAT.format(date)
    val crashesDir =
        try {
            getExternalCrashesDirectory()
        } catch (_: Exception) {
            File(filesDir, "crashes").apply { mkdirs() }
        }
    val targetDir = File(crashesDir, timestamp).apply { mkdirs() }
    log(TAG, "Backing up raw database files to '$targetDir'")
    val externalCopySuccess =
        copyFiles(
            NotesDatabase.getExternalDatabaseFiles(this),
            File(targetDir, "external").apply { mkdirs() },
        )
    val internalCopySuccess =
        copyFiles(
            NotesDatabase.getInternalDatabaseFiles(this),
            File(targetDir, "internal").apply { mkdirs() },
        )
    keepOnlyNewest(crashesDir, 20)
    return if (externalCopySuccess && internalCopySuccess) targetDir else null
}

private fun ContextWrapper.copyFiles(sourceFiles: List<File>, targetDir: File): Boolean {
    var success = true
    sourceFiles.forEach { sourceFile ->
        if (sourceFile.exists()) {
            try {
                val destination = File(targetDir, sourceFile.name)
                log(TAG, msg = "Copying file '${sourceFile.path}' to '${destination.path}'...")
                sourceFile.copyTo(destination, overwrite = true)
            } catch (e: Exception) {
                log(TAG, msg = "Failed to copy file '${sourceFile.path}'", throwable = e)
                success = false
            }
        }
    }
    return success
}

/** Entry of the backup ZIP with the theme and the accent of Commons (absent from older backups). */
const val APPEARANCE_FILE_NAME = "appearance.json"
