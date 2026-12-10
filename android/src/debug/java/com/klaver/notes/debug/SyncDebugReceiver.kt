package com.klaver.notes.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.data.document.ocr.OcrDownloadException
import com.klaver.notes.data.document.ocr.OcrLanguageCatalog
import com.klaver.notes.data.document.ocr.OcrLanguageDownloader
import com.klaver.notes.data.document.ocr.OcrLanguages
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.AttachmentHashes
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.data.sync.SyncManager
import com.klaver.notes.data.sync.SyncWorker
import com.klaver.notes.data.sync.toNote
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditDocumentActivity
import com.klaver.notes.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.SyncTransport
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.attachmentFileOrNull
import com.klaver.notes.utils.backup.exportAsZip
import com.klaver.notes.utils.backup.importAudio
import com.klaver.notes.utils.backup.importZip
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.editor
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.scheduleReminder
import java.io.File
import java.net.InetSocketAddress
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Debug builds only: lets a script do on the phone what a user would do in the app, and look at the
 * result, for the trials of the synchronisation from adb (`scripts/sync-e2e.sh`).
 *
 * Only adb reaches it: the manifest asks the sender for `android.permission.DUMP`, which the shell
 * of adb holds and an app can't get (`SyncDebugReceiverTest`). The names of files (`file`, `image`,
 * `audio`) are plain names of `files/sync-debug/` ([SyncDebugFiles]).
 *
 * ```
 * adb shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC \
 *     --es do <command> [--es title … --es body … --es id … --es label … --es file …]
 * adb shell run-as com.klaver.notes cat files/sync-debug/result.json
 * ```
 *
 * Commands (`do`): `create` (a note: `title`, `body`, optional `label`, `image` = a file of
 * `files/sync-debug/` to attach, `audio` = a recording of `files/sync-debug/` to attach (added as
 * the editor adds a recording, `importAudio`), `file` = a file of `files/sync-debug/` attached as a
 * file (type `mime`), `synth-audio` = seconds of a tone of `hz` Hz (440 by default) recorded by the
 * encoder of the phone (AAC in MPEG-4, as `MediaRecorder`), `hidden` = true, `pinned` = true,
 * `folder` = NOTES, ARCHIVED or DELETED, `list` = true for a list whose items are the lines of
 * `body` (">" before a line: a subtask, then "[x] ": checked or "[/] ": in progress), `reminder-at`
 * = a reminder at this date in milliseconds, its alarm set as the editor sets it), `probe-audio`
 * (`id`: each recording of the note read by `MediaMetadataRetriever` and prepared by `MediaPlayer`,
 * as the player of the app does: its length, or the error), `update` (`id` = identity of the note,
 * then what changes: `title`, `body`, `items` = the lines of a list as `body` of `create`,
 * `folder`, `hidden`, `pinned`), `append` (`id`, `body`: a line added), `bin`, `delete` (for good,
 * with its files), `label` (adds the label `label`), `rename-label` (`label`, `to`), `edit-begin` /
 * `edit-end` (`id`: the note is held, as by an editor with changes not saved yet), `open` (`id`:
 * opens the note in its editor, as a touch on its card; Notes must be on screen), `sync`
 * (synchronises once, as the periodic job does), `job` (has WorkManager run the job of the
 * synchronisation now), `dump` (everything, as JSON), `note` (`id`: that note only, as `dump` gives
 * it, `null` when unknown), `status`, `pair` (`host`, optional `port`: pairs with the computer
 * there, accepted on this side), `unpair` (forgets every paired device, or only the device `id`),
 * `backup-export` (`file`: "Back up now" to this file of `files/sync-debug/`, optional `password`)
 * and `backup-restore` (`file`: "Restore a backup" from this file of `files/sync-debug/`, optional
 * `password`, `duplicates` = false to restore the notes the phone has already).
 *
 * Documents (`archive/document-scanning`), written through `DocumentPages` as the screens of the
 * documents will: `document` (a document: `title`, `body`, `pages` = how many pages, 1 by default;
 * each page has a photo of `original-bytes` bytes and a page made from it of `processed-bytes`
 * bytes, made up here, never the same twice, or with `paper` = true a photo and a page drawn as
 * sheets of paper, that the screens show (sous-étape 09); `text` = words read from each page,
 * followed by "page N"; `pdf` = the pages of an imported PDF (a real PDF of these pages, padded to
 * about `pdf-bytes` bytes: [SyncDebugPdf]) added after them as one entry, with its text when `text`
 * is given; `hidden`, `folder`; answers its `id` and the identities of its `pages`), `page-add`
 * (`id`, `pages`, optional `index`), `page-remove` (`id`, `page` = the identity of a page),
 * `page-move` (`id`, `page`, `index`), `page-rework` (`id`, `page`: the page worked again, a new
 * file turned by `rotation`, drawn with `paper` = true), `page-read` (`id`, `page`, `text`: what
 * the OCR would write for the page, read from the page as it is now or from the fingerprint
 * `source`; answers `result` = WRITTEN, CHANGED, HELD or MISSING), `page-stale` (`id`, `page`: its
 * text marked to read again) and `search` (`keyword`: the titles of the notes the search of the app
 * finds), `share` (`uris`, separated by commas, `type`, `subject`: the files shared to a new
 * document as another app does, `SEND` or `SEND_MULTIPLE`; Notes must be on screen); `paper-text`
 * (with `paper`): lines of words written on each page, separated by "|", for the OCR. Languages of
 * the OCR (sous-étape 16): `ocr-languages` (installed, read, downloads under way), `ocr-download`
 * (`language`: downloaded now by the downloader of the screen, from the real address;
 * `cancel-after` = cancelled after so many milliseconds; answers `outcome` = DOWNLOADED, NETWORK,
 * WRONG_FILE, STORAGE or CANCELLED), `ocr-delete` (`language`). `dump` gives, for each note, the
 * files of its pages with their fingerprints (`pageFiles`) and whether each page is to read again
 * (`needsText`).
 *
 * The answer is written in `files/sync-debug/result.json` (`{"ok":true,…}`), with the `tag` given,
 * so that the script knows the command is done.
 */
class SyncDebugReceiver : BroadcastReceiver(), KoinComponent {
    private val devices: SyncDevices by inject()
    private val manager: SyncManager by inject()
    private val ocrLanguages: OcrLanguages by inject()
    private val ocrDownloader: OcrLanguageDownloader by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pending = goAsync()
        val app = context.applicationContext as ContextWrapper
        thread(name = "notes-sync-debug") {
            val tag = intent.getStringExtra("tag").orEmpty()
            val result =
                try {
                    runBlocking { run(app, intent) }
                } catch (e: Exception) {
                    Log.w(TAG, "failed", e)
                    buildJsonObject {
                        put("ok", false)
                        put("error", "${e.javaClass.simpleName}: ${e.message}")
                    }
                }
            val answer = buildJsonObject {
                put("tag", tag)
                result.forEach { (key, value) -> put(key, value) }
            }
            val directory = File(app.filesDir, DIRECTORY).apply { mkdirs() }
            val temporary = File(directory, "result.tmp")
            temporary.writeText(answer.toString())
            temporary.renameTo(File(directory, "result.json"))
            Log.i(TAG, "done: ${intent.getStringExtra("do")} $tag")
            pending.finish()
        }
    }

    private suspend fun run(
        app: ContextWrapper,
        intent: Intent,
    ): kotlinx.serialization.json.JsonObject {
        val database = NotesDatabase.getDatabase(app).value ?: error("no database")
        val notes = database.getBaseNoteDao()
        val sync = database.getSyncDao()
        fun text(name: String) = intent.getStringExtra(name)
        suspend fun note(): BaseNote {
            val id = text("id") ?: error("id missing")
            return sync.getNoteBySyncId(id) ?: error("unknown note")
        }
        fun ok(vararg values: Pair<String, String?>) = buildJsonObject {
            put("ok", true)
            values.forEach { (key, value) -> put(key, value?.let(::JsonPrimitive) ?: JsonNull) }
        }
        val now = System.currentTimeMillis()
        val documents = DocumentPages(app, database)
        /** Pages made up: for each, a photo and the page made from it, two files of their own. */
        suspend fun scan(count: Int): List<NotePage> =
            (1..count).map {
                // `paper`: pages drawn as sheets of paper, that the screens show (the editor of
                // the documents, the cards); else bytes made up, that only the synchronisation
                // reads
                val paper = text("paper") == "true"
                // `paper-text`: lines written on the page (separated by "|"), for the OCR
                val lines = text("paper-text")?.split("|")
                val original =
                    if (paper) paperImage(app, it, text("title").orEmpty(), photo = true, lines)
                    else madeUpImage(app, text("original-bytes")?.toIntOrNull() ?: 300_000)
                val processed =
                    if (paper) paperImage(app, it, text("title").orEmpty(), photo = false, lines)
                    else madeUpImage(app, text("processed-bytes")?.toIntOrNull() ?: 120_000)
                NotePage(
                    id = UUID.randomUUID().toString().replace("-", ""),
                    original = NoteFile(original, "IMG_$it.jpg", "image/jpeg"),
                    processed = processed,
                    settings = PageSettings(),
                )
            }
        fun pageIds(pages: List<NotePage>) = JsonArray(pages.map { JsonPrimitive(it.id) })
        /**
         * What the OCR writes: [words] read from the page [page] as it is now, or from `source`.
         */
        suspend fun read(noteId: Long, page: NotePage, words: String): PageTextWrite =
            documents.writeText(
                noteId,
                page.id,
                text("source") ?: page.fingerprint,
                PageTextFile(
                    engine = "debug",
                    timestamp = now,
                    pages = listOf(PageTextContent(text = words)),
                ),
            )
        return when (val command = text("do")) {
            "document" -> {
                val scanned = scan(text("pages")?.toIntOrNull() ?: 1)
                // An imported PDF after the pages scanned: one entry, whatever its pages
                val pdfPages = text("pdf")?.toIntOrNull() ?: 0
                val pdf =
                    if (pdfPages <= 0) null
                    else
                        NotePage(
                            id = UUID.randomUUID().toString().replace("-", ""),
                            kind = NotePageKind.PDF,
                            original =
                                NoteFile(
                                    madeUpPdf(
                                        app,
                                        pdfPages,
                                        text("pdf-bytes")?.toIntOrNull() ?: 200_000,
                                    ),
                                    "import.pdf",
                                    "application/pdf",
                                ),
                            pageCount = pdfPages,
                        )
                val pages = scanned + listOfNotNull(pdf)
                val noteId =
                    documents.create(
                        BaseNote(
                            id = 0,
                            type = Type.DOCUMENT,
                            folder = text("folder")?.let(Folder::valueOf) ?: Folder.NOTES,
                            color = BaseNote.COLOR_DEFAULT,
                            title = text("title").orEmpty(),
                            pinned = false,
                            timestamp = now,
                            modifiedTimestamp = now,
                            labels = emptyList(),
                            body = text("body").orEmpty(),
                            spans = emptyList(),
                            items = emptyList(),
                            images = emptyList(),
                            files = emptyList(),
                            audios = emptyList(),
                            reminders = emptyList(),
                            viewMode = NoteViewMode.EDIT,
                            isPinnedToStatus = false,
                            hidden = text("hidden") == "true",
                            pages = pages,
                        )
                    )
                text("text")?.let { words ->
                    scanned.forEachIndexed { index, page ->
                        read(noteId, page, "$words page ${index + 1}")
                    }
                    // The text of the PDF, taken from it when it is imported: one file, a text
                    // for each of its pages
                    if (pdf != null) {
                        documents.writeText(
                            noteId,
                            pdf.id,
                            pdf.fingerprint,
                            PageTextFile(
                                engine = "debug-pdf",
                                timestamp = now,
                                pages =
                                    (1..pdfPages).map {
                                        PageTextContent(
                                            text = "$words pdf page $it",
                                            origin = PageTextOrigin.PDF,
                                        )
                                    },
                            ),
                        )
                    }
                }
                buildJsonObject {
                    put("ok", true)
                    put("id", sync.getNoteSync(noteId)?.syncId)
                    put("pages", pageIds(pages))
                }
            }
            // The languages of the OCR (sous-étape 16), as their screen does
            "ocr-languages" ->
                buildJsonObject {
                    put("ok", true)
                    put(
                        "installed",
                        JsonArray(ocrLanguages.installed().sorted().map(::JsonPrimitive)),
                    )
                    put("active", JsonArray(ocrLanguages.active().map(::JsonPrimitive)))
                    put(
                        "downloading",
                        JsonArray(ocrLanguages.downloadsDir.list().orEmpty().map(::JsonPrimitive)),
                    )
                }
            "ocr-download" -> {
                val language =
                    OcrLanguageCatalog.of(text("language") ?: error("language")) ?: error("unknown")
                val cancelAfter = text("cancel-after")?.toLongOrNull()
                val started = System.nanoTime()
                var received = 0L
                val outcome = coroutineScope {
                    val download = async {
                        try {
                            ocrDownloader.download(language) { done, _ -> received = done }
                            "DOWNLOADED"
                        } catch (e: OcrDownloadException) {
                            e.failure.name
                        }
                    }
                    if (cancelAfter != null) {
                        delay(cancelAfter)
                        val cancelled = System.nanoTime()
                        download.cancel()
                        val result = runCatching { download.await() }.getOrElse { "CANCELLED" }
                        Log.i(
                            TAG,
                            "ocr-download cancelled after $received bytes, ended in " +
                                "${(System.nanoTime() - cancelled) / 1_000_000} ms",
                        )
                        result
                    } else download.await()
                }
                buildJsonObject {
                    put("ok", true)
                    put("outcome", outcome)
                    put("received", received)
                    put("millis", (System.nanoTime() - started) / 1_000_000)
                    put(
                        "installed",
                        JsonArray(ocrLanguages.installed().sorted().map(::JsonPrimitive)),
                    )
                    put(
                        "leftovers",
                        JsonArray(ocrLanguages.downloadsDir.list().orEmpty().map(::JsonPrimitive)),
                    )
                }
            }
            "ocr-delete" ->
                buildJsonObject {
                    put("ok", ocrLanguages.delete(text("language") ?: error("language")))
                    put(
                        "installed",
                        JsonArray(ocrLanguages.installed().sorted().map(::JsonPrimitive)),
                    )
                }
            "page-add" -> {
                val pages = scan(text("pages")?.toIntOrNull() ?: 1)
                val added =
                    documents.add(note().id, pages, text("index")?.toIntOrNull() ?: Int.MAX_VALUE)
                buildJsonObject {
                    put("ok", added)
                    put("pages", pageIds(pages))
                }
            }
            "page-remove" ->
                buildJsonObject {
                    put("ok", documents.remove(note().id, listOf(text("page") ?: error("page"))))
                }
            "page-move" ->
                buildJsonObject {
                    val index = text("index")?.toIntOrNull() ?: error("index missing")
                    put("ok", documents.move(note().id, text("page") ?: error("page"), index))
                }
            "page-rework" -> {
                val processed =
                    if (text("paper") == "true") {
                        paperImage(app, 0, text("title") ?: "Page worked again", photo = false)
                    } else madeUpImage(app, text("processed-bytes")?.toIntOrNull() ?: 120_000)
                val settings = PageSettings(rotation = text("rotation")?.toIntOrNull() ?: 90)
                val done =
                    documents.replaceProcessed(
                        note().id,
                        text("page") ?: error("page missing"),
                        processed,
                        settings,
                    )
                buildJsonObject {
                    put("ok", done)
                    put("processed", processed)
                }
            }
            "page-read" -> {
                val stored = note()
                val page =
                    stored.pages.firstOrNull { it.id == text("page") } ?: error("unknown page")
                val result = read(stored.id, page, text("text").orEmpty())
                buildJsonObject {
                    put("ok", true)
                    put("result", result.name)
                }
            }
            "page-stale" ->
                buildJsonObject {
                    put("ok", documents.markTextStale(note().id, text("page") ?: error("page")))
                }
            "search" ->
                buildJsonObject {
                    put("ok", true)
                    put(
                        "titles",
                        JsonArray(
                            notes
                                .getByKeyword(text("keyword").orEmpty(), Folder.NOTES, "", false)
                                .first()
                                .map { JsonPrimitive(it.title) }
                        ),
                    )
                }
            "create" -> {
                val list = text("list") == "true"
                val body = text("body").orEmpty()
                val image =
                    text("image")?.let { name ->
                        val source = debugFile(app, name)
                        val local = java.util.UUID.randomUUID().toString() + ".png"
                        source.copyTo(File(app.getCurrentImagesDirectory(), local))
                        AttachmentHashes.of(app, SUBFOLDER_IMAGES, local)
                        FileAttachment(local, name, "image/png")
                    }
                val audio =
                    text("audio")?.let { name -> app.importAudio(debugFile(app, name), false) }
                        ?: text("synth-audio")?.toDoubleOrNull()?.let { seconds ->
                            val made = File(app.cacheDir, "synthetic-audio.m4a")
                            try {
                                SyntheticAudio.write(
                                    made,
                                    seconds,
                                    text("hz")?.toDoubleOrNull() ?: DEFAULT_TONE_HZ,
                                )
                                app.importAudio(made, true)
                            } finally {
                                made.delete()
                            }
                        }
                audio?.let { AttachmentHashes.of(app, SUBFOLDER_AUDIOS, it.name) }
                val document =
                    text("file")?.let { name ->
                        val source = debugFile(app, name)
                        val local = java.util.UUID.randomUUID().toString() + "." + source.extension
                        source.copyTo(File(app.getCurrentFilesDirectory(), local))
                        AttachmentHashes.of(app, SUBFOLDER_FILES, local)
                        FileAttachment(
                            local,
                            name,
                            text("mime") ?: "application/octet-stream",
                        )
                    }
                val label = text("label")
                if (label != null) database.getLabelDao().insert(Label(label, 0))
                val created =
                    BaseNote(
                        id = 0,
                        type = if (list) Type.LIST else Type.NOTE,
                        folder = text("folder")?.let(Folder::valueOf) ?: Folder.NOTES,
                        color = BaseNote.COLOR_DEFAULT,
                        title = text("title").orEmpty(),
                        pinned = text("pinned") == "true",
                        timestamp = now,
                        modifiedTimestamp = now,
                        labels = listOfNotNull(label),
                        body = if (list) "" else body,
                        spans = emptyList(),
                        items = if (!list) emptyList() else listItems(body, now),
                        images = listOfNotNull(image),
                        files = listOfNotNull(document),
                        audios = listOfNotNull(audio),
                        reminders =
                            listOfNotNull(
                                text("reminder-at")?.toLongOrNull()?.let {
                                    Reminder(0, java.util.Date(it), null)
                                }
                            ),
                        viewMode = NoteViewMode.EDIT,
                        isPinnedToStatus = false,
                        hidden = text("hidden") == "true",
                    )
                val noteId = notes.insert(created)
                // As the editor does for a reminder added (NoteModel.addReminder)
                created.reminders.forEach { app.scheduleReminder(noteId, it) }
                ok("id" to sync.getNoteSync(noteId)?.syncId)
            }
            "update" -> {
                val before = note()
                notes.insert(
                    before.copy(
                        title = text("title") ?: before.title,
                        body = text("body") ?: before.body,
                        items = text("items")?.let { listItems(it, now) } ?: before.items,
                        folder = text("folder")?.let(Folder::valueOf) ?: before.folder,
                        hidden = text("hidden")?.toBooleanStrict() ?: before.hidden,
                        pinned = text("pinned")?.toBooleanStrict() ?: before.pinned,
                        modifiedTimestamp = now,
                    )
                )
                ok()
            }
            "append" -> {
                val before = note()
                val line = text("body").orEmpty()
                notes.insert(
                    before.copy(
                        body = if (before.body.isEmpty()) line else before.body + "\n" + line,
                        modifiedTimestamp = now,
                    )
                )
                ok()
            }
            "probe-audio" -> {
                val stored = note()
                buildJsonObject {
                    put("ok", true)
                    put(
                        "audios",
                        JsonArray(
                            stored.audios.map { audio ->
                                val file =
                                    app.getCurrentAudioDirectory()?.attachmentFileOrNull(audio.name)
                                buildJsonObject {
                                    put("name", audio.name)
                                    put("duration", audio.duration)
                                    put(
                                        "sha256",
                                        AttachmentHashes.of(app, SUBFOLDER_AUDIOS, audio.name)
                                            ?.sha256,
                                    )
                                    if (file == null || !file.isFile) {
                                        put("error", "missing")
                                        return@buildJsonObject
                                    }
                                    try {
                                        val retriever = MediaMetadataRetriever()
                                        try {
                                            retriever.setDataSource(file.path)
                                            put(
                                                "retrieverDuration",
                                                retriever
                                                    .extractMetadata(
                                                        MediaMetadataRetriever.METADATA_KEY_DURATION
                                                    )
                                                    ?.toLong(),
                                            )
                                            put(
                                                "mimeType",
                                                retriever.extractMetadata(
                                                    MediaMetadataRetriever.METADATA_KEY_MIMETYPE
                                                ),
                                            )
                                        } finally {
                                            retriever.release()
                                        }
                                        val player = MediaPlayer()
                                        try {
                                            player.setDataSource(file.path)
                                            player.prepare()
                                            put("playerDuration", player.duration)
                                        } finally {
                                            player.release()
                                        }
                                    } catch (e: Exception) {
                                        put("error", "${e.javaClass.simpleName}: ${e.message}")
                                    }
                                }
                            }
                        ),
                    )
                }
            }
            "bin" -> ok().also { notes.move(longArrayOf(note().id), Folder.DELETED) }
            "delete" ->
                ok().also {
                    // As the app does: its alarms, the note, then its files
                    val stored = note()
                    app.cancelPinAndReminders(listOf(stored))
                    notes.delete(stored.id)
                    app.deleteAttachments(listOf(stored))
                }
            "label" -> ok().also { database.getLabelDao().insert(Label(text("label")!!, 0)) }
            "rename-label" ->
                ok().also { database.getCommonDao().updateLabel(text("label")!!, text("to")!!) }
            "edit-begin" -> ok().also { NotesBeingEdited.begin(note().id) }
            "edit-end" -> ok().also { NotesBeingEdited.end(note().id) }
            "open" ->
                ok().also {
                    val stored = note()
                    app.startActivity(
                        Intent(app, stored.type.editor)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, stored.id)
                            // A document on its screen "Export" (sous-étape 15)
                            .putExtra(
                                EditDocumentActivity.EXTRA_OPEN_EXPORT,
                                text("export") == "true",
                            )
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            "export" -> {
                // The export of a document (sous-étape 15), to a file of files/sync-debug/
                // (pulled by adb): `format` pdf or jpeg (the JPEG of the pages one after the
                // other: `file` then `-N.jpg`), `quality` low, balanced or high
                val stored = note()
                val exports: DocumentExports by inject()
                val quality =
                    DocumentExportQuality.valueOf((text("quality") ?: "balanced").uppercase())
                        .scanQuality
                val name = text("file") ?: error("file")
                if (text("format") == "jpeg") {
                    var count = 0
                    exports.writeJpegs(stored.pages, quality) { number, jpeg ->
                        debugFile(app, "$name-$number.jpg").writeBytes(jpeg)
                        count++
                    }
                    ok("images" to count.toString())
                } else {
                    val file = debugFile(app, name)
                    file.outputStream().use {
                        exports.writePdf(stored.pages, stored.title, quality, it)
                    }
                    ok("bytes" to file.length().toString())
                }
            }
            "share" ->
                ok().also {
                    // As another app shares files to the document of Notes (sous-étape 13):
                    // `uris` (separated by commas, content URIs Notes can read), `type`, `subject`
                    val uris =
                        text("uris")
                            .orEmpty()
                            .split(',')
                            .filter { it.isNotBlank() }
                            .map { android.net.Uri.parse(it.trim()) }
                    val share =
                        if (uris.size == 1) {
                            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                        } else {
                            Intent(Intent.ACTION_SEND_MULTIPLE)
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                        }
                    app.startActivity(
                        share
                            .setType(text("type") ?: "*/*")
                            .putExtra(Intent.EXTRA_SUBJECT, text("subject"))
                            .setClass(app, EditDocumentActivity::class.java)
                            .addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                    )
                }
            "pair" -> {
                // Asks the computer at `host` to be paired and accepts on this side: the script
                // accepts on the computer, with the code its status shows
                val host = text("host") ?: error("host missing")
                val port = text("port")?.toIntOrNull() ?: SyncTransport.PORT
                val session = devices.client.pair(InetSocketAddress(host, port))
                session.accept()
                val result = session.await()
                buildJsonObject {
                    put("ok", result == PairingSession.Result.PAIRED)
                    put("result", result.name)
                    put("code", session.code)
                }
            }
            "unpair" -> {
                // Every paired device, or only the device `id`
                val id = text("id")
                devices.paired
                    .all()
                    .filter { id == null || it.id == id }
                    .forEach { devices.client.forget(it) }
                ok()
            }
            "job" -> {
                // The job itself, run by WorkManager now (the periodic one can't be run before its
                // time): what the periodic job does when its time comes
                WorkManager.getInstance(app)
                    .enqueue(OneTimeWorkRequest.Builder(SyncWorker::class.java).build())
                ok()
            }
            "sync" -> {
                val done = manager.syncOnce(text("timeout")?.toLongOrNull() ?: SYNC_TIMEOUT_MILLIS)
                buildJsonObject { put("ok", done) }
            }
            "status" ->
                buildJsonObject {
                    put("ok", true)
                    put("device", devices.local.id)
                    put("revision", sync.getRevision())
                    put(
                        "devices",
                        JsonArray(
                            devices.paired.all().map { device ->
                                val status = manager.status.value[device.id]
                                val kept = sync.getDevice(device.id)
                                buildJsonObject {
                                    put("id", device.id)
                                    put("name", device.name)
                                    put("host", device.host)
                                    put("connected", status?.connected == true)
                                    put("upToDate", status?.upToDate == true)
                                    status?.amount?.let { amount ->
                                        put(
                                            "progress",
                                            buildJsonObject {
                                                put("done", amount.done)
                                                put("total", amount.total)
                                                put("bytesDone", amount.bytesDone)
                                                put("bytesTotal", amount.bytesTotal)
                                            },
                                        )
                                    }
                                    put("problem", status?.problem?.name)
                                    put("lastSync", kept?.lastSyncTimestamp)
                                    put("received", kept?.receivedRevision)
                                    put("acknowledged", kept?.acknowledgedRevision)
                                }
                            }
                        ),
                    )
                }
            // One note, as `dump` gives it, without the rest: a dump of every note and of the
            // hashes
            // of their files took 6 s on the Pixel 7 of test (48 notes, 26 documents), longer than
            // what a check of the synchronisation waits (22b, L4)
            "note" ->
                buildJsonObject {
                    put("ok", true)
                    val id = text("id") ?: error("id missing")
                    val stored = sync.getNoteBySyncId(id)
                    put(
                        "note",
                        stored?.let {
                            SyncFormat.json.encodeToJsonElement(
                                com.klaver.notes.shared.model.Note.serializer(),
                                it.toNote(),
                            )
                        } ?: JsonNull,
                    )
                }
            "dump" ->
                buildJsonObject {
                    put("ok", true)
                    put("revision", sync.getRevision())
                    put(
                        "notes",
                        JsonArray(
                            notes.getAll().map { stored ->
                                buildJsonObject {
                                    put("id", sync.getNoteSync(stored.id)?.syncId)
                                    put(
                                        "note",
                                        SyncFormat.json.encodeToJsonElement(
                                            com.klaver.notes.shared.model.Note.serializer(),
                                            stored.toNote(),
                                        ),
                                    )
                                    put(
                                        "pageFiles",
                                        JsonArray(
                                            stored.pages.attachmentKeys().map { (kind, name) ->
                                                val subfolder =
                                                    if (kind == AttachmentKind.IMAGE)
                                                        SUBFOLDER_IMAGES
                                                    else SUBFOLDER_FILES
                                                buildJsonObject {
                                                    put("kind", kind.name)
                                                    put("name", name)
                                                    put(
                                                        "sha256",
                                                        AttachmentHashes.of(app, subfolder, name)
                                                            ?.sha256,
                                                    )
                                                }
                                            }
                                        ),
                                    )
                                    put(
                                        "needsText",
                                        JsonArray(stored.pages.map { JsonPrimitive(it.needsText) }),
                                    )
                                    put(
                                        "documents",
                                        JsonArray(
                                            stored.files.map { file ->
                                                buildJsonObject {
                                                    put("name", file.localName)
                                                    put(
                                                        "sha256",
                                                        AttachmentHashes.of(
                                                                app,
                                                                SUBFOLDER_FILES,
                                                                file.localName,
                                                            )
                                                            ?.sha256,
                                                    )
                                                }
                                            }
                                        ),
                                    )
                                    put(
                                        "files",
                                        JsonArray(
                                            stored.images.map { image ->
                                                val hash =
                                                    AttachmentHashes.of(
                                                        app,
                                                        SUBFOLDER_IMAGES,
                                                        image.localName,
                                                    )
                                                buildJsonObject {
                                                    put("name", image.localName)
                                                    put("sha256", hash?.sha256)
                                                }
                                            }
                                        ),
                                    )
                                }
                            }
                        ),
                    )
                    put(
                        "audios",
                        JsonArray(
                            notes.getAll().flatMap { stored ->
                                stored.audios.map { audio ->
                                    buildJsonObject {
                                        put("id", sync.getNoteSync(stored.id)?.syncId)
                                        put("name", audio.name)
                                        put(
                                            "sha256",
                                            AttachmentHashes.of(app, SUBFOLDER_AUDIOS, audio.name)
                                                ?.sha256,
                                        )
                                    }
                                }
                            }
                        ),
                    )
                    put("labels", JsonArray(sync.getLabels().map { JsonPrimitive(it.value) }))
                    put(
                        "deletedNotes",
                        JsonArray(sync.getDeletedNotesSince(0).map { JsonPrimitive(it.syncId) }),
                    )
                }
            "backup-export" -> {
                // "Back up now", to a file of files/sync-debug/ (pulled by adb)
                // Only a file of files/sync-debug/ is replaced (never the database or another file)
                val file = debugFile(app, text("file") ?: error("file"))
                file.delete()
                val (exportedNotes, exportedAttachments) =
                    app.exportAsZip(
                        Uri.fromFile(file),
                        password = text("password") ?: PASSWORD_EMPTY,
                    )
                ok(
                    "notes" to exportedNotes.toString(),
                    "attachments" to exportedAttachments.toString(),
                )
            }
            "backup-restore" -> {
                // "Restore a backup", from a file of files/sync-debug/ (pushed by adb)
                val file = debugFile(app, text("file") ?: error("file"))
                check(file.isFile) { "no such file" }
                val before = notes.count()
                app.importZip(
                    Uri.fromFile(file),
                    app.getBackupDir(),
                    text("password").orEmpty(),
                    checkDuplicates = text("duplicates") != "false",
                )
                ok("added" to (notes.count() - before).toString())
            }
            else -> error("unknown command: $command")
        }
    }

    /**
     * An image made up, of [size] bytes that are never the same twice (two files of the same
     * content would be sent once), among the images of the app; returns its name. It starts as a
     * JPEG does, and is nothing a decoder reads: the trials look at what is exchanged, not at it.
     */
    private suspend fun madeUpImage(app: ContextWrapper, size: Int): String {
        val name = "${UUID.randomUUID()}.jpg"
        val content = ByteArray(size.coerceAtLeast(JPEG_START.size))
        Random.nextBytes(content)
        JPEG_START.copyInto(content)
        File(app.getCurrentImagesDirectory(), name).writeBytes(content)
        AttachmentHashes.of(app, SUBFOLDER_IMAGES, name)
        return name
    }

    /**
     * A page of paper drawn as a JPEG among the images of the app (the page [number] of [title]:
     * its title, lines of text, its number at the bottom); returns its name. The [photo] is the
     * page on a table, as the camera takes it; else the page alone, as the processing gives it.
     */
    private suspend fun paperImage(
        app: ContextWrapper,
        number: Int,
        title: String,
        photo: Boolean,
        lines: List<String>? = null,
    ): String {
        val name = "${UUID.randomUUID()}.jpg"
        val width = 1240
        val height = 1754
        val bitmap =
            android.graphics.Bitmap.createBitmap(
                if (photo) width + 240 else width,
                if (photo) height + 320 else height,
                android.graphics.Bitmap.Config.ARGB_8888,
            )
        android.graphics.Canvas(bitmap).apply {
            if (photo) {
                drawColor(android.graphics.Color.rgb(120, 98, 78))
                translate(120f, 160f)
            }
            drawRect(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                android.graphics.Paint().apply {
                    color = android.graphics.Color.rgb(250, 249, 245)
                },
            )
            val ink =
                android.graphics.Paint().apply {
                    color = android.graphics.Color.rgb(60, 60, 70)
                    isAntiAlias = true
                }
            drawText(title.ifEmpty { "Document" }, 110f, 200f, ink.apply { textSize = 72f })
            val line =
                android.graphics.Paint().apply { color = android.graphics.Color.rgb(150, 150, 158) }
            if (lines != null) {
                // Real words, for the OCR (sous-étape 16: a page in a language downloaded)
                ink.textSize = 44f
                lines.forEachIndexed { row, words -> drawText(words, 110f, 340f + row * 70f, ink) }
            } else {
                for (row in 0 until 28) {
                    val top = 320f + row * 46f
                    drawRect(110f, top, if (row % 5 == 4) 760f else 1130f, top + 14f, line)
                }
            }
            drawText("$number", width / 2f - 20f, height - 90f, ink.apply { textSize = 48f })
        }
        File(app.getCurrentImagesDirectory(), name).outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
        }
        bitmap.recycle()
        AttachmentHashes.of(app, SUBFOLDER_IMAGES, name)
        return name
    }

    /**
     * A PDF made up, of [size] bytes that are never the same twice, among the files of the app;
     * returns its name. It starts as a PDF does and is nothing a reader opens.
     */
    private suspend fun madeUpPdf(app: ContextWrapper, pages: Int, size: Int): String {
        val name = "${UUID.randomUUID()}.pdf"
        SyncDebugPdf.write(app, File(app.getCurrentFilesDirectory(), name), pages, size)
        AttachmentHashes.of(app, SUBFOLDER_FILES, name)
        return name
    }

    /** The file [name] of `files/sync-debug/`, a plain name only ([SyncDebugFiles]). */
    private fun debugFile(app: ContextWrapper, name: String): File =
        SyncDebugFiles.resolve(File(app.filesDir, DIRECTORY).apply { mkdirs() }, name)

    /**
     * The items of a list from lines: ">" before a line makes it a subtask, then "[x] " checks it
     * and "[/] " starts it (in progress since [now]), in the order of the lines (the order the list
     * is stored in).
     */
    private fun listItems(lines: String, now: Long): List<ListItem> =
        lines.split("\n").mapIndexed { index, line ->
            val isChild = line.startsWith(">")
            val rest = line.removePrefix(">")
            val checked = rest.startsWith("[x] ")
            val started = rest.startsWith("[/] ")
            ListItem(
                rest.removePrefix("[x] ").removePrefix("[/] "),
                checked,
                isChild,
                index,
                mutableListOf(),
                checkedTimestamp = if (checked) now else null,
                startedTimestamp = if (started) now else null,
            )
        }

    private companion object {
        const val TAG = "NotesSyncDebug"
        const val ACTION = "com.klaver.notes.debug.SYNC"
        const val DIRECTORY = "sync-debug"
        const val SYNC_TIMEOUT_MILLIS = 60_000L
        const val DEFAULT_TONE_HZ = 440.0
        val JPEG_START = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    }
}
