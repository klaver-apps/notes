package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.DeletedLabel
import com.klaver.notes.desktop.data.DeletedNote
import com.klaver.notes.desktop.data.Sql
import com.klaver.notes.desktop.data.StoredAttachment
import com.klaver.notes.desktop.data.StoredLabel
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.data.isSyncId
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.model.normalized
import com.klaver.notes.shared.model.storedLayout
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.sql.ResultSet
import java.sql.SQLException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** The file is not the database of a backup of Notes. */
class InvalidBackupException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * A note of the database of a backup.
 *
 * @property originalId its id in this database (`BaseNote.id`): the links between notes of the
 *   backup name their note by it (`note://12/NOTE`), the restore gives them the identity of the
 *   note restored
 * @property syncId its identity on every device (`NoteSync.syncId`), `null` in a backup made before
 *   the synchronisation existed, or when it can't be read
 */
data class BackupNote(val originalId: Long, val syncId: String?, val note: Note)

/** A label of the database of a backup, with its identity on every device if it has one. */
data class BackupLabel(val value: String, val order: Int, val syncId: String?)

/**
 * What the database of a backup holds.
 *
 * @property corrupted the notes that could not be read (left out, counted)
 * @property documentsLeftOut the documents of the backup, left out for now (see
 *   [AndroidDatabase.read])
 */
data class BackupContent(
    val notes: List<BackupNote>,
    val labels: List<BackupLabel>,
    val corrupted: Int,
    val documentsLeftOut: Int = 0,
)

/**
 * What a backup made by this computer holds: every note (the hidden ones too, as in a backup of
 * Notes Android, which is a copy of its database), every label, and what the synchronisation keeps
 * next to them (identities, traces of what was deleted, counter of changes).
 */
data class BackupSnapshot(
    val notes: List<StoredNote>,
    val labels: List<StoredLabel>,
    val deletedNotes: List<DeletedNote> = emptyList(),
    val deletedLabels: List<DeletedLabel> = emptyList(),
    val revision: Long = 0,
    val databaseId: String = "",
    val attachments: List<StoredAttachment> = emptyList(),
)

/** The folder of the files of the attachments of this kind, in Notes Android and in its backups. */
val AttachmentKind.backupFolder: String
    get() =
        when (this) {
            AttachmentKind.IMAGE -> "Images"
            AttachmentKind.FILE -> "Files"
            AttachmentKind.AUDIO -> "Audios"
        }

/**
 * The database of Notes Android (Room, `NotesDatabase`), as its backups hold it: a plain SQLite
 * file named [FILE_NAME] with the notes (`BaseNote`), the labels (`Label`) and the tables of the
 * synchronisation (`NoteSync`, `LabelSync`…, sous-étape 03).
 *
 * [read] reads the database of any version of Notes Android (and of NotallyX and Notally before
 * it): a column that an older version didn't have is read as its default, as the restore of Android
 * does (`readBaseNotes`). [write] writes the database of the version [VERSION], table for table
 * what Room makes: a backup of this computer is restored by Notes Android as one of its own.
 */
object AndroidDatabase {
    /** Name of the database in a backup: inherited from NotallyX, never renamed (`AGENTS.md`). */
    const val FILE_NAME = "NotallyDatabase"

    /** The version of the database of Notes Android that [write] writes. */
    const val VERSION = 16

    /** What Room checks when it opens a database of [VERSION] (`android/schemas/…/16.json`). */
    const val IDENTITY_HASH = "91a89fd3ac6705f5662f0671bc9d1c64"

    /** The tables and indexes of [VERSION], as Room creates them. */
    internal val SCHEMA =
        listOf(
            "CREATE TABLE IF NOT EXISTS `BaseNote` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `folder` TEXT NOT NULL, `color` TEXT NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `modifiedTimestamp` INTEGER NOT NULL, `labels` TEXT NOT NULL, `body` TEXT NOT NULL, `spans` TEXT NOT NULL, `items` TEXT NOT NULL, `images` TEXT NOT NULL, `files` TEXT NOT NULL, `audios` TEXT NOT NULL, `reminders` TEXT NOT NULL, `viewMode` TEXT NOT NULL, `isPinnedToStatus` INTEGER NOT NULL, `hidden` INTEGER NOT NULL, `pages` TEXT NOT NULL DEFAULT '[]')",
            "CREATE INDEX IF NOT EXISTS `index_BaseNote_id_folder_pinned_timestamp_labels` ON `BaseNote` (`id`, `folder`, `pinned`, `timestamp`, `labels`)",
            "CREATE TABLE IF NOT EXISTS `Label` (`value` TEXT NOT NULL, `order` INTEGER NOT NULL, PRIMARY KEY(`value`))",
            "CREATE TABLE IF NOT EXISTS `NoteSync` (`noteId` INTEGER NOT NULL, `syncId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`noteId`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_NoteSync_syncId` ON `NoteSync` (`syncId`)",
            "CREATE INDEX IF NOT EXISTS `index_NoteSync_revision` ON `NoteSync` (`revision`)",
            "CREATE TABLE IF NOT EXISTS `DeletedNote` (`syncId` TEXT NOT NULL, `noteId` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `deletedTimestamp` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`syncId`))",
            "CREATE INDEX IF NOT EXISTS `index_DeletedNote_revision` ON `DeletedNote` (`revision`)",
            "CREATE INDEX IF NOT EXISTS `index_DeletedNote_noteId` ON `DeletedNote` (`noteId`)",
            "CREATE TABLE IF NOT EXISTS `LabelSync` (`value` TEXT NOT NULL, `syncId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`value`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_LabelSync_syncId` ON `LabelSync` (`syncId`)",
            "CREATE INDEX IF NOT EXISTS `index_LabelSync_revision` ON `LabelSync` (`revision`)",
            "CREATE TABLE IF NOT EXISTS `DeletedLabel` (`syncId` TEXT NOT NULL, `value` TEXT NOT NULL, `revision` INTEGER NOT NULL, `deletedTimestamp` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`syncId`))",
            "CREATE INDEX IF NOT EXISTS `index_DeletedLabel_revision` ON `DeletedLabel` (`revision`)",
            "CREATE TABLE IF NOT EXISTS `SyncState` (`id` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `remoteOrigin` TEXT, `databaseId` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `AttachmentHash` (`subfolder` TEXT NOT NULL, `name` TEXT NOT NULL, `sha256` TEXT NOT NULL, `size` INTEGER NOT NULL, `lastModified` INTEGER NOT NULL, PRIMARY KEY(`subfolder`, `name`))",
            "CREATE INDEX IF NOT EXISTS `index_AttachmentHash_sha256` ON `AttachmentHash` (`sha256`)",
            "CREATE TABLE IF NOT EXISTS `SyncDevice` (`device` TEXT NOT NULL, `databaseId` TEXT, `receivedRevision` INTEGER NOT NULL, `acknowledgedRevision` INTEGER NOT NULL, `lastSyncTimestamp` INTEGER, `labelsBase` TEXT, `sentRevision` INTEGER, `seenRevision` INTEGER, PRIMARY KEY(`device`))",
            "CREATE TABLE IF NOT EXISTS `SyncNoteBase` (`device` TEXT NOT NULL, `syncId` TEXT NOT NULL, `content` TEXT NOT NULL, PRIMARY KEY(`device`, `syncId`))",
            "CREATE TABLE IF NOT EXISTS `PendingAttachment` (`subfolder` TEXT NOT NULL, `name` TEXT NOT NULL, `sha256` TEXT NOT NULL, `size` INTEGER NOT NULL, PRIMARY KEY(`subfolder`, `name`))",
            "CREATE TABLE IF NOT EXISTS `PageTextIndex` (`name` TEXT NOT NULL, `page` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`name`, `page`))",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        )

    // --- Reading ---

    /**
     * Reads the notes and the labels of the database [file] of a backup.
     *
     * @throws InvalidBackupException if [file] is not a database of Notes that can be read (not an
     *   SQLite file, encrypted, without its table of notes)
     */
    fun read(file: File): BackupContent {
        val sql =
            try {
                Sql.openPlain(file)
            } catch (e: SQLException) {
                throw InvalidBackupException("Not a database: ${file.name}", e)
            }
        try {
            return sql.use { read(it) }
        } catch (e: SQLException) {
            throw InvalidBackupException("The database of the backup can't be read", e)
        }
    }

    private fun read(sql: Sql): BackupContent {
        val columns = sql.columns("BaseNote")
        if (columns.isEmpty()) throw InvalidBackupException("No table of notes in the backup")
        val charset = sql.charset()
        val noteIds = sql.syncIds("NoteSync", "noteId") { it.getLong(1) }
        val labelIds = sql.syncIds("LabelSync", "value") { it.getString(1) }

        val labelColumns = sql.columns("Label")
        val labels =
            if ("value" !in labelColumns) emptyList()
            else
                sql.query("SELECT * FROM `Label`") { row ->
                        val value = row.getString("value")
                        val order = if ("order" in labelColumns) row.getInt("order") else 0
                        value?.let { BackupLabel(it, order, labelIds[it]) }
                    }
                    .filterNotNull()

        // The body as bytes, decoded here: SQLite ends a text at its first NUL character
        val selection =
            columns.joinToString(", ") { column ->
                if (column == "body") "CAST(`body` AS BLOB) AS `body`" else "`$column`"
            }
        var corrupted = 0
        val notes =
            sql.query("SELECT $selection FROM `BaseNote`") { row ->
                    try {
                        val id = row.getLong("id")
                        BackupNote(id, noteIds[id], row.toNote(columns, charset))
                    } catch (e: IllegalArgumentException) {
                        // Never the content of the note in the log
                        AppLog.warning("Note de la sauvegarde illisible : ${e.message}")
                        corrupted++
                        null
                    }
                }
                .filterNotNull()
        // Until the backups hold the documents whole, with the files of their pages (sous-étape 07
        // of feat/document-scanning): a document is left out, counted, rather than restored
        // without its pages. The backup itself is not changed
        val restored = notes.filter { it.note.type != NoteType.DOCUMENT }
        val documents = notes.size - restored.size
        if (documents > 0) AppLog.warning("Documents de la sauvegarde laissés de côté : $documents")
        return BackupContent(restored, labels, corrupted, documents)
    }

    private fun Sql.columns(table: String): Set<String> =
        query("PRAGMA table_info(`$table`)") { it.getString("name") }.toSet()

    /** The charset of the texts of the database, as SQLite gives them as bytes. */
    private fun Sql.charset(): Charset =
        when (queryOne("PRAGMA encoding") { it.getString(1) }) {
            "UTF-16le" -> Charsets.UTF_16LE
            "UTF-16be" -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }

    /**
     * The identities of [table] by the [key] of what they name; empty if the backup has none (made
     * before they existed) or if they can't be read: the notes are restored all the same.
     */
    private fun <K> Sql.syncIds(
        table: String,
        key: String,
        readKey: (ResultSet) -> K,
    ): Map<K, String> =
        try {
            if (columns(table).isEmpty()) emptyMap()
            else
                query("SELECT `$key`, `syncId` FROM `$table`") { row ->
                        val id = row.getString(2)
                        val named = readKey(row)
                        if (named != null && !row.wasNull() && id != null && id.isSyncId()) {
                            named to id
                        } else null
                    }
                    .filterNotNull()
                    .toMap()
        } catch (e: SQLException) {
            AppLog.warning("Identités de la sauvegarde illisibles ($table) : ${e.message}")
            emptyMap()
        }

    private fun ResultSet.toNote(columns: Set<String>, charset: Charset): Note {
        fun text(column: String): String? = if (column in columns) getString(column) else null
        val pinned =
            when (getInt("pinned")) {
                0 -> false
                1 -> true
                else -> throw IllegalArgumentException("pinned must be 0 or 1")
            }
        val timestamp = getLong("timestamp")
        // Missing, or the text 'timestamp' (read as 0) left by an older migration
        val modified =
            if ("modifiedTimestamp" in columns) getLong("modifiedTimestamp").takeIf { it > 0 }
            else null
        val body = getBytes("body")?.toString(charset).orEmpty()
        val reminders =
            when {
                "reminders" in columns -> AndroidJson.reminders(text("reminders"))
                // Notally kept one reminder
                else -> AndroidJson.legacyReminder(text("reminder"))
            }
        return Note(
            type = enumOr(text("type"), NoteType.NOTE),
            folder = enumOr(text("folder"), NoteFolder.NOTES),
            color = AndroidJson.color(text("color")),
            title = text("title").orEmpty(),
            pinned = pinned,
            timestamp = timestamp,
            modifiedTimestamp = modified ?: timestamp,
            labels = AndroidJson.labels(text("labels")),
            body = body,
            spans = AndroidJson.spans(text("spans")),
            items = AndroidJson.items(text("items")),
            images = AndroidJson.files(text("images")),
            files = AndroidJson.files(text("files")),
            audios = AndroidJson.audios(text("audios")),
            reminders = reminders,
            viewMode = enumOr(text("viewMode"), NoteViewMode.EDIT),
            // A hidden note stays hidden once restored
            hidden = "hidden" in columns && getInt("hidden") == 1,
            pages = if ("pages" in columns) AndroidJson.pages(text("pages")) else emptyList(),
        )
    }

    // --- Writing ---

    /**
     * Writes [snapshot] to the new database [file], as Room makes the database of Notes Android.
     *
     * @return the id each note got in this database (`BaseNote.id`), by its identity
     */
    fun write(file: File, snapshot: BackupSnapshot): Map<String, Long> {
        require(!file.exists() || file.length() == 0L) { "Not a new file: ${file.path}" }
        val notes = snapshot.notes.sortedWith(compareBy({ it.note.timestamp }, { it.id }))
        val ids = notes.withIndex().associate { (index, stored) -> stored.id to index + 1L }
        Sql.openPlain(file).use { sql ->
            sql.transaction {
                SCHEMA.forEach { sql.execute(it) }
                sql.execute(
                    "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, ?)",
                    IDENTITY_HASH,
                )
                for (stored in notes) {
                    val id = ids.getValue(stored.id)
                    sql.insertNote(id, stored.note.withLocalLinks(ids))
                    sql.execute(
                        "INSERT INTO `NoteSync` (`noteId`, `syncId`, `revision`, `origin`) VALUES (?, ?, ?, ?)",
                        id,
                        stored.id,
                        stored.revision,
                        stored.origin,
                    )
                }
                // In the reverse of the order they are shown in (the highest order first, then by
                // text): the restore of Android numbers the labels again in the order of the rows,
                // and shows the last one first
                val shown =
                    snapshot.labels.sortedWith(
                        compareByDescending<StoredLabel> { it.order }.thenBy { it.value }
                    )
                for (label in shown.asReversed()) {
                    sql.execute(
                        "INSERT INTO `Label` (`value`, `order`) VALUES (?, ?)",
                        label.value,
                        label.order,
                    )
                    sql.execute(
                        "INSERT INTO `LabelSync` (`value`, `syncId`, `revision`, `origin`) VALUES (?, ?, ?, ?)",
                        label.value,
                        label.id,
                        label.revision,
                        label.origin,
                    )
                }
                for (deleted in snapshot.deletedNotes) {
                    sql.execute(
                        "INSERT INTO `DeletedNote` (`syncId`, `noteId`, `revision`, `deletedTimestamp`, `origin`) VALUES (?, 0, ?, ?, ?)",
                        deleted.id,
                        deleted.revision,
                        deleted.deletedTimestamp,
                        deleted.origin,
                    )
                }
                for (deleted in snapshot.deletedLabels) {
                    sql.execute(
                        "INSERT INTO `DeletedLabel` (`syncId`, `value`, `revision`, `deletedTimestamp`, `origin`) VALUES (?, ?, ?, ?, ?)",
                        deleted.id,
                        deleted.value,
                        deleted.revision,
                        deleted.deletedTimestamp,
                        deleted.origin,
                    )
                }
                sql.execute(
                    "INSERT INTO `SyncState` (`id`, `revision`, `remoteOrigin`, `databaseId`) VALUES (0, ?, NULL, ?)",
                    snapshot.revision,
                    snapshot.databaseId,
                )
                for (attachment in snapshot.attachments) {
                    sql.execute(
                        "INSERT OR REPLACE INTO `AttachmentHash` (`subfolder`, `name`, `sha256`, `size`, `lastModified`) VALUES (?, ?, ?, ?, 0)",
                        attachment.kind.backupFolder,
                        attachment.name,
                        attachment.sha256,
                        attachment.size,
                    )
                }
            }
            sql.execute("PRAGMA user_version = $VERSION")
        }
        return ids
    }

    private fun Sql.insertNote(id: Long, note: Note) {
        execute(
            "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `modifiedTimestamp`, `labels`, `body`, `spans`, `items`, `images`, `files`, `audios`, `reminders`, `viewMode`, `isPinnedToStatus`, `hidden`, `pages`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)",
            id,
            note.type,
            note.folder,
            note.color,
            note.title,
            note.pinned,
            note.timestamp,
            note.modifiedTimestamp,
            AndroidJson.labelsToJson(note.labels),
            note.body,
            AndroidJson.spansToJson(note.spans),
            AndroidJson.itemsToJson(note.items),
            AndroidJson.filesToJson(note.images),
            AndroidJson.filesToJson(note.files),
            AndroidJson.audiosToJson(note.audios),
            AndroidJson.remindersToJson(note.reminders),
            note.viewMode,
            note.hidden,
            AndroidJson.pagesToJson(note.pages),
        )
    }

    /**
     * The links between notes as Android keeps them: the note of a link by its id in this database
     * when it is in it, else by its identity (which Android opens too).
     */
    private fun Note.withLocalLinks(ids: Map<String, Long>): Note = withLinkTargets { target ->
        ids[target]?.toString()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}

private const val NOTE_URL_PREFIX = "note://"

/**
 * This note with the target of each link to a note (`note://<target>/<type>`) replaced by what
 * [target] gives for it, kept when it gives `null`.
 */
internal fun Note.withLinkTargets(target: (String) -> String?): Note {
    if (spans.none { it.link && it.linkData?.startsWith(NOTE_URL_PREFIX) == true }) return this
    return copy(
        spans =
            spans.map { span ->
                val url = span.linkData
                if (!span.link || url == null || !url.startsWith(NOTE_URL_PREFIX)) return@map span
                val rest = url.removePrefix(NOTE_URL_PREFIX)
                val current = rest.substringBefore("/")
                val replaced = target(current) ?: return@map span
                span.copy(linkData = NOTE_URL_PREFIX + replaced + rest.removePrefix(current))
            }
    )
}

/** As [withLinkTargets], for the links that name their note by its id in a backup of Android. */
internal fun Note.withLinks(identity: (Long) -> String?): Note = withLinkTargets { target ->
    target.toLongOrNull()?.let(identity)
}

/**
 * The JSON of the columns of the database of Notes Android (`Converters.kt`), read with the same
 * tolerance (an element that can't be read is left out, the others are kept) and written with the
 * same properties.
 */
internal object AndroidJson {
    private val json = Json { isLenient = true }

    /**
     * The pages of a document, the JSON of the module shared on both apps (`Converters.pagesToJson`
     * of Android): a page that can't be read is left out, the others are kept.
     */
    fun pages(text: String?): List<NotePage> =
        array(text).orEmpty().mapNotNull { element ->
            try {
                SyncFormat.json.decodeFromJsonElement(NotePage.serializer(), element).takeIf {
                    it.id.isNotEmpty()
                }
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    fun pagesToJson(pages: List<NotePage>): String =
        if (pages.isEmpty()) "[]"
        else SyncFormat.json.encodeToString(ListSerializer(NotePage.serializer()), pages)

    private fun array(text: String?): JsonArray? =
        try {
            text?.let { json.parseToJsonElement(it) as? JsonArray }
        } catch (_: Exception) {
            null
        }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    private fun JsonObject.boolean(name: String): Boolean =
        (this[name] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.content == "true") } ?: false

    private fun JsonObject.long(name: String): Long? =
        (this[name] as? JsonPrimitive)?.let {
            it.longOrNull ?: it.doubleOrNull?.toLong() ?: it.content.toLongOrNull()
        }

    private fun <T : Any> JsonArray.objects(read: (JsonObject) -> T?): List<T> = mapNotNull {
        try {
            (it as? JsonObject)?.let(read)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** `#RRGGBB`, `#AARRGGBB`, the name of a colour of an older version, else the default. */
    fun color(value: String?): String {
        if (value == null) return Note.COLOR_DEFAULT
        if (HEX_COLOR.matches(value)) return value
        return NoteColor.entries.firstOrNull { it.name == value }?.light ?: Note.COLOR_DEFAULT
    }

    private val HEX_COLOR = Regex("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")

    fun labels(text: String?): List<String> =
        array(text)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            ?: emptyList()

    fun spans(text: String?): List<NoteSpan> =
        array(text)?.objects { span ->
            NoteSpan(
                start = span.long("start")?.toInt() ?: return@objects null,
                end = span.long("end")?.toInt() ?: return@objects null,
                bold = span.boolean("bold"),
                link = span.boolean("link"),
                linkData = span.string("linkData"),
                italic = span.boolean("italic"),
                monospace = span.boolean("monospace"),
                strikethrough = span.boolean("strikethrough"),
            )
        } ?: emptyList()

    /**
     * The items in the order of the list. In the database of Android, the checked tasks can be
     * after all the others (setting "checked items at the bottom"); their `order` tells where they
     * are in the list. Orders missing or shared by several items are not used (as the conversion of
     * Android for the synchronisation, `BaseNote.toNote`).
     */
    fun items(text: String?): List<NoteItem> {
        val read =
            array(text)?.objects { item ->
                item.long("order")?.toInt() to
                    NoteItem(
                        body = item.string("body").orEmpty(),
                        checked = item.boolean("checked"),
                        isChild = item.boolean("isChild"),
                        checkedTimestamp = item.long("checkedTimestamp"),
                        collapsed = item.boolean("collapsed"),
                        startedTimestamp = item.long("startedTimestamp"),
                    )
            } ?: return emptyList()
        val groups = ArrayList<MutableList<Pair<Int?, NoteItem>>>()
        for (item in read) {
            if (item.second.isChild && groups.isNotEmpty()) groups.last().add(item)
            else groups.add(arrayListOf(item))
        }
        val orders = read.map { it.first }
        val ordered =
            if (orders.any { it == null } || orders.toSet().size != read.size) groups
            else groups.sortedBy { it.first().first }
        return ordered.flatten().map { it.second }.normalized()
    }

    fun files(text: String?): List<NoteFile> =
        array(text)?.objects { file ->
            val localName = file.string("localName") ?: file.string("name") ?: return@objects null
            NoteFile(
                localName = localName,
                originalName = file.string("originalName") ?: localName.substringAfterLast("/"),
                mimeType = file.string("mimeType") ?: return@objects null,
            )
        } ?: emptyList()

    fun audios(text: String?): List<NoteAudio> =
        array(text)?.objects { audio ->
            NoteAudio(
                name = audio.string("name") ?: return@objects null,
                duration = audio.long("duration"),
                timestamp = audio.long("timestamp") ?: return@objects null,
            )
        } ?: emptyList()

    fun reminders(text: String?): List<NoteReminder> =
        array(text)?.objects { reminder ->
            NoteReminder(
                id = reminder.long("id") ?: return@objects null,
                dateTime = reminder.long("dateTime") ?: return@objects null,
                repetition = repetition(reminder["repetition"]),
            )
        } ?: emptyList()

    /** The repetition of a reminder: an object, or (older versions) its JSON in a string. */
    private fun repetition(element: JsonElement?): NoteRepetition? {
        val value =
            when (element) {
                is JsonObject -> element
                is JsonPrimitive ->
                    if (element is JsonNull) return null
                    else
                        try {
                            json.parseToJsonElement(element.content) as? JsonObject
                        } catch (_: Exception) {
                            null
                        }
                else -> return null
            }
        // As Android: a repetition that can't be read is "every day"
        val fallback = NoteRepetition(1, RepetitionUnit.DAYS)
        if (value == null) return fallback
        val unit =
            RepetitionUnit.entries.firstOrNull { it.name == value.string("unit") }
                ?: return fallback
        val count = value.long("value")?.toInt() ?: return fallback
        val occurrence = value.long("occurrence")?.toInt()
        val dayOfWeek = value.long("dayOfWeek")?.toInt()
        val custom = occurrence in setOf(-1, 1, 2, 3, 4) && dayOfWeek in 1..7
        return NoteRepetition(
            count.coerceAtLeast(1),
            unit,
            occurrence.takeIf { custom },
            dayOfWeek.takeIf { custom },
        )
    }

    /**
     * The one reminder Notally kept (`{"timestamp": …, "frequency": "DAILY" | "MONTHLY"}`), as
     * Android reads it (`toNotesReminder`).
     */
    fun legacyReminder(text: String?): List<NoteReminder> {
        val reminder =
            try {
                text?.let { json.parseToJsonElement(it) as? JsonObject }
            } catch (_: Exception) {
                null
            } ?: return emptyList()
        val date = reminder.long("timestamp") ?: return emptyList()
        val repetition =
            when (reminder.string("frequency")) {
                "DAILY" -> NoteRepetition(1, RepetitionUnit.DAYS)
                "MONTHLY" -> NoteRepetition(1, RepetitionUnit.MONTHS)
                else -> null
            }
        return listOf(NoteReminder(id = 0, dateTime = date, repetition = repetition))
    }

    /** Each label as Android looks for the notes of a label in the column (`jsonEscaped`). */
    fun labelsToJson(labels: List<String>): String =
        labels.joinToString(",", "[", "]") { "\"${jsonEscaped(it)}\"" }

    fun spansToJson(spans: List<NoteSpan>): String = buildJsonArray {
        for (span in spans) {
            add(
                buildJsonObject {
                    put("bold", span.bold)
                    put("link", span.link)
                    span.linkData?.let { put("linkData", it) }
                    put("italic", span.italic)
                    put("monospace", span.monospace)
                    put("strikethrough", span.strikethrough)
                    put("start", span.start)
                    put("end", span.end)
                }
            )
        }
    }
        .encoded()

    /**
     * The items as the editor of Android saves them with its default setting ("checked items at the
     * bottom"): the checked tasks after the others, the `order` of each one telling its place.
     */
    fun itemsToJson(items: List<NoteItem>): String = buildJsonArray {
        for ((order, item) in items.storedLayout(checkedLast = true)) {
            add(
                buildJsonObject {
                    put("body", item.body)
                    put("checked", item.checked)
                    put("isChild", item.isChild)
                    put("order", order)
                    item.checkedTimestamp?.let { put("checkedTimestamp", it) }
                    if (item.collapsed) put("collapsed", true)
                    item.startedTimestamp?.let { put("startedTimestamp", it) }
                }
            )
        }
    }
        .encoded()

    fun filesToJson(files: List<NoteFile>): String = buildJsonArray {
        for (file in files) {
            add(
                buildJsonObject {
                    put("localName", file.localName)
                    put("originalName", file.originalName)
                    put("mimeType", file.mimeType)
                }
            )
        }
    }
        .encoded()

    fun audiosToJson(audios: List<NoteAudio>): String = buildJsonArray {
        for (audio in audios) {
            add(
                buildJsonObject {
                    put("name", audio.name)
                    audio.duration?.let { put("duration", it) }
                    put("timestamp", audio.timestamp)
                }
            )
        }
    }
        .encoded()

    fun remindersToJson(reminders: List<NoteReminder>): String = buildJsonArray {
        for (reminder in reminders) {
            add(
                buildJsonObject {
                    put("id", reminder.id)
                    put("dateTime", reminder.dateTime)
                    reminder.repetition?.let { repetition ->
                        put(
                            "repetition",
                            buildJsonObject {
                                put("value", repetition.value)
                                put("unit", repetition.unit.name)
                                repetition.occurrence?.let { put("occurrence", it) }
                                repetition.dayOfWeek?.let { put("dayOfWeek", it) }
                            },
                        )
                    }
                    put("isNotificationVisible", false)
                }
            )
        }
    }
        .encoded()

    private fun JsonArray.encoded(): String = escapeLoneSurrogates(toString())

    /**
     * [text] as the JSON of Android writes it inside a string, without its quotes (`jsonEscaped`,
     * that is `JSONObject.quote`): `"`, `\` and `/` after a backslash, the control characters as
     * escapes. The same form, character for character: Android looks for the notes of a label by a
     * LIKE of this form on the column.
     */
    fun jsonEscaped(text: String): String =
        escapeLoneSurrogates(
            buildString(text.length + 8) {
                for (char in text) {
                    when (char) {
                        '"',
                        '\\',
                        '/' -> append('\\').append(char)
                        '\t' -> append("\\t")
                        '\b' -> append("\\b")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\u000C' -> append("\\f")
                        else ->
                            if (char.code <= 0x1F) append("\\u%04x".format(char.code))
                            else append(char)
                    }
                }
            }
        )

    /**
     * Each lone surrogate (half of a pair) as a JSON escape: SQLite keeps the text in UTF-8, where
     * it can't be encoded, and the JSON read back would no longer be valid (Android does the same).
     */
    fun escapeLoneSurrogates(text: String): String {
        if (text.none { it.isSurrogate() }) return text
        return buildString(text.length + 16) {
            var index = 0
            while (index < text.length) {
                val char = text[index]
                val pair =
                    char.isHighSurrogate() &&
                        index + 1 < text.length &&
                        text[index + 1].isLowSurrogate()
                when {
                    pair -> {
                        append(char).append(text[index + 1])
                        index += 2
                        continue
                    }
                    char.isSurrogate() -> append("\\u%04x".format(char.code))
                    else -> append(char)
                }
                index++
            }
        }
    }
}
