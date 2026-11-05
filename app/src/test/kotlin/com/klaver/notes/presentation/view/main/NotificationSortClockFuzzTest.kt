package com.klaver.notes.presentation.view.main

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.main.sorting.BaseNoteLastNotificationSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteMostRecentNotificationSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteNextNotificationSort
import com.klaver.notes.presentation.view.main.sorting.BaseNoteReminderPeriodSort
import com.klaver.notes.presentation.view.main.sorting.ItemSort
import com.klaver.notes.presentation.view.main.sorting.ReminderPeriod
import com.klaver.notes.presentation.view.main.sorting.compareLastNotification
import com.klaver.notes.presentation.view.main.sorting.compareNextNotification
import com.klaver.notes.presentation.view.main.sorting.reminderPeriodAt
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import java.util.Date
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the clock of the sorts by notification (ItemSort.freezeTime): random reminders
 * (passed, to come, repeated every minute, hour or day, several per note), clocks that go on at
 * each reading, stand still or go back (a clock set back), lists sorted again and again in the same
 * SortedList while the time goes on. Each sort reads the time once, before it; the list holds every
 * note once, in the order of the time read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NotificationSortClockFuzzTest {

    private class NoAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            throw UnsupportedOperationException()

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}

        override fun getItemCount() = 0
    }

    private val start = 1_800_000_000_000L

    private fun Random.note(id: Long): BaseNote {
        val reminders =
            List(nextInt(0, 3)) { index ->
                Reminder(
                    index.toLong(),
                    Date(start + nextLong(-3 * 86_400_000L, 3 * 86_400_000L)),
                    if (nextInt(3) == 0)
                        Repetition(
                            nextInt(1, 3),
                            listOf(
                                    RepetitionTimeUnit.MINUTES,
                                    RepetitionTimeUnit.HOURS,
                                    RepetitionTimeUnit.DAYS,
                                )
                                .random(this),
                        )
                    else null,
                )
            }
        return BaseNote(
            id,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            "Note $id",
            false,
            id,
            id,
            listOf(),
            "",
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            reminders,
            NoteViewMode.EDIT,
            false,
        )
    }

    @Test
    fun `sorts by notification read the time once per list and sort at that time`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 60) {
            val random = Random(seed)
            var time = start
            var readings = 0
            val step = listOf(0L, 1_000L, 60_000L, 3_600_000L, -60_000L).random(random)
            val clock = {
                readings++
                time.also { time += step }
            }
            val notes = List(random.nextInt(20, 80)) { random.note(it + 1L) }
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
                val list = SortedList(Item::class.java, callback)
                repeat(4) { round ->
                    // As BaseNoteAdapter.submitList: the time read, then the list sorted
                    callback.freezeTime()
                    val now = Date(time - step)
                    val read = readings
                    val submitted =
                        notes.shuffled(random).take(random.nextInt(notes.size / 2, notes.size + 1))
                    try {
                        list.replaceAll(submitted)
                    } catch (e: IllegalArgumentException) {
                        failures += "seed $seed sort $index round $round: $e"
                        return@repeat
                    }
                    val shown = (0 until list.size()).map { list[it] as BaseNote }
                    val case = "seed $seed sort $index round $round (step $step)"
                    if (readings != read) failures += "$case: time read ${readings - read} times"
                    if (shown.map { it.id }.sorted() != submitted.map { it.id }.sorted()) {
                        failures += "$case: ${shown.size} notes shown of ${submitted.size}"
                    } else if (!shown.zipWithNext().all { (a, b) -> inOrder(a, b, now) }) {
                        failures += "$case: not in order at $now"
                    }
                }
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
