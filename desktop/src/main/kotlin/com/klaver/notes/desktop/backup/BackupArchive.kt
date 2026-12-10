package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.desktop.data.isSyncId
import com.klaver.notes.desktop.data.newSyncId
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.textFiles
import com.klaver.notes.shared.model.withFilesRenamed
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod

/** The password given doesn't open the backup. */
class WrongBackupPasswordException(cause: Throwable? = null) :
    IOException("Wrong password for the backup", cause)

/** What a backup made holds. */
data class BackupStats(val notes: Int, val attachments: Int, val missingAttachments: Int)

/**
 * What a restore or an import did.
 *
 * @property inserted notes added
 * @property duplicates notes left out: the computer has a note with all the same contents
 * @property corrupted notes that could not be read or written
 */
data class NotesImportResult(val inserted: Int, val duplicates: Int, val corrupted: Int)

/** How far a backup, a restore or an import is; [total] 0 while it is not known. */
data class BackupProgress(val current: Int = 0, val total: Int = 0)

/**
 * The backups of the notes of this computer, in the format of Notes Android in both directions: a
 * ZIP ([net.lingala.zip4j], AES when it has a password, as Android writes them) with the database
 * of Android ([AndroidDatabase]), the theme (`appearance.json`) and the files of the attachments
 * (`Images/`, `Files/`, `Audios/`). A backup made here is restored by the phone, and a backup of
 * the phone here.
 *
 * Nothing of the notes is ever written in clear to the disk on the way: the database of a backup is
 * made and read in [temp] (memory of the session, user only), the files of the attachments go from
 * their encrypted file to the ZIP, and back, as streams. The ZIP itself is in clear when the user
 * gives no password: that is what a backup without password is.
 *
 * Every function blocks: call them off the thread of the interface.
 */
class BackupArchive(
    private val storage: NotesStorage,
    private val temp: PrivateTemp,
    /** The theme and the accent, as the settings export them (keys and values of Android). */
    private val appearance: () -> String? = { null },
) {
    private val database = storage.database
    private val attachments = storage.attachments

    // --- Backup ---

    /**
     * Writes a backup of every note of this computer to [target] (replaced only once the backup is
     * whole and read back), protected by [password] when it is not empty.
     */
    fun export(
        target: File,
        password: String = "",
        progress: (BackupProgress) -> Unit = {},
    ): BackupStats {
        val snapshot = database.readBlocking {
            BackupSnapshot(
                notes = allNotes(),
                labels = labels(),
                deletedNotes = deletedNotesSince(0),
                deletedLabels = deletedLabelsSince(0),
                revision = revision(),
                databaseId = databaseId(),
                attachments = attachments(),
            )
        }
        val files = snapshot.notes.flatMap { it.note.attachmentNames() }.distinct()
        val known = snapshot.attachments.associateBy { it.kind to it.name }
        progress(BackupProgress(0, files.size))
        val databaseFile = temp.newFile()
        val part =
            File(target.absoluteFile.parentFile, ".${target.name}.${newSyncId().take(8)}.tmp")
        try {
            AndroidDatabase.write(databaseFile, snapshot)
            val zip = ZipFile(part, password.takeIf { it.isNotEmpty() }?.toCharArray())
            val parameters = parameters(encrypted = password.isNotEmpty())
            zip.addFile(databaseFile, parameters.named(AndroidDatabase.FILE_NAME))
            appearance()?.toByteArray()?.let { bytes ->
                zip.addStream(
                    ByteArrayInputStream(bytes),
                    parameters.named(APPEARANCE_FILE_NAME, bytes.size.toLong()),
                )
            }
            var missing = 0
            files.forEachIndexed { index, (kind, name) ->
                val size = known[kind to name]?.size ?: attachments.infoOrNull(kind, name)?.size
                if (size == null || !attachments.addTo(zip, parameters, kind, name, size)) missing++
                progress(BackupProgress(index + 1, files.size))
            }
            zip.close()
            verify(part, password, databaseFile)
            moveInPlace(part, target)
            return BackupStats(snapshot.notes.size, files.size - missing, missing)
        } catch (e: ZipException) {
            throw IOException("The backup could not be written: ${e.message}", e)
        } finally {
            Files.deleteIfExists(databaseFile.toPath())
            Files.deleteIfExists(part.toPath())
        }
    }

    private fun parameters(encrypted: Boolean) =
        ZipParameters().apply {
            // As Android: the attachments are compressed already (images, recordings)
            compressionMethod = CompressionMethod.STORE
            compressionLevel = CompressionLevel.NO_COMPRESSION
            isEncryptFiles = encrypted
            if (encrypted) encryptionMethod = EncryptionMethod.AES
        }

    private fun ZipParameters.named(name: String, size: Long? = null) =
        ZipParameters(this).apply {
            fileNameInZip = name
            // Asked by zip4j for a stream stored without compression
            if (size != null) entrySize = size
        }

    private fun AttachmentStore.infoOrNull(kind: AttachmentKind, name: String) =
        if (AttachmentStore.isSafeName(name)) info(kind, name) else null

    /** Adds the file of an attachment to [zip]; `false` if this computer doesn't have it. */
    private fun AttachmentStore.addTo(
        zip: ZipFile,
        parameters: ZipParameters,
        kind: AttachmentKind,
        name: String,
        size: Long,
    ): Boolean =
        try {
            open(kind, name).use { content ->
                zip.addStream(content, parameters.named("${kind.backupFolder}/$name", size))
            }
            true
        } catch (_: FileNotFoundException) {
            // Still expected from another device, or lost: the backup is made without it
            AppLog.warning("Sauvegarde : pièce jointe absente de cet ordinateur ($kind)")
            false
        }

    /** Reads the backup just written back: a whole ZIP, whose database is the one written. */
    private fun verify(zipFile: File, password: String, databaseFile: File) {
        val zip = ZipFile(zipFile, password.takeIf { it.isNotEmpty() }?.toCharArray())
        zip.use {
            if (!it.isValidZipFile) throw IOException("The backup written is not a valid ZIP")
            val header =
                it.getFileHeader(AndroidDatabase.FILE_NAME)
                    ?: throw IOException("The backup written has no database")
            val same =
                it.getInputStream(header).use { written ->
                    databaseFile.inputStream().use { original -> sameContent(written, original) }
                }
            if (!same) throw IOException("The database of the backup written can't be read back")
        }
    }

    private fun sameContent(a: InputStream, b: InputStream): Boolean {
        val bufferA = ByteArray(BUFFER_BYTES)
        val bufferB = ByteArray(BUFFER_BYTES)
        while (true) {
            val read = a.readNBytes(bufferA, 0, BUFFER_BYTES)
            if (b.readNBytes(bufferB, 0, BUFFER_BYTES) != read) return false
            if (read == 0) return true
            if (!bufferA.copyOf(read).contentEquals(bufferB.copyOf(read))) return false
        }
    }

    // --- Restore ---

    /**
     * Whether the backup [zipFile] asks for a password.
     *
     * @throws InvalidBackupException if it is not a ZIP
     */
    fun isEncrypted(zipFile: File): Boolean =
        try {
            ZipFile(zipFile).use { zip ->
                if (!zip.isValidZipFile) throw InvalidBackupException("Not a ZIP: ${zipFile.name}")
                zip.isEncrypted
            }
        } catch (e: ZipException) {
            throw InvalidBackupException("Not a ZIP: ${zipFile.name}", e)
        }

    /**
     * Restores the backup [zipFile] (made by Notes Android or by this app): its notes are added to
     * those of this computer, nothing is replaced nor deleted.
     *
     * @param checkDuplicates leaves out the notes this computer has already, with all the same
     *   contents
     * @return what was done, and the theme of the backup (`appearance.json`) if it has one
     * @throws WrongBackupPasswordException if [password] doesn't open it
     * @throws InvalidBackupException if it is not a backup of Notes
     */
    fun restore(
        zipFile: File,
        password: String = "",
        checkDuplicates: Boolean = true,
        progress: (BackupProgress) -> Unit = {},
    ): Pair<NotesImportResult, String?> {
        val databaseFile = temp.newFile()
        try {
            ZipFile(zipFile).use { zip ->
                if (!zip.isValidZipFile) throw InvalidBackupException("Not a ZIP: ${zipFile.name}")
                if (zip.isEncrypted) zip.setPassword(password.toCharArray())
                val header =
                    zip.getFileHeader(AndroidDatabase.FILE_NAME)
                        ?: throw InvalidBackupException("No database in the backup")
                zip.getInputStream(header).use { content ->
                    databaseFile.outputStream().use { content.copyTo(it) }
                }
                val content = AndroidDatabase.read(databaseFile)
                val appearance = readAppearance(zip)
                val result =
                    NotesRestore(storage)
                        .restore(
                            content,
                            checkDuplicates,
                            progress,
                            ZipAttachments(zip),
                        )
                return result to appearance
            }
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongBackupPasswordException(e)
            throw InvalidBackupException("The backup can't be read: ${e.message}", e)
        } finally {
            Files.deleteIfExists(databaseFile.toPath())
            // SQLite may leave its journal next to the database it read
            databaseFile.parentFile
                ?.listFiles { file -> file.name.startsWith(databaseFile.name) }
                ?.forEach { it.delete() }
        }
    }

    /**
     * Restores a bare database of Notes Android (the "raw database" its crash screen exports):
     * notes and labels, without the files of the attachments.
     */
    fun restoreDatabase(databaseFile: File, checkDuplicates: Boolean = true): NotesImportResult {
        val copy = temp.newFile()
        try {
            // Never opened where it is: SQLite would write next to the file of the user
            databaseFile.copyTo(copy, overwrite = true)
            return NotesRestore(storage)
                .restore(AndroidDatabase.read(copy), checkDuplicates, {}, AttachmentSource.None)
        } finally {
            copy.parentFile
                ?.listFiles { file -> file.name.startsWith(copy.name) }
                ?.forEach { it.delete() }
        }
    }

    private fun readAppearance(zip: ZipFile): String? =
        try {
            zip.getFileHeader(APPEARANCE_FILE_NAME)
                ?.takeIf { it.uncompressedSize <= MAX_APPEARANCE_BYTES }
                ?.let { header ->
                    zip.getInputStream(header).use { it.readBytes().decodeToString() }
                }
        } catch (e: IOException) {
            AppLog.warning("Thème de la sauvegarde illisible : ${e.message}")
            null
        }

    /** The files of the attachments of a backup: the entries `Images/<name>`… of its ZIP. */
    private class ZipAttachments(private val zip: ZipFile) : AttachmentSource {
        override fun open(kind: AttachmentKind, name: String): InputStream? =
            zip.getFileHeader("${kind.backupFolder}/$name")
                ?.takeIf { !it.isDirectory }
                ?.let { zip.getInputStream(it) }
    }

    private fun moveInPlace(part: File, target: File) {
        try {
            Files.move(
                part.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        /** Entry of the ZIP with the theme and the accent (absent from older backups). */
        const val APPEARANCE_FILE_NAME = "appearance.json"
        private const val MAX_APPEARANCE_BYTES = 64 * 1024
        private const val BUFFER_BYTES = 64 * 1024
    }
}

/** Where the files of the attachments of the notes being restored or imported come from. */
fun interface AttachmentSource {
    /** The content of the file [name] of an attachment, `null` if the source doesn't have it. */
    fun open(kind: AttachmentKind, name: String): InputStream?

    companion object {
        /** No file comes with the notes (a bare database, JSON or text files). */
        val None = AttachmentSource { _, _ -> null }
    }
}

/**
 * Adds notes read from a backup or from another app to those of this computer, as the restore of
 * Notes Android does (`CommonDao.importBackup`): nothing is replaced nor deleted.
 *
 * **Identities** (what makes a note the same note on every device, sous-étapes 03 and 06): a note
 * of a backup keeps the identity it has there when this computer doesn't know it (no note with it,
 * no trace of its deletion): restored on a computer made anew, the notes are still the same notes
 * for the phone, the next synchronisation finds them equal instead of doubling them. A note whose
 * identity this computer knows (the note is here, changed or not, or was deleted here) is restored
 * as another note, with a new identity: it never writes over a note, and never brings back under
 * its old identity a note that the devices agreed to delete. A restore is a change made on this
 * computer: the notes added go to the paired devices as any new note; nothing is deleted there.
 *
 * **Files**: a note that keeps its identity keeps the names of its files (the same on every device)
 * when this computer has no file of these names; else, and for every note restored as another one,
 * each file gets a new name: two notes never share a file.
 *
 * **Documents** (`archive/document-scanning`, sous-étape 07): a document is restored as a note is,
 * with its pages and their files (the photo, the page made from it, the imported PDF, the file of
 * the text read), which are attachments like the others: same identities, same names of files, same
 * copies. A document this computer knows is never changed: the one of the backup is added as
 * another document, with files of its own. The text of its pages is indexed for the search.
 */
class NotesRestore(private val storage: NotesStorage) {
    private val database = storage.database
    private val attachments = storage.attachments

    fun restore(
        content: BackupContent,
        checkDuplicates: Boolean,
        progress: (BackupProgress) -> Unit,
        source: AttachmentSource,
    ): NotesImportResult {
        // The files written by this restore: those no note has at the end are deleted
        val created = ArrayList<Pair<AttachmentKind, String>>()
        try {
            val keptIds = database.readBlocking {
                val kept = HashSet<String>()
                for (note in content.notes) {
                    val id = note.syncId ?: continue
                    if (id.isSyncId() && note(id) == null && deletedNote(id) == null) {
                        kept.add(id)
                    }
                }
                kept
            }
            // (a file that two pages of a document name is restored once)
            val total =
                content.notes.sumOf { backup ->
                    val note = backup.note
                    note.images.size +
                        note.files.size +
                        note.audios.size +
                        note.pages.attachmentKeys().distinct().size
                }
            var done = 0
            progress(BackupProgress(0, total))
            val taken = HashSet<String>()
            var prepared =
                content.notes.map { backup ->
                    // Two notes of a backup never have the same identity; if they did, one keeps it
                    val keepsIdentity = backup.syncId in keptIds && taken.add(backup.syncId!!)
                    val note =
                        backup.note.withFiles { kind, name ->
                            val restored = restoreFile(kind, name, keepsIdentity, source, created)
                            progress(BackupProgress(++done, total))
                            restored
                        }
                    val id = if (keepsIdentity) backup.syncId!! else newSyncId()
                    Prepared(backup, note, id, keepsIdentity)
                }
            val duplicates = if (checkDuplicates) NoteDuplicates(storage) else null
            var corrupted = content.corrupted
            var skipped = 0
            var inserted = 0
            // The files of the texts of the pages of the documents written
            val textFiles = LinkedHashSet<String>()
            while (true) {
                // The identities are decided in the transaction that writes: a note that came
                // under one of them while the files were restored (the synchronisation doesn't
                // wait for a restore) is never written over
                val known = database.writeBlocking {
                    val known =
                        prepared
                            .filter { it.keepsIdentity }
                            .filter { note(it.id) != null || deletedNote(it.id) != null }
                            .mapTo(HashSet()) { it.id }
                    if (known.isNotEmpty()) return@writeBlocking known
                    duplicates?.load(allNotes())
                    // The notes of the backup by their id there, for the links between them:
                    // the note restored, or the note of this computer it duplicates
                    val finalIds = HashMap<Long, String>()
                    val toWrite = ArrayList<Prepared>()
                    for (item in prepared) {
                        val duplicate = duplicates?.claim(item.note)
                        if (duplicate != null) {
                            finalIds[item.backup.originalId] = duplicate
                            skipped++
                        } else {
                            finalIds[item.backup.originalId] = item.id
                            toWrite.add(item)
                        }
                    }
                    for (item in toWrite) {
                        try {
                            putNote(item.id, item.note.withLinks { finalIds[it] })
                            inserted++
                            textFiles += item.note.pages.textFiles()
                        } catch (e: IllegalArgumentException) {
                            AppLog.warning("Note de la sauvegarde non restaurée : ${e.message}")
                            corrupted++
                        }
                    }
                    // After the notes: a restore that fails before leaves no label without
                    // notes. Shown in the order of the backup (the highest order first, then
                    // by text), above the labels of this computer: the last one shown is added
                    // first
                    val knownLabels = labels().mapTo(HashSet()) { it.value }
                    val shown =
                        content.labels.sortedWith(
                            compareByDescending<BackupLabel> { it.order }.thenBy { it.value }
                        )
                    for (label in shown.asReversed()) {
                        if (label.value in knownLabels) continue
                        val id =
                            label.syncId?.takeIf {
                                it.isSyncId() && labelById(it) == null && deletedLabel(it) == null
                            }
                        if (id != null) addLabel(label.value, id) else addLabel(label.value)
                    }
                    emptySet()
                }
                if (known.isEmpty()) break
                // Known since: restored as other notes, each with files of its own
                prepared = prepared.map { item ->
                    if (item.keepsIdentity && item.id in known) another(item, created) else item
                }
            }
            // The text of the pages of the documents restored is searched as soon as they are there
            indexPageTexts(textFiles)
            return NotesImportResult(inserted, skipped, corrupted)
        } finally {
            deleteUnreferenced(created)
        }
    }

    /**
     * The files of the texts of the pages just restored, read into the index of the search. A
     * restore that could not do it is still a restore: the index is completed at the next start.
     */
    private fun indexPageTexts(names: Collection<String>) {
        for (name in names) {
            try {
                storage.pageTexts.index(name)
            } catch (e: RuntimeException) {
                // Never the error itself: it may quote the text
                AppLog.warning("Texte d'une page restaurée non indexé (${e::class.simpleName})")
            }
        }
    }

    private class Prepared(
        val backup: BackupNote,
        val note: Note,
        val id: String,
        val keepsIdentity: Boolean,
    )

    /**
     * [item], which was to keep its identity, as another note: a new identity, and a copy of its
     * own of each of its files (the note that has its identity now names the same files).
     */
    private fun another(
        item: Prepared,
        created: MutableList<Pair<AttachmentKind, String>>,
    ): Prepared {
        val note =
            item.note.withFiles { kind, name ->
                val copy = AttachmentStore.newAttachmentName(name.substringAfterLast('.', ""))
                try {
                    attachments.copy(kind, name, copy)?.let {
                        created.add(kind to copy)
                        copy
                    }
                } catch (e: IOException) {
                    AppLog.warning("Pièce jointe non copiée : ${e.message}")
                    null
                }
            }
        return Prepared(item.backup, note, newSyncId(), keepsIdentity = false)
    }

    /**
     * The name on this computer of the file [name] of a restored note, `null` if the note loses it:
     * its name is not a plain file name (it could name any file), or neither the backup nor this
     * computer has the file.
     */
    private fun restoreFile(
        kind: AttachmentKind,
        name: String,
        keepsIdentity: Boolean,
        source: AttachmentSource,
        created: MutableList<Pair<AttachmentKind, String>>,
    ): String? {
        if (!AttachmentStore.isSafeName(name)) {
            AppLog.warning("Pièce jointe non restaurée : son nom n'est pas un nom de fichier")
            return null
        }
        val exists = attachments.exists(kind, name)
        val content =
            try {
                source.open(kind, name)
            } catch (e: IOException) {
                AppLog.warning("Pièce jointe de la sauvegarde illisible : ${e.message}")
                null
            }
        if (content == null) {
            // Missing from the backup: kept only if its file is here (a backup restored where it
            // was made). The note it belongs to keeps it; another note gets its own copy
            if (!exists) return null
            if (keepsIdentity) return name
            val copy = AttachmentStore.newAttachmentName(name.substringAfterLast('.', ""))
            return try {
                attachments.copy(kind, name, copy)?.let {
                    created.add(kind to copy)
                    copy
                }
            } catch (e: IOException) {
                AppLog.warning("Pièce jointe non copiée : ${e.message}")
                null
            }
        }
        val target =
            if (keepsIdentity && !exists) name
            else AttachmentStore.newAttachmentName(name.substringAfterLast('.', ""))
        return try {
            content.use { attachments.add(kind, target, it) }
            created.add(kind to target)
            target
        } catch (e: IOException) {
            AppLog.warning("Pièce jointe de la sauvegarde non restaurée : ${e.message}")
            attachments.delete(kind, target)
            null
        }
    }

    private fun deleteUnreferenced(created: List<Pair<AttachmentKind, String>>) {
        if (created.isEmpty()) return
        try {
            val referenced = database.readBlocking { referencedAttachments() }
            created
                .filter { it !in referenced }
                .forEach { (kind, name) -> attachments.delete(kind, name) }
        } catch (e: IllegalStateException) {
            // The database closed meanwhile: the files unused are deleted later (deleteUnused)
            AppLog.warning("Pièces jointes inutilisées non supprimées : ${e.message}")
        }
    }
}

/**
 * This note with the file of each attachment renamed by [rename] (kind and name of the file), an
 * attachment for which it gives `null` being left out. The files of the pages of a document are
 * renamed too ([withFilesRenamed]: a page keeps what is left of its files, and goes only when
 * nothing of it is left to show).
 */
internal fun Note.withFiles(rename: (AttachmentKind, String) -> String?): Note {
    if (images.isEmpty() && files.isEmpty() && audios.isEmpty() && pages.isEmpty()) return this
    fun List<NoteFile>.renamed(kind: AttachmentKind) = mapNotNull { file ->
        rename(kind, file.localName)?.let { file.copy(localName = it) }
    }
    return copy(
        images = images.renamed(AttachmentKind.IMAGE),
        files = files.renamed(AttachmentKind.FILE),
        audios =
            audios.mapNotNull { audio: NoteAudio ->
                rename(AttachmentKind.AUDIO, audio.name)?.let { audio.copy(name = it) }
            },
        pages = pages.withFilesRenamed(rename),
    )
}
