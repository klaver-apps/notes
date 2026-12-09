package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.net.Uri
import android.text.SpannableStringBuilder
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import java.util.concurrent.Executors
import kotlin.random.Random
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * Fuzzing of the saves of a note (NoteModel.saveNote since iteration 7: the note taken on the
 * calling thread, items and labels replaced as a whole, lock reduced to the writing, attachments
 * read again under the lock, order of the saves, note marked deleted) through the life of an
 * editor: saves from the main thread and from another one, files added and removed while saves run,
 * moves to the archive or the trash and back, conversion, pin and color, another note opened in the
 * same editor (onNewIntent: checkSave then setState), the editor recreated with a new model on the
 * same note, the same model loading its note again.
 *
 * Invariants: no note inserted twice, the note in the database is the one shown (last change kept),
 * its files are those of the editor (none lost, none deleted back), a note deleted is never written
 * again, a note left for another one keeps what it showed, and a model new or reloaded saves (the
 * order of the saves never stops a save that must be written).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class NoteModelLifecycleFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val SEEDS = 120
    }

    private val mainThread = Executors.newSingleThreadExecutor()
    private val main = mainThread.asCoroutineDispatcher()
    private lateinit var application: Application
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        // The models are never cleared here: the notes they hold would stay held for the tests
        // that come after in this JVM (the ids start again at 1 in each database)
        NotesBeingEdited.clear()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        mainThread.shutdownNow()
    }

    private fun all() = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }

    /** What the note shows, as the database must have it: neither its id nor its dates. */
    private fun BaseNote.shown() =
        copy(id = 0, timestamp = 0, modifiedTimestamp = 0).let {
            if (it.type == Type.NOTE) it.copy(items = listOf()) else it.copy(body = "")
        }

    private suspend fun NoteModel.closeLikeBack() {
        // EditActivity.checkSave
        if (isEmpty()) deleteBaseNote(checkAutoSave = false)
        else if (isModified()) saveNote() else checkBackupOnSave()
    }

    private fun NoteModel.edit(random: Random, marker: String, step: Int) {
        title = "$marker ${random.nextInt(1000)}"
        when (type) {
            Type.NOTE,
            Type.DOCUMENT -> body = SpannableStringBuilder("Texte $step ${random.nextInt(99)}")
            Type.LIST ->
                setItems(
                    List(random.nextInt(1, 30)) {
                        ListItem("Item $step.$it", random.nextBoolean(), false, it, mutableListOf())
                    }
                )
        }
    }

    private fun document(name: String) =
        File(application.cacheDir, name).apply { writeText("%PDF-1.4 $name") }

    /** Waits for the files added or removed on the model's own coroutines to be done. */
    private fun NoteModel.awaitFiles(expected: Int): String? {
        val until = System.currentTimeMillis() + 5_000
        while (
            (files.value.size != expected || addingFiles.value?.inProgress == true) &&
                System.currentTimeMillis() < until
        ) {
            Thread.sleep(10)
        }
        Thread.sleep(50)
        return if (files.value.size == expected) null
        else "files ${files.value.map { it.originalName }} instead of $expected, ${eventBus.value}"
    }

    private fun NoteModel.lock() =
        NoteModel::class
            .java
            .getDeclaredField("attachmentMutex")
            .apply { isAccessible = true }
            .get(this) as Mutex

    /**
     * A3 of the final review (seed 24 of the fuzzing below): a save started while a change of the
     * attachments waited for the lock (here held by the test, as by a save still writing) took the
     * attachments of the database, changed by the editor itself, for a change of another device. It
     * merged them: the note put in the bin by that save was taken out of it in the database ("in
     * the bin on one device, rewritten on the other"), while the editor showed it in the bin; the
     * checked items of a list could be ordered otherwise too.
     */
    @Test
    fun `a file deleted while a save waits leaves the note as shown`() {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        val lock = model.lock()
        runBlocking {
            withTimeout(20_000) {
                withContext(main) {
                    model.setState(0L)
                    model.title = "Bail"
                    model.saveNote(checkBackupOnSave = false)
                    model.addFiles(arrayOf(Uri.fromFile(document("bail.pdf"))))
                    withContext(Dispatchers.IO) { model.awaitFiles(1) }?.let { error(it) }
                    lock.lock()
                    // The file deleted: its change waits for the lock
                    model.deleteFiles(ArrayList(model.files.value))
                    delay(100)
                    // Put in the bin: the save takes the note as shown, then waits for the lock
                    model.folder = Folder.DELETED
                    val save = async { model.saveNote(checkBackupOnSave = false) }
                    delay(100)
                    lock.unlock()
                    save.await()
                }
            }
        }

        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(model.id) }
        assertNotNull(saved)
        assertEquals(Folder.DELETED, saved!!.folder)
        assertEquals(listOf<Any>(), saved.files)
        assertEquals(model.getBaseNote().shown(), saved.shown())
    }

    @Test
    fun `an editor's life leaves its notes as they were shown`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until SEEDS) {
            val random = Random(seed)
            val marker = "Vie$seed"
            val existing =
                if (random.nextInt(3) == 0) {
                    runBlocking(Dispatchers.IO) {
                        database
                            .getBaseNoteDao()
                            .insert(
                                GoogleKeepImporterTest.createBaseNote(
                                    title = "$marker existing",
                                    body = "Ancien",
                                    type = if (random.nextBoolean()) Type.LIST else Type.NOTE,
                                )
                            )
                    }
                } else 0L
            val createInDb = existing != 0L || random.nextBoolean()
            val model =
                EditActivityViewModel(application, NotesPreferences.getInstance(application))
            val steps = mutableListOf<String>()
            // 0 back with text, 1 another note opened, 2 deleted for good, 3 emptied then back
            val end = random.nextInt(4)
            var filesExpected = 0
            var switched: Pair<Long, BaseNote>? = null
            val errors = runBlocking {
                withTimeout(60_000) {
                    withContext(main) {
                        model.setState(existing, createInDb = createInDb)
                        if (existing == 0L && random.nextBoolean()) model.type = Type.LIST
                        model.edit(random, marker, 0)
                        val jobs = mutableListOf<Deferred<Throwable?>>()
                        val found = mutableListOf<Throwable>()
                        fun launchSave(on: kotlin.coroutines.CoroutineContext, what: String) {
                            jobs +=
                                async(on) {
                                    runCatching { model.saveNote(random.nextBoolean()) }
                                        .exceptionOrNull()
                                }
                            steps += what
                        }
                        repeat(random.nextInt(3, 14)) { step ->
                            when (random.nextInt(10)) {
                                0,
                                1 -> {
                                    model.edit(random, marker, step)
                                    steps += "edit"
                                }
                                2 -> launchSave(main, "auto-save")
                                3 -> launchSave(Dispatchers.Default, "save off main")
                                4 -> {
                                    // One adding at a time: the editor shows a dialog meanwhile
                                    // (imports at the same time: ConcurrentFileImportTest)
                                    withContext(Dispatchers.IO) { model.awaitFiles(filesExpected) }
                                        ?.let { found += IllegalStateException(it) }
                                    model.addFiles(
                                        arrayOf(Uri.fromFile(document("f$seed-$step.pdf")))
                                    )
                                    filesExpected++
                                    steps += "add file"
                                }
                                5 -> {
                                    // A file shown is deleted: the adding or deletion before is
                                    // done (else the same file could be deleted twice)
                                    withContext(Dispatchers.IO) { model.awaitFiles(filesExpected) }
                                        ?.let { found += IllegalStateException(it) }
                                    if (filesExpected > 0 && model.files.value.isNotEmpty()) {
                                        model.deleteFiles(
                                            arrayListOf(model.files.value.random(random))
                                        )
                                        filesExpected--
                                        steps += "delete file"
                                    }
                                }
                                6 -> {
                                    model.folder =
                                        listOf(Folder.NOTES, Folder.ARCHIVED, Folder.DELETED)
                                            .random(random)
                                    launchSave(main, "move to ${model.folder}")
                                }
                                7 ->
                                    if (createInDb) {
                                        val to =
                                            if (model.type == Type.NOTE) Type.LIST else Type.NOTE
                                        jobs += async {
                                            runCatching { model.convertTo(to) }.exceptionOrNull()
                                        }
                                        steps += "convert to $to"
                                    }
                                8 -> {
                                    model.pinned = !model.pinned
                                    model.color =
                                        listOf("#FF0000", "#00FF00", "DEFAULT").random(random)
                                    steps += "pin, color"
                                }
                                else -> delay(random.nextLong(0, 5))
                            }
                            if (random.nextBoolean()) yield()
                        }
                        // The files added are imported, as before the user leaves
                        val pending = jobs.toList()
                        jobs.clear()
                        found += pending.awaitAll().filterNotNull()
                        withContext(Dispatchers.IO) { model.awaitFiles(filesExpected) }
                            ?.let { found += IllegalStateException(it) }
                        when (end) {
                            0 -> {
                                model.edit(random, marker, 99)
                                steps += "back"
                                model.closeLikeBack()
                            }
                            1 -> {
                                // onNewIntent: checkSave, then the other note loaded
                                model.edit(random, marker, 98)
                                steps += "other note opened"
                                val other =
                                    withContext(Dispatchers.IO) {
                                        database
                                            .getBaseNoteDao()
                                            .insert(
                                                GoogleKeepImporterTest.createBaseNote(
                                                    title = "${marker}B start",
                                                    body = "Autre",
                                                )
                                            )
                                    }
                                if (random.nextBoolean()) launchSave(main, "auto-save")
                                model.closeLikeBack()
                                val left = model.getBaseNote()
                                switched = model.id to left
                                model.setState(other)
                                model.title = "${marker}B end"
                                model.body = SpannableStringBuilder("Autre modifiée")
                                if (random.nextBoolean()) launchSave(main, "auto-save B")
                                model.closeLikeBack()
                            }
                            2 -> {
                                steps += "deleted"
                                if (random.nextBoolean()) launchSave(main, "auto-save")
                                model.deleteBaseNote(false)
                            }
                            else -> {
                                model.title = ""
                                model.body = SpannableStringBuilder()
                                model.setItems(listOf())
                                if (filesExpected > 0) {
                                    model.deleteFiles(ArrayList(model.files.value))
                                    filesExpected = 0
                                    withContext(Dispatchers.IO) { model.awaitFiles(0) }
                                        ?.let { found += IllegalStateException(it) }
                                }
                                steps += "emptied, back"
                                model.closeLikeBack()
                            }
                        }
                        // A save that comes after: auto-save, rotation
                        if (random.nextBoolean()) launchSave(main, "save after")
                        found += jobs.awaitAll().filterNotNull()
                        found
                    }
                }
            }
            val case =
                "seed $seed (${if (existing != 0L) "existing" else "new, in db $createInDb"}): ${steps.joinToString()}"
            errors.forEach { failures += "$case: $it" }
            val notes = all()
            val mine = notes.filter {
                it.title.startsWith(marker) && !it.title.startsWith("${marker}B")
            }
            when (end) {
                0 ->
                    if (mine.size != 1) failures += "$case: ${mine.size} notes"
                    else if (mine.single().shown() != model.getBaseNote().shown()) {
                        failures +=
                            "$case: saved ${mine.single().shown()}\n  shown ${model.getBaseNote().shown()}"
                    }
                1 -> {
                    val (leftId, left) = switched!!
                    val b = notes.filter { it.title.startsWith("${marker}B") }
                    if (mine.size != 1 || mine.single().id != leftId) {
                        failures +=
                            "$case: ${mine.size} notes left (${mine.map { it.id }}, $leftId)"
                    } else if (mine.single().shown() != left.shown()) {
                        failures += "$case: left ${mine.single().shown()}\n  shown ${left.shown()}"
                    }
                    if (b.map { it.title } != listOf("${marker}B end")) {
                        failures += "$case: other note ${b.map { it.title }}"
                    } else if (b.single().shown() != model.getBaseNote().shown()) {
                        failures +=
                            "$case: other saved ${b.single().shown()}\n  shown ${model.getBaseNote().shown()}"
                    }
                }
                else -> if (notes.isNotEmpty()) failures += "$case: ${notes.size} notes left"
            }
            // The editor recreated (a new model) on the note kept, then the same model reloading
            // it: each saves its change
            if (end == 0 && mine.size == 1) {
                val id = mine.single().id
                val again =
                    EditActivityViewModel(application, NotesPreferences.getInstance(application))
                runBlocking {
                    withContext(main) {
                        again.setState(id)
                        again.title = "$marker recreated"
                        again.saveNote(false)
                        again.setState(id)
                        again.title = "$marker reloaded"
                        again.saveNote(false)
                    }
                }
                val title = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id) }?.title
                if (title != "$marker reloaded") failures += "$case: recreated, saved $title"
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
            if (failures.size > 10) break
        }
        assertEquals(failures.take(10).joinToString("\n"), 0, failures.size)
    }
}
