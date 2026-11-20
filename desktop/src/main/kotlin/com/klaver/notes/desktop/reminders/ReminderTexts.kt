package com.klaver.notes.desktop.reminders

import androidx.compose.runtime.Composable
import com.klaver.notes.desktop.integration.DesktopNotification
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.daily
import com.klaver.notes.desktop.resources.days_unit
import com.klaver.notes.desktop.resources.desktop_hidden_note_notification
import com.klaver.notes.desktop.resources.desktop_reminder_late
import com.klaver.notes.desktop.resources.every
import com.klaver.notes.desktop.resources.hidden_note
import com.klaver.notes.desktop.resources.hours
import com.klaver.notes.desktop.resources.minutes
import com.klaver.notes.desktop.resources.monthly
import com.klaver.notes.desktop.resources.months
import com.klaver.notes.desktop.resources.note
import com.klaver.notes.desktop.resources.of_the_month
import com.klaver.notes.desktop.resources.of_the_month_last
import com.klaver.notes.desktop.resources.open_note
import com.klaver.notes.desktop.resources.reminder_no_repetition
import com.klaver.notes.desktop.resources.weekly
import com.klaver.notes.desktop.resources.weeks
import com.klaver.notes.desktop.resources.yearly
import com.klaver.notes.desktop.resources.years
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.RepetitionUnit
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The texts of the strings of the app out of a composable (the notifications; fakes in tests). */
internal interface Texts {
    suspend fun string(resource: StringResource, vararg args: Any): String

    companion object {
        val suspending =
            object : Texts {
                override suspend fun string(resource: StringResource, vararg args: Any) =
                    getString(resource, *args)
            }
    }
}

/**
 * How a reminder repeats, in words, as Android writes it (`toRepetitionText`): "No repetition",
 * "Daily", "3. day of the month", "Last Friday of the month", "Every 2 Weeks"…
 */
@Composable
fun repetitionText(reminder: NoteReminder): String {
    val repetition = reminder.repetition ?: return stringResource(Res.string.reminder_no_repetition)
    if (repetition.isMonthlyOnDay()) return monthlyDayText(reminder.dateTime)
    return repetitionText(repetition)
}

/** The text of a repetition alone (Android: `Repetition.toText`). */
@Composable
fun repetitionText(repetition: NoteRepetition): String {
    val occurrence = repetition.occurrence
    val dayOfWeek = repetition.dayOfWeek
    if (repetition.unit == RepetitionUnit.MONTHS && occurrence != null && dayOfWeek != null) {
        val day = weekdayName(dayOfWeek)
        val option =
            if (occurrence == -1) stringResource(Res.string.of_the_month_last, day)
            else "$occurrence. ${stringResource(Res.string.of_the_month, day)}"
        if (repetition.value == 1) return option
        return "${stringResource(Res.string.every)} ${repetition.value} " +
            "${stringResource(Res.string.months)} $option"
    }
    return when {
        repetition.value == 1 && repetition.unit == RepetitionUnit.DAYS ->
            stringResource(Res.string.daily)
        repetition.value == 1 && repetition.unit == RepetitionUnit.WEEKS ->
            stringResource(Res.string.weekly)
        repetition.value == 1 && repetition.unit == RepetitionUnit.MONTHS ->
            stringResource(Res.string.monthly)
        repetition.value == 1 && repetition.unit == RepetitionUnit.YEARS ->
            stringResource(Res.string.yearly)
        else ->
            "${stringResource(Res.string.every)} ${repetition.value} ${unitText(repetition.unit)}"
    }
}

/** The name of a unit of the repetitions ("Minutes", "Days"…), as Android names them. */
@Composable
fun unitText(unit: RepetitionUnit): String =
    when (unit) {
        RepetitionUnit.MINUTES -> stringResource(Res.string.minutes)
        RepetitionUnit.HOURS -> stringResource(Res.string.hours)
        RepetitionUnit.DAYS -> pluralStringResource(Res.plurals.days_unit, PLURAL_DAYS)
        RepetitionUnit.WEEKS -> stringResource(Res.string.weeks)
        RepetitionUnit.MONTHS -> stringResource(Res.string.months)
        RepetitionUnit.YEARS -> stringResource(Res.string.years)
    }

/**
 * "3. day of the month", or "Last day of the month" on the last day of its month: the monthly
 * repetition on the day of [dateTime] (Android: the first option of its monthly dialog).
 */
@Composable
fun monthlyDayText(dateTime: Long): String {
    val calendar = Calendar.getInstance().apply { timeInMillis = dateTime }
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    val dayUnit = pluralStringResource(Res.plurals.days_unit, 1)
    return if (day == calendar.getActualMaximum(Calendar.DAY_OF_MONTH)) {
        stringResource(Res.string.of_the_month_last, dayUnit)
    } else "$day. ${stringResource(Res.string.of_the_month, dayUnit)}"
}

/** Monthly on the day of the month of its date (not on a weekday). */
fun NoteRepetition.isMonthlyOnDay() =
    unit == RepetitionUnit.MONTHS && occurrence == null && value == 1

/** The name of the day of the week [dayOfWeek] (1: Sunday, as `java.util.Calendar`). */
fun weekdayName(dayOfWeek: Int): String =
    SimpleDateFormat("EEEE", Locale.getDefault())
        .format(Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, dayOfWeek) }.time)

/** "May 3, 2030, 4:00 PM": the date and the time of a reminder, as the session writes them. */
fun formatReminderDate(millis: Long): String =
    SystemFormats.dateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** "4:00 PM": the time of a reminder, on the clock of the session. */
fun formatReminderTime(millis: Long): String = SystemFormats.timeFormat().format(Date(millis))

/** "May 3, 2030": the day of a reminder. */
fun formatReminderDay(millis: Long): String =
    SystemFormats.dateFormat(DateFormat.MEDIUM).format(Date(millis))

/** "Fri": the day of the week of a reminder, for the days of this week. */
fun formatReminderWeekday(millis: Long): String =
    SimpleDateFormat("EEE", Locale.getDefault()).format(Date(millis))

/** Whether the times are written on 24 hours, as the session writes them. */
fun uses24Hours(): Boolean = SystemFormats.clockIs24Hours()

/**
 * The notification of a reminder that is due, as Android writes it (`createNotification`): the
 * title of the note ("Note" without one) and its text, or its items with their boxes; for a hidden
 * note, nothing of it. A notification shown late (the app was not running) says when it was due.
 * The text is escaped: the servers read a little HTML in it.
 */
internal suspend fun reminderNotification(
    due: DueReminder,
    late: Boolean,
    texts: Texts = Texts.suspending,
): DesktopNotification {
    val note = due.note
    val lateLine =
        if (late) texts.string(Res.string.desktop_reminder_late, formatReminderDate(due.occurrence))
        else null
    val actions = listOf(OPEN_ACTION to texts.string(Res.string.open_note))
    if (note.hidden) {
        // Neither its title nor its content: opening it asks for the password of the session
        return DesktopNotification(
            texts.string(Res.string.hidden_note),
            escapeMarkup(
                listOfNotNull(lateLine, texts.string(Res.string.desktop_hidden_note_notification))
                    .joinToString("\n")
            ),
            actions,
        )
    }
    val content =
        if (note.type == NoteType.LIST) {
            note.items.joinToString("\n") {
                when {
                    it.checked -> "✅ "
                    it.inProgress -> "▶️ "
                    else -> "🔳 "
                } + it.body
            }
        } else note.body
    val body = listOfNotNull(lateLine, content.take(MAX_BODY).ifEmpty { null }).joinToString("\n")
    return DesktopNotification(
        note.title.ifBlank { texts.string(Res.string.note) },
        escapeMarkup(body),
        actions,
    )
}

/** The text of a notification, its few marks of HTML read as text. */
internal fun escapeMarkup(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

/** The button "Open note" of a notification. */
const val OPEN_ACTION = "open"

/** The text of a note shown at most in a notification (the server cuts it before anyway). */
private const val MAX_BODY = 1_000

/** The plural that names the unit "Days" in a list of units, as Android (`days_unit`, 10). */
private const val PLURAL_DAYS = 10
