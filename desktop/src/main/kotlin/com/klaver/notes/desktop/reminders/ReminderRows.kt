package com.klaver.notes.desktop.reminders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.main.noteColor
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.later
import com.klaver.notes.desktop.resources.this_week
import com.klaver.notes.desktop.resources.today
import com.klaver.notes.desktop.resources.tomorrow
import com.klaver.notes.shared.reminder.ReminderPeriod
import java.util.Calendar
import org.jetbrains.compose.resources.stringResource

/** Tag of a row of the screen of the reminders, for the tests. */
const val REMINDER_NOTE_ROW_TAG = "reminder-row-"

/**
 * The lines of the screen of the reminders (Android: `ReminderRowVH` and the headers of the
 * periods), full width in the grid of the notes.
 */
fun LazyStaggeredGridScope.reminderRows(
    entries: List<ReminderEntry>,
    now: Long,
    selection: Set<String>,
    onClick: (ReminderEntry.Row) -> Unit,
    onSecondaryClick: (ReminderEntry.Row) -> Unit,
) {
    items(entries, key = { it.key }, span = { StaggeredGridItemSpan.FullLine }) { entry ->
        when (entry) {
            is ReminderEntry.Header -> PeriodHeader(entry.period)
            is ReminderEntry.Row ->
                ReminderRow(
                    entry,
                    now,
                    selected = entry.note.id in selection,
                    onClick = { onClick(entry) },
                    onSecondaryClick = { onSecondaryClick(entry) },
                )
        }
    }
}

@Composable
private fun PeriodHeader(period: ReminderPeriod) {
    val text =
        stringResource(
            when (period) {
                ReminderPeriod.TODAY -> Res.string.today
                ReminderPeriod.TOMORROW -> Res.string.tomorrow
                ReminderPeriod.THIS_WEEK -> Res.string.this_week
                ReminderPeriod.LATER -> Res.string.later
            }
        )
    Text(
        text = text,
        style = ArdoiseTheme.textStyles.label,
        color = ArdoiseTheme.colors.inkSecondary,
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    top = HEADER_TOP,
                    bottom = ArdoiseDimens.space1,
                )
                .semantics { heading() },
    )
}

/**
 * A note of the screen of the reminders: the time of its reminder first, its day below when it is
 * not today, then the colour of the note, its title and the repetition (or its labels).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReminderRow(
    entry: ReminderEntry.Row,
    now: Long,
    selected: Boolean,
    onClick: () -> Unit,
    onSecondaryClick: () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    val note = entry.note.note
    val date = entry.date
    val shape = RoundedCornerShape(ArdoiseDimens.radiusMd)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = ArdoiseDimens.rowMinTwoLine)
                .clip(shape)
                .background(if (selected) colors.accentSoft else colors.bg)
                .semantics { this.selected = selected }
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (event.buttons.isSecondaryPressed) onSecondaryClick()
                }
                .clickable(onClick = onClick)
                .padding(horizontal = ArdoiseDimens.space3, vertical = ArdoiseDimens.space2)
                .testTag(REMINDER_NOTE_ROW_TAG + entry.note.id),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space4),
    ) {
        Column(modifier = Modifier.widthIn(min = TIME_WIDTH)) {
            Text(
                text = date?.let(::formatReminderTime).orEmpty(),
                style = styles.title,
                color = if (entry.elapsed) colors.inkSecondary else colors.ink,
                maxLines = 1,
            )
            dayText(date, now)?.let {
                Text(text = it, style = styles.subtext, color = colors.inkSecondary, maxLines = 1)
            }
        }
        Box(
            modifier =
                Modifier.size(DOT_SIZE)
                    .clip(CircleShape)
                    .background(noteColor(note.color, colors.isDark, colors.surfaceHigh))
                    .border(
                        ArdoiseDimens.lineWidth,
                        colors.ink.copy(alpha = DOT_LINE_ALPHA),
                        CircleShape,
                    )
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = note.title.ifBlank { note.body.lineSequence().firstOrNull().orEmpty() },
                style = styles.body,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val repeating = entry.repeating
            val subtitle = repeating?.let { repetitionText(it) } ?: note.labels.joinToString(", ")
            if (subtitle.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
                ) {
                    if (repeating != null) {
                        Icon(
                            NotesIcons.Repetition,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(ArdoiseDimens.iconSmall),
                        )
                    }
                    Text(
                        text = subtitle,
                        style = styles.subtext,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The day under the time of a row, as Android: none for today, the day of the week for tomorrow and
 * this week, the date otherwise (past included).
 */
private fun dayText(date: Long?, now: Long): String? {
    if (date == null) return null
    val period = ReminderPeriod.of(date, now)
    return when {
        period == ReminderPeriod.TODAY && sameDay(date, now) -> null
        period == ReminderPeriod.TOMORROW || period == ReminderPeriod.THIS_WEEK ->
            formatReminderWeekday(date)
        else -> formatReminderDay(date)
    }
}

private fun sameDay(a: Long, b: Long): Boolean {
    val first = Calendar.getInstance().apply { timeInMillis = a }
    val second = Calendar.getInstance().apply { timeInMillis = b }
    return first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
        first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)
}

private val TIME_WIDTH = 88.dp
private val DOT_SIZE = 12.dp
private val HEADER_TOP = 14.dp
private const val DOT_LINE_ALPHA = 0.25f
