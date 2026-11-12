package com.klaver.notes.desktop.reminders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseTextField
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_reminder
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.daily
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_reminder_question
import com.klaver.notes.desktop.resources.desktop_date_invalid
import com.klaver.notes.desktop.resources.desktop_edit_reminder
import com.klaver.notes.desktop.resources.desktop_repetition_custom_choice
import com.klaver.notes.desktop.resources.edit
import com.klaver.notes.desktop.resources.every
import com.klaver.notes.desktop.resources.reminder_no_repetition
import com.klaver.notes.desktop.resources.reminder_on
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.repetition
import com.klaver.notes.desktop.resources.repetition_value_hint
import com.klaver.notes.desktop.resources.repetition_value_invalid
import com.klaver.notes.desktop.resources.save
import com.klaver.notes.desktop.resources.time
import com.klaver.notes.desktop.resources.weekly
import com.klaver.notes.desktop.resources.yearly
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.reminder.ReminderTimes
import java.util.Calendar
import java.util.TimeZone
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val REMINDER_CHIP_TAG = "reminder-chip"
const val REMINDER_ROW_TAG = "reminder-of-note-"
const val REMINDER_ADD_TAG = "reminder-add"
const val REMINDER_REPETITION_TAG = "reminder-repetition"
const val REMINDER_VALUE_TAG = "reminder-repetition-value"
const val REMINDER_UNIT_TAG = "reminder-repetition-unit"

/**
 * The reminders of a note (Android: `RemindersActivity`): their list, with "Add Reminder", and for
 * each one "Edit" and "Delete" (with a question). A note without reminder opens straight on a new
 * one, and closes once it is saved, as Android opens its date picker at once. [onChange] gets the
 * reminders of the note after each change.
 */
@Composable
fun NoteRemindersDialog(
    reminders: List<NoteReminder>,
    now: () -> Long,
    onChange: (List<NoteReminder>) -> Unit,
    onDismiss: () -> Unit,
) {
    val startedEmpty = remember { reminders.isEmpty() }
    var editing by remember {
        mutableStateOf<ReminderEdit?>(if (startedEmpty) ReminderEdit(null) else null)
    }
    var deleting by remember { mutableStateOf<NoteReminder?>(null) }

    val current = editing
    if (current != null) {
        ReminderEditDialog(
            initial = current.reminder,
            now = now(),
            onSave = { dateTime, repetition ->
                val edited = current.reminder
                onChange(
                    if (edited == null) {
                        val id = (reminders.maxOfOrNull { it.id } ?: -1) + 1
                        reminders + NoteReminder(id, dateTime, repetition)
                    } else {
                        reminders.map {
                            if (it.id == edited.id)
                                it.copy(dateTime = dateTime, repetition = repetition)
                            else it
                        }
                    }
                )
                editing = null
                if (startedEmpty) onDismiss()
            },
            onDismiss = {
                editing = null
                if (startedEmpty) onDismiss()
            },
        )
        return
    }
    deleting?.let { reminder ->
        ArdoiseConfirmationDialog(
            title = stringResource(Res.string.delete_reminder_question),
            message = "${formatReminderDate(reminder.dateTime)}\n${repetitionText(reminder)}",
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                deleting = null
                onChange(reminders.filter { it.id != reminder.id })
            },
            onCancel = { deleting = null },
            destructive = true,
        )
        return
    }
    ArdoiseDialog(
        title = stringResource(Res.string.reminders),
        onDismissRequest = onDismiss,
        dismissLabel = stringResource(Res.string.close),
        confirmLabel = stringResource(Res.string.add_reminder),
        onConfirm = { editing = ReminderEdit(null) },
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            reminders
                .sortedBy { it.dateTime }
                .forEach { reminder ->
                    ReminderOfNote(
                        reminder,
                        onEdit = { editing = ReminderEdit(reminder) },
                        onDelete = { deleting = reminder },
                    )
                }
        }
    }
}

/** The reminder being edited, `null` for a new one. */
private class ReminderEdit(val reminder: NoteReminder?)

/** A reminder of the list of a note (Android: `ReminderVH`): date, repetition, edit, delete. */
@Composable
private fun ReminderOfNote(reminder: NoteReminder, onEdit: () -> Unit, onDelete: () -> Unit) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = ArdoiseDimens.rowMinTwoLine)
                .testTag(REMINDER_ROW_TAG + reminder.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatReminderDate(reminder.dateTime),
                style = ArdoiseTheme.textStyles.body,
                color = colors.ink,
            )
            Text(
                text = repetitionText(reminder),
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
            )
        }
        ArdoiseIconButton(NotesIcons.Edit, stringResource(Res.string.edit), onEdit)
        ArdoiseIconButton(NotesIcons.Delete, stringResource(Res.string.delete), onDelete)
    }
}

/**
 * Adds or edits a reminder (Android: its date picker, then its time picker, then its repetition
 * dialogs, in one dialog here): the date (calendar or typed), the time, and the repetition with the
 * choices of Android, custom ones included.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditDialog(
    initial: NoteReminder?,
    now: Long,
    onSave: (dateTime: Long, repetition: NoteRepetition?) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = remember {
        Calendar.getInstance().apply { timeInMillis = initial?.dateTime ?: nextHour(now) }
    }
    val dateState =
        rememberDatePickerState(
            initialSelectedDateMillis = utcMidnight(start),
            initialDisplayMode = DisplayMode.Input,
        )
    val timeState =
        rememberTimePickerState(
            initialHour = start.get(Calendar.HOUR_OF_DAY),
            initialMinute = start.get(Calendar.MINUTE),
            is24Hour = uses24Hours(),
        )
    var choice by remember { mutableStateOf(RepetitionChoice.of(initial?.repetition)) }
    var customValue by remember {
        mutableStateOf(
            (initial?.repetition?.takeIf { choice == RepetitionChoice.CUSTOM }?.value ?: 1)
                .toString()
        )
    }
    var customUnit by remember {
        mutableStateOf(
            initial?.repetition?.takeIf { choice == RepetitionChoice.CUSTOM }?.unit
                ?: RepetitionUnit.DAYS
        )
    }
    val selectedDate = dateState.selectedDateMillis
    val dateTime = selectedDate?.let { localDateTime(it, timeState.hour, timeState.minute) }
    val value = customValue.trim().toIntOrNull()?.takeIf { it > 0 }
    val valid = dateTime != null && (choice != RepetitionChoice.CUSTOM || value != null)

    ArdoiseDialog(
        title =
            stringResource(
                if (initial == null) Res.string.add_reminder else Res.string.desktop_edit_reminder
            ),
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(Res.string.save),
        confirmEnabled = valid,
        onConfirm = {
            val at = dateTime ?: return@ArdoiseDialog
            val repetition =
                if (choice == RepetitionChoice.CUSTOM)
                    NoteRepetition(value ?: return@ArdoiseDialog, customUnit)
                else choice.repetition(at)
            onSave(at, repetition)
        },
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space4),
        ) {
            DatePicker(
                state = dateState,
                title = null,
                headline = null,
                showModeToggle = true,
                colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
            )
            if (selectedDate == null) {
                Text(
                    text = stringResource(Res.string.desktop_date_invalid),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = ArdoiseTheme.colors.danger,
                )
            }
            FieldLabel(stringResource(Res.string.time))
            TimeInput(state = timeState, colors = TimePickerDefaults.colors())
            val reference = dateTime ?: start.timeInMillis
            ChoiceField(
                label = stringResource(Res.string.repetition),
                value =
                    if (choice == RepetitionChoice.CUSTOM) {
                        stringResource(Res.string.desktop_repetition_custom_choice)
                    } else choice.text(reference),
                options =
                    RepetitionChoice.entries.map { option ->
                        option.text(reference) to { choice = option }
                    },
                tag = REMINDER_REPETITION_TAG,
            )
            if (choice == RepetitionChoice.CUSTOM) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    ArdoiseTextField(
                        value = customValue,
                        onValueChange = { customValue = it.filter(Char::isDigit).take(MAX_DIGITS) },
                        label =
                            "${stringResource(Res.string.every)} (${stringResource(Res.string.repetition_value_hint)})",
                        error =
                            if (value == null && customValue.isNotEmpty()) {
                                stringResource(Res.string.repetition_value_invalid)
                            } else null,
                        modifier = Modifier.weight(1f),
                        fieldModifier = Modifier.testTag(REMINDER_VALUE_TAG),
                    )
                    ChoiceField(
                        label = "",
                        value = unitText(customUnit),
                        options =
                            RepetitionUnit.entries.map { unit ->
                                unitText(unit) to { customUnit = unit }
                            },
                        modifier = Modifier.weight(1f),
                        tag = REMINDER_UNIT_TAG,
                    )
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = ArdoiseTheme.textStyles.subtext,
        color = ArdoiseTheme.colors.inkSecondary,
    )
}

/** A field whose value is chosen in a menu (the repetition, its unit). */
@Composable
private fun ChoiceField(
    label: String,
    value: String,
    options: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
    /** The tag of the field, for the tests. */
    tag: String = "",
) {
    val colors = ArdoiseTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ArdoiseDimens.radiusSm)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1)) {
        if (label.isNotEmpty()) FieldLabel(label)
        Box {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = ArdoiseDimens.controlLg)
                        .clip(shape)
                        .border(ArdoiseDimens.lineWidth, colors.lineStrong, shape)
                        .clickable(role = Role.DropdownList) { expanded = true }
                        .padding(horizontal = ArdoiseDimens.space4)
                        .testTag(tag),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = value,
                    style = ArdoiseTheme.textStyles.body,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    ArdoiseIcons.ArrowDropDown,
                    contentDescription = null,
                    tint = colors.inkSecondary,
                )
            }
            ArdoiseDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                groups =
                    listOf(
                        options.map { (text, onClick) ->
                            ArdoiseMenuItem(text, onClick, checked = text == value)
                        }
                    ),
            )
        }
    }
}

/**
 * The choices of repetition of Android: none, daily, weekly, monthly (on its day, on its weekday:
 * 1st to 4th, last), yearly, custom (a number of minutes, hours, days, weeks, months or years).
 */
enum class RepetitionChoice {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY_DAY,
    MONTHLY_1ST,
    MONTHLY_2ND,
    MONTHLY_3RD,
    MONTHLY_4TH,
    MONTHLY_LAST,
    YEARLY,
    CUSTOM;

    private val weekdayOccurrence: Int?
        get() =
            when (this) {
                MONTHLY_1ST -> 1
                MONTHLY_2ND -> 2
                MONTHLY_3RD -> 3
                MONTHLY_4TH -> 4
                MONTHLY_LAST -> -1
                else -> null
            }

    /** The repetition of this choice for a reminder at [dateTime] (not for [CUSTOM]). */
    fun repetition(dateTime: Long): NoteRepetition? {
        weekdayOccurrence?.let { occurrence ->
            val dayOfWeek =
                Calendar.getInstance().apply { timeInMillis = dateTime }.get(Calendar.DAY_OF_WEEK)
            return NoteRepetition(1, RepetitionUnit.MONTHS, occurrence, dayOfWeek)
        }
        return when (this) {
            DAILY -> NoteRepetition(1, RepetitionUnit.DAYS)
            WEEKLY -> NoteRepetition(1, RepetitionUnit.WEEKS)
            MONTHLY_DAY -> NoteRepetition(1, RepetitionUnit.MONTHS)
            YEARLY -> NoteRepetition(1, RepetitionUnit.YEARS)
            else -> null
        }
    }

    @Composable
    fun text(dateTime: Long): String =
        when (this) {
            NONE -> stringResource(Res.string.reminder_no_repetition)
            DAILY -> stringResource(Res.string.daily)
            WEEKLY -> stringResource(Res.string.weekly)
            MONTHLY_DAY -> monthlyDayText(dateTime)
            YEARLY -> stringResource(Res.string.yearly)
            CUSTOM -> stringResource(Res.string.desktop_repetition_custom_choice)
            else -> repetitionText(repetition(dateTime)!!)
        }

    companion object {
        /** The choice that gives [repetition]. */
        fun of(repetition: NoteRepetition?): RepetitionChoice {
            if (repetition == null) return NONE
            if (repetition.value != 1) return CUSTOM
            return when (repetition.unit) {
                RepetitionUnit.DAYS -> DAILY
                RepetitionUnit.WEEKS -> WEEKLY
                RepetitionUnit.YEARS -> YEARLY
                RepetitionUnit.MONTHS ->
                    if (repetition.occurrence == null || repetition.dayOfWeek == null) MONTHLY_DAY
                    else
                        entries.firstOrNull { it.weekdayOccurrence == repetition.occurrence }
                            ?: MONTHLY_DAY
                else -> CUSTOM
            }
        }
    }
}

/**
 * The reminder of a note in its editor (Android: `EditNoteReminderChip`): the next notification of
 * its reminders (or the last one, struck through and faded once all are past), the repetition shown
 * by an icon; a click opens the reminders of the note.
 */
@Composable
fun ReminderChip(reminders: List<NoteReminder>, now: Long, ink: Color, onClick: () -> Unit) {
    if (reminders.isEmpty()) return
    val next = ReminderTimes.nextOf(reminders, now)
    val date = next ?: reminders.maxOf { it.dateTime }
    val elapsed = next == null
    val text = formatReminderDate(date)
    val description = stringResource(Res.string.reminder_on, text)
    val shape = RoundedCornerShape(ArdoiseDimens.radiusSm)
    Row(
        modifier =
            Modifier.heightIn(min = ArdoiseDimens.controlSm)
                .alpha(if (elapsed) ELAPSED_ALPHA else 1f)
                .clip(shape)
                .background(ink.copy(alpha = CHIP_ALPHA))
                .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
                .padding(horizontal = CHIP_PADDING)
                .testTag(REMINDER_CHIP_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        Icon(
            NotesIcons.Notifications,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(ArdoiseDimens.iconSmall),
        )
        Text(
            text = text,
            style =
                ArdoiseTheme.textStyles.subtext.copy(
                    textDecoration = if (elapsed) TextDecoration.LineThrough else null
                ),
            color = ink,
            maxLines = 1,
        )
        if (reminders.any { it.repetition != null }) {
            Spacer(Modifier.width(ArdoiseDimens.space1))
            Icon(
                NotesIcons.Repetition,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
            )
        }
    }
}

/** The start of the next hour after [now]: the time a new reminder proposes. */
private fun nextHour(now: Long): Long =
    Calendar.getInstance()
        .apply {
            timeInMillis = now
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.HOUR_OF_DAY, 1)
        }
        .timeInMillis

/** The date of [local] as the date picker keeps it: its day at midnight UTC. */
private fun utcMidnight(local: Calendar): Long =
    Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        .apply {
            clear()
            set(
                local.get(Calendar.YEAR),
                local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH),
            )
        }
        .timeInMillis

/** The day [utcDate] of the date picker at [hour]:[minute], here. */
private fun localDateTime(utcDate: Long, hour: Int, minute: Int): Long {
    val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDate }
    return Calendar.getInstance()
        .apply {
            clear()
            set(
                day.get(Calendar.YEAR),
                day.get(Calendar.MONTH),
                day.get(Calendar.DAY_OF_MONTH),
                hour,
                minute,
            )
        }
        .timeInMillis
}

private const val MAX_DIGITS = 6
private const val ELAPSED_ALPHA = 0.5f
private const val CHIP_ALPHA = 0.1f
private val CHIP_PADDING = 10.dp
