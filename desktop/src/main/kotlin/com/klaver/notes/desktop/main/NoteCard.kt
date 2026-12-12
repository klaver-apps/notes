package com.klaver.notes.desktop.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.klaver.notes.desktop.ardoise.ArdoiseColors
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoisePill
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTag
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.ardoise.ardoiseFocusRing
import com.klaver.notes.desktop.ardoise.ardoisePalette
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.formatElapsed
import com.klaver.notes.desktop.editor.richText
import com.klaver.notes.desktop.editor.toStyleRuns
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.reminders.formatReminderDate
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.attachments_count
import com.klaver.notes.desktop.resources.audio_recordings
import com.klaver.notes.desktop.resources.cant_load_image
import com.klaver.notes.desktop.resources.checked_items_progress
import com.klaver.notes.desktop.resources.creation_date
import com.klaver.notes.desktop.resources.document_holds_pdf
import com.klaver.notes.desktop.resources.document_imported_on
import com.klaver.notes.desktop.resources.document_pdf_badge
import com.klaver.notes.desktop.resources.document_scanned_on
import com.klaver.notes.desktop.resources.empty_list
import com.klaver.notes.desktop.resources.empty_note
import com.klaver.notes.desktop.resources.images_count
import com.klaver.notes.desktop.resources.item_checked_description
import com.klaver.notes.desktop.resources.item_in_progress_description
import com.klaver.notes.desktop.resources.item_unchecked_description
import com.klaver.notes.desktop.resources.modified_date
import com.klaver.notes.desktop.resources.more_items
import com.klaver.notes.desktop.resources.more_labels
import com.klaver.notes.desktop.resources.pages_count
import com.klaver.notes.desktop.resources.reminder_on
import com.klaver.notes.desktop.resources.selected
import com.klaver.notes.shared.model.DocumentCardFallback
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.documentCardFallback
import com.klaver.notes.shared.model.hasPdf
import com.klaver.notes.shared.model.pageCount
import com.klaver.notes.shared.model.shownInProgressSince
import com.klaver.notes.shared.reminder.ReminderTimes
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tag of the card of a note, followed by its identity, for the tests. */
const val NOTE_CARD_TAG = "note-card-"

/** Semantics of a card: `true` when its note is the one of the tab shown (tests). */
internal val OpenNoteKey = SemanticsPropertyKey<Boolean>("OpenNote")
private var SemanticsPropertyReceiver.openNote by OpenNoteKey

/**
 * The card of a note (mockup, `.card`): its thumbnails at the top, its title, the beginning of its
 * text or of its list (with the progress of the list), its pills (reminder, recordings, files), its
 * labels and, if the cards show it, the date of the sort. In the colour of the note, with a
 * [ArdoiseDimens.lineWidth] outline of `lineStrong` under the mouse; selected, or [open] in the tab
 * shown: an accent outline (selected: and a check mark, the other cards dimmed while selecting).
 *
 * @param keyword the searched text: the card shows the part of the note that has it, highlighted
 * @param onSecondaryClick right click (selects, as the long press on Android)
 * @param open the note is the one of the tab of the editor that is shown
 * @param maxThumbs thumbnails side by side at the top of the card (two in a grid, three in a list)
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
    open: Boolean = false,
    selectionActive: Boolean = false,
    thumbnails: Thumbnails? = null,
    maxThumbs: Int = GRID_THUMBS,
    /** The time the reminder of the card is seen at (sous-étape 17): past, it is struck through. */
    now: Long = System.currentTimeMillis(),
    /** Grid or list: a document is a row of its own in a list (design P1, lines C). */
    view: NotesView = NotesView.GRID,
    /** The text read from the pages of the documents (`null`: their cards don't show it). */
    documentTexts: DocumentCardTexts? = null,
) {
    val note = stored.note
    val colors = ArdoiseTheme.colors
    val background = noteColor(note.color, colors.isDark, colors.surface)
    val ink = remember(background, colors) { noteInk(background, note.color, colors) }
    val selectedText = stringResource(Res.string.selected)
    val shape = ArdoiseShapes.large
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val outline =
        when {
            selected || open -> BorderStroke(ArdoiseDimens.controlBorder, colors.accent)
            hovered -> BorderStroke(ArdoiseDimens.lineWidth, colors.lineStrong)
            colors.isHighContrast -> BorderStroke(ArdoiseDimens.lineWidth, colors.surfaceEdge)
            else -> null
        }
    val document = note.type == NoteType.DOCUMENT
    val withImages =
        !document && note.images.isNotEmpty() && !options.hideImages && thumbnails != null
    val cardPage = if (document && !options.hideImages) note.pages.cardPage() else null
    val recognized = if (document) recognizedText(note, documentTexts) else DocumentCardText.NONE
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (selectionActive && !selected) ALPHA_NOT_SELECTED else 1f)
                .testTag(NOTE_CARD_TAG + stored.id)
                .semantics {
                    this.selected = selected
                    openNote = open
                    if (selected) stateDescription = selectedText
                }
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (event.buttons.isSecondaryPressed) onSecondaryClick()
                }
                .ardoiseFocusRing(colors, shape)
                .clip(shape)
                .background(background)
                .hoverable(source)
                .clickable(
                    interactionSource = source,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
    ) {
        if (document && view == NotesView.LIST) {
            DocumentRow(note, cardPage, thumbnails, keyword, recognized, ink, now)
        } else {
            val banner = cardPage != null && thumbnails != null
            Column {
                if (withImages && thumbnails != null) CardThumbs(note, thumbnails, ink, maxThumbs)
                if (banner && cardPage != null && thumbnails != null) {
                    DocumentBanner(note, cardPage, thumbnails, ink)
                }
                Column(
                    modifier =
                        Modifier.padding(horizontal = ArdoiseDimens.space4)
                            .padding(
                                top =
                                    if (withImages || banner) ArdoiseDimens.space2
                                    else ArdoiseDimens.space3,
                                bottom = ArdoiseDimens.space3,
                            ),
                    verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
                ) {
                    CardContent(note, options, sortBy, keyword, ink, now, recognized)
                }
            }
        }
        // Over the thumbnails: the outline is not covered by them
        if (outline != null) Box(Modifier.matchParentSize().border(outline, shape))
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

/**
 * The thumbnails at the top of a card (`.thumbs`): the first [maxThumbs] images side by side, as
 * high as `cardImageHeight`, to the edges of the card; "N" on the last one when there are more.
 */
@Composable
private fun CardThumbs(note: Note, thumbnails: Thumbnails, ink: Color, maxThumbs: Int) {
    val shown = note.images.take(maxThumbs)
    Row(
        modifier = Modifier.fillMaxWidth().height(ArdoiseDimens.cardImageHeight),
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        shown.forEachIndexed { index, image ->
            val last = index == shown.lastIndex
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                CardThumb(thumbnails, image.localName, hidden = note.hidden, ink)
                if (last && note.images.size > shown.size) {
                    ImageCount(note.images.size, Modifier.align(Alignment.BottomEnd))
                }
            }
        }
    }
}

@Composable
private fun CardThumb(
    thumbnails: Thumbnails,
    name: String,
    hidden: Boolean,
    ink: Color,
    alignment: Alignment = Alignment.Center,
) {
    // The image of a hidden note is never kept by the cache: nothing of it stays in memory once
    // its card is gone (they are locked again)
    when (val result = rememberThumbnail(thumbnails, name, keep = !hidden)) {
        is Thumbnails.Result.Loaded ->
            Image(
                bitmap = result.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                modifier = Modifier.fillMaxSize().testTag(CARD_IMAGE_TAG),
            )
        Thumbnails.Result.Missing ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    ArdoiseIcons.BrokenImage,
                    contentDescription = stringResource(Res.string.cant_load_image),
                    tint = ink.copy(alpha = SECONDARY_ALPHA),
                )
            }
        // Read: the place of the image is kept, the card does not jump
        null -> Box(modifier = Modifier.fillMaxSize())
    }
}

/** "3" on the last thumbnail, always light on a dark background, as Android. */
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

/** The blocks of a card, one under the other (the column that holds them spaces them). */
@Composable
private fun CardContent(
    note: Note,
    options: CardOptions,
    sortBy: NoteSortBy,
    keyword: String,
    ink: Color,
    now: Long,
    /**
     * The text read from the pages of a document ([DocumentCardText.NONE]: none, or not a document;
     * `null` while it is read).
     */
    recognized: DocumentCardText? = DocumentCardText.NONE,
) {
    val styles = ArdoiseTheme.textStyles
    val titleSize = options.textSize.sp
    val bodySize = (options.textSize - BODY_SIZE_OFFSET).sp
    val metaSize = (options.textSize - META_SIZE_OFFSET).coerceAtLeast(MIN_META_SIZE).sp
    val secondary = ink.copy(alpha = SECONDARY_ALPHA)
    val empty =
        note.title.isBlank() && note.body.isEmpty() && note.items.isEmpty() && note.pages.isEmpty()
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
        )
    }
    when (note.type) {
        NoteType.DOCUMENT -> DocumentText(note, keyword, recognized, options, hasTitle, ink, now)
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
                )
            }
        NoteType.LIST ->
            if (note.items.isNotEmpty()) {
                CardList(note, options, keyword, hasTitle, bodySize.value, metaSize.value, ink)
            }
    }
    CardPills(note, ink, now)
    val date =
        when (sortBy) {
            NoteSortBy.CREATION_DATE -> Res.string.creation_date to note.timestamp
            NoteSortBy.MODIFIED_DATE -> Res.string.modified_date to note.modifiedTimestamp
            else -> null
        }
    if (options.showDate && date != null) {
        val prefix = stringResource(date.first)
        Text(
            text = "$prefix ${formatDate(date.second)}",
            style = styles.caption.copy(fontSize = metaSize),
            color = secondary,
            maxLines = 1,
        )
    }
    if (!options.hideLabels && note.labels.isNotEmpty()) CardLabels(note, ink)
}

/**
 * The text read from the pages of [note] (a document), from [texts]: `null` while it is read,
 * [DocumentCardText.NONE] when no page has a text yet.
 */
@Composable
private fun recognizedText(note: Note, texts: DocumentCardTexts?): DocumentCardText? {
    if (texts == null || note.pages.isEmpty()) return DocumentCardText.NONE
    val text by
        produceState(texts.peek(note), texts, note.pages, note.hidden) { value = texts.of(note) }
    return text
}

/**
 * The text of the card of a document (design P1, carte A): its own text, else the beginning of the
 * readable lines read from its pages, in grey; without title nor readable line, the name of its PDF
 * or when it was scanned or imported ([documentCardFallback]), in grey too. A search shows the part
 * that has the word, of its text or of a page (the whole text of the pages: the search is never
 * filtered).
 */
@Composable
private fun DocumentText(
    note: Note,
    keyword: String,
    recognized: DocumentCardText?,
    options: CardOptions,
    hasTitle: Boolean,
    ink: Color,
    now: Long,
    /** In a row (`.crow .cx`): smaller, and its own text grey too. */
    row: Boolean = false,
) {
    val styles = ArdoiseTheme.textStyles
    val bodySize =
        (options.textSize - if (row) META_SIZE_OFFSET else BODY_SIZE_OFFSET)
            .coerceAtLeast(MIN_META_SIZE)
            .sp
    val bodySnippet = searchSnippet(note.body, keyword)
    val pageSnippet =
        if (bodySnippet == null) recognized?.let { searchSnippet(it.all, keyword) } else null
    val ownText = note.body.isNotEmpty() && pageSnippet == null
    val fallback =
        if (recognized != null && recognized.readable.isBlank()) {
            documentCardFallback(note.title, note.pages, note.timestamp)
        } else null
    val text =
        when {
            bodySnippet != null -> highlighted(bodySnippet.text, keyword)
            pageSnippet != null -> highlighted(pageSnippet.text, keyword)
            ownText -> formatted(note.body, note.spans)
            recognized == null -> return
            recognized.readable.isNotBlank() -> AnnotatedString(recognized.readable)
            fallback != null -> AnnotatedString(documentCardFallbackText(fallback, now))
            else -> return
        }
    if (options.maxLines < 1 && hasTitle) return
    Text(
        text = text,
        style =
            styles.subtext.copy(
                fontSize = bodySize,
                lineHeight = styles.subtext.lineHeight * BODY_LINE_SPACING,
            ),
        // The text read from the pages, in grey (`ink_tertiary` of Android)
        color =
            when {
                !ownText && bodySnippet == null -> ink.copy(alpha = TERTIARY_ALPHA)
                row -> ink.copy(alpha = SECONDARY_ALPHA)
                else -> ink
            },
        maxLines = if (options.maxLines < 1) 1 else options.maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag(if (ownText) DOCUMENT_TEXT_TAG else RECOGNIZED_TEXT_TAG),
    )
}

/**
 * What the card of a document without title nor readable text says ([fallback]): the name of its
 * PDF, or "Scanné le 3 déc." / "Importé le 28 nov." ([formatCardDay]).
 */
@Composable
private fun documentCardFallbackText(fallback: DocumentCardFallback, now: Long): String =
    when (fallback) {
        is DocumentCardFallback.FileName -> fallback.name
        is DocumentCardFallback.Scanned ->
            stringResource(Res.string.document_scanned_on, formatCardDay(fallback.timestamp, now))
        is DocumentCardFallback.Imported ->
            stringResource(Res.string.document_imported_on, formatCardDay(fallback.timestamp, now))
    }

/**
 * The day of [millis] as the session writes a short date: without its year when it is the year of
 * [now] ("3 déc."), with it otherwise ("3 déc. 2025").
 */
internal fun formatCardDay(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val year = { time: Long -> Instant.ofEpochMilli(time).atZone(zone).year }
    val format =
        if (year(millis) == year(now)) SystemFormats.shortDateFormat()
        else SystemFormats.dateFormat(DateFormat.MEDIUM)
    return format.apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date(millis))
}

/** The text of a document on its card: its own, or read from its pages (tests). */
const val DOCUMENT_TEXT_TAG = "document-text"
const val RECOGNIZED_TEXT_TAG = "recognized-text"

/** The first page of a document on its card (tests). */
const val DOCUMENT_PAGE_TAG = "document-page"

/** The badges of a document: its number of pages, "PDF" (tests). */
const val DOCUMENT_PAGE_COUNT_TAG = "document-page-count"
const val DOCUMENT_PDF_BADGE_TAG = "document-pdf-badge"

/**
 * The top of the card of a document (design P1, carte A): the top of its first page, the number of
 * its pages at the bottom left and "PDF" at the bottom right when it holds an imported PDF.
 */
@Composable
private fun DocumentBanner(note: Note, page: CardPage, thumbnails: Thumbnails, ink: Color) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .height(ArdoiseDimens.cardImageHeight)
                .background(ArdoiseTheme.colors.surfaceHigh)
                .testTag(DOCUMENT_PAGE_TAG)
    ) {
        DocumentPageImage(page, thumbnails, hidden = note.hidden, ink)
        PageCountBadge(note.pageCount, Modifier.align(Alignment.BottomStart))
        if (note.hasPdf) PdfBadge(Modifier.align(Alignment.BottomEnd).padding(ArdoiseDimens.space2))
    }
}

/** The first page of a document, from its top, the place kept while it is read. */
@Composable
private fun DocumentPageImage(page: CardPage, thumbnails: Thumbnails, hidden: Boolean, ink: Color) {
    val name = if (page.pdf) Thumbnails.pdfKey(page.name) else page.name
    // Never kept for a hidden document (sous-étape 21: nothing of it stays in memory)
    CardThumb(thumbnails, name, hidden = hidden, ink, alignment = Alignment.TopCenter)
}

/**
 * "3" pages, on the first page of a document, light on dark (`.cnt` of the mockup, black at 64 %):
 * the scrim of the dark theme in both themes, readable on a white page (21d, MP4).
 */
@Composable
private fun PageCountBadge(count: Int, modifier: Modifier) {
    DarkBadge(
        NotesIcons.Document,
        count.toString(),
        modifier.padding(ArdoiseDimens.space2).testTag(DOCUMENT_PAGE_COUNT_TAG),
        description = pluralStringResource(Res.plurals.pages_count, count, count),
    )
}

/**
 * An icon and a few words over an image, white on the scrim of the dark theme in both themes: the
 * badge of the number of pages of a document, also "2 / 5" on the images of a note (G2 of 21g).
 * [description] replaces the words for a screen reader.
 */
@Composable
internal fun DarkBadge(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Row(
        modifier =
            modifier
                .background(ardoisePalette(dark = true).scrim, ArdoiseShapes.small)
                .padding(horizontal = BADGE_PADDING_H, vertical = BADGE_PADDING_V)
                .semantics(mergeDescendants = true) {
                    if (description != null) contentDescription = description
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BADGE_GAP),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(BADGE_ICON),
        )
        Text(text = text, style = ArdoiseTheme.textStyles.caption, color = Color.White)
    }
}

/**
 * "PDF" on the first page of a document: it holds an imported PDF (as `pdf_badge` of Android). Red
 * with white words in both themes (`.pdfb` of the mockup): the danger of the light theme, on a page
 * that is always light (21d, MP5).
 */
@Composable
private fun PdfBadge(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.document_holds_pdf)
    val paper = ardoisePalette(dark = false)
    Text(
        text = stringResource(Res.string.document_pdf_badge),
        style = ArdoiseTheme.textStyles.caption.copy(fontWeight = FontWeight.Bold),
        color = paper.onDanger,
        modifier =
            modifier
                .testTag(DOCUMENT_PDF_BADGE_TAG)
                .background(paper.danger, ArdoiseShapes.small)
                .padding(horizontal = BADGE_PADDING_H, vertical = PDF_BADGE_PADDING_V)
                .semantics { contentDescription = description },
    )
}

/**
 * A document in a list of rows (design P1, lines C): the first page at the left, then its title,
 * the beginning of its text and its labels; at the right its number of pages, "PDF" and the
 * reminder.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentRow(
    note: Note,
    page: CardPage?,
    thumbnails: Thumbnails?,
    keyword: String,
    recognized: DocumentCardText?,
    ink: Color,
    now: Long,
) {
    val styles = ArdoiseTheme.textStyles
    val secondary = ink.copy(alpha = SECONDARY_ALPHA)
    val pdfDescription = stringResource(Res.string.document_holds_pdf)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space2,
                    end = ArdoiseDimens.space4,
                    top = ArdoiseDimens.space2,
                    bottom = ArdoiseDimens.space2,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        // The hairline of the page (`.pg` of the mockup), over it: a white page of a PDF stands
        // out from the white card of the light theme (21c P4)
        Box(
            modifier =
                Modifier.width(ROW_PAGE_WIDTH)
                    .aspectRatio(PAGE_RATIO)
                    .clip(ArdoiseShapes.small)
                    .background(ArdoiseTheme.colors.surfaceHigh)
                    .border(ArdoiseDimens.lineWidth, ArdoiseTheme.colors.line, ArdoiseShapes.small)
                    .testTag(DOCUMENT_PAGE_TAG)
        ) {
            if (page != null && thumbnails != null) {
                DocumentPageImage(page, thumbnails, hidden = note.hidden, ink)
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        ) {
            if (note.title.isNotBlank()) {
                Text(
                    text = highlighted(note.title, keyword),
                    style = styles.label,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DocumentText(
                note,
                keyword,
                recognized,
                CardOptions(maxLines = 1),
                hasTitle = false,
                ink,
                now,
                row = true,
            )
            if (note.labels.isNotEmpty()) CardLabels(note, ink)
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        ) {
            Text(
                text =
                    pluralStringResource(Res.plurals.pages_count, note.pageCount, note.pageCount),
                style = styles.caption,
                color = secondary,
                maxLines = 1,
            )
            if (note.hasPdf) {
                // A grey tag in a row (`.crow .rm .tag`), the red badge is the card's
                val own = tagColors(note, ink, secondary = true)
                ArdoiseTag(
                    stringResource(Res.string.document_pdf_badge),
                    modifier =
                        Modifier.testTag(DOCUMENT_PDF_BADGE_TAG).semantics {
                            contentDescription = pdfDescription
                        },
                    containerColor = own?.container ?: ArdoiseTheme.colors.hover,
                    contentColor = own?.content ?: ArdoiseTheme.colors.inkSecondary,
                )
            }
            if (note.reminders.isNotEmpty()) {
                val next = ReminderTimes.nextOf(note.reminders, now)
                val text = formatReminderDate(next ?: note.reminders.maxOf { it.dateTime })
                Icon(
                    NotesIcons.Notifications,
                    contentDescription = stringResource(Res.string.reminder_on, text),
                    tint = secondary,
                    modifier = Modifier.size(ArdoiseDimens.iconXs),
                )
            }
        }
    }
}

/** The background and the text of the pills and labels of a note of a colour of its own. */
private data class TagColors(val container: Color, val content: Color)

private fun tagColors(note: Note, ink: Color, secondary: Boolean): TagColors? =
    if (note.color == Note.COLOR_DEFAULT) null
    else
        TagColors(
            ink.copy(alpha = TAG_ALPHA),
            ink.copy(alpha = if (secondary) SECONDARY_ALPHA else 1f),
        )

/**
 * The pills of a card (`.pill`): the reminder (Android: `setupReminderMeta`: its next notification,
 * or the last one struck through once none is to come, with an icon when it repeats), the
 * recordings with their length, and the files.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardPills(note: Note, ink: Color, now: Long) {
    if (note.reminders.isEmpty() && note.audios.isEmpty() && note.files.isEmpty()) return
    val colors = tagColors(note, ink, secondary = false)
    val container = colors?.container ?: ArdoiseTheme.colors.hover
    val content = colors?.content ?: ArdoiseTheme.colors.ink
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        if (note.reminders.isNotEmpty()) {
            val next = ReminderTimes.nextOf(note.reminders, now)
            val text = formatReminderDate(next ?: note.reminders.maxOf { it.dateTime })
            val description = stringResource(Res.string.reminder_on, text)
            ArdoisePill(
                text = text,
                icon = NotesIcons.Notifications,
                trailingIcon =
                    if (note.reminders.any { it.repetition != null }) NotesIcons.Repetition
                    else null,
                strikethrough = next == null,
                containerColor = container,
                contentColor = content,
                modifier =
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = description
                    },
            )
        }
        val recordings = stringResource(Res.string.audio_recordings)
        note.audios.take(MAX_AUDIO_PILLS).forEach { audio ->
            val length = formatElapsed(audio.duration ?: 0L)
            ArdoisePill(
                text = length,
                icon = ArdoiseIcons.PlayArrowFill,
                containerColor = container,
                contentColor = content,
                modifier =
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "$recordings $length"
                    },
            )
        }
        val moreAudios = note.audios.size - MAX_AUDIO_PILLS
        if (moreAudios > 0) {
            ArdoisePill("+$moreAudios", containerColor = container, contentColor = content)
        }
        if (note.files.isNotEmpty()) {
            val text =
                pluralStringResource(
                    Res.plurals.attachments_count,
                    note.files.size,
                    note.files.size,
                )
            ArdoisePill(
                text = text,
                icon = ArdoiseIcons.AttachFile,
                containerColor = container,
                contentColor = content,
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
    // A task is shown in progress while one of its subtasks is
    val inProgress = items.shownInProgressSince().map { it != null }
    val match =
        if (keyword.isEmpty()) -1
        else items.indexOfFirst { it.body.contains(keyword, ignoreCase = true) }
    val shownIndexes: List<Int> =
        when {
            match >= 0 ->
                ((match - SEARCH_SNIPPET_ITEMS).coerceAtLeast(0) until
                        (match + SEARCH_SNIPPET_ITEMS + 1).coerceAtMost(items.size))
                    .toList()
            options.maxItems < 1 && !hasTitle -> items.indices.take(1)
            else -> items.indices.take(options.maxItems.coerceAtLeast(0))
        }
    val shown: List<NoteItem> = shownIndexes.map { items[it] }
    val styles = ArdoiseTheme.textStyles
    val secondary = ink.copy(alpha = SECONDARY_ALPHA)
    Column(verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1)) {
        shownIndexes.forEach { index ->
            CardListItem(items[index], inProgress[index], keyword, bodySize, ink)
        }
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
                modifier = Modifier.padding(start = ArdoiseDimens.space6),
            )
        }
        CardListProgress(note, metaSize, ink)
    }
}

@Composable
private fun CardListItem(
    item: NoteItem,
    inProgress: Boolean,
    keyword: String,
    bodySize: Float,
    ink: Color,
) {
    val description =
        stringResource(
            when {
                item.checked -> Res.string.item_checked_description
                inProgress -> Res.string.item_in_progress_description
                else -> Res.string.item_unchecked_description
            },
            item.body,
        )
    Row(
        modifier =
            Modifier.padding(start = if (item.isChild) CHILD_INDENT else 0.dp)
                .alpha(if (item.checked) CHECKED_ALPHA else 1f)
                .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        Icon(
            when {
                item.checked -> ArdoiseIcons.CheckBox
                inProgress -> ArdoiseIcons.CheckBoxInProgress
                else -> ArdoiseIcons.CheckBoxOutlineBlank
            },
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(ArdoiseDimens.iconXs),
        )
        Text(
            text = highlighted(item.body, keyword),
            style =
                ArdoiseTheme.textStyles.subtext.copy(
                    fontSize = bodySize.sp,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    fontWeight = if (inProgress) FontWeight(IN_PROGRESS_WEIGHT) else null,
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

/** The labels of the card (`.tag`): [MAX_LABELS] of them, then "+2". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardLabels(note: Note, ink: Color) {
    val labels = note.labels
    val shown = labels.take(MAX_LABELS)
    val more = labels.size - shown.size
    val moreDescription =
        if (more > 0) pluralStringResource(Res.plurals.more_labels, more, more) else ""
    val own = tagColors(note, ink, secondary = true)
    val container = own?.container ?: ArdoiseTheme.colors.hover
    val content = own?.content ?: ArdoiseTheme.colors.inkSecondary
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        shown.forEach { label ->
            ArdoiseTag(label, containerColor = container, contentColor = content)
        }
        if (more > 0) {
            ArdoiseTag(
                "+$more",
                modifier = Modifier.semantics { contentDescription = moreDescription },
                containerColor = container,
                contentColor = content,
            )
        }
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
    SystemFormats.dateFormat(DateFormat.MEDIUM).format(Date(timestamp))

private const val ALPHA_NOT_SELECTED = 0.6f
private const val CHECKED_ALPHA = 0.6f
private const val SECONDARY_ALPHA = 0.72f
/** The text read from the pages of a document, in grey on its card. */
private const val TERTIARY_ALPHA = 0.5f
private const val PROGRESS_ALPHA = 0.75f
private const val TRACK_ALPHA = 0.14f
private const val TAG_ALPHA = 0.1f
private const val MAX_LABELS = 2
/** Thumbnails side by side at the top of a card: two in a grid, three in a list. */
const val GRID_THUMBS = 2
const val LIST_THUMBS = 3
private const val MAX_AUDIO_PILLS = 3
private const val BODY_SIZE_OFFSET = 2f
private const val META_SIZE_OFFSET = 4f
private const val MIN_META_SIZE = 10f
private const val BODY_LINE_SPACING = 1.1f

// Dimensions of the card that the design does not name
private val CHILD_INDENT = 20.dp
private val PROGRESS_TOP = 10.dp
private val PROGRESS_THICKNESS = 4.dp
private val BADGE_ICON = 14.dp
private val BADGE_GAP = 3.dp
private val BADGE_PADDING_H = 6.dp
private val BADGE_PADDING_V = 3.dp
private val PDF_BADGE_PADDING_V = 2.dp

/** The first page of a document in a list of rows (`.crow .pgw` of the mockup), A4 high. */
private val ROW_PAGE_WIDTH = 46.dp
private const val PAGE_RATIO = 210f / 297f

/** The text of an item in progress, as Android. */
private const val IN_PROGRESS_WEIGHT = 600
