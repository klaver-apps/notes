package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.settings.booleanSetting
import com.klaver.notes.desktop.settings.intSetting
import com.klaver.notes.desktop.settings.longSetting
import com.klaver.notes.desktop.settings.stringSetting
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.textsByPage
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException

/**
 * The settings of the backups (sous-étape 15), under the keys of Notes Android when the setting is
 * the same (`NotesPreferences`: a file of settings exported by one app is imported by the other).
 */
object BackupSettings {
    /**
     * The folder of the automatic backups, empty: none. Proper to the PC (`desktop…`): Android
     * keeps the address of a folder of the phone under `autoBackup`, which means nothing here.
     */
    val Folder = stringSetting("desktopBackupsFolder", "")

    /** Days between two automatic backups, 0: none (Android: `autoBackupPeriodDays`). */
    val PeriodDays = intSetting("autoBackupPeriodDays", 0, 0..PERIOD_DAYS_MAX)

    /** Automatic backups kept, the oldest are deleted (Android: `maxBackups`). */
    val MaxBackups = intSetting("maxBackups", 3, 1..MAX_BACKUPS_MAX)

    /** A backup each time a note is left (Android: `backupOnSave`). */
    val OnSave = booleanSetting("backupOnSave", false)

    /**
     * When the last automatic backup was made, -1: never. Proper to this computer, not exported
     * (Android exports its `periodicBackupLastExecution`: the one of the phone must not hold back
     * the backups of the computer).
     */
    val LastExecution = longSetting("desktopBackupLastExecution", -1L)

    /** What "Export / Import / Reset settings…" handle. */
    val exported = listOf(Folder, PeriodDays, MaxBackups, OnSave)

    const val PERIOD_DAYS_MAX = 31
    const val MAX_BACKUPS_MAX = 10

    /** The choices of the screen of Android ("Frequency", "Keep"). */
    val PERIOD_PRESETS = listOf(1, 7, 30)
    val MAX_BACKUPS_PRESETS = listOf(3, 5, 10)
}

/**
 * The password of the backups. Android keeps it in its encrypted preferences, out of the exported
 * settings; here it is never in `settings.json` either.
 */
interface BackupPasswordStore {
    /** The password, empty: the backups are not protected. */
    fun get(): String

    fun set(password: String)

    /** Kept while the app runs only (tests). */
    class InMemory(private var password: String = "") : BackupPasswordStore {
        override fun get() = password

        override fun set(password: String) {
            this.password = password
        }
    }
}

/**
 * The password of the backups in a file of the data folder, encrypted (AES-256-GCM) with a key
 * derived from the key of the data: as protected as the notes (the wallet of the desktop when the
 * key is there), readable by the user alone, never exported nor saved in a backup.
 */
class SealedBackupPassword(private val file: File, key: ByteArray) : BackupPasswordStore {
    private val key = SecretKeySpec(key, "AES")
    @Volatile private var cached: String? = null

    @Synchronized
    override fun get(): String {
        cached?.let {
            return it
        }
        val password =
            try {
                if (!file.isFile) ""
                else {
                    val bytes = file.readBytes()
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        key,
                        GCMParameterSpec(TAG_BITS, bytes, 0, NONCE_BYTES),
                    )
                    cipher.doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES).decodeToString()
                }
            } catch (e: IOException) {
                AppLog.warning("Mot de passe des sauvegardes illisible : ${e.message}")
                ""
            } catch (e: GeneralSecurityException) {
                AppLog.warning("Mot de passe des sauvegardes illisible (autre clé ?)")
                ""
            } catch (e: IllegalArgumentException) {
                AppLog.warning("Mot de passe des sauvegardes illisible (fichier abîmé)")
                ""
            }
        cached = password
        return password
    }

    @Synchronized
    override fun set(password: String) {
        if (password.isEmpty()) {
            Files.deleteIfExists(file.toPath())
        } else {
            val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            val sealed = nonce + cipher.doFinal(password.toByteArray())
            val temporary = File(file.parentFile, "${file.name}.tmp")
            Files.deleteIfExists(temporary.toPath())
            Files.createFile(
                temporary.toPath(),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
            )
            temporary.writeBytes(sealed)
            Files.move(
                temporary.toPath(),
                file.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        }
        cached = password
    }

    companion object {
        /** The file of the data folder. */
        const val FILE = "backup-password.bin"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128
    }
}

/** What the backups are doing, for the screen of the settings. */
data class BackupActivity(
    /** A backup, a restore or an import runs. */
    val running: Boolean = false,
    val progress: BackupProgress = BackupProgress(),
    /** The last automatic backup failed: why (told by the settings until the next one works). */
    val automaticFailure: String? = null,
)

/**
 * The backups of the running app: "Back up now", "Restore a backup", the imports from other apps,
 * the exports of notes, and the **automatic backups**, which run with or without a window (the app
 * lives in the system tray, sous-étape 16):
 * - every [BackupSettings.PeriodDays] days, a new file `NotallyX_Backup_<date>.zip` in the folder
 *   of the backups, the oldest ones beyond [BackupSettings.MaxBackups] being deleted (Android:
 *   `AutoBackupWorker`, `createBackup`);
 * - each time a note is left, when [BackupSettings.OnSave] is on, the file
 *   `NotallyX_AutoBackup.zip` of that folder is written again (Android: `autoBackupOnSave`).
 *
 * The names of these files are those of Notes Android (inherited from NotallyX, never renamed): the
 * same folder can be shared with the phone by any other means, each app rotating the backups.
 */
class BackupService(
    private val storage: NotesStorage,
    val settings: SettingsStore,
    temp: PrivateTemp,
    val password: BackupPasswordStore,
    private val clock: () -> Long = System::currentTimeMillis,
    /** How long after a note is left its backup is made: several notes closed, one backup. */
    private val onSaveDelayMillis: Long = ON_SAVE_DELAY_MILLIS,
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One backup, restore or import at a time. */
    private val mutex = Mutex()
    private val _activity = MutableStateFlow(BackupActivity())
    val activity: StateFlow<BackupActivity> = _activity.asStateFlow()

    val archive =
        BackupArchive(storage, temp) {
            // The theme and the accent with the keys and the values of Android
            settings.export(APPEARANCE_KEYS)
        }

    val importer = NotesImporter(storage, temp)

    /** The PDF of a document beside its export as a text (D29, sous-étape 18). */
    private val documents = DocumentExports(storage, temp)

    private var scheduler: Job? = null
    private var onSaveJob: Job? = null
    @Volatile private var onSaveRevision = -1L
    private val noteClosed: () -> Unit = { noteLeft() }

    // --- What the user asks ---

    /** "Back up now": every note to [target], with the password of the backups. */
    suspend fun backupNow(target: File): BackupStats = exclusive {
        AppLog.info("Sauvegarde vers ${target.path}")
        archive.export(target, password.get(), ::progress).also {
            AppLog.info("Sauvegarde faite : ${it.notes} notes, ${it.attachments} pièces jointes")
        }
    }

    /**
     * "Restore a backup": a ZIP of Notes (Android or PC), the XML of an old backup of Notally, or a
     * bare database of Notes. The theme of the backup is applied once the notes are restored.
     */
    suspend fun restore(file: File, password: String, checkDuplicates: Boolean): NotesImportResult =
        exclusive {
            AppLog.info("Restauration de ${file.path}")
            val result =
                when (BackupKind.of(file)) {
                    BackupKind.ZIP -> {
                        val (result, appearance) =
                            archive.restore(file, password, checkDuplicates, ::progress)
                        appearance?.let { settings.import(it, APPEARANCE_KEYS) }
                        result
                    }
                    BackupKind.XML -> importer.importXmlBackup(file)
                    BackupKind.DATABASE -> archive.restoreDatabase(file, checkDuplicates)
                }
            AppLog.info(
                "Restauration faite : ${result.inserted} notes, ${result.duplicates} doublons, " +
                    "${result.corrupted} illisibles"
            )
            result
        }

    /** Whether "Restore a backup" must ask for a password for [file]. */
    suspend fun asksPassword(file: File): Boolean =
        withContext(Dispatchers.IO) {
            BackupKind.of(file) == BackupKind.ZIP && archive.isEncrypted(file)
        }

    /** "Import notes from another app": [files] exported by [source]. */
    suspend fun import(source: ImportSource, files: List<File>): NotesImportResult = exclusive {
        AppLog.info("Import ${source.name} de ${files.size} fichier(s)")
        importer.import(source, files, ::progress)
    }

    /**
     * "Export…" of one note: [note] in [format] to [target]; a document gets its PDF beside it, in
     * the same folder, in the default quality (D29, sous-étape 18).
     */
    suspend fun exportNote(note: Note, format: ExportFormat, target: File): NotesExportResult =
        withContext(Dispatchers.IO) {
            target.writeText(NoteExport.export(note, format, ::image, pageTexts(note)))
            val pdfMissing =
                note.type == NoteType.DOCUMENT &&
                    !documents.writePdfBeside(note, target, exportQuality())
            NotesExportResult(1, if (pdfMissing) 1 else 0)
        }

    /**
     * "Export…" of several notes: one file per note in [folder], named after its title ([untitled]
     * without one).
     *
     * @return how many files were written
     */
    suspend fun exportNotes(
        notes: List<Note>,
        format: ExportFormat,
        folder: File,
        untitled: String,
    ): NotesExportResult =
        withContext(Dispatchers.IO) {
            // The PDF of each document beside its file (D29), in the default quality
            val quality = exportQuality()
            var pdfsMissing = 0
            val written =
                NoteExport.exportToFolder(
                    notes,
                    format,
                    folder,
                    untitled,
                    ::image,
                    pageTexts = ::pageTexts,
                    besideDocument = { document, file ->
                        if (!documents.writePdfBeside(document, file, quality)) pdfsMissing++
                    },
                )
            NotesExportResult(written.size, pdfsMissing)
        }

    /** The quality of the PDF beside the exports: the default one ([DocumentSettings]). */
    private fun exportQuality(): ScanQuality = settings[DocumentSettings.ExportQuality]

    /**
     * The text read from each page of [note], a document, from the files of the texts (D29); empty
     * for the other types.
     */
    internal fun pageTexts(note: Note): List<String> =
        if (note.type != NoteType.DOCUMENT) emptyList()
        else note.pages.textsByPage(storage.pageTexts::read)

    /** The content of an image of a note, for its HTML export. */
    private fun image(name: String): ByteArray? =
        try {
            if (!AttachmentStore.isSafeName(name)) null
            else storage.attachments.readBytes(AttachmentKind.IMAGE, name)
        } catch (_: IOException) {
            null
        }

    private fun progress(progress: BackupProgress) {
        _activity.value = _activity.value.copy(progress = progress)
    }

    private suspend fun <T> exclusive(block: () -> T): T =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                _activity.value = _activity.value.copy(running = true, progress = BackupProgress())
                try {
                    block()
                } finally {
                    _activity.value = _activity.value.copy(running = false)
                }
            }
        }

    // --- Automatic backups ---

    /** Starts the automatic backups; they follow the settings as they change. */
    fun start() {
        if (scheduler != null) return
        storage.database.editing.addListener(noteClosed)
        scheduler = scope.launch {
            combine(
                    settings.flow(BackupSettings.Folder),
                    settings.flow(BackupSettings.PeriodDays),
                    settings.flow(BackupSettings.MaxBackups),
                ) { folder, period, _ ->
                    folder.isNotEmpty() && period > 0
                }
                .collectLatest { enabled ->
                    if (!enabled) return@collectLatest
                    // Not while the app starts
                    delay(START_DELAY_MILLIS)
                    while (true) {
                        val wait = millisUntilDue()
                        if (wait <= 0) {
                            runPeriodicBackup()
                            delay(RETRY_MILLIS)
                        } else delay(minOf(wait, CHECK_MILLIS))
                    }
                }
        }
    }

    /** How long until the next periodic backup is due; 0 or less: now. */
    private fun millisUntilDue(): Long {
        val last = settings[BackupSettings.LastExecution]
        if (last < 0) return 0
        val period = settings[BackupSettings.PeriodDays] * DAY_MILLIS
        val now = clock()
        // A clock set back: not for ever without a backup
        if (last > now) return 0
        return last + period - now
    }

    /**
     * Makes the periodic backup now, if a folder is set: a new file, then the rotation.
     *
     * @return the backup written, `null` if there was nothing to do or if it failed (told by
     *   [activity])
     */
    suspend fun runPeriodicBackup(): File? =
        withContext(Dispatchers.IO) {
            val folder = backupsFolder() ?: return@withContext null
            mutex.withLock {
                try {
                    periodicBackup(folder).also {
                        settings.set(BackupSettings.LastExecution, clock())
                        _activity.value = _activity.value.copy(automaticFailure = null)
                    }
                } catch (e: IOException) {
                    failed(e)
                    null
                } catch (e: IllegalStateException) {
                    // The database closed meanwhile: the app stops
                    null
                }
            }
        }

    private fun periodicBackup(folder: File): File? {
        deleteLeftovers(folder)
        val existing = { listBackups(folder) }
        // Left empty by an app killed as it made them
        existing().filter { it.length() == 0L }.forEach { it.delete() }
        val previous = existing()
        val target = File(folder, "$PERIODIC_PREFIX${FILE_TIMESTAMP.format(Date(clock()))}.zip")
        val stats = archive.export(target, password.get())
        if (stats.notes == 0 && previous.isNotEmpty()) {
            // An empty database never pushes out the backups of the notes there were
            AppLog.info("Sauvegarde automatique sans notes : sauvegardes précédentes gardées")
            target.delete()
            return null
        }
        val (complete, incomplete) = existing().partition { it == target || isCompleteZip(it) }
        incomplete.forEach {
            AppLog.info("Sauvegarde automatique incomplète supprimée : ${it.name}")
            it.delete()
        }
        // The newest first; never the one just written, whatever its name
        val older = complete.filter { it != target }.sortedByDescending { it.name }
        val keep = (settings[BackupSettings.MaxBackups] - 1).coerceAtLeast(0)
        older.drop(keep).forEach { it.delete() }
        AppLog.info(
            "Sauvegarde automatique faite : ${target.name} (${stats.notes} notes, " +
                "${stats.attachments} pièces jointes)"
        )
        return target
    }

    /**
     * Deletes the files an app killed as it wrote a backup left in [folder]: a backup is written
     * under a temporary name (`.NotallyX_….tmp`) until it is whole.
     */
    private fun deleteLeftovers(folder: File) {
        val old = System.currentTimeMillis() - LEFTOVER_MILLIS
        folder
            .listFiles { file ->
                file.isFile &&
                    file.name.startsWith(".NotallyX_") &&
                    file.name.endsWith(".tmp") &&
                    file.lastModified() < old
            }
            ?.forEach { it.delete() }
    }

    /** The periodic backups of [folder]. */
    private fun listBackups(folder: File): List<File> =
        folder
            .listFiles { file ->
                file.isFile && file.name.startsWith(PERIODIC_PREFIX) && file.name.endsWith(".zip")
            }
            .orEmpty()
            .toList()

    private fun isCompleteZip(file: File): Boolean =
        try {
            ZipFile(file).use { it.isValidZipFile && it.fileHeaders.isNotEmpty() }
        } catch (_: ZipException) {
            false
        } catch (_: IOException) {
            false
        }

    /** A note was closed by its editor: the backup "when leaving a note", if it is on. */
    private fun noteLeft() {
        if (!settings[BackupSettings.OnSave]) return
        onSaveJob?.cancel()
        onSaveJob = scope.launch {
            // Several notes closed in a row (the window closes): one backup
            delay(onSaveDelayMillis)
            runOnSaveBackup()
        }
    }

    /**
     * Writes `NotallyX_AutoBackup.zip` again, if something changed since the last time: a whole
     * backup (Android only adds what the note left changed; here the files are on a fast disk).
     */
    suspend fun runOnSaveBackup(): File? =
        withContext(Dispatchers.IO) {
            val folder = backupsFolder() ?: return@withContext null
            mutex.withLock {
                try {
                    val revision = storage.database.readBlocking { revision() }
                    val target = File(folder, "$ON_SAVE_FILE.zip")
                    if (revision == onSaveRevision && target.isFile) return@withLock target
                    deleteLeftovers(folder)
                    val empty = storage.database.readBlocking { noteCount() } == 0
                    if (empty && target.isFile) return@withLock target
                    archive.export(target, password.get())
                    onSaveRevision = revision
                    _activity.value = _activity.value.copy(automaticFailure = null)
                    target
                } catch (e: IOException) {
                    failed(e)
                    null
                } catch (e: IllegalStateException) {
                    null
                }
            }
        }

    /** The folder of the backups if it is set and can be written to. */
    private fun backupsFolder(): File? {
        val path = settings[BackupSettings.Folder]
        if (path.isEmpty()) return null
        val folder = File(path)
        if (!folder.isDirectory || !folder.canWrite()) {
            failed(IOException("Backups folder not found or not writable: $path"))
            return null
        }
        return folder
    }

    private fun failed(e: IOException) {
        AppLog.error("Sauvegarde automatique impossible", e)
        _activity.value = _activity.value.copy(automaticFailure = e.message ?: e.javaClass.name)
    }

    /** Stops the automatic backups, letting the one being written end. */
    override fun close() {
        storage.database.editing.removeListener(noteClosed)
        scheduler?.cancel()
        onSaveJob?.cancel()
        runBlocking { withTimeoutOrNull(CLOSE_TIMEOUT_MILLIS) { mutex.withLock {} } }
        scope.cancel()
    }

    companion object {
        /** Names inherited from NotallyX, never renamed (`AGENTS.md`). */
        const val PERIODIC_PREFIX = "NotallyX_Backup_"
        const val ON_SAVE_FILE = "NotallyX_AutoBackup"

        /** The date in the name of a periodic backup, as Android writes it. */
        private val FILE_TIMESTAMP
            get() = SimpleDateFormat("yyyy-MM-dd_HH_mm_ss_SSS", Locale.ENGLISH)

        /** The name proposed by "Back up now", as Android. */
        fun manualBackupName(now: Long = System.currentTimeMillis()): String =
            "Notes Backup ${SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.getDefault()).format(Date(now))}.zip"

        internal val APPEARANCE_KEYS = listOf(AppSettings.ThemeMode, AppSettings.Accent)

        private const val DAY_MILLIS = 24L * 60 * 60 * 1000
        private const val START_DELAY_MILLIS = 60_000L
        private const val CHECK_MILLIS = 15L * 60 * 1000
        private const val RETRY_MILLIS = 60L * 60 * 1000
        private const val ON_SAVE_DELAY_MILLIS = 3_000L
        private const val CLOSE_TIMEOUT_MILLIS = 20_000L
        private const val LEFTOVER_MILLIS = 60L * 60 * 1000
    }
}

/** What "Restore a backup" was given, told by the first bytes of the file. */
enum class BackupKind {
    /** A backup of Notes (Android or PC). */
    ZIP,

    /** An old backup of Notally, in XML. */
    XML,

    /** A bare database of Notes Android. */
    DATABASE;

    companion object {
        fun of(file: File): BackupKind {
            val head = ByteArray(HEAD_BYTES)
            val read =
                try {
                    file.inputStream().use { it.readNBytes(head, 0, HEAD_BYTES) }
                } catch (e: IOException) {
                    throw InvalidBackupException("The backup can't be read: ${e.message}", e)
                }
            val text = String(head, 0, read, Charsets.ISO_8859_1)
            return when {
                text.startsWith("PK") -> ZIP
                text.startsWith("SQLite format 3") -> DATABASE
                text.trimStart('﻿', 'ï', '»', '¿', ' ', '\n', '\r', '\t').startsWith("<") -> XML
                else -> throw InvalidBackupException("Not a backup of Notes: ${file.name}")
            }
        }

        private const val HEAD_BYTES = 64
    }
}

/**
 * What "Export…" wrote: [files] files of notes, and how many documents among them have no PDF
 * beside their file ([pdfsMissing]: pages not on this computer yet, or unreadable; D29).
 */
data class NotesExportResult(val files: Int, val pdfsMissing: Int = 0)
