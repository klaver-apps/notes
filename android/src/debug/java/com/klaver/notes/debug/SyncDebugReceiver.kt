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
import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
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
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.scheduleReminder
import java.io.File
import java.net.InetSocketAddress
import kotlin.concurrent.thread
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
 * synchronisation now), `dump` (everything, as JSON), `status`, `pair` (`host`, optional `port`:
 * pairs with the computer there, accepted on this side), `unpair` (forgets every paired device, or
 * only the device `id`), `backup-export` (`file`: "Back up now" to this file of
 * `files/sync-debug/`, optional `password`) and `backup-restore` (`file`: "Restore a backup" from
 * this file of `files/sync-debug/`, optional `password`, `duplicates` = false to restore the notes
 * the phone has already).
 *
 * The answer is written in `files/sync-debug/result.json` (`{"ok":true,…}`), with the `tag` given,
 * so that the script knows the command is done.
 */
class SyncDebugReceiver : BroadcastReceiver(), KoinComponent {
    private val devices: SyncDevices by inject()
    private val manager: SyncManager by inject()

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
        return when (val command = text("do")) {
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
                    val editor =
                        when (stored.type) {
                            Type.NOTE,
                            Type.DOCUMENT -> EditNoteActivity::class.java
                            Type.LIST -> EditListActivity::class.java
                        }
                    app.startActivity(
                        Intent(app, editor)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, stored.id)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
                                    put("filePercent", status?.filePercent)
                                    put("problem", status?.problem?.name)
                                    put("lastSync", kept?.lastSyncTimestamp)
                                    put("received", kept?.receivedRevision)
                                    put("acknowledged", kept?.acknowledgedRevision)
                                }
                            }
                        ),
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
    }
}
