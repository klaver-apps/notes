package com.klaver.notes.shared.reminder

import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import java.util.Calendar
import java.util.TimeZone

/**
 * When the reminders of a note notify, computed as the Android app computes them
 * (`ModelExtensions.kt`: `nextNotification`, `lastNotification`, the private `occurrence`), so that
 * the phone and the computer notify at the same times. The Android app keeps its own functions; a
 * test of the module android checks that both give the same dates (`SharedReminderTimesTest`).
 *
 * The dates are in milliseconds; the days, weeks, months and years follow the calendar of [zone]
 * (the zone of the device by default): a reminder at 09:00 stays at 09:00 after a change of time.
 */
object ReminderTimes {

    /**
     * The first notification of [reminder] after [from] (strictly), `null` if there is none (a
     * reminder without repetition at or before [from]).
     */
    fun next(reminder: NoteReminder, from: Long, zone: TimeZone = TimeZone.getDefault()): Long? {
        if (from < reminder.dateTime) return reminder.dateTime
        val repetition = reminder.repetition ?: return null
        // The first occurrence after 'from'. Occurrence 0 is dateTime (at or before 'from') except
        // for the nth weekday of the month, where it can be later in the month of dateTime.
        return occurrence(
            reminder,
            repetition,
            zone,
            firstOccurrence(reminder, repetition, zone, minimum = 0, near = from) { it > from },
        )
    }

    /**
     * The last notification of [reminder] before [before] (strictly), `null` if there is none yet.
     */
    fun last(reminder: NoteReminder, before: Long, zone: TimeZone = TimeZone.getDefault()): Long? {
        if (before <= reminder.dateTime) return null
        val repetition = reminder.repetition ?: return reminder.dateTime
        // The occurrence before the first one at or after 'before'. The first notification is
        // always dateTime: an occurrence of the nth weekday of its month before it was never one.
        val first =
            firstOccurrence(reminder, repetition, zone, minimum = 0, near = before) { it >= before }
        if (first == 0L) return reminder.dateTime
        return occurrence(reminder, repetition, zone, first - 1).takeIf { it > reminder.dateTime }
            ?: reminder.dateTime
    }

    /** Whether [reminder] still has a notification to come after [now]. */
    fun isUpcoming(reminder: NoteReminder, now: Long): Boolean =
        reminder.repetition != null || reminder.dateTime >= now

    /** The next notification of any of [reminders] after [from], `null` if none has one. */
    fun nextOf(
        reminders: Collection<NoteReminder>,
        from: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long? = reminders.mapNotNull { next(it, from, zone) }.minOrNull()

    /** The last notification of any of [reminders] before [before], `null` if none had one. */
    fun lastOf(
        reminders: Collection<NoteReminder>,
        before: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long? = reminders.mapNotNull { last(it, before, zone) }.maxOrNull()

    /** Whether some of [reminders] still have a notification to come after [now]. */
    fun anyUpcoming(reminders: Collection<NoteReminder>, now: Long): Boolean = reminders.any {
        isUpcoming(it, now)
    }

    /**
     * The step of a repetition, at least 1: a repetition of 0 (typed by an older version of the
     * Android app, or stored by hand) is read as 1, as the Android app reads it.
     */
    private val NoteRepetition.step: Int
        get() = value.coerceAtLeast(1)

    private val NoteRepetition.isOnWeekdayOfMonth: Boolean
        get() = unit == RepetitionUnit.MONTHS && occurrence != null && dayOfWeek != null

    /**
     * The [n]th occurrence of a repeated reminder (0 is its date), computed from its date itself:
     * at its local time on each date for the days, weeks, months and years, at a fixed interval for
     * the minutes and hours. For the nth weekday of the month: that weekday in the [n]th repeated
     * month from the month of the date.
     */
    private fun occurrence(
        reminder: NoteReminder,
        repetition: NoteRepetition,
        zone: TimeZone,
        n: Long,
    ): Long {
        val steps = n * repetition.step
        val clampedSteps = steps.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (repetition.isOnWeekdayOfMonth) {
            val month =
                calendar(reminder.dateTime, zone).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, clampedSteps)
                }
            return weekdayOfMonth(
                    month.get(Calendar.YEAR),
                    month.get(Calendar.MONTH),
                    repetition.occurrence!!,
                    repetition.dayOfWeek!!,
                    calendar(reminder.dateTime, zone),
                )
                .timeInMillis
        }
        return when (repetition.unit) {
            RepetitionUnit.MINUTES -> reminder.dateTime + steps * MINUTE_MILLIS
            RepetitionUnit.HOURS -> reminder.dateTime + steps * HOUR_MILLIS
            else ->
                calendar(reminder.dateTime, zone)
                    .apply { add(repetition.unit.calendarField(), clampedSteps) }
                    .timeInMillis
        }
    }

    /**
     * The first n, at least [minimum], whose occurrence satisfies [predicate] (false then true as n
     * grows: the occurrences always go forward), searched from an estimate near [near].
     */
    private inline fun firstOccurrence(
        reminder: NoteReminder,
        repetition: NoteRepetition,
        zone: TimeZone,
        minimum: Long,
        near: Long,
        predicate: (Long) -> Boolean,
    ): Long {
        val estimate = (near - reminder.dateTime) / repetition.approximateMillis()
        var n = maxOf(minimum, estimate)
        while (n > minimum && predicate(occurrence(reminder, repetition, zone, n - 1))) n--
        while (!predicate(occurrence(reminder, repetition, zone, n))) n++
        return n
    }

    /** The duration of a repetition: exact for minutes and hours, about it for the others. */
    private fun NoteRepetition.approximateMillis(): Long =
        step *
            when (unit) {
                RepetitionUnit.MINUTES -> MINUTE_MILLIS
                RepetitionUnit.HOURS -> HOUR_MILLIS
                RepetitionUnit.DAYS -> DAY_MILLIS
                RepetitionUnit.WEEKS -> WEEK_MILLIS
                RepetitionUnit.MONTHS -> MONTH_MILLIS
                RepetitionUnit.YEARS -> YEAR_MILLIS
            }

    private fun RepetitionUnit.calendarField(): Int =
        when (this) {
            RepetitionUnit.MINUTES -> Calendar.MINUTE
            RepetitionUnit.HOURS -> Calendar.HOUR
            RepetitionUnit.DAYS -> Calendar.DAY_OF_MONTH
            RepetitionUnit.WEEKS -> Calendar.WEEK_OF_YEAR
            RepetitionUnit.MONTHS -> Calendar.MONTH
            RepetitionUnit.YEARS -> Calendar.YEAR
        }

    /**
     * The [occurrence]th [dayOfWeek] of [month] of [year] (-1: the last one; the 4th when there is
     * no 5th), at the time of [time] (`findOccurrenceInMonth` of the Android app).
     */
    private fun weekdayOfMonth(
        year: Int,
        month: Int,
        occurrence: Int,
        dayOfWeek: Int,
        time: Calendar,
    ): Calendar {
        val cal =
            (time.clone() as Calendar).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, time.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, time.get(Calendar.MINUTE))
                set(Calendar.SECOND, time.get(Calendar.SECOND))
                set(Calendar.MILLISECOND, time.get(Calendar.MILLISECOND))
            }
        if (occurrence > 0) {
            while (cal.get(Calendar.DAY_OF_WEEK) != dayOfWeek) cal.add(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.DAY_OF_MONTH, DAYS_IN_WEEK * (occurrence - 1))
            // Past the end of the month: this month has fewer of that weekday
            if (cal.get(Calendar.MONTH) != month) {
                return weekdayOfMonth(year, month, occurrence - 1, dayOfWeek, time)
            }
        } else if (occurrence == -1) {
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            while (cal.get(Calendar.DAY_OF_WEEK) != dayOfWeek) cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return cal
    }

    private fun calendar(millis: Long, zone: TimeZone): Calendar =
        Calendar.getInstance(zone).apply { timeInMillis = millis }

    private const val MINUTE_MILLIS = 60_000L
    private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
    private const val DAY_MILLIS = 24 * HOUR_MILLIS
    private const val WEEK_MILLIS = 7 * DAY_MILLIS
    private const val MONTH_MILLIS = 30 * DAY_MILLIS
    private const val YEAR_MILLIS = 365 * DAY_MILLIS
    private const val DAYS_IN_WEEK = 7
}

/**
 * The period of the next notification of a reminder, as the screen of the reminders of the Android
 * app groups the upcoming ones (`ReminderPeriod`): today, tomorrow, within the week, later.
 */
enum class ReminderPeriod {
    TODAY,
    TOMORROW,
    THIS_WEEK,
    LATER;

    companion object {
        /** The period of [date] seen from [now]. */
        fun of(date: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): ReminderPeriod {
            val startOfToday =
                Calendar.getInstance(zone).apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            fun startOfDayIn(days: Int) =
                (startOfToday.clone() as Calendar)
                    .apply { add(Calendar.DAY_OF_YEAR, days) }
                    .timeInMillis
            return when {
                date < startOfDayIn(1) -> TODAY
                date < startOfDayIn(2) -> TOMORROW
                date < startOfDayIn(DAYS_OF_THIS_WEEK) -> THIS_WEEK
                else -> LATER
            }
        }

        private const val DAYS_OF_THIS_WEEK = 7
    }
}
