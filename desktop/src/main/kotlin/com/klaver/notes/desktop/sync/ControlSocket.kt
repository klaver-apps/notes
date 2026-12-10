package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.attachments.audio.AudioDecoder
import com.klaver.notes.desktop.attachments.audio.AudioEncoder
import com.klaver.notes.desktop.attachments.audio.AudioRecorder
import com.klaver.notes.desktop.attachments.audio.Ffmpeg
import com.klaver.notes.desktop.attachments.audio.PcmFormat
import com.klaver.notes.desktop.attachments.audio.RecorderStatus
import com.klaver.notes.desktop.attachments.audio.SyntheticCapture
import com.klaver.notes.desktop.attachments.audio.readAll
import com.klaver.notes.desktop.attachments.audio.toneStrength
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.backup.BackupSettings
import com.klaver.notes.desktop.backup.ExportFormat
import com.klaver.notes.desktop.backup.ImportSource
import com.klaver.notes.desktop.backup.NotesImportResult
import com.klaver.notes.desktop.backup.WrongBackupPasswordException
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.dumpJson
import com.klaver.notes.desktop.data.statusJson
import com.klaver.notes.desktop.integration.AppRequest
import com.klaver.notes.desktop.scan.DocumentExportResult
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.documentcrop.toPageQuad
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import java.io.File
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ClosedChannelException
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What [ControlSocket] asks of the window and of the life of the app (sous-étape 16). */
interface AppCommands {
    /** Asks [request] of the window; `false` if there is none (no display). */
    fun window(request: AppRequest): Boolean

    /** Stops the app (after the reply is sent). */
    fun quit()

    /** The window and the system tray, in JSON. */
    fun statusJson(): String

    /**
     * The notifications of the reminders (sous-étape 17): `status` (JSON), `close` (takes away the
     * notifications the app shows); `null` without them.
     */
    fun reminders(action: String): String? = null
}

/**
 * Commands for the running app, sent by a second launch with `--control "<command>"`: how a script
 * (or a person without the window) answers a pairing, lists the devices, forgets one. They go
 * through a Unix socket of the data folder, which only the user of the session can open.
 *
 * ```
 * status                   the state of the synchronisation, in JSON
 * pairing open | close     takes requests for pairing, or stops taking them (open: trials)
 * pairing accept <code>    accepts the pairing going on, if its code is <code> (trials)
 * pairing reject           refuses it
 * forget <identity>        forgets a paired device
 * sync wait [<ms>]         waits until every device connected is up to date (trials)
 * data status              what the database holds, in a few numbers, in JSON
 * data dump                everything the database holds, notes included, in JSON (trials)
 * window show              shows the window (opened again if it was closed), in front
 * window new-note          the same, on a new note
 * window open-note <id>    shows the note <id> in its editor, without taking the focus (trials)
 * window show-unfocused    shows the window without taking the focus (trials)
 * window close             closes the window, as its close button (trials)
 * window status            whether the window is open and the icon of the system tray shown, in JSON
 * reminders status         the notifications of the reminders: on or off, shown, next one, in JSON
 * reminders close          takes away the notifications of reminders the app shows (trials)
 * quit                     stops the app, as "Quit" of the system tray
 * ```
 *
 * The commands marked "(trials)" above that give or let in the notes (`data dump`, `pairing open`,
 * `pairing accept`) are only taken on a folder of a trial (marked by the option `--trial`,
 * `NotesStorage.isTrialDirectory`), as the commands below. On the data of a user, wherever their
 * folder is, the hidden notes only open with the password of the session and a device is only
 * paired in the screen "Devices" of the window.
 *
 * The commands `window` and `quit` are how a second launch of the app hands over to the one that
 * runs (sous-étape 16: one instance a data folder).
 *
 * For the trials of the synchronisation, with a data folder of a trial (they are refused on any
 * other folder): what a user would do in the window, done by a script.
 *
 * ```
 * note create <json>            adds a note (the JSON of the shared model `Note`); answers its id
 * note update <id> <json>       replaces the note
 * note delete <id>              deletes it for good
 * note get <id>                 the note, in JSON
 * label add <text>              adds a label
 * label rename <json>           renames a label: ["old text", "new text"]
 * label delete <text>           deletes a label
 * attachment add <kind> <path>  keeps a copy of the file (kind: IMAGE, FILE or AUDIO); answers
 *                               the name to give it in a note
 * attachment info <kind> <name> its fingerprint and its size, in JSON
 * attachment record-synthetic <seconds> [<hz>]
 *                               records a made-up tone (never the microphone) as the window
 *                               records ("Record audio"): answers the name, the length and the
 *                               fingerprint of the recording, in JSON
 * attachment probe <name> [<hz>] decodes the recording <name> as the player does: its length (ms)
 *                               and how strong the tone <hz> is in it (0 to 1), in JSON
 * edit begin <id> | end <id>    the note is open in an editor, or not any more
 * page add <id> <json>          adds pages to the document <id> (a document is made with `note
 *                               create`, type DOCUMENT): the JSON of a list of `NotePage`, their
 *                               files added before with `attachment add`
 * page remove <id> <page>       removes the page <page> (its identity), with its files
 * page move <id> <page> <index> moves it there
 * page rework <id> <page> <name> [<rotation>]
 *                               the page worked again: the image <name> (added with `attachment
 *                               add image`) becomes the page shown, turned by <rotation>
 * page text <id> <page> <text>  writes <text> as the text read from the page as it is now (what
 *                               the import of a PDF does on the computer); answers WRITTEN,
 *                               CHANGED, HELD or MISSING
 * page stale <id> <page>        marks its text to read again
 * document pdf <id> <quality> <file>
 *                               "Export as PDF…" of the document <id> to <file>, in the quality
 *                               low, balanced or high (sous-étape 18); answers its size
 * document export <format> <folder> <id>
 *                               "Export…" of the note <id> in TXT, MD, HTML or JSON to <folder>,
 *                               a document with its PDF beside (D29); answers the files written
 * document rework <id> <page> <change>…
 *                               the page made again from its photo as "Rework the page" does
 *                               (sous-étape 19), changes `left`, `right`, `color=auto|color|gray|
 *                               bw`, `frame=detect|whole|<8 numbers>`; answers the result and the
 *                               page (its new file, whether its text is to read again)
 * document pdf-page-delete <id> <entry> <index>
 *                               "Delete" on the page <index> (from 0) of the imported PDF <entry>
 *                               (P9 of 21c): that page only, the PDF written again without it;
 *                               answers the result and the pages left in the PDF
 * data search <text>            the titles of the notes found by the search, in JSON
 * backup password <text>        sets the password of the backups (nothing: none)
 * backup folder <path>          sets the folder of the automatic backups
 * backup export <file>          "Back up now" to this file; answers what it holds, in JSON
 * backup restore <file>[<tab><password>]
 *                               "Restore a backup" (a ZIP of Notes Android or PC, an XML of
 *                               Notally, a bare database), leaving out the notes already here;
 *                               `restore-all`: without this check
 * backup import <source> <path> "Import notes from another app": GOOGLE_KEEP, EVERNOTE, QUILLPAD,
 *                               PLAIN_TEXT or JSON
 * backup periodic | on-save     makes the automatic backup now; answers its file
 * ```
 *
 * The answer is `ok` or `error: <reason>`, followed by what was asked for.
 */
class ControlSocket(
    private val dataDir: File,
    /** The synchronisation; `null` when it is off (`--no-sync`): its commands are refused. */
    private val service: SyncService?,
    /** What the app keeps (commands `data …`); `null` in the tests of the synchronisation alone. */
    private val storage: NotesStorage? = null,
    /** Where the recordings of the trials are made (`attachment record-synthetic`). */
    private val temp: PrivateTemp? = null,
    /** The window and the life of the app (sous-étape 16); `null`: commands refused. */
    private val app: AppCommands? = null,
    /** The backups (sous-étape 15); `null`: commands `backup …` refused. */
    private val backups: BackupService? = null,
    /**
     * Whether [dataDir] holds the data of a user, the commands of the trials being then refused:
     * every folder but one marked for trials (`NotesStorage.isTrialDirectory`), wherever it is.
     */
    private val userData: Boolean = !NotesStorage.isTrialDirectory(dataDir),
) : AutoCloseable {
    private var channel: ServerSocketChannel? = null
    private var path: Path? = null

    /**
     * Starts answering.
     *
     * @throws IOException if another instance of the app already answers for this data folder
     */
    fun start() {
        val path = socketPath(dataDir)
        if (Files.exists(path)) {
            if (isAnswering(path)) {
                throw IOException("Another instance uses this data folder: ${dataDir.path}")
            }
            // Left by an instance that was killed
            Files.delete(path)
        }
        Files.createDirectories(path.parent)
        val channel = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
        channel.bind(UnixDomainSocketAddress.of(path))
        Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"))
        this.channel = channel
        this.path = path
        Thread({ acceptLoop(channel) }, "notes-control").apply {
            isDaemon = true
            start()
        }
    }

    private fun acceptLoop(server: ServerSocketChannel) {
        while (true) {
            val client =
                try {
                    server.accept()
                } catch (_: ClosedChannelException) {
                    return
                } catch (e: IOException) {
                    AppLog.warning("Commande non reçue", e)
                    return
                }
            try {
                client.use { serve(it) }
            } catch (e: IOException) {
                AppLog.warning("Commande interrompue", e)
            }
        }
    }

    private fun serve(client: SocketChannel) {
        val command = Channels.newReader(client, Charsets.UTF_8).buffered().readLine() ?: return
        val answer =
            try {
                execute(command.trim())
            } catch (e: IllegalArgumentException) {
                "error: ${e.message}"
            } catch (e: IllegalStateException) {
                "error: ${e.message}"
            }
        client.write(ByteBuffer.wrap((answer + "\n").toByteArray(Charsets.UTF_8)))
    }

    internal fun execute(command: String): String {
        val words = command.split(Regex("\\s+"), limit = 3)
        // Only the commands listed (the help of `--control` is made of the list): it can't
        // forget one
        if (words[0] !in KEYS && "${words[0]} ${words.getOrNull(1)}" !in KEYS) {
            throw unknown(command)
        }
        fun ok(done: Boolean, otherwise: String) = if (done) "ok" else "error: $otherwise"
        val sync by lazy { service ?: throw IllegalStateException("synchronisation off") }
        return when (words[0]) {
            "ping" -> "ok"
            "status" -> "ok\n" + statusJson(sync)
            "pairing" ->
                when (words.getOrNull(1)) {
                    // On the data of the user, a pairing is only taken in the screen "Devices" of
                    // the window: never opened nor accepted by a command
                    "open" ->
                        if (userData) NOT_ON_USER_DATA else "ok".also { sync.setPairingOpen(true) }
                    "close" -> "ok".also { sync.setPairingOpen(false) }
                    "accept" -> {
                        if (userData) return NOT_ON_USER_DATA
                        val code = requireNotNull(words.getOrNull(2)) { "code missing" }
                        ok(sync.acceptPairing(code), "no pairing with this code")
                    }
                    "reject" -> ok(sync.rejectPairing(), "no pairing")
                    else -> throw unknown(command)
                }
            "forget" -> {
                val id = requireNotNull(words.getOrNull(1)) { "identity missing" }
                ok(sync.forget(id), "unknown device")
            }
            "sync" ->
                when (words.getOrNull(1)) {
                    "wait" -> {
                        val millis = words.getOrNull(2)?.toLongOrNull() ?: DEFAULT_WAIT_MILLIS
                        ok(sync.awaitSettled(millis), "not up to date")
                    }
                    else -> throw unknown(command)
                }
            "note",
            "label",
            "attachment",
            "page",
            "edit" -> {
                val storage = storage ?: return "error: no database"
                if (userData) return NOT_ON_USER_DATA
                trial(storage, words[0], words.getOrNull(1), words.getOrNull(2).orEmpty())
            }
            "window" -> {
                val app = app ?: return "error: no window"
                when (words.getOrNull(1)) {
                    "show" -> ok(app.window(AppRequest.SHOW), "no window")
                    "new-note" -> ok(app.window(AppRequest.NEW_NOTE), "no window")
                    "open-note" -> {
                        val id = words.getOrNull(2) ?: throw unknown(command)
                        ok(app.window(AppRequest.OpenNote(id, raise = false)), "no window")
                    }
                    "show-unfocused" -> ok(app.window(AppRequest.SHOW_UNFOCUSED), "no window")
                    "close" -> ok(app.window(AppRequest.CLOSE_WINDOW), "no window")
                    "status" -> "ok\n" + app.statusJson()
                    else -> throw unknown(command)
                }
            }
            "reminders" -> {
                val app = app ?: return "error: no reminders"
                val action = words.getOrNull(1)
                if (action != "status" && action != "close") throw unknown(command)
                app.reminders(action)?.let { "ok\n$it".trimEnd() } ?: "error: no reminders"
            }
            "quit" -> {
                val app = app ?: return "error: not here"
                "ok".also { app.quit() }
            }
            "backup" -> {
                val backups = backups ?: return "error: no backups"
                if (userData) return NOT_ON_USER_DATA
                backup(backups, command.removePrefix("backup").trim())
            }
            "document" -> {
                val storage = storage ?: return "error: no database"
                val temp = temp ?: return "error: no temporary folder"
                if (userData) return NOT_ON_USER_DATA
                document(storage, temp, command.removePrefix("document").trim())
            }
            "data" -> {
                val storage = storage ?: return "error: no database"
                when (words.getOrNull(1)) {
                    "status" -> "ok\n" + storage.statusJson()
                    // Every note in clear, hidden ones included: trials only
                    "dump" -> if (userData) NOT_ON_USER_DATA else "ok\n" + storage.dumpJson()
                    // What the search finds (the text of the pages of the documents included)
                    "search" -> {
                        if (userData) return NOT_ON_USER_DATA
                        val keyword = requireNotNull(words.getOrNull(2)) { "text missing" }
                        val found =
                            storage.database.readBlocking { notes(NoteQuery(keyword = keyword)) }
                        "ok\n" + JsonArray(found.map { JsonPrimitive(it.note.title) })
                    }
                    else -> throw unknown(command)
                }
            }
            else -> throw unknown(command)
        }
    }

    /**
     * The exports of a document in the trials (sous-étape 18 of `archive/document-scanning`): what
     * "Export as PDF…" and "Export…" of its tab do, to a file or a folder given.
     */
    private fun document(storage: NotesStorage, temp: PrivateTemp, command: String): String {
        val words = command.split(' ', limit = 4)
        fun stored(id: String): Note? = storage.database.readBlocking { note(id) }?.note
        return when (words.getOrNull(0)) {
            "pdf" -> {
                if (words.size < 4) return "error: document pdf <id> <quality> <file>"
                val note = stored(words[1]) ?: return "error: unknown note"
                val quality =
                    DocumentSettings.ExportQuality.decodeOrNull(JsonPrimitive(words[2]))
                        ?: return "error: quality: low, balanced or high"
                val target = File(words[3])
                val result = runBlocking {
                    DocumentExports(storage, temp).exportPdf(note, quality, target)
                }
                if (result is DocumentExportResult.Done) "ok\n" + target.length()
                else "error: " + result.toString()
            }
            "export" -> {
                val backups = backups ?: return "error: no backups"
                if (words.size < 4) return "error: document export <format> <folder> <id>"
                val format =
                    ExportFormat.entries.firstOrNull { it.name == words[1].uppercase() }
                        ?: return "error: format: TXT, MD, HTML or JSON"
                val folder = File(words[2]).takeIf { it.isDirectory } ?: return "error: no folder"
                val note = stored(words[3]) ?: return "error: unknown note"
                val before = folder.list().orEmpty().toSet()
                val result = runBlocking {
                    backups.exportNotes(listOf(note), format, folder, "Note")
                }
                val written = folder.list().orEmpty().filter { it !in before }.sorted()
                "ok\n" +
                    buildJsonObject {
                        put("files", JsonArray(written.map(::JsonPrimitive)))
                        put("pdfsMissing", result.pdfsMissing)
                    }
            }
            "rework" -> {
                if (words.size < 4) return "error: document rework <id> <page> <change>…"
                rework(storage, words[1], words[2], words[3])
            }
            // "Delete" on a page of an imported PDF (P9 of 21c): that page only, from 0
            "pdf-page-delete" -> {
                val index = words.getOrNull(3)?.toIntOrNull()
                if (index == null) return "error: document pdf-page-delete <id> <entry> <index>"
                val result = runBlocking {
                    DocumentReworks(storage).removePdfPage(words[1], words[2], index)
                }
                "ok\n" +
                    buildJsonObject {
                        put("result", result.name)
                        val entry =
                            storage.documents.pages(words[1])?.firstOrNull { it.id == words[2] }
                        put("pageCount", entry?.pageCount ?: 0)
                    }
            }
            else -> throw unknown("document $command")
        }
    }

    /**
     * A page worked again as "Rework the page" of the tab does it (sous-étape 19 of
     * `archive/document-scanning`): from its photo, by the same code as the phone. [changes],
     * separated by spaces: `left`, `right` (a quarter of a turn), `color=auto|color|gray|bw`,
     * `frame=detect|whole|<x1>,<y1>,<x2>,<y2>,<x3>,<y3>,<x4>,<y4>` (from 0 to 1, before rotation).
     * Answers the result and the page as it is then.
     */
    private fun rework(storage: NotesStorage, id: String, pageId: String, changes: String): String {
        val reworks = DocumentReworks(storage)
        val page =
            storage.documents.pages(id)?.firstOrNull { it.id == pageId }
                ?: return "error: unknown page"
        var turns = 0
        var color: PageColorMode? = null
        var colorSet = false
        var frame: PageQuad? = null
        var frameSet = false
        for (change in changes.split(' ').filter { it.isNotBlank() }) {
            when {
                change == "left" -> turns += 3
                change == "right" -> turns += 1
                change.startsWith("color=") -> {
                    colorSet = true
                    color =
                        when (change.substringAfter('=')) {
                            "auto" -> null
                            "color" -> PageColorMode.COLOR
                            "gray" -> PageColorMode.GRAYSCALE
                            "bw" -> PageColorMode.BLACK_AND_WHITE
                            else -> return "error: color: auto, color, gray or bw"
                        }
                }
                change.startsWith("frame=") -> {
                    frameSet = true
                    frame =
                        when (val value = change.substringAfter('=')) {
                            "whole" -> WHOLE_IMAGE.toPageQuad()
                            "detect" -> {
                                val photo =
                                    runBlocking { reworks.openPhoto(page) }
                                        ?: return "error: no photo"
                                photo.use { runBlocking { reworks.detect(it) } }
                                    ?: return "error: no page found"
                            }
                            else -> {
                                val numbers = value.split(',').map { it.toDoubleOrNull() }
                                if (numbers.size != 8 || numbers.any { it == null }) {
                                    return "error: frame: detect, whole or 8 numbers"
                                }
                                val n = numbers.map { it!! }
                                PageQuad(
                                    PagePoint(n[0], n[1]),
                                    PagePoint(n[2], n[3]),
                                    PagePoint(n[4], n[5]),
                                    PagePoint(n[6], n[7]),
                                )
                            }
                        }
                }
                else -> return "error: unknown change $change"
            }
        }
        val result = runBlocking {
            reworks.rework(id, pageId) { from ->
                var settings = from
                if (turns % 4 != 0) {
                    settings =
                        settings.copy(rotation = Math.floorMod(settings.rotation + turns * 90, 360))
                }
                if (colorSet) settings = settings.copy(colorMode = color)
                if (frameSet) settings = settings.copy(quad = frame)
                settings
            }
        }
        val now = storage.documents.pages(id)?.firstOrNull { it.id == pageId }
        return "ok\n" +
            buildJsonObject {
                put("result", result.name)
                put("processed", now?.processed)
                put("needsText", now?.needsText)
                put("rotation", now?.settings?.rotation)
                put("colorMode", now?.settings?.colorMode?.name)
            }
    }

    /** The backups of the trials: what a user would do in the settings. */
    private fun backup(backups: BackupService, command: String): String {
        val action = command.substringBefore(' ')
        val argument = command.substringAfter(' ', "").trim()
        fun result(result: NotesImportResult) =
            "ok\n" +
                buildJsonObject {
                    put("inserted", result.inserted)
                    put("duplicates", result.duplicates)
                    put("corrupted", result.corrupted)
                }
        return try {
            when (action) {
                "password" -> "ok".also { backups.password.set(argument) }
                "folder" -> "ok".also { backups.settings.set(BackupSettings.Folder, argument) }
                "export" -> {
                    require(argument.isNotEmpty()) { "backup export <file>" }
                    val stats = runBlocking { backups.backupNow(File(argument)) }
                    "ok\n" +
                        buildJsonObject {
                            put("notes", stats.notes)
                            put("attachments", stats.attachments)
                            put("missing", stats.missingAttachments)
                        }
                }
                "restore",
                "restore-all" -> {
                    // The password after the file, separated by a tab (a path can hold spaces)
                    val file = argument.substringBefore('\t')
                    val password = argument.substringAfter('\t', "")
                    require(file.isNotEmpty()) { "backup restore <file>[<tab><password>]" }
                    result(
                        runBlocking { backups.restore(File(file), password, action == "restore") }
                    )
                }
                "import" -> {
                    val source =
                        ImportSource.entries.firstOrNull {
                            it.name == argument.substringBefore(' ').uppercase()
                        } ?: throw IllegalArgumentException("source: ${ImportSource.entries}")
                    val file = argument.substringAfter(' ', "").trim()
                    require(file.isNotEmpty()) { "backup import <source> <file>" }
                    result(runBlocking { backups.import(source, listOf(File(file))) })
                }
                "periodic" ->
                    runBlocking { backups.runPeriodicBackup() }?.let { "ok\n${it.path}" }
                        ?: "error: no backup made"
                "on-save" ->
                    runBlocking { backups.runOnSaveBackup() }?.let { "ok\n${it.path}" }
                        ?: "error: no backup made"
                else -> throw unknown("backup $command")
            }
        } catch (e: WrongBackupPasswordException) {
            "error: wrong password"
        } catch (e: IOException) {
            "error: ${e.message}"
        }
    }

    /** The commands of the trials: what a user would do in the window. */
    private fun trial(
        storage: NotesStorage,
        what: String,
        action: String?,
        argument: String,
    ): String {
        val database = storage.database
        fun note(json: String): Note =
            try {
                SyncFormat.decodeNote(json)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("not the JSON of a note")
            }
        fun kind(name: String): AttachmentKind =
            AttachmentKind.entries.firstOrNull { it.name == name.uppercase() }
                ?: throw IllegalArgumentException("kind: IMAGE, FILE or AUDIO")
        val first = argument.substringBefore(' ')
        val rest = argument.substringAfter(' ', "").trim()
        fun done(done: Boolean) = if (done) "ok" else "error: unknown document or page"
        return when ("$what $action") {
            "note create" -> "ok\n" + database.writeBlocking { createNote(note(argument)).id }
            "note update" -> {
                val exists = database.readBlocking { this.note(first) != null }
                if (!exists) return "error: unknown note"
                database.writeBlocking { putNote(first, note(rest)) }
                "ok"
            }
            "note delete" ->
                if (database.writeBlocking { deleteNote(first) } != null) "ok"
                else "error: unknown note"
            "note get" -> {
                val stored =
                    database.readBlocking { this.note(first) } ?: return "error: unknown note"
                "ok\n" + SyncFormat.encodeNote(stored.note)
            }
            "label add" ->
                if (database.writeBlocking { addLabel(argument) }) "ok" else "error: label exists"
            "label rename" -> {
                val texts =
                    try {
                        SyncFormat.json.decodeFromString(
                            ListSerializer(String.serializer()),
                            argument,
                        )
                    } catch (e: SerializationException) {
                        throw IllegalArgumentException("label rename [\"old\", \"new\"]")
                    }
                require(texts.size == 2) { "label rename [\"old\", \"new\"]" }
                if (database.writeBlocking { renameLabel(texts[0], texts[1]) }) "ok"
                else "error: not renamed"
            }
            "label delete" ->
                if (database.writeBlocking { deleteLabel(argument) }) "ok"
                else "error: unknown label"
            "attachment add" -> {
                val file = File(rest)
                if (!file.isFile) return "error: no such file"
                val name = AttachmentStore.newAttachmentName(file.extension)
                storage.attachments.add(kind(first), name, file)
                "ok\n$name"
            }
            "attachment info" -> {
                val info =
                    storage.attachments.info(kind(first), rest)
                        ?: return "error: no such attachment"
                "ok\n" +
                    buildJsonObject {
                        put("sha256", info.sha256)
                        put("size", info.size)
                    }
            }
            "attachment record-synthetic" -> {
                val temp = temp ?: return "error: no temporary folder"
                val seconds = first.toDoubleOrNull() ?: return "error: seconds"
                val hz = rest.toDoubleOrNull() ?: SyntheticCapture.DEFAULT_FREQUENCY
                val format = PcmFormat.RECORDING
                val recorder =
                    AudioRecorder(
                        SyntheticCapture(
                            format,
                            frequency = hz,
                            realTime = false,
                            limitFrames = (seconds * format.sampleRate).toLong(),
                        ),
                        AudioEncoder.preferred(Ffmpeg.system) { temp.newFile(".$it") },
                    )
                recorder.start()
                while (
                    recorder.status.value == RecorderStatus.RECORDING &&
                        recorder.elapsedMillis < (seconds * MILLIS).toLong()
                ) {
                    Thread.sleep(POLL_MILLIS)
                }
                val recording = recorder.stop() ?: return "error: nothing recorded"
                val name = AttachmentStore.newAttachmentName(recording.extension)
                try {
                    storage.attachments.add(AttachmentKind.AUDIO, name, recording.file)
                } finally {
                    recording.file.delete()
                }
                val info = storage.attachments.info(AttachmentKind.AUDIO, name)
                "ok\n" +
                    buildJsonObject {
                        put("name", name)
                        put("duration", recording.durationMillis)
                        put("sha256", info?.sha256)
                    }
            }
            "attachment probe" -> {
                val temp = temp ?: return "error: no temporary folder"
                val hz = rest.toDoubleOrNull() ?: SyntheticCapture.DEFAULT_FREQUENCY
                val file = temp.newFile(".${first.substringAfterLast('.', "")}")
                try {
                    storage.attachments.export(AttachmentKind.AUDIO, first, file)
                    val decoder = AudioDecoder.open(file, 0, Ffmpeg.system)
                    val format = decoder.format
                    val pcm = decoder.readAll()
                    "ok\n" +
                        buildJsonObject {
                            put(
                                "millis",
                                format.millisOf((pcm.size / format.bytesPerFrame).toLong()),
                            )
                            put("tone", toneStrength(pcm, format, hz))
                        }
                } finally {
                    file.delete()
                }
            }
            "edit begin" -> "ok".also { database.editing.begin(argument) }
            "edit end" -> "ok".also { database.editing.end(argument) }
            "page add" -> {
                val pages =
                    try {
                        SyncFormat.json.decodeFromString(
                            ListSerializer(NotePage.serializer()),
                            rest,
                        )
                    } catch (e: SerializationException) {
                        throw IllegalArgumentException("page add <id> [<the JSON of a page>, …]")
                    }
                done(storage.documents.add(first, pages))
            }
            "page remove" -> done(storage.documents.remove(first, listOf(rest)))
            "page move" -> {
                val index =
                    rest.substringAfter(' ', "").trim().toIntOrNull()
                        ?: throw IllegalArgumentException("page move <id> <page> <index>")
                done(storage.documents.move(first, rest.substringBefore(' '), index))
            }
            "page rework" -> {
                val values = rest.split(' ').filter { it.isNotEmpty() }
                require(values.size in 2..3) { "page rework <id> <page> <name> [<rotation>]" }
                if (!storage.attachments.exists(AttachmentKind.IMAGE, values[1])) {
                    return "error: no such image"
                }
                val settings = PageSettings(rotation = values.getOrNull(2)?.toIntOrNull() ?: 0)
                done(storage.documents.replaceProcessed(first, values[0], values[1], settings))
            }
            "page text" -> {
                val page = rest.substringBefore(' ')
                val source =
                    storage.documents.pages(first)?.firstOrNull { it.id == page }?.fingerprint
                        ?: return "error: unknown page"
                val text =
                    PageTextFile(
                        engine = "trial",
                        timestamp = System.currentTimeMillis(),
                        pages = listOf(PageTextContent(text = rest.substringAfter(' ', ""))),
                    )
                "ok\n" + storage.documents.writeText(first, page, source, text).name
            }
            "page stale" -> done(storage.documents.markTextStale(first, rest))
            else -> throw unknown("$what $action")
        }
    }

    private fun statusJson(service: SyncService): String {
        val state = service.state.value
        return buildJsonObject {
            put("name", state.deviceName)
            put("id", state.deviceId)
            put("port", state.port?.let(::JsonPrimitive) ?: JsonNull)
            put("error", state.error?.name?.let(::JsonPrimitive) ?: JsonNull)
            put("discoverable", state.discoverable)
            put("pairingOpen", state.pairingOpen)
            put(
                "pairing",
                state.pairing?.let {
                    buildJsonObject {
                        put("name", it.deviceName)
                        put("code", it.code)
                        put("waitingForPeer", it.waitingForPeer)
                    }
                } ?: JsonNull,
            )
            put("lastPairing", state.lastPairing?.name?.let(::JsonPrimitive) ?: JsonNull)
            put(
                "devices",
                JsonArray(
                    state.devices.map {
                        buildJsonObject {
                            put("id", it.id)
                            put("name", it.name)
                            put("kind", it.kind.name)
                            put("connected", it.connected)
                            put("upToDate", it.upToDate)
                            put(
                                "progress",
                                it.amount?.let { amount ->
                                    buildJsonObject {
                                        put("done", amount.done)
                                        put("total", amount.total)
                                        put("bytesDone", amount.bytesDone)
                                        put("bytesTotal", amount.bytesTotal)
                                    }
                                } ?: JsonNull,
                            )
                            put("lastSync", it.lastSync?.let(::JsonPrimitive) ?: JsonNull)
                            put("problem", it.problem?.name?.let(::JsonPrimitive) ?: JsonNull)
                        }
                    }
                ),
            )
        }
            .toString()
    }

    override fun close() {
        try {
            channel?.close()
            path?.let(Files::deleteIfExists)
        } catch (_: IOException) {}
    }

    companion object {
        private const val SOCKET_NAME = "control.sock"
        private const val NOT_ON_USER_DATA = "error: not on the data of the user"

        /**
         * Every command the app answers, as `--help` lists them (`LaunchOptions.USAGE` is made of
         * this list): any other is refused as unknown (`ControlSocketTest` checks that each one is
         * answered). See the comment of the class for what they do.
         */
        val COMMANDS =
            listOf(
                "status",
                "pairing open",
                "pairing close",
                "pairing accept <code>",
                "pairing reject",
                "forget <identity>",
                "sync wait [<ms>]",
                "data status",
                "data dump",
                "window show",
                "window new-note",
                "window open-note <id>",
                "window show-unfocused",
                "window close",
                "window status",
                "reminders status",
                "reminders close",
                "quit",
                "ping",
            )

        /** The commands of the trials, refused on the data of the user (as `data dump`). */
        val TRIAL_COMMANDS =
            listOf(
                "note create <json>",
                "note update <id> <json>",
                "note delete <id>",
                "note get <id>",
                "label add <text>",
                "label rename <json>",
                "label delete <text>",
                "attachment add <kind> <path>",
                "attachment info <kind> <name>",
                "attachment record-synthetic <seconds> [<hz>]",
                "attachment probe <name> [<hz>]",
                "edit begin <id>",
                "edit end <id>",
                "page add <id> <json>",
                "page remove <id> <page>",
                "page move <id> <page> <index>",
                "page rework <id> <page> <name> [<rotation>]",
                "page text <id> <page> <text>",
                "page stale <id> <page>",
                "document pdf <id> <quality> <file>",
                "document export <format> <folder> <id>",
                "document rework <id> <page> <change>…",
                "document pdf-page-delete <id> <entry> <index>",
                "data search <text>",
                "backup password <text>",
                "backup folder <path>",
                "backup export <file>",
                "backup restore <file>[<tab><password>]",
                "backup restore-all <file>[<tab><password>]",
                "backup import <source> <path>",
                "backup periodic",
                "backup on-save",
            )

        /** The words that name a command of [COMMANDS] or [TRIAL_COMMANDS], before its values. */
        internal fun key(syntax: String): String =
            syntax
                .split(' ')
                .takeWhile { !it.startsWith("<") && !it.startsWith("[") }
                .joinToString(" ")

        private val KEYS = (COMMANDS + TRIAL_COMMANDS).mapTo(HashSet(), ::key)

        private fun unknown(command: String) =
            IllegalArgumentException("unknown command: $command (notes-desktop --help)")

        private const val DEFAULT_WAIT_MILLIS = 30_000L
        private const val MILLIS = 1000.0
        private const val POLL_MILLIS = 5L

        /** The longest path the system takes for a Unix socket is 108 bytes. */
        private const val MAX_PATH_BYTES = 100
        private const val HASH_LENGTH = 16

        /**
         * `control.sock` in the data folder; when that path is too long for a socket, a file named
         * after the data folder in `$XDG_RUNTIME_DIR` (or the temporary folder).
         */
        fun socketPath(dataDir: File, environment: Map<String, String> = System.getenv()): Path {
            val inDataDir = File(dataDir.absoluteFile, SOCKET_NAME).toPath()
            if (inDataDir.toString().toByteArray().size <= MAX_PATH_BYTES) return inDataDir
            val hash =
                MessageDigest.getInstance("SHA-256")
                    .digest(dataDir.absolutePath.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                    .take(HASH_LENGTH)
            val runtimeDir =
                environment["XDG_RUNTIME_DIR"]?.takeIf { it.isNotBlank() }
                    ?: System.getProperty("java.io.tmpdir")
            return File(runtimeDir, "notes-desktop-$hash.sock").toPath()
        }

        private fun isAnswering(path: Path): Boolean =
            try {
                send(path, "ping").startsWith("ok")
            } catch (_: IOException) {
                false
            }

        /**
         * Sends [command] to the app that runs with [dataDir] and returns its answer.
         *
         * @throws IOException if no app runs with this data folder
         */
        fun send(dataDir: File, command: String): String = send(socketPath(dataDir), command)

        private fun send(path: Path, command: String): String =
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(UnixDomainSocketAddress.of(path))
                channel.write(ByteBuffer.wrap((command + "\n").toByteArray(Charsets.UTF_8)))
                channel.shutdownOutput()
                Channels.newReader(channel, Charsets.UTF_8).readText().trim()
            }
    }
}
