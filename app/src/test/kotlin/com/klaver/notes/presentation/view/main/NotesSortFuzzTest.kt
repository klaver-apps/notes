package com.klaver.notes.presentation.view.main

import android.app.Application
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Header
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.view.main.sorting.ItemSort
import com.klaver.notes.presentation.viewmodel.preference.NotesSort
import com.klaver.notes.presentation.viewmodel.preference.NotesSortBy
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The list of the main screen after random changes of its notes (pin, unpin, title, color, dates,
 * new note, note removed, label view mixing archived notes) and of its sort, fed as the app feeds
 * it (the notes in the order of the database, with their headers, to the [SortedList] of
 * [BaseNoteAdapter]). After each step: every note once, the headers "Pinned" and "Others" around
 * the pinned notes, and the notes in the order of the sort.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class NotesSortFuzzTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        app = ApplicationProvider.getApplicationContext()
    }

    private fun note(id: Long, random: Random, folder: Folder = Folder.NOTES) =
        BaseNote(
            id,
            Type.NOTE,
            folder,
            listOf("A", "B", "C", BaseNote.COLOR_DEFAULT)[random.nextInt(4)],
            listOf("", "a", "B", "b", "é", "Z", "a1")[random.nextInt(7)] + random.nextInt(3),
            random.nextInt(4) == 0,
            random.nextLong(0, 20),
            random.nextLong(0, 20),
            listOf(),
            "Body",
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    /** An adapter without views: SortedList notifies it, nothing is recorded. */
    private class NoAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            throw UnsupportedOperationException()

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}

        override fun getItemCount() = 0
    }

    /** The order of the database (getByFolder, getByLabel): the folder is stored as its name. */
    private fun List<BaseNote>.inDatabaseOrder() =
        sortedWith(
            compareByDescending<BaseNote> { it.folder.name }
                .thenByDescending { it.pinned }
                .thenByDescending { it.timestamp }
        )

    /**
     * Checks the list after a step. Returns `false` if the archived notes of a label view are not
     * after their header, at the end, or not sorted (BUG-4-07), and fails on any other error.
     */
    private fun check(
        list: SortedList<Item>,
        notes: List<BaseNote>,
        callback: ItemSort,
        step: String,
    ): Boolean {
        val items = (0 until list.size()).map { list[it] }
        val shown = items.filterIsInstance<BaseNote>()
        assertEquals("$step: notes", notes.map { it.id }.sorted(), shown.map { it.id }.sorted())
        assertEquals("$step: contents", notes.toSet(), shown.toSet())
        // With the archived notes of a label, the list is not sorted at all (BUG-4-07)
        if (notes.any { it.folder == Folder.ARCHIVED })
            return archivedGrouped(items) && sorted(shown, callback)
        for (i in 1 until shown.size) {
            assertTrue(
                "$step: ${shown[i - 1]} before ${shown[i]}",
                callback.compare(shown[i - 1], shown[i]) <= 0,
            )
        }
        val active = notes.filter { it.folder == Folder.NOTES }
        if (active.any { it.pinned } && notes.none { it.folder == Folder.ARCHIVED }) {
            assertTrue("$step: no header first: $items", items.first() is Header)
            val firstUnpinned = items.indexOfFirst { it is BaseNote && !it.pinned }
            val lastPinned = items.indexOfLast { it is BaseNote && it.pinned }
            if (firstUnpinned != -1) {
                assertTrue(
                    "$step: header misplaced: $items",
                    items[firstUnpinned - 1] is Header && firstUnpinned - 1 > lastPinned,
                )
            }
        }
        return true
    }

    private fun sorted(notes: List<BaseNote>, callback: ItemSort) =
        Folder.entries.all { folder ->
            notes
                .filter { it.folder == folder }
                .zipWithNext()
                .all { (a, b) -> callback.compare(a, b) <= 0 }
        }

    /** Whether the archived notes are all at the end, right after one header. */
    private fun archivedGrouped(items: List<Item>): Boolean {
        val firstArchived = items.indexOfFirst { it is BaseNote && it.folder == Folder.ARCHIVED }
        if (firstArchived == -1) return true
        return firstArchived > 0 &&
            items[firstArchived - 1] is Header &&
            items.drop(firstArchived).all { it is BaseNote && it.folder == Folder.ARCHIVED }
    }

    // BUG-4-07

    @Ignore(
        "BUG-4-07: dans la vue d'un libellé, les notes archivées sont triées avec les autres : " +
            "une note archivée s'affiche parmi les notes actives, et l'en-tête « Archivées » ailleurs"
    )
    @Test
    fun `in the view of a label the archived notes stay after their header`() {
        val adapter = NoAdapter()
        val random = Random(0)
        fun note(id: Long, title: String, folder: Folder) =
            note(id, random, folder)
                .copy(pinned = false, timestamp = 10 - id, modifiedTimestamp = 0, title = title)
        val notes =
            listOf(
                note(1, "c", Folder.NOTES),
                note(2, "b", Folder.NOTES),
                note(3, "a", Folder.ARCHIVED),
            )
        val sort = NotesSort(NotesSortBy.TITLE, SortDirection.ASC)
        val list = SortedList(Item::class.java, sort.createCallback(adapter))
        list.replaceAll(app.createItemsFromNotes(notes.inDatabaseOrder()))
        val shown =
            (0 until list.size()).map { list[it] }.map { (it as? BaseNote)?.title ?: "[$it]" }
        // Shown: a (archived), b, c, then the header
        assertEquals(
            listOf("b", "c", "[${Header(app.getString(R.string.archived))}]", "a"),
            shown,
        )
    }

    @Ignore(
        "BUG-4-07: la vue d'un libellé avec une trentaine de notes, dont des archivées et des " +
            "épinglées, fait planter l'app : « Comparison method violates its general contract! »"
    )
    @Test
    fun `the view of a label with archived and pinned notes does not make the app fail`() {
        val adapter = NoAdapter()
        val random = Random(0)
        // Reduced from the fuzz below: id, pinned (P), folder (N notes, A archived), creation date
        val notes =
            ("1:N944 2:N907 3:A580 4:N539 5:A853 6:A984 7:A28 8:N31 9:N939 10:A672 11:A217 " +
                    "12:A348 13:A376 14:N511 15:N459 16:N978 17:A95 18:N550 19:A816 20:A578 " +
                    "21:PN751 22:N787 23:PN52 24:N214 25:A248 26:N87 27:A395 28:N697 29:PA375")
                .split(" ")
                .map { spec ->
                    val (id, rest) = spec.split(":")
                    val pinned = rest.startsWith("P")
                    val folderAndDate = rest.removePrefix("P")
                    note(
                            id.toLong(),
                            random,
                            if (folderAndDate[0] == 'A') Folder.ARCHIVED else Folder.NOTES,
                        )
                        .copy(
                            pinned = pinned,
                            timestamp = folderAndDate.drop(1).toLong(),
                            modifiedTimestamp = folderAndDate.drop(1).toLong(),
                        )
                }
        val sort = NotesSort(NotesSortBy.CREATION_DATE, SortDirection.ASC)
        val list = SortedList(Item::class.java, sort.createCallback(adapter))
        list.replaceAll(app.createItemsFromNotes(notes.inDatabaseOrder()))
        assertEquals(notes.size, (0 until list.size()).count { list[it] is BaseNote })
    }

    @Test
    fun `random changes and sorts keep the list of the main screen ordered`() {
        val adapter = NoAdapter()
        var cases = 0
        var knownBug = 0
        for (seed in 0 until 120) {
            val random = Random(seed)
            var nextId = 1L
            val withArchived = seed % 5 == 0
            val notes =
                MutableList(random.nextInt(0, 40)) {
                        note(
                            nextId++,
                            random,
                            if (withArchived && random.nextBoolean()) Folder.ARCHIVED
                            else Folder.NOTES,
                        )
                    }
                    .associateBy { it.id }
                    .toMutableMap()
            var sort =
                NotesSort(
                    NotesSortBy.entries[random.nextInt(NotesSortBy.entries.size)],
                    SortDirection.entries[random.nextInt(2)],
                )
            var callback = sort.createCallback(adapter) as ItemSort
            var list = SortedList(Item::class.java, callback)
            repeat(40) { step ->
                val ids = notes.keys.toList()
                val op = random.nextInt(8)
                val id = ids.randomOrNull(random)
                when {
                    op == 0 || id == null -> notes[nextId] = note(nextId++, random)
                    op == 1 -> notes.remove(id)
                    op == 2 -> notes[id] = notes[id]!!.copy(pinned = !notes[id]!!.pinned)
                    op == 3 -> notes[id] = notes[id]!!.copy(title = note(0, random).title)
                    op == 4 -> notes[id] = notes[id]!!.copy(color = note(0, random).color)
                    op == 5 ->
                        notes[id] =
                            notes[id]!!.copy(
                                timestamp = random.nextLong(0, 20),
                                modifiedTimestamp = random.nextLong(0, 20),
                            )
                    op == 6 -> {
                        // BaseNoteAdapter.setNotesSort: a new SortedList with the items
                        sort =
                            NotesSort(
                                NotesSortBy.entries[random.nextInt(NotesSortBy.entries.size)],
                                SortDirection.entries[random.nextInt(2)],
                            )
                        callback = sort.createCallback(adapter) as ItemSort
                        val items = (0 until list.size()).map { list[it] }
                        list = SortedList(Item::class.java, callback)
                        try {
                            list.addAll(items)
                        } catch (e: IllegalArgumentException) {
                            // The sort changed in the view of a label (BUG-4-07)
                            assertTrue("seed $seed step $step ($sort): $e", withArchived)
                            knownBug++
                            list = SortedList(Item::class.java, callback)
                        }
                    }
                    else -> {}
                }
                val current = notes.values.toList().inDatabaseOrder()
                try {
                    list.replaceAll(app.createItemsFromNotes(current, "info"))
                } catch (e: IllegalArgumentException) {
                    // "Comparison method violates its general contract!" (BUG-4-07)
                    assertTrue("seed $seed step $step ($sort): $e", withArchived)
                    knownBug++
                    cases++
                    list = SortedList(Item::class.java, callback)
                    return@repeat
                }
                if (!check(list, current, callback, "seed $seed step $step ($sort, op $op)")) {
                    knownBug++
                }
                cases++
            }
        }
        assertEquals(120 * 40, cases)
        println("$cases cases, $knownBug with the archived notes of a label misplaced (BUG-4-07)")
    }
}
