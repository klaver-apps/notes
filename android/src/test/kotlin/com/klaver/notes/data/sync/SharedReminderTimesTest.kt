package com.klaver.notes.data.sync

import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.lastNotification
import com.klaver.notes.data.model.nextNotification
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.reminder.ReminderTimes
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The app of the PC computes the dates of the reminders with `ReminderTimes` of the module shared
 * (sous-étape 17), the phone with its own functions (`ModelExtensions.kt`): both must notify at the
 * same times, for any reminder the editor can create, in a zone with changes of time.
 */
class SharedReminderTimesTest {
    private lateinit var defaultZone: TimeZone

    @Before
    fun setUp() {
        defaultZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultZone)
    }

    @Test
    fun `the next and the last notification are those of the phone`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 2_000) {
            val random = Random(seed)
            val unit = RepetitionTimeUnit.entries[random.nextInt(RepetitionTimeUnit.entries.size)]
            val value =
                when (random.nextInt(4)) {
                    0 -> 1
                    1 -> random.nextInt(2, 13)
                    2 -> random.nextInt(13, 400)
                    else -> 0
                }
            val repetition =
                when {
                    random.nextInt(5) == 0 -> null
                    unit == RepetitionTimeUnit.MONTHS && value == 1 && random.nextBoolean() ->
                        Repetition(
                            1,
                            unit,
                            listOf(-1, 1, 2, 3, 4).random(random),
                            random.nextInt(1, 8),
                        )
                    else -> Repetition(value, unit)
                }
            val first =
                Calendar.getInstance()
                    .apply {
                        clear()
                        set(
                            random.nextInt(1990, 2040),
                            random.nextInt(0, 12),
                            random.nextInt(1, 32),
                            random.nextInt(0, 24),
                            random.nextInt(0, 60),
                        )
                    }
                    .time
            val at =
                Date(first.time + random.nextLong(-2L * 365 * 86_400_000, 20L * 365 * 86_400_000))
            val phone = Reminder(0, first, repetition)
            val shared =
                NoteReminder(
                    0,
                    first.time,
                    repetition?.let {
                        NoteRepetition(
                            it.value,
                            RepetitionUnit.valueOf(it.unit.name),
                            it.occurrence,
                            it.dayOfWeek,
                        )
                    },
                )
            val next = phone.nextNotification(at)?.time
            val last = phone.lastNotification(at)?.time
            if (next != ReminderTimes.next(shared, at.time)) {
                failures += "seed $seed next: $next != ${ReminderTimes.next(shared, at.time)}"
            }
            if (last != ReminderTimes.last(shared, at.time)) {
                failures += "seed $seed last: $last != ${ReminderTimes.last(shared, at.time)}"
            }
        }
        assertEquals(failures.take(10).joinToString("\n"), 0, failures.size)
    }
}
