package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonSize
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.components.ardoise.ArdoiseProgressIndicator
import com.klaver.commons.compose.theme.ardoise.ArdoiseSizes
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.commons.compose.theme.ardoise.LocalReduceMotion
import com.klaver.commons.helpers.ArdoiseColor
import com.klaver.commons.helpers.getArdoiseColor
import com.klaver.notes.R
import com.klaver.notes.data.document.ocr.TextReading
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.utils.findAllOccurrences
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/*
 * The parts of the editor of a document drawn in Compose (D18), around the title and the text of
 * the editor of the notes (Views): the band of the pages at the top (design M5 B, M9, M10) and the
 * text read from the pages at the bottom.
 */

/**
 * The colors of the parts of the editor on the note: those of the theme on a note without color,
 * else the ink of the note ([DocumentEditorActivity] gives it), as the controls of the editor of
 * the notes.
 */
@Immutable
data class DocumentInk(
    val ink: Color,
    val inkSecondary: Color,
    val line: Color,
    val well: Color,
)

/** [DocumentInk] on a note of the color [noteInk] (its text), the theme when `null`. */
@Composable
fun documentInk(noteInk: Color?): DocumentInk {
    val colors = ArdoiseTheme.colors
    return if (noteInk == null) {
        DocumentInk(colors.ink, colors.inkSecondary, colors.lineStrong, colors.surfaceHigh)
    } else {
        DocumentInk(
            noteInk,
            noteInk.copy(alpha = 0.72f),
            noteInk.copy(alpha = 0.28f),
            noteInk.copy(alpha = 0.08f),
        )
    }
}

/**
 * The image of a page shown by the editor: its processed file, else its original; and the pages of
 * an imported PDF, drawn (sous-étape 13).
 */
fun interface PageImages {
    fun image(page: NotePage): File?

    /**
     * The page [index] (from 0) of the imported PDF [page], drawn with [maxSide] pixels at most on
     * its longer side; `null` when it can't be drawn (the file not received yet). Never on the main
     * thread.
     */
    fun pdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? = null

    /**
     * The page [index] of the imported PDF [page] as [pdfPage] drew it, when it is kept so: at
     * once, on the main thread (A29 of 21b: a page drawn before shows at once, [PdfPageCache]).
     */
    fun shownPdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? = null

    /**
     * The page [index] of the imported PDF [page] as [pdfPage] drew it, when it is kept (drawn
     * again from its compressed copy when needed, never by the system); `null` otherwise. Never on
     * the main thread.
     */
    fun keptPdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? = null

    /**
     * The file of the imported PDF [page], there or not yet (on its way from another device);
     * `null` when unknown.
     */
    fun pdfFile(page: NotePage): File? = null
}

/** How often a page whose file is not there yet looks for it (A4 of 21f). */
private const val FILE_LOOKED_FOR_MS = 500L

/**
 * Returns once [file] is there: the file of a page changed by the synchronisation comes after the
 * page (the files follow the notes), and the page is drawn again then (A4 of 21f: it stayed grey
 * until the document was opened again). Only while the page is on screen.
 */
private suspend fun awaitFile(file: File) {
    while (!withContext(Dispatchers.IO) { file.exists() }) delay(FILE_LOOKED_FOR_MS)
}

/**
 * The page [index] of the imported PDF [page] drawn by [images], off the main thread; at once when
 * [images] keeps it as drawn (A29 of 21b, [PageImages.shownPdfPage]).
 */
@Composable
fun rememberPdfPageBitmap(
    images: PageImages?,
    page: NotePage,
    index: Int,
    maxSide: Int,
): ImageBitmap? {
    if (images == null || page.kind != NotePageKind.PDF) return null
    val file = page.original?.localName
    if (LocalInspectionMode.current) {
        return remember(file, index, maxSide) { images.pdfPage(page, index, maxSide) }
    }
    val bitmap =
        remember(file, index, maxSide) { mutableStateOf(images.shownPdfPage(page, index, maxSide)) }
    LaunchedEffect(bitmap) {
        if (bitmap.value == null) {
            bitmap.value = withContext(Dispatchers.IO) { images.pdfPage(page, index, maxSide) }
        }
        // Its file not there yet: drawn once it is (A4 of 21f)
        val missing = images.pdfFile(page) ?: return@LaunchedEffect
        if (bitmap.value == null && !withContext(Dispatchers.IO) { missing.exists() }) {
            awaitFile(missing)
            bitmap.value = withContext(Dispatchers.IO) { images.pdfPage(page, index, maxSide) }
        }
    }
    return bitmap.value
}

/**
 * The image of [file], at most [maxSide] pixels on its longer side, read off the main thread. Never
 * kept anywhere else than in the composition (a hidden document leaves nothing behind it).
 */
@Composable
fun rememberPageBitmap(file: File?, maxSide: Int): ImageBitmap? {
    // A preview (and the images of the tests) can't wait for another thread
    if (LocalInspectionMode.current) {
        return remember(file?.path, maxSide) { file?.let { decodePage(it, maxSide) } }
    }
    val bitmap by
        produceState<ImageBitmap?>(null, file?.path, maxSide) {
            if (file == null) return@produceState
            value = withContext(Dispatchers.IO) { decodePage(file, maxSide) }
            // Its file not there yet: read once it is (A4 of 21f)
            if (value == null && !withContext(Dispatchers.IO) { file.exists() }) {
                awaitFile(file)
                value = withContext(Dispatchers.IO) { decodePage(file, maxSide) }
            }
        }
    return bitmap
}

/** [file] decoded at the smallest size that keeps [maxSide] pixels, `null` if it isn't an image. */
fun decodePage(file: File, maxSide: Int): ImageBitmap? =
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        file.inputStream().buffered().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            file
                .inputStream()
                .buffered()
                .use { BitmapFactory.decodeStream(it, null, options) }
                ?.asImageBitmap()
        }
    } catch (_: IOException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

/** The ratio of a sheet of paper (A4), the place of a page whose image is not there. */
private const val PAPER_RATIO = 210f / 297f

/**
 * The band of the pages, at the top of the editor (design M5 B): the pages in large, "1 / N" and
 * "Add pages"; a touch opens a page (M5 D), a long touch then a drag changes their order (R2). The
 * imported PDFs are named above it (M9), the state of a page is under it (M10 B). Without pages,
 * the zone "No pages" (M9).
 */
@Composable
fun DocumentPagesHeader(
    pages: List<NotePage>,
    work: Map<String, PageWork>,
    images: PageImages,
    ink: DocumentInk,
    onOpen: (NotePage) -> Unit,
    onMove: (pageId: String, index: Int) -> Unit,
    onAddPages: () -> Unit,
    onScan: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    reading: TextReading? = null,
    onCancelReading: () -> Unit = {},
) {
    if (pages.isEmpty()) {
        NoPages(ink, onScan, onImport, modifier)
        return
    }
    Column(modifier.fillMaxWidth().padding(top = ArdoiseTheme.spacing.s1)) {
        val numbers = pages.firstPageNumbers()
        pages.forEachIndexed { index, page ->
            if (page.kind == NotePageKind.PDF) {
                PdfName(page, numbers[index], ink)
            }
        }
        PagesBand(pages, numbers, work, images, ink, onOpen, onMove, onAddPages)
        reading?.let { TextReadingLine(it, ink, onCancelReading) }
    }
}

/**
 * While the text of the pages is read (design M10 B): "Text: 1 page of 3", "Cancel" and a bar,
 * under the band of the pages.
 */
@Composable
private fun TextReadingLine(reading: TextReading, ink: DocumentInk, onCancel: () -> Unit) {
    val label = stringResource(R.string.reading_text_of_pages)
    Column(Modifier.fillMaxWidth().padding(bottom = ArdoiseTheme.spacing.s2)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = ArdoiseTheme.spacing.screen, end = ArdoiseTheme.spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                pluralStringResource(
                    R.plurals.text_reading_progress,
                    reading.done,
                    reading.done,
                    reading.total,
                ),
                style = ArdoiseTheme.textStyles.caption,
                color = ink.inkSecondary,
                modifier = Modifier.weight(1f),
            )
            ArdoiseButton(
                text = stringResource(CommonsR.string.cancel),
                onClick = onCancel,
                variant = ArdoiseButtonVariant.Plain,
            )
        }
        ArdoiseProgressIndicator(
            label = label,
            linear = true,
            progress = {
                if (reading.total <= 0) 0f else reading.done.toFloat() / reading.total.toFloat()
            },
            modifier = Modifier.padding(horizontal = ArdoiseTheme.spacing.screen),
        )
    }
}

@Composable
private fun PdfName(page: NotePage, first: Int, ink: DocumentInk) {
    val last = first + page.pageCount.coerceAtLeast(1) - 1
    Row(
        Modifier.fillMaxWidth()
            .padding(
                horizontal = ArdoiseTheme.spacing.screen,
                vertical = ArdoiseTheme.spacing.s1,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painterResource(R.drawable.picture_as_pdf),
            contentDescription = null,
            tint = ink.inkSecondary,
            modifier = Modifier.size(ArdoiseTheme.sizes.iconSmall),
        )
        Text(
            stringResource(R.string.pdf_pages_range, pdfName(page), first, last),
            style = ArdoiseTheme.textStyles.subtext,
            fontWeight = FontWeight.SemiBold,
            color = ink.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The name of an imported PDF, as the user knows it. */
@Composable
internal fun pdfName(page: NotePage): String =
    page.original?.originalName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.document_pdf_badge)

@Composable
private fun PagesBand(
    pages: List<NotePage>,
    numbers: List<Int>,
    work: Map<String, PageWork>,
    images: PageImages,
    ink: DocumentInk,
    onOpen: (NotePage) -> Unit,
    onMove: (pageId: String, index: Int) -> Unit,
    onAddPages: () -> Unit,
) {
    // The order shown while a page is dragged: the database takes it when the page is dropped
    var order by remember { mutableStateOf(pages) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(pages) { if (!dragging) order = pages }
    val listState = rememberLazyListState()
    val reorderState =
        rememberReorderableLazyListState(listState) { from, to ->
            order = order.toMutableList().apply { add(to.index, removeAt(from.index)) }
        }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val orderNumbers = remember(order) { order.firstPageNumbers() }
    val total = pages.sumOf { it.pageCount.coerceAtLeast(1) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // As the design (M5 B: pages of 210 px in a phone of 306, MA14 of 21d)
        val pageWidth = min(maxWidth * BAND_PAGE_SHARE, 280.dp)
        val pixels = with(LocalDensity.current) { pageWidth.roundToPx() }
        Column {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = ArdoiseTheme.spacing.screen),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(order, key = { it.id }) { page ->
                    ReorderableItem(reorderState, key = page.id) { _ ->
                        val number = orderNumbers.getOrElse(order.indexOf(page)) { 1 }
                        PageThumbnail(
                            page = page,
                            number = number,
                            images = images,
                            maxSide = pixels * 3 / 2,
                            width = pageWidth,
                            status = pageStatus(page, work[page.id]),
                            ink = ink,
                            modifier =
                                Modifier.longPressDraggableHandle(
                                        onDragStarted = {
                                            dragging = true
                                            // The scroll view of the editor would take the gesture
                                            view.parent?.requestDisallowInterceptTouchEvent(true)
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.LongPress
                                            )
                                        },
                                        onDragStopped = {
                                            dragging = false
                                            val before = pages.indexOfFirst { it.id == page.id }
                                            val after = order.indexOfFirst { it.id == page.id }
                                            if (after >= 0 && after != before) {
                                                onMove(page.id, after)
                                            }
                                        },
                                    )
                                    .clickable(onClickLabel = stringResource(R.string.open_page)) {
                                        onOpen(page)
                                    },
                        )
                    }
                }
            }
            val shown by remember {
                derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, numbers.size - 1) }
            }
            PagesCounter(numbers.getOrElse(shown) { 1 }, total, ink, onAddPages)
        }
    }
}

/** The share of the width of the editor taken by a page of its band (design M5 B). */
private const val BAND_PAGE_SHARE = 210f / 306f

@Composable
private fun PagesCounter(shown: Int, total: Int, ink: DocumentInk, onAddPages: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .padding(start = ArdoiseTheme.spacing.screen, end = ArdoiseTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.page_position, shown, total),
            style = ArdoiseTheme.textStyles.caption,
            color = ink.inkSecondary,
            modifier = Modifier.weight(1f),
        )
        AddPagesButton(onAddPages)
    }
}

@Composable
private fun PageThumbnail(
    page: NotePage,
    number: Int,
    images: PageImages,
    maxSide: Int,
    width: androidx.compose.ui.unit.Dp,
    status: PageStatus?,
    ink: DocumentInk,
    modifier: Modifier,
) {
    val description =
        if (page.kind == NotePageKind.PDF) stringResource(R.string.pdf_page, pdfName(page), number)
        else stringResource(R.string.page_number, number)
    Column(
        Modifier.width(width),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PageSheet(
            page = page,
            image = images.image(page),
            maxSide = maxSide,
            ink = ink,
            contentScale = ContentScale.Crop,
            images = images,
            modifier =
                modifier.fillMaxWidth().aspectRatio(PAPER_RATIO).semantics {
                    contentDescription = description
                },
        )
        status?.let { PageStatusLine(it, number, ink) }
    }
}

/**
 * A page as a sheet of paper: its image, or for an imported PDF its page [pdfIndex] drawn by
 * [images] (sous-étape 13); the place of the page while it is not drawn (or its file not there).
 */
@Composable
internal fun PageSheet(
    page: NotePage,
    image: File?,
    maxSide: Int,
    ink: DocumentInk,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    images: PageImages? = null,
    pdfIndex: Int = 0,
) {
    // A sheet of paper, square at its corners, its edge a hairline and a light shadow (design
    // `.pg`: MA14 of 21d), not a card
    BoxWithConstraints(modifier.paper().background(ink.well)) {
        val bitmap =
            if (page.kind == NotePageKind.IMAGE) rememberPageBitmap(image, maxSide)
            else rememberPdfPageBitmap(images, page, pdfIndex, maxSide)
        if (bitmap != null) {
            // A page in landscape is whole in a tile, with margins (A10 of 21b, Q2): filled, only
            // its middle was seen; a page in portrait fills it from its top
            val landscape = contentScale == ContentScale.Crop && bitmap.width > bitmap.height
            Image(
                bitmap,
                contentDescription = null,
                contentScale = if (landscape) ContentScale.Fit else contentScale,
                alignment = if (landscape) Alignment.Center else Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painterResource(
                    if (page.kind == NotePageKind.PDF) R.drawable.picture_as_pdf
                    else R.drawable.image
                ),
                contentDescription = null,
                tint = ink.inkSecondary,
                modifier = Modifier.align(Alignment.Center).size(ArdoiseTheme.sizes.iconEmpty),
            )
        }
        if (page.kind == NotePageKind.PDF) {
            val context = LocalContext.current
            val badge = remember(context) { context.pdfBadgeColors() }
            // The narrow tiles of the band of the review (46 dp) take a smaller badge: the one of
            // the editor's wrapped on two lines over half of the tile (A13 of 21b)
            val narrow = maxWidth < NARROW_SHEET
            Text(
                stringResource(R.string.document_pdf_badge),
                style =
                    if (narrow) ArdoiseTheme.textStyles.caption.copy(fontSize = 9.sp)
                    else ArdoiseTheme.textStyles.caption,
                fontWeight = FontWeight.Bold,
                color = Color(badge.second),
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier.align(Alignment.TopStart)
                        .padding(if (narrow) 3.dp else ArdoiseTheme.spacing.s2)
                        .clip(RoundedCornerShape(if (narrow) 3.dp else 4.dp))
                        .background(Color(badge.first))
                        .padding(horizontal = if (narrow) 3.dp else 6.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * The colours of the badge "PDF" (its background, its words): the danger of the light theme and its
 * ink, in both themes (design `.ptag`, `.pdfb`: red, white words; MA32 of 21d), as on the PC (MP5):
 * the page under it is always light, the salmon of the dark theme was pale on it.
 */
fun Context.pdfBadgeColors(): Pair<Int, Int> {
    val configuration =
        Configuration(resources.configuration).apply {
            uiMode =
                (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    Configuration.UI_MODE_NIGHT_NO
        }
    val light = createConfigurationContext(configuration)
    return light.getArdoiseColor(ArdoiseColor.DANGER) to
        light.getArdoiseColor(ArdoiseColor.ON_DANGER)
}

/**
 * The background of the badge of the number of pages of a card: the scrim of the dark theme, in
 * both themes (design `.cnt`, black at 64 %; A3 of 21e, Q8), as on the PC (MP4): readable on the
 * page under it, always light. The light scrim of the badges of the images (32 %) was pale on it.
 */
fun Context.pageCountBadgeColor(): Int {
    val configuration =
        Configuration(resources.configuration).apply {
            uiMode =
                (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    Configuration.UI_MODE_NIGHT_YES
        }
    return createConfigurationContext(configuration).getArdoiseColor(ArdoiseColor.SCRIM)
}

/** The corners of a sheet of paper (design `.pg{border-radius:1px}`). */
internal val PAPER_CORNER = 1.dp

/** The shape of a sheet of paper. */
internal val PaperShape = RoundedCornerShape(PAPER_CORNER)

/**
 * A sheet of paper (design `.pg{box-shadow:0 0 0 1px #0000001a,0 1px 3px #0000001f}`): a hairline
 * around it and a light shadow under it, then clipped to its square corners.
 */
internal fun Modifier.paper(): Modifier =
    this.shadow(PAPER_SHADOW, PaperShape, clip = false)
        .border(ArdoiseSizes.line, PAPER_EDGE, PaperShape)
        .clip(PaperShape)

private val PAPER_SHADOW = 1.dp
private val PAPER_EDGE = Color.Black.copy(alpha = 0.1f)

/** Below this width, a sheet takes the small badge "PDF". */
private val NARROW_SHEET = 72.dp

/** The line under a page (design M10 B). */
@Composable
private fun PageStatusLine(status: PageStatus, number: Int, ink: DocumentInk) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val color =
            if (status == PageStatus.TEXT_TO_READ_AGAIN) ArdoiseTheme.colors.warning
            else ink.inkSecondary
        if (status == PageStatus.TEXT_TO_READ_AGAIN) {
            Icon(
                painterResource(R.drawable.replay),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp),
            )
        } else {
            WorkIndicator(Modifier.size(11.dp))
        }
        Text(
            stringResource(
                when (status) {
                    PageStatus.PROCESSING -> R.string.page_processing
                    PageStatus.READING -> R.string.page_text_reading
                    PageStatus.TEXT_TO_READ_AGAIN -> R.string.page_text_to_read_again
                },
                number,
            ),
            style = ArdoiseTheme.textStyles.caption,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

/** A document without pages (design M9): "No pages", with "Scan" and "Import". */
@Composable
private fun NoPages(
    ink: DocumentInk,
    onScan: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier,
) {
    val radius = with(LocalDensity.current) { 18.dp.toPx() }
    val stroke = with(LocalDensity.current) { 1.5.dp.toPx() }
    val dash = with(LocalDensity.current) { 6.dp.toPx() }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = ArdoiseTheme.spacing.screen, vertical = ArdoiseTheme.spacing.s2)
            .drawBehind {
                drawRoundRect(
                    color = ink.line,
                    cornerRadius = CornerRadius(radius, radius),
                    style =
                        Stroke(
                            width = stroke,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                        ),
                )
            }
            .padding(
                horizontal = ArdoiseTheme.spacing.s4,
                vertical = ArdoiseTheme.spacing.s6,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painterResource(R.drawable.document_scanner),
            contentDescription = null,
            tint = ink.inkSecondary,
            modifier = Modifier.size(ArdoiseTheme.sizes.iconEmpty),
        )
        Text(
            stringResource(R.string.no_pages),
            style = ArdoiseTheme.textStyles.headline,
            color = ink.ink,
        )
        Text(
            stringResource(R.string.no_pages_message),
            style = ArdoiseTheme.textStyles.subtext,
            color = ink.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s2),
            modifier = Modifier.padding(top = ArdoiseTheme.spacing.s1),
        ) {
            ArdoiseButton(
                text = stringResource(R.string.new_document_scan),
                onClick = onScan,
                icon = painterResource(R.drawable.photo_camera),
            )
            ArdoiseButton(
                text = stringResource(R.string.import_action),
                onClick = onImport,
                variant = ArdoiseButtonVariant.Secondary,
            )
        }
    }
}

/** "Add pages", under the band of the pages, at its right (design M5 B). */
@Composable
private fun AddPagesButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    ArdoiseButton(
        text = stringResource(R.string.add_pages),
        onClick = onClick,
        variant = ArdoiseButtonVariant.Plain,
        icon = painterResource(R.drawable.add),
        modifier = modifier,
    )
}

/**
 * "Text read from the pages", folded under the text of the document (design M5 B): the number of
 * pages read and their languages; unfolded, the text of each page, read-only and copyable (Q4): its
 * readable lines only, unless [showAll] (the lines of garbage the OCR writes for a photo or
 * handwriting are hidden: [HiddenLines] says how many, with "Show all", [onShowAll]). Nothing when
 * no page has a text.
 *
 * The [search] of the bar of the editor highlights its occurrences in [highlight] (the one selected
 * in full, the others lightly, as in the text of the document); [onSelectedShown] gets the top of
 * the line of the one selected in this section, to scroll to it (A2 of sous-étape 21b). Its results
 * count the whole text: the editor shows every line when one of them is in a line hidden.
 */
@Composable
fun RecognizedTextSection(
    pages: List<NotePage>,
    texts: Map<String, PageTextFile>,
    expanded: Boolean,
    onToggle: () -> Unit,
    ink: DocumentInk,
    modifier: Modifier = Modifier,
    showAll: Boolean = false,
    onShowAll: (Boolean) -> Unit = {},
    search: PageTextSearch? = null,
    highlight: Color = Color.Unspecified,
    onSelectedShown: (top: Int) -> Unit = {},
) {
    val read = remember(pages, texts) { pages.recognizedTexts(texts) }
    // The pages that show something: their readable lines, or all of them
    val shown =
        remember(read, showAll) {
            read.mapNotNull { page ->
                page.shown(showAll).takeIf { it.isNotBlank() }?.let { page to it }
            }
        }
    val occurrences =
        remember(shown, search?.query) {
            search
                ?.query
                ?.takeIf { it.isNotEmpty() }
                ?.let { query -> shown.map { (_, text) -> text.findAllOccurrences(query) } }
        }
    if (read.isEmpty()) return
    val languages = remember(pages, texts) { pages.recognizedLanguages(texts) }
    val onlyPdf = read.all { it.origin == com.klaver.notes.shared.model.PageTextOrigin.PDF }
    Column(modifier.fillMaxWidth().animateContentSize()) {
        Spacer(
            Modifier.fillMaxWidth()
                .padding(top = ArdoiseTheme.spacing.s2)
                .heightIn(min = 1.dp, max = 1.dp)
                .background(ink.line.copy(alpha = 0.5f))
        )
        Row(
            Modifier.fillMaxWidth()
                .clickable(onClick = onToggle)
                .heightIn(min = ArdoiseTheme.sizes.rowMinTwoLine)
                .padding(horizontal = ArdoiseTheme.spacing.screen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s4),
        ) {
            Icon(
                painterResource(R.drawable.recognized_text),
                contentDescription = null,
                tint = ink.inkSecondary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (onlyPdf) R.string.text_of_pdf else R.string.recognized_text_of_pages
                    ),
                    style = ArdoiseTheme.textStyles.body,
                    fontWeight = FontWeight.SemiBold,
                    color = ink.ink,
                )
                val count = read.size
                Text(
                    (listOf(pluralStringResource(R.plurals.pages_count, count, count)) + languages)
                        .joinToString(" · "),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = ink.inkSecondary,
                )
            }
            val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
            Icon(
                painterResource(R.drawable.expand_more),
                contentDescription = null,
                tint = ink.inkSecondary,
                modifier = Modifier.rotate(turn),
            )
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(
                        start = ArdoiseTheme.spacing.screen,
                        end = ArdoiseTheme.spacing.screen,
                        bottom = ArdoiseTheme.spacing.s4,
                    ),
                verticalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s3),
            ) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s3)) {
                        var before = 0
                        shown.forEachIndexed { index, (page, text) ->
                            val found = occurrences?.getOrNull(index).orEmpty()
                            val selected =
                                search?.selected?.minus(before)?.takeIf { it in found.indices }
                            before += found.size
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.page_number, page.number),
                                    style = ArdoiseTheme.textStyles.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink.inkSecondary,
                                )
                                FoundText(
                                    text,
                                    found,
                                    selected,
                                    highlight,
                                    ink.ink,
                                    onSelectedShown,
                                )
                            }
                        }
                    }
                }
                HiddenLines(
                    hidden = read.sumOf { it.hidden },
                    showAll = showAll,
                    nothingReadable = shown.isEmpty(),
                    onShowAll = onShowAll,
                    color = ink.inkSecondary,
                )
            }
        }
    }
}

/**
 * Under the text read from pages whose lines of garbage are hidden: how many are ("3 unreadable
 * lines hidden", or "No readable line" when none is left) and "Show all"; once all is shown, "Hide
 * unreadable lines". Nothing when no line is hidden.
 */
@Composable
internal fun HiddenLines(
    hidden: Int,
    showAll: Boolean,
    nothingReadable: Boolean,
    onShowAll: (Boolean) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (hidden == 0) return
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s2),
    ) {
        if (!showAll) {
            Text(
                if (nothingReadable) stringResource(R.string.no_readable_line)
                else pluralStringResource(R.plurals.unreadable_lines_hidden, hidden, hidden),
                style = ArdoiseTheme.textStyles.caption,
                color = color,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        ArdoiseButton(
            text =
                stringResource(
                    if (showAll) R.string.hide_unreadable_lines else R.string.show_all_lines
                ),
            onClick = { onShowAll(!showAll) },
            variant = ArdoiseButtonVariant.Plain,
            size = ArdoiseButtonSize.Small,
        )
    }
}

/**
 * The text read from a page, its occurrences [found] of the search highlighted ([selected] in
 * full); the top of the line of the one selected, in the root of the composition, given to
 * [onSelectedShown].
 */
@Composable
private fun FoundText(
    text: String,
    found: List<Pair<Int, Int>>,
    selected: Int?,
    highlight: Color,
    color: Color,
    onSelectedShown: (top: Int) -> Unit,
) {
    val shown =
        remember(text, found, selected, highlight) {
            buildAnnotatedString {
                append(text)
                found.forEachIndexed { index, (start, end) ->
                    val background =
                        if (index == selected) highlight else highlight.copy(alpha = 0.1f)
                    addStyle(SpanStyle(background = background), start, end)
                }
            }
        }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var top by remember { mutableFloatStateOf(0f) }
    Text(
        shown,
        style = ArdoiseTheme.textStyles.body,
        color = color,
        onTextLayout = { layout = it },
        modifier = Modifier.onGloballyPositioned { top = it.positionInRoot().y },
    )
    val start = selected?.let { found[it].first }
    if (start != null) {
        LaunchedEffect(start, layout, top) {
            layout?.let {
                onSelectedShown((top + it.getLineTop(it.getLineForOffset(start))).roundToInt())
            }
        }
    }
}

/**
 * The small wheel of a page being worked on ("processing…", "reading the text", design M10): it
 * turns, unless the animations of the phone are off ("Remove animations"), where it stands still.
 * Of the accent, or [color] (white on the band of the camera, design M2 C).
 */
@Composable
fun WorkIndicator(modifier: Modifier = Modifier, color: Color = ArdoiseTheme.colors.accent) {
    if (LocalReduceMotion.current) {
        CircularProgressIndicator(
            progress = { 0.75f },
            modifier = modifier,
            strokeWidth = 2.dp,
            color = color,
            trackColor = Color.Transparent,
        )
    } else {
        CircularProgressIndicator(modifier = modifier, strokeWidth = 2.dp, color = color)
    }
}
