package com.klaver.notes.desktop.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.klaver.notes.desktop.ardoise.ArdoiseCard
import com.klaver.notes.desktop.ardoise.ArdoiseColors
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.richText
import com.klaver.notes.desktop.editor.toStyleRuns
import com.klaver.notes.desktop.reminders.formatReminderDate
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.attachments_count
import com.klaver.notes.desktop.resources.cant_load_image
import com.klaver.notes.desktop.resources.checked_items_progress
import com.klaver.notes.desktop.resources.creation_date
import com.klaver.notes.desktop.resources.empty_list
import com.klaver.notes.desktop.resources.empty_note
import com.klaver.notes.desktop.resources.images_count
import com.klaver.notes.desktop.resources.item_checked_description
import com.klaver.notes.desktop.resources.item_unchecked_description
import com.klaver.notes.desktop.resources.modified_date
import com.klaver.notes.desktop.resources.more_items
import com.klaver.notes.desktop.resources.more_labels
import com.klaver.notes.desktop.resources.reminder_on
import com.klaver.notes.desktop.resources.selected
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.reminder.ReminderTimes
import java.text.DateFormat
import java.util.Date
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tag of the card of a note, followed by its identity, for the tests. */
const val NOTE_CARD_TAG = "note-card-"

/**
 * The card of a note, as `BaseNoteVH` of Notes Android: its first image, its title, the beginning
 * of its text or of its list (with the progress of the list), its labels, its files and, if the
 * cards show it, the date of the sort. In the colour of the note; selected: accent outline and
 * check mark, the other cards dimmed while selecting.
 *
 * @param keyword the searched text: the card shows the part of the note that has it, highlighted
 * @param onSecondaryClick right click (selects, as the long press on Android)
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NoteCard(
    stored: StoredNote,
    options: CardOptions,
    sortBy: NoteSortBy,
    onClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    keyword: String = "",
    selected: Boolean = false,
    selectionActive: Boolean = false,
    thumbnails: Thumbnails? = null,
    /** The time the reminder of the card is seen at (sous-étape 17): past, it is struck through. */
    now: Long = System.currentTimeMillis(),
) {
    val note = stored.note
    val colors = ArdoiseTheme.colors
    val background = noteColor(note.color, colors.isDark, colors.surface)
    val ink = remember(background, colors) { noteInk(background, note.color, colors) }
    val selectedText = stringResource(Res.string.selected)
    ArdoiseCard(
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (selectionActive && !selected) ALPHA_NOT_SELECTED else 1f)
                .testTag(NOTE_CARD_TAG + stored.id)
                .semantics {
                    this.selected = selected
                    if (selected) stateDescription = selectedText
                }
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (event.buttons.isSecondaryPressed) onSecondaryClick()
                },
        containerColor = background,
        contentColor = ink,
        selected = selected,
        onClick = onClick,
        contentPadding = PaddingValues(bottom = CARD_BOTTOM_PADDING),
    ) {
        Box {
            Column {
                if (note.images.isNotEmpty() && !options.hideImages && thumbnails != null) {
                    CardImage(note, thumbnails, ink)
                }
                CardContent(note, options, sortBy, keyword, ink, now)
            }
            if (selected) {
                Icon(
                    ArdoiseIcons.CheckCircle,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .padding(ArdoiseDimens.space2)
                            .size(ArdoiseDimens.iconSmall)
                            .background(background, ArdoiseShapes.extraLarge),
                )
            }
        }
    }
}

/** The text colour on a note: ink of the theme, or the ink that reads on its colour. */
internal fun noteInk(background: Color, color: String, colors: ArdoiseColors): Color =
    when {
        color == Note.COLOR_DEFAULT -> colors.ink
        needsLightInk(background) ->
            ardoiseColors(isDark = true, colors.isHighContrast, DefaultArdoiseAccent).ink
        else -> ardoiseColors(isDark = false, colors.isHighContrast, DefaultArdoiseAccent).ink
    }

/** The image shown on a card (tests). */
const val CARD_IMAGE_TAG = "card-image"

@Composable
private fun CardImage(note: Note, thumbnails: Thumbnails, ink: Color) {
    val first = note.images.first()
    val count = note.images.size
    // The image of a hidden note is never kept by the cache: nothing of it stays in memory once
    // its card is gone (they are locked again)
    when (val result = rememberThumbnail(thumbnails, first.localName, keep = !note.hidden)) {
        is Thumbnails.Result.Loaded ->
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(IMAGE_RATIO).testTag(CARD_IMAGE_TAG)
            ) {
                Image(
                    bitmap = result.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (count > 1) ImageCount(count, Modifier.align(Alignment.BottomStart))
            }
        Thumbnails.Result.Missing ->
            Box(
                modifier = Modifier.fillMaxWidth().height(BROKEN_IMAGE_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    ArdoiseIcons.BrokenImage,
                    contentDescription = stringResource(Res.string.cant_load_image),
                    tint = ink.copy(alpha = SECONDARY_ALPHA),
                )
            }
        // Read: the place of the image is kept, the card does not jump
        null -> Box(modifier = Modifier.fillMaxWidth().aspectRatio(IMAGE_RATIO))
    }
}

/** "3" on the image, always light on a dark background, as Android. */
@Composable
private fun ImageCount(count: Int, modifier: Modifier) {
    val description = pluralStringResource(Res.plurals.images_count, count, count)
    Row(
        modifier =
            modifier
                .padding(ArdoiseDimens.space2)
                .background(ArdoiseTheme.colors.scrim, ArdoiseShapes.small)
                .padding(horizontal = BADGE_PADDING_H, vertical = BADGE_PADDING_V)
                .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BADGE_GAP),
    ) {
        Icon(
            ArdoiseIcons.Image,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(BADGE_ICON),
        )
        Text(text = count.toString(), style = ArdoiseTheme.textStyles.caption, color = Color.White)
    }
}

@Composable
private fun CardContent(
    note: Note,
    options: CardOptions,
    sortBy: NoteSortBy,
    keyword: String,
    ink: Color,
    now: Long,
) {
    val styles = ArdoiseTheme.textStyles
    val titleSize = options.textSize.sp
    val bodySize = (options.textSize - BODY_SIZE_OFFSET).sp
    val metaSize = (options.textSize - META_SIZE_OFFSET).coerceAtLeast(MIN_META_SIZE).sp
    val secondary = ink.copy(alpha = SECONDARY_ALPHA)
    val empty = note.title.isBlank() && note.body.isEmpty() && note.items.isEmpty()
    val title =
        when {
            empty && note.images.isEmpty() ->
                stringResource(
                    if (note.type == NoteType.LIST) Res.string.empty_list else Res.string.empty_note
                )
            else -> note.title
        }
    val hasTitle = title.isNotEmpty()
    if (hasTitle) {
        Text(
            text = highlighted(title, keyword),
            style = styles.bodyEmphasis.copy(fontSize = titleSize),
            color = ink,
            maxLines = options.maxTitleLines,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier.padding(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    top = ArdoiseDimens.space3,
                ),
        )
    }
    val contentTop = if (hasTitle) ArdoiseDimens.space1 else ArdoiseDimens.space3
    when (note.type) {
        NoteType.NOTE ->
            if (note.body.isNotEmpty() && (options.maxLines > 0 || !hasTitle)) {
                val snippet = searchSnippet(note.body, keyword)
                val text =
                    if (snippet != null) highlighted(snippet.text, keyword)
                    else formatted(note.body, note.spans)
                Text(
                    text = text,
                    style =
                        styles.subtext.copy(
                            fontSize = bodySize,
                            lineHeight = styles.subtext.lineHeight * BODY_LINE_SPACING,
                        ),
                    color = ink,
                    maxLines = if (options.maxLines < 1) 1 else options.maxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier.padding(
                            start = ArdoiseDimens.space4,
                            end = ArdoiseDimens.space4,
                            top = contentTop,
                        ),
                )
            }
        NoteType.LIST ->
            if (note.items.isNotEmpty()) {
                CardList(note, options, keyword, hasTitle, bodySize.value, metaSize.value, ink)
            }
    }
    if (!options.hideLabels && note.labels.isNotEmpty()) {
        CardLabels(note.labels, metaSize.value, ink)
    }
    val date =
        when (sortBy) {
            NoteSortBy.CREATION_DATE -> Res.string.creation_date to note.timestamp
            NoteSortBy.MODIFIED_DATE -> Res.string.modified_date to note.modifiedTimestamp
            else -> null
        }
    val showDate = options.showDate && date != null
    val showReminder = DesktopFeatures.reminders && note.reminders.isNotEmpty()
    if (note.files.isNotEmpty() || showDate || showReminder) {
        Row(
            modifier =
                Modifier.padding(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    top = ArdoiseDimens.space2,
                ),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (note.files.isNotEmpty()) {
                val description =
                    pluralStringResource(
                        Res.plurals.attachments_count,
                        note.files.size,
                        note.files.size,
                    )
                Row(
                    modifier =
                        Modifier.heightIn(min = ArdoiseDimens.icon).semantics(
                            mergeDescendants = true
                        ) {
                            contentDescription = description
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
                ) {
                    Icon(
                        ArdoiseIcons.AttachFile,
                        contentDescription = null,
                        tint = secondary,
                        modifier = Modifier.size(META_ICON),
                    )
                    Text(
                        text = note.files.size.toString(),
                        style = styles.caption.copy(fontSize = metaSize),
                        color = secondary,
                    )
                }
            }
            if (showReminder) CardReminder(note, metaSize, secondary, now)
            if (showDate && date != null) {
                val prefix = stringResource(date.first)
                Text(
                    text = "$prefix ${formatDate(date.second)}",
                    style = styles.caption.copy(fontSize = metaSize),
                    color = secondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The reminder of a card (Android: `setupReminderMeta`): its next notification, or the last one
 * struck through once none is to come, with an icon when it repeats.
 */
@Composable
private fun CardReminder(note: Note, metaSize: TextUnit, color: Color, now: Long) {
    val next = ReminderTimes.nextOf(note.reminders, now)
    val date = next ?: note.reminders.maxOf { it.dateTime }
    val text = formatReminderDate(date)
    val description = stringResource(Res.string.reminder_on, text)
    Row(
        modifier =
            Modifier.heightIn(min = ArdoiseDimens.icon).semantics(mergeDescendants = true) {
                contentDescription = description
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        Icon(
            NotesIcons.Notifications,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(META_ICON),
        )
        Text(
            text = text,
            style =
                ArdoiseTheme.textStyles.caption.copy(
                    fontSize = metaSize,
                    textDecoration = if (next == null) TextDecoration.LineThrough else null,
                ),
            color = color,
            maxLines = 1,
        )
        if (note.reminders.any { it.repetition != null }) {
            Icon(
                NotesIcons.Repetition,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(META_ICON),
            )
        }
    }
}

@Composable
private fun CardList(
    note: Note,
    options: CardOptions,
    keyword: String,
    hasTitle: Boolean,
    bodySize: Float,
    metaSize: Float,
    ink: Color,
) {
    val items = note.cardItems()
    val match =
        if (keyword.isEmpty()) -1
        else items.indexOfFirst { it.body.contains(keyword, ignoreCase = true) }
    val shown: List<NoteItem> =
        when {
            match >= 0 ->
                items.subList(
                    (match - SEARCH_SNIPPET_ITEMS).coerceAtLeast(0),
                    (match + SEARCH_SNIPPET_ITEMS + 1).coerceAtMost(items.size),
                )
            options.maxItems < 1 && !hasTitle -> items.take(1)
            else -> items.take(options.maxItems.coerceAtLeast(0))
        }
    val styles = ArdoiseTheme.textStyles
    val secondary = ink.copy(alpha = SECONDARY_ALPHA)
    Column(
        modifier =
            Modifier.padding(
                start = ArdoiseDimens.space4,
                end = ArdoiseDimens.space4,
                top = if (hasTitle) LIST_TOP_WITH_TITLE else LIST_TOP,
            )
    ) {
        shown.forEach { item -> CardListItem(item, keyword, bodySize, ink) }
        if (shown.isNotEmpty() && items.size > shown.size) {
            Text(
                text =
                    pluralStringResource(
                        Res.plurals.more_items,
                        items.size - shown.size,
                        items.size - shown.size,
                    ),
                style = styles.caption.copy(fontSize = metaSize.sp),
                color = secondary,
                modifier = Modifier.padding(start = ArdoiseDimens.space6, top = 2.dp),
            )
        }
        CardListProgress(note, metaSize, ink)
    }
}

@Composable
private fun CardListItem(item: NoteItem, keyword: String, bodySize: Float, ink: Color) {
    val description =
        stringResource(
            if (item.checked) Res.string.item_checked_description
            else Res.string.item_unchecked_description,
            item.body,
        )
    Row(
        modifier =
            Modifier.padding(start = if (item.isChild) CHILD_INDENT else 0.dp)
                .padding(bottom = ArdoiseDimens.space1)
                .alpha(if (item.checked) CHECKED_ALPHA else 1f)
                .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        Icon(
            if (item.checked) ArdoiseIcons.CheckBox else ArdoiseIcons.CheckBoxOutlineBlank,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(ArdoiseDimens.iconSmall),
        )
        Text(
            text = highlighted(item.body, keyword),
            style =
                ArdoiseTheme.textStyles.subtext.copy(
                    fontSize = bodySize.sp,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                ),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "3/8" and its bar, as the cards of the lists of Android. */
@Composable
private fun CardListProgress(note: Note, metaSize: Float, ink: Color) {
    val total = note.items.size
    val checked = note.items.count { it.checked }
    val colors = ArdoiseTheme.colors
    val background = noteColor(note.color, colors.isDark, colors.surface)
    val description = stringResource(Res.string.checked_items_progress, checked, total)
    Row(
        modifier =
            Modifier.fillMaxWidth().padding(top = PROGRESS_TOP).semantics(mergeDescendants = true) {
                contentDescription = description
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinearProgressIndicator(
            progress = { checked.toFloat() / total },
            modifier = Modifier.weight(1f).height(PROGRESS_THICKNESS).clip(ArdoiseShapes.small),
            color =
                if (note.color == Note.COLOR_DEFAULT) colors.accent
                else ink.copy(alpha = PROGRESS_ALPHA).compositeOver(background),
            trackColor = ink.copy(alpha = TRACK_ALPHA).compositeOver(background),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Text(
            text = "$checked/$total",
            style =
                ArdoiseTheme.textStyles.caption.copy(
                    fontSize = metaSize.sp,
                    fontFeatureSettings = "tnum",
                ),
            color = ink.copy(alpha = SECONDARY_ALPHA),
            modifier = Modifier.padding(start = ArdoiseDimens.space2),
        )
    }
}

/** The labels of the card: [MAX_LABELS] of them, then "+2". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardLabels(labels: List<String>, metaSize: Float, ink: Color) {
    val shown = labels.take(MAX_LABELS)
    val more = labels.size - shown.size
    val moreDescription =
        if (more > 0) pluralStringResource(Res.plurals.more_labels, more, more) else ""
    FlowRow(
        modifier =
            Modifier.padding(
                start = ArdoiseDimens.space4,
                end = ArdoiseDimens.space4,
                top = ArdoiseDimens.space2,
            ),
        horizontalArrangement = Arrangement.spacedBy(LABEL_SPACING),
        verticalArrangement = Arrangement.spacedBy(LABEL_SPACING),
    ) {
        shown.forEach { label -> LabelTag(label, metaSize, ink) }
        if (more > 0) {
            LabelTag(
                "+$more",
                metaSize,
                ink,
                Modifier.alpha(SECONDARY_ALPHA).semantics { contentDescription = moreDescription },
                background = false,
            )
        }
    }
}

@Composable
private fun LabelTag(
    text: String,
    metaSize: Float,
    ink: Color,
    modifier: Modifier = Modifier,
    background: Boolean = true,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = LABEL_MIN_HEIGHT)
                .then(
                    if (background)
                        Modifier.background(ink.copy(alpha = TAG_ALPHA), ArdoiseShapes.small)
                    else Modifier
                )
                .padding(horizontal = ArdoiseDimens.space2, vertical = LABEL_PADDING_V),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.caption.copy(fontSize = metaSize.sp),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The text of a note with its formatting (bold, italic, monospace, strikethrough, links). */
@Composable
private fun formatted(body: String, spans: List<NoteSpan>): AnnotatedString {
    val link = ArdoiseTheme.colors.link
    return remember(body, spans, link) { richText(body, spans.toStyleRuns(), link) }
}

/** [text] with the occurrences of [keyword] highlighted. */
@Composable
private fun highlighted(text: String, keyword: String): AnnotatedString {
    val highlight = ArdoiseTheme.colors.accentSoft
    val onHighlight = ArdoiseTheme.colors.onAccentSoft
    return remember(text, keyword, highlight) {
        buildAnnotatedString {
            append(text)
            if (keyword.isEmpty()) return@buildAnnotatedString
            var index = text.indexOf(keyword, ignoreCase = true)
            while (index >= 0) {
                addStyle(
                    SpanStyle(background = highlight, color = onHighlight),
                    index,
                    index + keyword.length,
                )
                index = text.indexOf(keyword, index + keyword.length, ignoreCase = true)
            }
        }
    }
}

private fun formatDate(timestamp: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))

private const val ALPHA_NOT_SELECTED = 0.6f
private const val CHECKED_ALPHA = 0.6f
private const val SECONDARY_ALPHA = 0.72f
private const val PROGRESS_ALPHA = 0.75f
private const val TRACK_ALPHA = 0.14f
private const val TAG_ALPHA = 0.1f
private const val MAX_LABELS = 2
private const val IMAGE_RATIO = 16f / 9f
private const val BODY_SIZE_OFFSET = 2f
private const val META_SIZE_OFFSET = 4f
private const val MIN_META_SIZE = 10f
private const val BODY_LINE_SPACING = 1.1f

// Dimensions of the card of Notes Android (recycler_base_note.xml) that Ardoise does not name
private val CARD_BOTTOM_PADDING = 14.dp
private val BROKEN_IMAGE_HEIGHT = 48.dp
private val LIST_TOP = 12.dp
private val LIST_TOP_WITH_TITLE = 6.dp
private val CHILD_INDENT = 20.dp
private val PROGRESS_TOP = 10.dp
private val PROGRESS_THICKNESS = 4.dp
private val LABEL_SPACING = 4.dp
private val LABEL_MIN_HEIGHT = 24.dp
private val LABEL_PADDING_V = 3.dp
private val META_ICON = 16.dp
private val BADGE_ICON = 14.dp
private val BADGE_GAP = 3.dp
private val BADGE_PADDING_H = 6.dp
private val BADGE_PADDING_V = 3.dp
