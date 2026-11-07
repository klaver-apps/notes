package com.klaver.notes.utils

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Attachment
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The files of the attachments through everything that copies, shares, moves or deletes them, in
 * random sequences (fixed seeds): notes created, shared files (notes duplicated by older versions,
 * restored backups), duplication, attachment removed from a note, notes deleted forever (editor,
 * selection, bin emptied, automatic removal), bin and restore, switch of the storage (whole, or
 * interrupted with files left on both sides).
 *
 * After every step: each attachment of each note of the database has its file, with its content, in
 * one of both storages; and no file is left that no note references (the files of deleted notes are
 * deleted). A failure gives the seed and the shortest sequence that still fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class AttachmentLifecycleFuzzTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    private val dao
        get() = database.getBaseNoteDao()

    private val days30 = 30L * 24 * 60 * 60 * 1000

    // Operations, replayable: the notes they act on are picked by index modulo the notes there are

    sealed class Op {
        data class Create(val folder: Folder, val images: Int, val files: Int, val audios: Int) :
            Op()

        /** A note sharing the files of another (duplicated by an older version, or restored). */
        data class Share(val pick: Int) : Op()

        data class Duplicate(val picks: List<Int>) : Op()

        /** An image, file or audio removed from a note in its editor. */
        data class RemoveAttachment(val pick: Int, val which: Int) : Op()

        data class DeleteFromEditor(val pick: Int) : Op()

        data class DeleteSelection(val picks: List<Int>) : Op()

        data class MoveToBin(val pick: Int, val daysAgo: Int) : Op()

        data class Restore(val pick: Int) : Op()

        object EmptyBin : Op() {
            override fun toString() = "EmptyBin"
        }

        object AutoRemove : Op() {
            override fun toString() = "AutoRemove"
        }

        object SwitchStorage : Op() {
            override fun toString() = "SwitchStorage"
        }

        /** A switch of the storage killed in the middle: some files moved, or only copied. */
        data class InterruptedSwitch(val seed: Int, val copyOnly: Boolean) : Op()
    }

    private var counter = 0
    private val contents = HashMap<String, String>()

    private fun write(directory: File, name: String): String {
        val content = "content of $name ${counter++}"
        File(directory, name).writeText(content)
        contents[name] = content
        return name
    }

    private fun newImage() =
        FileAttachment(
            write(application.getCurrentImagesDirectory(), "img${counter}.jpg"),
            "photo.jpg",
            "image/jpeg",
        )

    private fun newFile() =
        FileAttachment(
            write(application.getCurrentFilesDirectory(), "file${counter}.pdf"),
            "doc.pdf",
            "application/pdf",
        )

    private fun newAudio() =
        Audio(write(application.getCurrentAudioDirectory(), "audio${counter}.m4a"), 1000L, 0L)

    private fun note(
        folder: Folder,
        modified: Long = System.currentTimeMillis(),
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
    ) =
        BaseNote(
            0,
            Type.NOTE,
            folder,
            BaseNote.COLOR_DEFAULT,
            "Title",
            false,
            modified,
            modified,
            listOf(),
            "Body",
            listOf(),
            listOf(),
            images,
            files,
            audios,
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private fun BaseNote.attachments(): List<Pair<String, String>> =
        images.map { SUBFOLDER_IMAGES to it.localName } +
            files.map { SUBFOLDER_FILES to it.localName } +
            audios.map { SUBFOLDER_AUDIOS to it.name }

    private fun storages(): List<File> =
        listOf(application.getPrivateAttachmentsRoot(), application.getExternalMediaDirectory())

    private fun filesOnDisk(): List<Pair<String, File>> =
        storages().flatMap { root ->
            listOf(SUBFOLDER_IMAGES, SUBFOLDER_FILES, SUBFOLDER_AUDIOS).flatMap { sub ->
                File(root, sub).listFiles().orEmpty().filter { it.isFile }.map { sub to it }
            }
        }

    private fun List<BaseNote>.pick(index: Int) = if (isEmpty()) null else this[index % size]

    private fun apply(op: Op) = runBlocking {
        val notes = dao.getAll().sortedBy { it.id }
        when (op) {
            is Op.Create ->
                dao.insert(
                    note(
                        op.folder,
                        images = List(op.images) { newImage() },
                        files = List(op.files) { newFile() },
                        audios = List(op.audios) { newAudio() },
                    )
                )
            is Op.Share -> {
                val other = notes.pick(op.pick) ?: return@runBlocking
                dao.insert(
                    other.copy(id = 0, folder = Folder.ARCHIVED, title = "${other.title} shared")
                )
            }
            is Op.Duplicate -> {
                val originals = op.picks.mapNotNull { notes.pick(it) }.distinctBy { it.id }
                if (originals.isEmpty()) return@runBlocking
                val ids = EditActivityViewModel(application, preferences).duplicateNotes(originals)
                // The copies: same contents under their own names
                ids.zip(originals).forEach { (id, original) ->
                    val copy = dao.get(id)!!
                    copy.attachments().zip(original.attachments()).forEach { (copied, from) ->
                        contents[copied.second] = contents[from.second] ?: ""
                    }
                }
            }
            is Op.RemoveAttachment -> {
                val note = notes.pick(op.pick) ?: return@runBlocking
                val all: List<Attachment> = note.images + note.files + note.audios
                if (all.isEmpty()) return@runBlocking
                val removed = all[op.which % all.size]
                // As NoteModel.deleteImages / deleteFiles / deleteAudio
                when (removed) {
                    is Audio -> dao.updateAudios(note.id, note.audios - removed)
                    is FileAttachment ->
                        if (removed in note.images) dao.updateImages(note.id, note.images - removed)
                        else dao.updateFiles(note.id, note.files - removed)
                }
                application.deleteAttachments(arrayListOf(removed))
            }
            is Op.DeleteFromEditor -> {
                val note = notes.pick(op.pick) ?: return@runBlocking
                val model = EditActivityViewModel(application, preferences)
                model.setState(note.id)
                model.deleteBaseNote(checkAutoSave = false)
            }
            is Op.DeleteSelection -> {
                // As NotesFragmentViewModel.deleteSelectedBaseNotes, then ModelFolderObserver
                val selected = op.picks.mapNotNull { notes.pick(it) }.distinctBy { it.id }
                dao.delete(selected.map { it.id }.toLongArray())
                application.deleteAttachments(selected)
            }
            is Op.MoveToBin -> {
                val note = notes.pick(op.pick) ?: return@runBlocking
                dao.move(
                    longArrayOf(note.id),
                    Folder.DELETED,
                    System.currentTimeMillis() - op.daysAgo * 24L * 60 * 60 * 1000,
                )
            }
            is Op.Restore -> {
                val note =
                    notes.filter { it.folder == Folder.DELETED }.pick(op.pick) ?: return@runBlocking
                dao.move(longArrayOf(note.id), Folder.NOTES)
            }
            Op.EmptyBin -> {
                // As DeletedViewModel.deleteAllTrashedBaseNotes
                val ids = dao.getDeletedNoteIds(hidden = false)
                val attachments =
                    dao.getDeletedNoteImages(hidden = false).flatMap {
                        Converters.jsonToFiles(it)
                    } +
                        dao.getDeletedNoteFiles(hidden = false).flatMap {
                            Converters.jsonToFiles(it)
                        } +
                        dao.getDeletedNoteAudios(hidden = false).flatMap {
                            Converters.jsonToAudios(it)
                        }
                dao.deleteFrom(Folder.DELETED, hidden = false)
                application.deleteAttachments(attachments, ids)
            }
            Op.AutoRemove -> {
                preferences.autoRemoveDeletedNotesAfterDays.save(30)
                application.removeOldDeletedNotes(preferences)
            }
            Op.SwitchStorage -> {
                // As DatabaseTransitionActivity: files moved, then the preference saved
                val public = preferences.dataInPublicFolder.value
                application.migrateAllAttachments(toPrivate = public)
                switches++
                preferences.dataInPublicFolder.save(!public)
            }
            is Op.InterruptedSwitch -> {
                val random = Random(op.seed)
                val public = preferences.dataInPublicFolder.value
                val (from, to) = if (public) storages().reversed() else storages()
                filesOnDisk()
                    .filter { (_, file) -> file.path.startsWith(from.path) }
                    .filter { random.nextBoolean() }
                    .forEach { (sub, file) ->
                        val target = File(File(to, sub).apply { mkdirs() }, file.name)
                        file.copyTo(target, overwrite = true)
                        if (!op.copyOnly) file.delete()
                    }
            }
        }
    }

    private var checkedAttachments = 0
    private var switches = 0

    /** The first broken invariant, null if none. */
    private fun check(): String? {
        val notes = dao.getAll()
        val referenced = HashSet<Pair<String, String>>()
        for (note in notes) {
            for ((sub, name) in note.attachments()) {
                // Images and files share the names (an image attached as a file)
                referenced += if (sub == SUBFOLDER_AUDIOS) sub to name else SUBFOLDER_FILES to name
                val file = application.resolveAttachmentFile(sub, name)
                if (file == null || !file.isFile) {
                    return "note ${note.id} (${note.folder}): the file of '$sub/$name' is missing"
                }
                checkedAttachments++
                val expected = contents[name]
                if (expected != null && file.readText() != expected) {
                    return "note ${note.id} (${note.folder}): '$sub/$name' has another content"
                }
            }
        }
        for ((sub, file) in filesOnDisk()) {
            val key =
                if (sub == SUBFOLDER_AUDIOS) sub to file.name else SUBFOLDER_FILES to file.name
            if (key !in referenced) return "the file '$sub/${file.name}' is left, no note has it"
        }
        return null
    }

    private fun reset() {
        database.clearAllTables()
        storages().forEach { root ->
            listOf(SUBFOLDER_IMAGES, SUBFOLDER_FILES, SUBFOLDER_AUDIOS).forEach {
                File(root, it).deleteRecursively()
            }
        }
        preferences.dataInPublicFolder.save(false)
        contents.clear()
    }

    /** The ops made up to the first failure, with its message; null if none fails. */
    private fun run(ops: List<Op>): Pair<Int, String>? {
        reset()
        ops.forEachIndexed { index, op ->
            apply(op)
            check()?.let {
                return index to it
            }
        }
        return null
    }

    private fun randomOp(random: Random): Op =
        when (random.nextInt(100)) {
            in 0 until 22 ->
                Op.Create(
                    Folder.entries.random(random),
                    random.nextInt(3),
                    random.nextInt(2),
                    random.nextInt(2),
                )
            in 22 until 28 -> Op.Share(random.nextInt(100))
            in 28 until 40 -> Op.Duplicate(List(1 + random.nextInt(3)) { random.nextInt(100) })
            in 40 until 50 -> Op.RemoveAttachment(random.nextInt(100), random.nextInt(10))
            in 50 until 56 -> Op.DeleteFromEditor(random.nextInt(100))
            in 56 until 62 ->
                Op.DeleteSelection(List(1 + random.nextInt(3)) { random.nextInt(100) })
            in 62 until 72 -> Op.MoveToBin(random.nextInt(100), random.nextInt(60))
            in 72 until 77 -> Op.Restore(random.nextInt(100))
            in 77 until 81 -> Op.EmptyBin
            in 81 until 86 -> Op.AutoRemove
            in 86 until 93 -> Op.SwitchStorage
            else -> Op.InterruptedSwitch(random.nextInt(), random.nextBoolean())
        }

    /** Removes operations one by one while the same kind of failure still happens. */
    private fun minimize(ops: List<Op>, message: String): List<Op> {
        val kind = message.substringAfter(": ").replace(Regex("'[^']*'"), "''")
        var current = ops
        var changed = true
        while (changed) {
            changed = false
            for (index in current.indices.reversed()) {
                val candidate = current.filterIndexed { i, _ -> i != index }
                val failure = run(candidate)
                if (
                    failure != null &&
                        failure.second.substringAfter(": ").replace(Regex("'[^']*'"), "''") == kind
                ) {
                    current = candidate.take(failure.first + 1)
                    changed = true
                    break
                }
            }
        }
        return current
    }

    @Test
    fun `random sequences keep the file of every attachment and leave no file behind`() {
        var steps = 0
        for (seed in 0 until 40) {
            val random = Random(seed)
            val ops = List(30) { randomOp(random) }
            val failure = run(ops)
            steps += ops.size
            if (failure != null) {
                val minimal = minimize(ops.take(failure.first + 1), failure.second)
                val message = run(minimal)?.second ?: failure.second
                fail("seed $seed: $message\nminimal sequence:\n${minimal.joinToString("\n")}")
            }
        }
        assertTrue(steps >= 1200)
        assertTrue("$checkedAttachments attachments checked", checkedAttachments > 2000)
        assertTrue("$switches switches", switches > 50)
    }
}
