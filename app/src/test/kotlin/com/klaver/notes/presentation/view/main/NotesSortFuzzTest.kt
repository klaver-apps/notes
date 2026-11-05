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
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.view.main.sorting.BaseNoteLastNotificationSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteMostRecentNotificationSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteNextNotificationSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteReminderPeriodSort
import com.klaver.notes.presentation.view.main.sorting.ItemSort
import com.klaver.notes.presentation.view.main.sorting.ReminderPeriod
import com.klaver.notes.presentation.view.main.sorting.compareLastNotification
import com.klaver.notes.presentation.view.main.sorting.compareNextNotification
import com.klaver.notes.presentation.view.main.sorting.reminderPeriodAt
import com.klaver.notes.presentation.viewmodel.preference.NotesSort
import com.klaver.notes.presentation.viewmodel.preference.NotesSortBy
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import com.klaver.notes.test.FakeAndroidKeyStore
import java.util.Date
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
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
     * Checks the list after a step: every note once, in the order of the sort, the archived notes
     * of a label view at the end after their header (BUG-4-07), and the headers "Pinned" and
     * "Others" around the pinned active notes.
     */
    private fun check(
        list: SortedList<Item>,
        notes: List<BaseNote>,
        callback: ItemSort,
        step: String,
    ) {
        val items = (0 until list.size()).map { list[it] }
        val shown = items.filterIsInstance<BaseNote>()
        assertEquals("$step: notes", notes.map { it.id }.sorted(), shown.map { it.id }.sorted())
        assertEquals("$step: contents", notes.toSet(), shown.toSet())
        assertTrue("$step: archived notes misplaced: $items", archivedGrouped(items))
        assertTrue("$step: not sorted: $items", sorted(shown, callback))
        for (i in 1 until shown.size) {
            assertTrue(
                "$step: ${shown[i - 1]} before ${shown[i]}",
                callback.compare(shown[i - 1], shown[i]) <= 0,
            )
        }
        val active = notes.filter { it.folder == Folder.NOTES }
        if (active.any { it.pinned }) {
            assertTrue("$step: no header first: $items", items.first() is Header)
            val isActive = { it: Item -> it is BaseNote && it.folder == Folder.NOTES }
            val firstUnpinned = items.indexOfFirst { isActive(it) && !(it as BaseNote).pinned }
            val lastPinned = items.indexOfLast { isActive(it) && (it as BaseNote).pinned }
            if (firstUnpinned != -1) {
                assertTrue(
                    "$step: header misplaced: $items",
                    items[firstUnpinned - 1] is Header && firstUnpinned - 1 > lastPinned,
                )
            }
        } else {
            // No "Pinned" nor "Others" header without pinned active notes
            assertEquals(
                "$step: headers: $items",
                if (notes.any { it.folder == Folder.ARCHIVED }) 1 else 0,
                items.count { it is Header },
            )
        }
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
            (0 until list.size())
                .map { list[it] }
                .map { (it as? BaseNote)?.title ?: "[${(it as Header).label}]" }
        assertEquals(listOf("b", "c", "[${app.getString(R.string.archived)}]", "a"), shown)
    }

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
        for (seed in 0 until 120) {
            val random = Random(seed)
            var nextId = 1L
            val withArchived = seed % 5 == 0
            val notes =
                // Up to 80 notes in a label view: the sort failed from about thirty (BUG-4-07)
                MutableList(random.nextInt(0, if (withArchived) 80 else 40)) {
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
                        list.addAll(items)
                    }
                    op == 7 && withArchived ->
                        // Archived or unarchived from the view of the label
                        notes[id] =
                            notes[id]!!.copy(
                                folder =
                                    if (notes[id]!!.folder == Folder.ARCHIVED) Folder.NOTES
                                    else Folder.ARCHIVED
                            )
                    else -> {}
                }
                val current = notes.values.toList().inDatabaseOrder()
                list.replaceAll(app.createItemsFromNotes(current, "info"))
                check(list, current, callback, "seed $seed step $step ($sort, op $op)")
                cases++
            }
        }
        assertEquals(120 * 40, cases)
    }

    /** Reminders of a note: none, past, upcoming, repeated, far from now (stable while sorting). */
    private fun reminders(random: Random): List<Reminder> {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        return List(random.nextInt(3)) { index ->
            // Never within two hours of now, nor any of its repetitions: a notification passing
            // while sorting changes the order (the sorts read the current time)
            val days = random.nextInt(1, 30) * (if (random.nextBoolean()) 1 else -1)
            val date = Date(now + days * day + random.nextInt(2, 6) * 3_600_000L + 1_800_000L)
            val repetition =
                if (random.nextInt(3) == 0)
                    Repetition(
                        random.nextInt(1, 4),
                        RepetitionTimeUnit.entries.drop(2).random(random),
                    )
                else null
            Reminder(index.toLong(), date, repetition)
        }
    }

    /**
     * Fuzz (iteration 5): the sorts by notification (next, last, most recent) with notes holding
     * reminders, every direction, in the view of a label with pinned and archived notes.
     */
    @Test
    fun `random notes with reminders sorted by notification keep the list ordered`() {
        val adapter = NoAdapter()
        // The sorts of the reminders screen, and those of the notes
        val callbacks: List<(SortDirection) -> ItemSort> =
            listOf<(SortDirection) -> ItemSort>(
                { direction -> BaseNoteNextNotificationSort(adapter, direction) },
                { direction -> BaseNoteLastNotificationSort(adapter, direction) },
                { direction -> BaseNoteMostRecentNotificationSort(adapter, direction) },
            ) +
                NotesSortBy.entries.map { by ->
                    { direction: SortDirection ->
                        NotesSort(by, direction).createCallback(adapter) as ItemSort
                    }
                }
        var cases = 0
        for (seed in 0 until 80) {
            val random = Random(seed)
            var nextId = 1L
            val notes =
                MutableList(random.nextInt(0, 60)) {
                        note(
                                nextId++,
                                random,
                                if (random.nextInt(3) == 0) Folder.ARCHIVED else Folder.NOTES,
                            )
                            .copy(reminders = reminders(random))
                    }
                    .associateBy { it.id }
                    .toMutableMap()
            repeat(15) { step ->
                val ids = notes.keys.toList()
                val id = ids.randomOrNull(random)
                when (random.nextInt(4)) {
                    0 -> notes[nextId] = note(nextId++, random).copy(reminders = reminders(random))
                    1 -> if (id != null) notes[id] = notes[id]!!.copy(reminders = reminders(random))
                    2 -> if (id != null) notes[id] = notes[id]!!.copy(pinned = !notes[id]!!.pinned)
                    else -> if (id != null) notes.remove(id)
                }
                val sort = random.nextInt(callbacks.size)
                val direction = SortDirection.entries.random(random)
                val callback = callbacks[sort](direction)
                val list = SortedList(Item::class.java, callback)
                val current = notes.values.toList().inDatabaseOrder()
                list.replaceAll(app.createItemsFromNotes(current, "info"))
                check(list, current, callback, "seed $seed step $step (sort $sort $direction)")
                cases++
            }
        }
        assertEquals(80 * 15, cases)
    }

    /**
     * The sorts by notification read the time once per sort ([ItemSort.freezeTime], before each
     * list sorted), not at each comparison: a notification passing during a sort would change the
     * order of the notes compared before and after it. A clock that goes on a minute at each
     * reading, notes whose notifications are a minute apart around it (more than 32 of them: the
     * merges of TimSort): the list is sorted at the time read before it, which is read once.
     */
    @Test
    fun `the sorts by notification compare the notes at the time of the sort`() {
        val start = 1_800_000_000_000L
        var readings = 0
        val clock = { start + 60_000L * readings++ }
        val notes =
            (0 until 60).map { index ->
                note(index + 1L, Random(index))
                    .copy(
                        folder = Folder.NOTES,
                        pinned = false,
                        reminders =
                            listOf(
                                Reminder(
                                    index.toLong(),
                                    Date(start + (index - 30) * 60_000L + 30_000L),
                                    null,
                                )
                            ),
                    )
            }
        val adapter = NoAdapter()
        val sorts: List<Pair<ItemSort, (BaseNote, BaseNote, Date) -> Boolean>> =
            listOf(
                BaseNoteNextNotificationSort(adapter, SortDirection.ASC, clock) to
                    { a, b, now ->
                        a.compareNextNotification(b, now) <= 0
                    },
                BaseNoteLastNotificationSort(adapter, SortDirection.DESC, clock) to
                    { a, b, now ->
                        a.compareLastNotification(b, now) >= 0
                    },
                BaseNoteMostRecentNotificationSort(adapter, SortDirection.DESC, clock) to
                    { a, b, now ->
                        (a.compareNextNotification(b, now).takeIf { it != 0 }
                            ?: a.compareLastNotification(b, now)) >= 0
                    },
                BaseNoteReminderPeriodSort(adapter, mapOf(), clock) to
                    { a, b, now ->
                        val periodA = a.reminderPeriodAt(now) ?: ReminderPeriod.LATER
                        val periodB = b.reminderPeriodAt(now) ?: ReminderPeriod.LATER
                        periodA < periodB ||
                            (periodA == periodB && a.compareNextNotification(b, now) <= 0)
                    },
            )
        sorts.forEachIndexed { index, (callback, inOrder) ->
            val now = Date(start + 60_000L * readings)
            callback.freezeTime()
            val readBefore = readings
            val list = SortedList(Item::class.java, callback)
            list.replaceAll(notes.shuffled(Random(index)))

            val shown = (0 until list.size()).map { list[it] as BaseNote }
            assertEquals("sort $index: time read during the sort", readBefore, readings)
            assertEquals("sort $index: notes", notes.size, shown.size)
            assertTrue(
                "sort $index: not sorted at $now: ${shown.map { it.id }}",
                shown.zipWithNext().all { (a, b) -> inOrder(a, b, now) },
            )
        }
    }
}
