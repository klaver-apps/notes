package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.text.SpannableStringBuilder
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.util.concurrent.Executors
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * Fuzzing of the saves of a note that overlap (BUG-5-06, BUG-6-12: the lock of NoteModel): a note
 * new (created in the database at the opening, or not, as a file edited in the plain text editor)
 * or already saved, changed while saves run: auto-save after idle time, back (checkSave), rotation
 * (onSaveInstanceState), conversion between text and list. As in the app, every save starts from
 * the main thread (here one thread of its own) and writes on Dispatchers.IO. At the end, the
 * database has the note once, as it is shown (or none, closed empty).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class NoteModelConcurrentSaveFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val SEEDS = 150
        private const val INTERLEAVED_SEEDS = 300
    }

    private val mainThread = Executors.newSingleThreadExecutor()
    private val main = mainThread.asCoroutineDispatcher()

    private lateinit var database: NotesDatabase

    /** A database of its own: the one of the app may have been closed by another test. */
    @Before
    fun setUp() {
        val application = ApplicationProvider.getApplicationContext<Application>()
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
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        mainThread.shutdownNow()
    }

    private fun notesTitled(marker: String) =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }
            .filter { it.title.startsWith(marker) }

    /** What the note shows, as the database must have it: neither its id nor its dates. */
    private fun BaseNote.shown() =
        copy(id = 0, timestamp = 0, modifiedTimestamp = 0).let {
            if (it.type == Type.NOTE) it.copy(items = listOf()) else it.copy(body = "")
        }

    private fun NoteModel.edit(random: Random, marker: String, step: Int) {
        title = "$marker ${random.nextInt(1000)}"
        when (type) {
            Type.NOTE,
            Type.DOCUMENT ->
                body = SpannableStringBuilder("Texte $step\n- ligne ${random.nextInt(99)}")
            Type.LIST ->
                setItems(
                    List(random.nextInt(1, 5)) {
                        ListItem("Item $step.$it", random.nextBoolean(), false, it, mutableListOf())
                    }
                )
        }
    }

    private suspend fun NoteModel.closeLikeBack() {
        // EditActivity.checkSave
        if (isEmpty()) deleteBaseNote(checkAutoSave = false)
        else if (isModified()) saveNote() else checkBackupOnSave()
    }

    @Test
    fun `saves that overlap leave the note once, as it is shown`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val failures = mutableListOf<String>()
        for (seed in 0 until SEEDS) {
            val random = Random(seed)
            val marker = "Fuzz$seed"
            val existing =
                if (random.nextInt(3) == 0) {
                    runBlocking(Dispatchers.IO) {
                        database
                            .getBaseNoteDao()
                            .insert(
                                com.klaver.notes.data.imports.google.GoogleKeepImporterTest
                                    .createBaseNote(title = "$marker existing", body = "Ancien")
                            )
                    }
                } else 0L
            val createInDb = existing != 0L || random.nextBoolean()
            val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
            val steps = mutableListOf<String>()
            val closedEmpty = random.nextInt(5) == 0
            var crashed: Throwable? = null
            /** A save, as the app launches it: an exception would stop the app (BUG-7-04). */
            fun kotlinx.coroutines.CoroutineScope.op(block: suspend () -> Unit) = launch {
                try {
                    block()
                } catch (e: ConcurrentModificationException) {
                    crashed = e
                }
            }
            runBlocking {
                withTimeout(60_000) {
                    withContext(main) {
                        model.setState(existing, createInDb = createInDb)
                        val jobs = mutableListOf<Job>()
                        repeat(random.nextInt(2, 10)) { step ->
                            when (random.nextInt(6)) {
                                0,
                                1 -> {
                                    model.edit(random, marker, step)
                                    steps += "edit"
                                }
                                2 -> {
                                    jobs += op { model.saveNote(checkBackupOnSave = false) }
                                    steps += "auto-save"
                                }
                                3 -> {
                                    jobs += op { model.saveNote(random.nextBoolean()) }
                                    steps += "rotation"
                                }
                                4 ->
                                    if (createInDb) {
                                        val to =
                                            if (model.type == Type.NOTE) Type.LIST else Type.NOTE
                                        jobs += op { model.convertTo(to) }
                                        steps += "convert to $to"
                                    }
                                else -> {
                                    // Back with a save still running: the last step below
                                    model.edit(random, marker, step)
                                    jobs += op { model.saveNote(checkBackupOnSave = false) }
                                    steps += "edit, auto-save"
                                }
                            }
                            if (random.nextBoolean()) yield()
                            if (random.nextInt(4) == 0) delay(random.nextLong(1, 5))
                        }
                        if (closedEmpty) {
                            model.title = ""
                            model.body = SpannableStringBuilder()
                            model.setItems(listOf())
                            steps += "emptied"
                        } else {
                            model.edit(random, marker, 99)
                            steps += "edit"
                        }
                        jobs += op { model.closeLikeBack() }
                        steps += "back"
                        jobs.joinAll()
                    }
                }
            }
            val saved = notesTitled(marker)
            val expectedCount = if (closedEmpty) 0 else 1
            val case =
                "seed $seed (${if (existing != 0L) "existing" else "new, in db $createInDb"}): ${steps.joinToString()}"
            crashed?.let { failures += "$case: $it (BUG-7-04)" }
            if (saved.size != expectedCount && !(closedEmpty && saved.isEmpty())) {
                failures += "$case: ${saved.size} notes instead of $expectedCount"
            } else if (!closedEmpty && saved.single().shown() != model.getBaseNote().shown()) {
                failures +=
                    "$case: saved ${saved.single().shown()}\n  shown ${model.getBaseNote().shown()}"
            }
            val empty =
                runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }
                    .filter { it.title.isEmpty() && it.body.isEmpty() && it.items.isEmpty() }
            // BUG-7-03: the note emptied then closed was deleted while a save still ran, which
            // wrote it again, empty
            if (empty.isNotEmpty()) failures += "$case: ${empty.size} empty notes left (BUG-7-03)"
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    private fun NoteModel.lock() =
        NoteModel::class
            .java
            .getDeclaredField("attachmentMutex")
            .apply { isAccessible = true }
            .get(this) as kotlinx.coroutines.sync.Mutex

    /**
     * BUG-7-03: a note emptied, then closed by back (checkSave: deleteBaseNote) while a save of it
     * waits for the lock of NoteModel (here held by the test, as by a save still writing): the
     * deletion didn't wait for the lock, the save then wrote the note again, empty. An empty note
     * was left in the list.
     *
     * The deletion now waits for the lock too: back is started while the lock is held, then the
     * lock is released, as the save writing ends (the test held it until back returned, which a
     * deletion waiting for the lock can't do).
     */
    @Test
    fun `a note emptied and closed while a save waits is not written again`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
        val lock = model.lock()
        runBlocking {
            withTimeout(20_000) {
                withContext(main) {
                    model.setState(0L)
                    model.title = "Courses"
                    model.saveNote(checkBackupOnSave = false)
                    lock.lock()
                    // Auto-save after idle time, waiting for the save before it
                    val autoSave = launch { model.saveNote(checkBackupOnSave = false) }
                    delay(100)
                    // The user empties the note and goes back
                    model.title = ""
                    val back = launch { model.closeLikeBack() }
                    delay(100)
                    lock.unlock()
                    joinAll(autoSave, back)
                    // A save that comes after (auto-save, rotation): nothing written
                    model.saveNote(checkBackupOnSave = false)
                }
            }
        }

        assertEquals(
            listOf<BaseNote>(),
            runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() },
        )
    }

    /**
     * BUG-7-03, for a new note not in the database (a file edited in place, converted into a note):
     * its first save inserts it while back deletes it (nothing to delete yet). The note is deleted
     * once inserted, and not inserted again.
     */
    @Test
    fun `a new note closed empty while it is inserted is not left`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
        val lock = model.lock()
        runBlocking {
            withTimeout(20_000) {
                withContext(main) {
                    model.setState(0L, createInDb = false)
                    model.title = "Courses"
                    lock.lock()
                    val save = launch { model.saveNote(checkBackupOnSave = false) }
                    delay(100)
                    model.title = ""
                    val back = launch { model.closeLikeBack() }
                    delay(100)
                    lock.unlock()
                    joinAll(save, back)
                    model.saveNote(checkBackupOnSave = false)
                }
            }
        }

        assertEquals(
            listOf<BaseNote>(),
            runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() },
        )
    }

    /**
     * BUG-7-04: a save reads the items of the list on Dispatchers.IO (getBaseNote, in the lock),
     * while the main thread replaces them (EditListActivity.updateModel and finish: setItems, which
     * clears the list then fills it): ConcurrentModificationException, uncaught in the coroutine of
     * the save, the app stops. Here the main thread replaces the items while one save runs.
     */
    /** Witness of BUG-7-04: the same list, saved without being replaced meanwhile. */
    @Test
    fun `a long list is saved whole`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
        val items = List(10_000) { ListItem("Item $it", false, false, it, mutableListOf()) }
        val id = runBlocking {
            withContext(main) {
                model.setState(0L)
                model.type = Type.LIST
                model.title = "Courses"
                model.setItems(items)
                model.saveNote(checkBackupOnSave = false)
            }
        }
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        assertEquals(items.size, saved.items.size)
    }

    @Test
    fun `a list replaced on the main thread while a save reads it is saved`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
        val items = List(10_000) { ListItem("Item $it", false, false, it, mutableListOf()) }
        val (error, id) =
            runBlocking {
                withContext(main) {
                    model.setState(0L)
                    model.type = Type.LIST
                    model.title = "Courses"
                    model.setItems(items)
                    // Auto-save, then back (EditListActivity.finish: setItems) while it runs
                    val save =
                        async(Dispatchers.Default) {
                            runCatching { model.saveNote(checkBackupOnSave = false) }
                                .exceptionOrNull()
                        }
                    while (save.isActive) model.setItems(items)
                    save.await() to model.id
                }
            }

        assertEquals(null, error)
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        assertEquals(items.size, saved.items.size)
    }

    /**
     * BUG-7-03 and BUG-7-04, repeated: saves started from the main thread (auto-save, rotation,
     * back) and from another thread (as the crash handler), while the main thread replaces the
     * items (EditListActivity.updateModel), changes them in place (ListManager), empties the note
     * and closes it, or deletes it for good. Every save ends without exception, a deleted note is
     * never written again, and a note kept is in the database once, as it is shown.
     */
    @Test
    fun `saves, lists replaced and deletions interleaved leave the note as shown`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val failures = mutableListOf<String>()
        for (seed in 0 until INTERLEAVED_SEEDS) {
            val random = Random(seed)
            val marker = "Mix$seed"
            val existing =
                if (random.nextInt(3) == 0) {
                    runBlocking(Dispatchers.IO) {
                        database
                            .getBaseNoteDao()
                            .insert(
                                com.klaver.notes.data.imports.google.GoogleKeepImporterTest
                                    .createBaseNote(title = "$marker existing", body = "Ancien")
                                    .copy(type = Type.LIST)
                            )
                    }
                } else 0L
            val createInDb = existing != 0L || random.nextBoolean()
            val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
            // How the note ends: closed with text, closed empty, or deleted for good
            val end = random.nextInt(4)
            val steps = mutableListOf<String>()
            fun items(step: Int) =
                List(random.nextInt(1, 300)) {
                    ListItem("Item $step.$it", random.nextBoolean(), false, it, mutableListOf())
                }
            val errors = runBlocking {
                withTimeout(120_000) {
                    withContext(main) {
                        model.setState(existing, createInDb = createInDb)
                        model.type = Type.LIST
                        model.title = "$marker 0"
                        model.setItems(items(0))
                        val saves = mutableListOf<kotlinx.coroutines.Deferred<Throwable?>>()
                        fun save(on: kotlin.coroutines.CoroutineContext, what: String) {
                            saves +=
                                async(on) {
                                    runCatching { model.saveNote(random.nextBoolean()) }
                                        .exceptionOrNull()
                                }
                            steps += what
                        }
                        repeat(random.nextInt(3, 15)) { step ->
                            when (random.nextInt(6)) {
                                0 -> save(main, "save")
                                1 -> save(Dispatchers.Default, "save off main")
                                2 -> {
                                    val replaced = items(step)
                                    repeat(random.nextInt(1, 40)) {
                                        model.setItems(replaced)
                                        if (random.nextBoolean()) yield()
                                    }
                                    steps += "replace"
                                }
                                3 -> {
                                    model.items.forEach { item ->
                                        item.body = "${item.body}+"
                                        item.checked = !item.checked
                                    }
                                    model.title = "$marker $step"
                                    steps += "change in place"
                                }
                                4 -> {
                                    model.setItems(items(step))
                                    save(main, "replace, save")
                                }
                                else -> delay(random.nextLong(0, 4))
                            }
                            if (random.nextBoolean()) yield()
                        }
                        when (end) {
                            0 -> {
                                model.title = ""
                                model.body = SpannableStringBuilder()
                                model.setItems(listOf())
                                steps += "emptied, back"
                                saves += async {
                                    runCatching { model.closeLikeBack() }.exceptionOrNull()
                                }
                            }
                            1 -> {
                                steps += "deleted"
                                saves += async {
                                    runCatching { model.deleteBaseNote(false) }.exceptionOrNull()
                                }
                            }
                            else -> {
                                model.title = "$marker end"
                                model.setItems(items(99))
                                steps += "back"
                                saves += async {
                                    runCatching { model.closeLikeBack() }.exceptionOrNull()
                                }
                            }
                        }
                        // Saves that come after: auto-save, rotation
                        if (random.nextBoolean()) save(main, "save after")
                        saves.awaitAll().filterNotNull()
                    }
                }
            }
            val case =
                "seed $seed (${if (existing != 0L) "existing" else "new, in db $createInDb"}): ${steps.joinToString()}"
            errors.forEach { failures += "$case: $it" }
            val all = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }
            val saved = all.filter { it.title.startsWith(marker) }
            when {
                end < 2 && all.isNotEmpty() ->
                    failures += "$case: ${all.size} notes left instead of none"
                end >= 2 && (all.size != 1 || saved.size != 1) ->
                    failures += "$case: ${all.size} notes, ${saved.size} of the note"
                end >= 2 && saved.single().shown() != model.getBaseNote().shown() ->
                    failures +=
                        "$case: saved ${saved.single().shown()}\n  shown ${model.getBaseNote().shown()}"
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
            if (failures.size > 10) break
        }
        assertEquals(failures.take(10).joinToString("\n"), 0, failures.size)
    }
}
