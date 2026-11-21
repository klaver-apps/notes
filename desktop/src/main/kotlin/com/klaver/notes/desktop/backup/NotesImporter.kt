package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.AttachmentImporter
import com.klaver.notes.desktop.attachments.ImageType
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.desktop.data.newSyncId
import com.klaver.notes.shared.model.DocumentExportText
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.importedFromJson
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.text.parseBodyAndSpansFromHtml
import com.klaver.notes.shared.text.parseBodyAndSpansFromMarkdown
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URLConnection
import java.nio.file.Files
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamException
import javax.xml.stream.XMLStreamReader
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** The apps and the files the notes can be imported from, as Notes Android (`ImportSource`). */
enum class ImportSource {
    /** The ZIP of Google Takeout, "Keep" data. */
    GOOGLE_KEEP,

    /** An ENEX file exported by Evernote. */
    EVERNOTE,

    /** The ZIP backup of Quillpad. */
    QUILLPAD,

    /** Text or Markdown files (or folders of them): one note per file. */
    PLAIN_TEXT,

    /** JSON files exported by Notes (or folders of them): one note per file. */
    JSON;

    /** Whether the source is files or folders (several can be chosen) and not one archive. */
    val takesFolders: Boolean
        get() = this == PLAIN_TEXT || this == JSON
}

/** The file given is not an export of the app chosen. */
class InvalidImportException(val source: ImportSource, message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * The imports of notes from other apps, with the rules of Notes Android (`NotesImporter` and its
 * importers): what each format gives as a note is the same, the HTML and the Markdown are read by
 * the same code (`:shared`, `com.klaver.notes.shared.text`).
 *
 * The notes imported are new notes (new identities); those this computer has already, with all the
 * same contents, are left out. The files of the attachments go from the export to their encrypted
 * files as streams, each under a new name; an attachment whose file is missing from the export, or
 * that is not an image when it should be one, is left out of its note.
 *
 * Every function blocks: call them off the thread of the interface.
 */
class NotesImporter(
    private val storage: NotesStorage,
    private val temp: PrivateTemp,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val attachments = storage.attachments
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        allowTrailingComma = true
    }

    /**
     * Imports the notes of [files], exported by [source].
     *
     * @throws InvalidImportException if a file is not what [source] exports
     */
    fun import(
        source: ImportSource,
        files: List<File>,
        progress: (BackupProgress) -> Unit = {},
    ): NotesImportResult {
        val created = ArrayList<Pair<AttachmentKind, String>>()
        val notes = ArrayList<Note>()
        var corrupted = 0
        // Each note as it is read: its files are stored at once, never kept in memory or in clear
        val collect: (Note, AttachmentSource) -> Unit = { note, filesOfNote ->
            notes.add(note.withFiles { kind, name -> store(kind, name, filesOfNote, created) })
            progress(BackupProgress(notes.size, 0))
        }
        try {
            for (file in files) {
                when (source) {
                    ImportSource.GOOGLE_KEEP -> corrupted += importGoogleKeep(file, collect)
                    ImportSource.QUILLPAD -> importQuillpad(file, collect)
                    ImportSource.EVERNOTE -> importEvernote(file, collect)
                    ImportSource.PLAIN_TEXT -> importTextFiles(file, collect)
                    ImportSource.JSON -> corrupted += importJsonFiles(file, collect)
                }
            }
            val labels = notes.flatMap { it.labels }.distinct().sorted()
            return add(notes, labels, checkDuplicates = true).let {
                it.copy(corrupted = it.corrupted + corrupted)
            }
        } finally {
            deleteUnreferenced(created)
        }
    }

    /**
     * Imports an old backup of Notally in XML (Android: "Restore a backup" with an XML file): notes
     * and labels, without check for duplicates, as Android.
     */
    fun importXmlBackup(file: File): NotesImportResult {
        val (notes, labels) =
            try {
                file.inputStream().use { readXmlBackup(it) }
            } catch (e: XMLStreamException) {
                throw InvalidBackupException("Not an XML backup of notes: ${file.name}", e)
            } catch (e: NumberFormatException) {
                throw InvalidBackupException("Not an XML backup of notes: ${file.name}", e)
            }
        return add(notes, labels, checkDuplicates = false)
    }

    // --- Writing ---

    private fun add(
        notes: List<Note>,
        labels: List<String>,
        checkDuplicates: Boolean,
    ): NotesImportResult {
        val duplicates = if (checkDuplicates) NoteDuplicates(storage) else null
        var inserted = 0
        var skipped = 0
        var corrupted = 0
        storage.database.writeBlocking {
            duplicates?.load(allNotes())
            // Claimed before any note is added: never compared to the notes just imported
            val toWrite = notes.filter { note ->
                (duplicates?.claim(note) == null).also { if (!it) skipped++ }
            }
            for (note in toWrite) {
                try {
                    putNote(newSyncId(), note)
                    inserted++
                } catch (e: IllegalArgumentException) {
                    AppLog.warning("Note importée illisible : ${e.message}")
                    corrupted++
                }
            }
            // After the notes: an import that fails before leaves no label without notes
            labels.forEach { addLabel(it) }
        }
        return NotesImportResult(inserted, skipped, corrupted)
    }

    /**
     * Stores the file [name] of an imported note under a new name; `null` (the note loses it) if
     * the export doesn't have it, or if it should be an image and is not one the apps show.
     */
    private fun store(
        kind: AttachmentKind,
        name: String,
        source: AttachmentSource,
        created: MutableList<Pair<AttachmentKind, String>>,
    ): String? {
        val content =
            try {
                source.open(kind, name)
            } catch (e: IOException) {
                null
            }
        if (content == null) {
            AppLog.warning("Import : pièce jointe absente de l'export ($kind)")
            return null
        }
        return try {
            content.buffered().use { input ->
                val extension =
                    if (kind == AttachmentKind.IMAGE) {
                        input.mark(ImageType.HEADER_BYTES)
                        val header = input.readNBytes(ImageType.HEADER_BYTES)
                        input.reset()
                        // As Android: an image of another format is not shown by the phone
                        (ImageType.of(header) ?: return null).extension
                    } else name.substringAfterLast('/').substringAfterLast('.', "")
                val target = AttachmentStore.newAttachmentName(extension)
                attachments.add(kind, target, input)
                created.add(kind to target)
                target
            }
        } catch (e: IOException) {
            AppLog.warning("Import : pièce jointe non importée (${e.javaClass.simpleName})")
            null
        }
    }

    private fun deleteUnreferenced(created: List<Pair<AttachmentKind, String>>) {
        if (created.isEmpty()) return
        try {
            val referenced = storage.database.readBlocking { referencedAttachments() }
            created
                .filter { it !in referenced }
                .forEach { (kind, name) -> attachments.delete(kind, name) }
        } catch (e: IllegalStateException) {
            AppLog.warning("Pièces jointes inutilisées non supprimées : ${e.message}")
        }
    }

    // --- JSON helpers ---

    private fun JsonObject.text(name: String): String? =
        (this[name] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.flag(name: String): Boolean =
        (this[name] as? JsonPrimitive)?.booleanOrNull ?: false

    private fun JsonObject.number(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.objects(name: String): List<JsonObject> =
        (this[name] as? JsonArray)?.filterIsInstance<JsonObject>() ?: emptyList()

    private fun parseObject(text: String): JsonObject? =
        try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (_: SerializationException) {
            null
        }

    // --- Google Keep ---

    /** The notes of a Takeout ZIP: one JSON file per note, its attachments next to it. */
    private fun importGoogleKeep(file: File, collect: (Note, AttachmentSource) -> Unit): Int {
        var corrupted = 0
        openZip(file, ImportSource.GOOGLE_KEEP).use { zip ->
            val entries =
                zip.entries().asSequence().filter {
                    !it.isDirectory && it.name.endsWith(".json", ignoreCase = true)
                }
            for (entry in entries.toList()) {
                val folder = entry.name.substringBeforeLast('/', "")
                val note =
                    zip.getInputStream(entry)
                        .use { it.readBytes().decodeToString() }
                        .let(::parseObject)
                        ?.let { googleKeepNote(it, folder) }
                if (note == null) {
                    corrupted++
                    continue
                }
                collect(note) { _, name -> zip.open(file, name) }
            }
        }
        return corrupted
    }

    internal fun googleKeepNote(keep: JsonObject, folder: String = ""): Note {
        val (body, spans) =
            parseBodyAndSpansFromHtml(
                keep.text("textContentHtml").orEmpty(),
                paragraphsAsNewLine = true,
                brTagsAsNewLine = true,
            )
        val prefix = if (folder.isEmpty()) "" else "$folder/"
        val files =
            keep.objects("attachments").mapNotNull { attachment ->
                val path = attachment.text("filePath") ?: return@mapNotNull null
                val mimeType = attachment.text("mimetype") ?: return@mapNotNull null
                Triple(prefix + path, path, mimeType)
            }
        val items =
            keep.objects("listContent").map {
                NoteItem(body = it.text("text").orEmpty(), checked = it.flag("isChecked"))
            }
        val now = clock()
        val created = keep.number("createdTimestampUsec")?.div(USEC_PER_MILLI) ?: now
        return Note(
            type = if (items.isNotEmpty()) NoteType.LIST else NoteType.NOTE,
            folder =
                when {
                    keep.flag("isTrashed") -> NoteFolder.DELETED
                    keep.flag("isArchived") -> NoteFolder.ARCHIVED
                    else -> NoteFolder.NOTES
                },
            title = keep.text("title").orEmpty(),
            pinned = keep.flag("isPinned"),
            timestamp = created,
            modifiedTimestamp = keep.number("userEditedTimestampUsec")?.div(USEC_PER_MILLI) ?: now,
            labels = keep.objects("labels").mapNotNull { it.text("name") },
            body = body,
            spans = spans,
            items = items,
            images =
                files
                    .filter { it.third.startsWith("image") }
                    .map { NoteFile(it.first, it.second, it.third) },
            files =
                files
                    .filter { !it.third.startsWith("image") && !it.third.startsWith("audio") }
                    .map { NoteFile(it.first, it.second, it.third) },
            audios =
                files
                    .filter { it.third.startsWith("audio") }
                    .map { NoteAudio(it.first, null, now) },
        )
    }

    // --- Quillpad ---

    /** The notes of a backup of Quillpad: `backup.json`, the attachments under `media/`. */
    private fun importQuillpad(file: File, collect: (Note, AttachmentSource) -> Unit) {
        openZip(file, ImportSource.QUILLPAD).use { zip ->
            val backup =
                zip.getEntry("backup.json")
                    ?.let { entry -> zip.getInputStream(entry).use { it.readBytes() } }
                    ?.decodeToString()
                    ?.let(::parseObject)
                    ?: throw InvalidImportException(
                        ImportSource.QUILLPAD,
                        "No backup.json in the ZIP",
                    )
            val notebooks =
                backup.objects("notebooks").mapNotNull { notebook ->
                    val id = notebook.number("id") ?: return@mapNotNull null
                    notebook.text("name")?.let { id to it }
                }
            for (note in backup.objects("notes")) {
                collect(quillpadNote(note, notebooks.toMap())) { _, name ->
                    zip.open(file, "media/$name") ?: zip.open(file, name)
                }
            }
        }
    }

    internal fun quillpadNote(quillpad: JsonObject, notebooks: Map<Long, String>): Note {
        val isList = quillpad.flag("isList")
        val content = quillpad.text("content")
        val (body, spans) =
            if (!isList && content != null) parseBodyAndSpansFromMarkdown(content)
            else "" to emptyList<NoteSpan>()
        val modified = (quillpad.number("modifiedDate") ?: 0) * MILLIS_PER_SECOND
        val images = ArrayList<NoteFile>()
        val files = ArrayList<NoteFile>()
        val audios = ArrayList<NoteAudio>()
        for (attachment in quillpad.objects("attachments")) {
            val name = attachment.text("fileName") ?: continue
            if (attachment.text("type") == "AUDIO") {
                audios.add(NoteAudio(name, null, modified))
                continue
            }
            val mimeType = URLConnection.guessContentTypeFromName(name)
            val shown = attachment.text("description") ?: name
            if (mimeType?.startsWith("image/") == true) images.add(NoteFile(name, shown, mimeType))
            else files.add(NoteFile(name, shown, mimeType ?: AttachmentImporter.DEFAULT_MIME_TYPE))
        }
        val labels = sortedSetOf<String>()
        quillpad.number("notebookId")?.let { notebooks[it] }?.let(labels::add)
        quillpad.objects("tags").mapNotNullTo(labels) { it.text("name") }
        return Note(
            type = if (isList) NoteType.LIST else NoteType.NOTE,
            folder =
                when {
                    quillpad.flag("isDeleted") -> NoteFolder.DELETED
                    quillpad.flag("isArchived") -> NoteFolder.ARCHIVED
                    else -> NoteFolder.NOTES
                },
            title = quillpad.text("title").orEmpty(),
            pinned = quillpad.flag("isPinned"),
            timestamp = (quillpad.number("creationDate") ?: 0) * MILLIS_PER_SECOND,
            modifiedTimestamp = modified,
            labels = labels.toList(),
            body = body,
            spans = spans,
            items =
                quillpad.objects("taskList").map {
                    NoteItem(body = it.text("content").orEmpty(), checked = it.flag("isDone"))
                },
            images = images,
            files = files,
            audios = audios,
            reminders =
                quillpad.objects("reminders").mapNotNull { reminder ->
                    val id = reminder.number("id") ?: return@mapNotNull null
                    reminder.number("date")?.let { NoteReminder(id, it) }
                },
        )
    }

    /**
     * The content of the entry [name] of this ZIP, `null` if it has none. Some apps write ZIPs
     * whose directory doesn't tell where an entry is (Quillpad writes its media as a stream): the
     * entry is then looked for by reading the ZIP from its start, as Android reads it.
     */
    private fun ZipFile.open(file: File, name: String): InputStream? {
        val entry = getEntry(name) ?: return null
        if (entry.isDirectory) return null
        try {
            val content = getInputStream(entry).buffered()
            // The place of the entry is only checked when it is read
            content.mark(1)
            content.read()
            content.reset()
            return content
        } catch (_: IOException) {
            val stream = ZipInputStream(file.inputStream().buffered())
            try {
                while (true) {
                    val next = stream.nextEntry ?: break
                    if (next.name == name) return stream
                }
            } catch (e: IOException) {
                AppLog.warning("Import : archive illisible (${e.javaClass.simpleName})")
            }
            stream.close()
            return null
        }
    }

    private fun openZip(file: File, source: ImportSource): ZipFile =
        try {
            ZipFile(file)
        } catch (e: ZipException) {
            throw InvalidImportException(source, "Not a ZIP: ${file.name}", e)
        }

    // --- Evernote ---

    /**
     * The notes of an ENEX file, read as a stream: each note with its resources (decoded from
     * Base64), then the next one.
     */
    private fun importEvernote(file: File, collect: (Note, AttachmentSource) -> Unit) {
        if (!file.name.endsWith(".enex", ignoreCase = true)) {
            throw InvalidImportException(ImportSource.EVERNOTE, "Not an ENEX file: ${file.name}")
        }
        try {
            file.inputStream().buffered().use { input ->
                val reader = xmlFactory().createXMLStreamReader(input)
                try {
                    var found = false
                    while (reader.hasNext()) {
                        if (reader.next() != XMLStreamConstants.START_ELEMENT) continue
                        when (reader.localName) {
                            "en-export" -> found = true
                            "note" -> {
                                if (!found) break
                                val (note, resources) = evernoteNote(reader)
                                collect(note) { _, name ->
                                    resources[name]?.let(::ByteArrayInputStream)
                                }
                            }
                        }
                    }
                    if (!found) {
                        throw InvalidImportException(
                            ImportSource.EVERNOTE,
                            "Not an export of Evernote",
                        )
                    }
                } finally {
                    reader.close()
                }
            }
        } catch (e: XMLStreamException) {
            throw InvalidImportException(ImportSource.EVERNOTE, "Not an export of Evernote", e)
        }
    }

    private class EvernoteResource(val mime: String, val fileName: String, val data: ByteArray)

    private fun evernoteNote(reader: XMLStreamReader): Pair<Note, Map<String, ByteArray>> {
        var title = ""
        var content = ""
        var created = ""
        var updated = ""
        val tags = ArrayList<String>()
        val resources = ArrayList<EvernoteResource>()
        val tasks = ArrayList<Triple<String, Boolean, String>>()
        reader.children("note") { name ->
            when (name) {
                "title" -> title = reader.elementText
                "content" -> content = reader.elementText
                "created" -> created = reader.elementText
                "updated" -> updated = reader.elementText
                "tag" -> tags.add(reader.elementText)
                "resource" -> evernoteResource(reader, resources.size)?.let(resources::add)
                "task" -> tasks.add(evernoteTask(reader))
                else -> reader.skip()
            }
        }
        val (body, spans) =
            parseBodyAndSpansFromHtml(
                content,
                "en-note",
                useInnermostRootTag = true,
                brTagsAsNewLine = false,
            )
        val now = clock()
        // A name per resource of the note: two notes can have a resource of the same name
        val byName = LinkedHashMap<String, ByteArray>()
        val named = resources.mapIndexed { index, resource ->
            val key = "$index/${resource.fileName}"
            byName[key] = resource.data
            key to resource
        }
        val note =
            Note(
                type = if (tasks.isEmpty()) NoteType.NOTE else NoteType.LIST,
                title = title,
                timestamp = evernoteDate(created) ?: now,
                modifiedTimestamp = evernoteDate(updated) ?: now,
                labels = tags,
                body = body,
                spans = spans,
                items =
                    tasks
                        .sortedBy { it.third }
                        .map { NoteItem(body = it.first, checked = it.second) },
                images =
                    named
                        .filter { it.second.mime.startsWith("image") }
                        .map { (key, resource) -> NoteFile(key, resource.fileName, resource.mime) },
                files =
                    named
                        .filter {
                            !it.second.mime.startsWith("image") &&
                                !it.second.mime.startsWith("audio")
                        }
                        .map { (key, resource) -> NoteFile(key, resource.fileName, resource.mime) },
                audios =
                    named
                        .filter { it.second.mime.startsWith("audio") }
                        .map { NoteAudio(it.first, null, now) },
            )
        return note to byName
    }

    private fun evernoteResource(reader: XMLStreamReader, index: Int): EvernoteResource? {
        var data: ByteArray? = null
        var mime = "*/*"
        var fileName = ""
        reader.children("resource") { name ->
            when (name) {
                "data" ->
                    data =
                        try {
                            Base64.getMimeDecoder().decode(reader.elementText.trim())
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                "mime" -> mime = reader.elementText.trim()
                "resource-attributes" ->
                    reader.children("resource-attributes") { attribute ->
                        if (attribute == "file-name") fileName = reader.elementText.trim()
                        else reader.skip()
                    }
                else -> reader.skip()
            }
        }
        val bytes = data ?: return null
        return EvernoteResource(mime, fileName.ifEmpty { "resource-${index + 1}" }, bytes)
    }

    private fun evernoteTask(reader: XMLStreamReader): Triple<String, Boolean, String> {
        var title = ""
        var completed = false
        var weight = ""
        reader.children("task") { name ->
            when (name) {
                "title" -> title = reader.elementText
                "taskStatus" -> completed = reader.elementText.trim() == "completed"
                "sortWeight" -> weight = reader.elementText
                else -> reader.skip()
            }
        }
        return Triple(title, completed, weight)
    }

    private fun evernoteDate(text: String): Long? =
        try {
            SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(text.trim())
                ?.time
        } catch (_: ParseException) {
            null
        }

    // --- XML ---

    /** A parser of XML that never reads anything outside of the file (no DTD, no entity). */
    private fun xmlFactory(): XMLInputFactory =
        XMLInputFactory.newInstance().apply {
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
            setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
            setProperty(XMLInputFactory.IS_COALESCING, true)
        }

    /** Calls [child] at the start of each child element of the element [parent] being read. */
    private fun XMLStreamReader.children(parent: String, child: (String) -> Unit) {
        while (hasNext()) {
            when (next()) {
                XMLStreamConstants.START_ELEMENT -> child(localName)
                XMLStreamConstants.END_ELEMENT -> if (localName == parent) return
            }
        }
    }

    /** Skips the element being read, with everything in it. */
    private fun XMLStreamReader.skip() {
        var depth = 1
        while (depth > 0 && hasNext()) {
            when (next()) {
                XMLStreamConstants.START_ELEMENT -> depth++
                XMLStreamConstants.END_ELEMENT -> depth--
            }
        }
    }

    /** The notes and the labels of an old XML backup of Notally (`XmlParserExtensions.kt`). */
    private fun readXmlBackup(input: InputStream): Pair<List<Note>, List<String>> {
        val reader = xmlFactory().createXMLStreamReader(input)
        val notes = ArrayList<Note>()
        val labels = ArrayList<String>()
        try {
            while (reader.hasNext()) {
                if (reader.next() != XMLStreamConstants.START_ELEMENT) continue
                when (val root = reader.localName) {
                    "notes" -> reader.xmlNotes(root, NoteFolder.NOTES, notes)
                    "deleted-notes" -> reader.xmlNotes(root, NoteFolder.DELETED, notes)
                    "archived-notes" -> reader.xmlNotes(root, NoteFolder.ARCHIVED, notes)
                    "label" -> labels.add(reader.elementText)
                }
            }
        } finally {
            reader.close()
        }
        if (notes.isEmpty() && labels.isEmpty()) {
            throw XMLStreamException("No note in the file")
        }
        return notes to labels
    }

    private fun XMLStreamReader.xmlNotes(
        root: String,
        folder: NoteFolder,
        notes: MutableList<Note>,
    ) = children(root) { tag -> notes.add(xmlNote(tag, folder)) }

    private fun XMLStreamReader.xmlNote(tag: String, folder: NoteFolder): Note {
        var note = Note(type = if (tag == "note") NoteType.NOTE else NoteType.LIST, folder = folder)
        val labels = ArrayList<String>()
        val spans = ArrayList<NoteSpan>()
        val items = ArrayList<Pair<Int?, NoteItem>>()
        children(tag) { name ->
            when (name) {
                "color" -> note = note.copy(color = AndroidJson.color(elementText))
                "title" -> note = note.copy(title = elementText)
                "body" -> note = note.copy(body = elementText)
                "date-created" ->
                    elementText.trim().toLong().let {
                        note = note.copy(timestamp = it, modifiedTimestamp = it)
                    }
                "pinned" -> note = note.copy(pinned = elementText.trim().toBoolean())
                "label" -> labels.add(elementText)
                "item" -> items.add(xmlItem())
                "span" -> {
                    fun flag(attribute: String) = getAttributeValue(null, attribute).toBoolean()
                    spans.add(
                        NoteSpan(
                            start = getAttributeValue(null, "start").toInt(),
                            end = getAttributeValue(null, "end").toInt(),
                            bold = flag("bold"),
                            link = flag("link"),
                            linkData = getAttributeValue(null, "linkData"),
                            italic = flag("italic"),
                            monospace = flag("monospace"),
                            strikethrough = flag("strike"),
                        )
                    )
                    skip()
                }
                else -> skip()
            }
        }
        return note.copy(labels = labels, spans = spans, items = items.map { it.second })
    }

    private fun XMLStreamReader.xmlItem(): Pair<Int?, NoteItem> {
        var item = NoteItem()
        var order: Int? = null
        children("item") { name ->
            when (name) {
                "text" -> item = item.copy(body = elementText)
                "checked" -> item = item.copy(checked = elementText.trim().toBoolean())
                "isChild" -> item = item.copy(isChild = elementText.trim().toBoolean())
                "order" -> order = elementText.trim().toIntOrNull()
                else -> skip()
            }
        }
        return order to item
    }

    // --- Text and JSON files ---

    /** The files under [root] (a file, or a folder and its folders), never through a link. */
    private fun filesOf(root: File): List<File> =
        if (root.isFile) listOf(root)
        else
            root
                .walkTopDown()
                .onEnter { !Files.isSymbolicLink(it.toPath()) }
                .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
                .sortedBy { it.path }
                .toList()

    /** One note per text file: a list when every line with text has a list marker. */
    private fun importTextFiles(root: File, collect: (Note, AttachmentSource) -> Unit) {
        for (file in filesOf(root)) {
            if (!isTextFile(file)) continue
            val note =
                try {
                    textNote(file.nameWithoutExtension, file.readText(), isMarkdown(file))
                } catch (e: IOException) {
                    AppLog.warning("Import : fichier illisible (${e.javaClass.simpleName})")
                    continue
                }
            collect(note, AttachmentSource.None)
        }
    }

    internal fun textNote(title: String, text: String, markdown: Boolean): Note {
        // A Markdown file can start with a heading alone: left out to tell whether it is a list
        val listContent =
            if (markdown && text.startsWith("#")) text.lines().drop(1).joinToString("\n") else text
        val items = listContent.findListSyntaxRegex()?.let(listContent::extractListItems).orEmpty()
        val now = clock()
        if (items.isNotEmpty()) {
            return Note(
                type = NoteType.LIST,
                title = title,
                timestamp = now,
                modifiedTimestamp = now,
                items = items,
            )
        }
        val (body, spans) =
            if (markdown) {
                try {
                    parseBodyAndSpansFromMarkdown(text)
                } catch (e: RuntimeException) {
                    // As Android: the raw text when the Markdown can't be read
                    text to emptyList()
                }
            } else text to emptyList()
        return Note(
            title = title,
            timestamp = now,
            modifiedTimestamp = now,
            body = body,
            spans = spans,
        )
    }

    private fun isMarkdown(file: File) = file.extension.equals("md", ignoreCase = true)

    private fun isTextFile(file: File): Boolean {
        if (file.extension.lowercase() in TEXT_EXTENSIONS) return true
        val type =
            try {
                Files.probeContentType(file.toPath())
            } catch (_: IOException) {
                null
            } ?: return file.extension.isEmpty()
        return type.startsWith("text/") || type in APPLICATION_TEXT_TYPES
    }

    /**
     * One note per JSON file, as Notes exports a note to JSON; its title is the name of the file.
     */
    private fun importJsonFiles(root: File, collect: (Note, AttachmentSource) -> Unit): Int {
        var corrupted = 0
        for (file in filesOf(root)) {
            if (!file.extension.equals("json", ignoreCase = true)) continue
            val note =
                try {
                    parseObject(file.readText())?.let { jsonNote(it, file.nameWithoutExtension) }
                } catch (e: IOException) {
                    null
                }
            if (note == null) corrupted++ else collect(note, AttachmentSource.None)
        }
        return corrupted
    }

    /**
     * The note of a JSON file. A document comes back as a note whose text holds the text of its
     * pages (`importedFromJson`): a JSON file has no file of its pages.
     */
    internal fun jsonNote(exported: JsonObject, title: String): Note {
        fun array(name: String) = (exported[name] as? JsonArray)?.toString()
        val now = clock()
        val timestamp = exported.number("timestamp") ?: now
        val (type, body) =
            importedFromJson(
                NoteType.entries.firstOrNull { it.name == exported.text("type") } ?: NoteType.NOTE,
                exported.text("body").orEmpty(),
                (exported[DocumentExportText.JSON_PAGE_TEXTS] as? JsonArray).orEmpty().map {
                    (it as? JsonPrimitive)?.takeIf { text -> text.isString }?.content.orEmpty()
                },
            )
        return Note(
            type = type,
            folder =
                NoteFolder.entries.firstOrNull { it.name == exported.text("folder") }
                    ?: NoteFolder.NOTES,
            color = AndroidJson.color(exported.text("color")),
            title = title,
            pinned = exported.flag("pinned"),
            timestamp = timestamp,
            modifiedTimestamp = exported.number("modifiedTimestamp") ?: timestamp,
            labels = AndroidJson.labels(array("labels")),
            body = body,
            spans = AndroidJson.spans(array("spans")),
            items = AndroidJson.items(array("items")),
            // The files of the attachments don't come with a JSON file: their names are left out
            reminders = AndroidJson.reminders(array("reminders")),
            viewMode =
                NoteViewMode.entries.firstOrNull { it.name == exported.text("viewMode") }
                    ?: NoteViewMode.EDIT,
            hidden = exported.flag("hidden"),
        )
    }

    private companion object {
        const val USEC_PER_MILLI = 1000L
        const val MILLIS_PER_SECOND = 1000L
        val TEXT_EXTENSIONS = setOf("txt", "md", "markdown", "text")
        val APPLICATION_TEXT_TYPES =
            setOf(
                "application/json",
                "application/xml",
                "application/javascript",
                "application/xhtml+xml",
                "application/yaml",
            )
    }
}

/** Every attachment of [notes], for the tests. */
internal fun List<Note>.attachmentCount(): Int = sumOf { it.attachmentNames().size }
