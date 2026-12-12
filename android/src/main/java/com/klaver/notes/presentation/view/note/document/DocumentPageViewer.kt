package com.klaver.notes.presentation.view.note.document

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ArdoiseSegmentedControl
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.components.ardoise.verticalScrollbar
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.engawapg.lib.zoomable.ScrollGesturePropagation
import net.engawapg.lib.zoomable.rememberZoomState
import net.engawapg.lib.zoomable.zoomable

/** The wheel on a page being worked on, for the tests. */
internal const val PAGE_WORKING_TAG = "page-working"

/** The wheel in the panel of the text of a page read again, for the tests. */
internal const val PAGE_TEXT_WORKING_TAG = "page-text-working"

/**
 * What the page viewer (design M5 D) and the review of the scan (M4 A) ask of the editor. The tools
 * that work a page again from its photo (rotation, crop, colour mode) are those of sous-étape 11.
 */
interface PageViewerActions {
    fun close()

    fun share(page: NotePage)

    fun rotate(page: NotePage, clockwise: Boolean)

    fun crop(page: NotePage)

    /** Works [page] again in the colour mode [mode] (`null`: automatic). */
    fun setColorMode(page: NotePage, mode: PageColorMode?)

    fun delete(page: NotePage)

    /**
     * "Delete" on the page [pdfIndex] (from 0) of the imported PDF [page]: that page only (P9 of
     * 21c of `archive/document-scanning`).
     */
    fun deletePdfPage(page: NotePage, pdfIndex: Int) = delete(page)

    fun copy(text: String)

    /**
     * Asks for the number of a page to go to (A27 of 21b, asked by the user): [shown] the page
     * shown now, from 1 to [count]; [onGo] with the number chosen.
     */
    fun goToPage(shown: Int, count: Int, onGo: (Int) -> Unit) {}
}

/**
 * A page of the document opened in large (design M5 D, R1): "Page 2 of 4" (on an imported PDF, its
 * name and the page shown under it, A30 of 21b), "Edit" and "share" in its top bar, the page (zoom
 * with two fingers, the next page by a swipe; the pages of a PDF with a discreet scrollbar) and the
 * text read from it, folded at first (A30), copyable, with its languages and its date. "Edit"
 * ([onEdit], with the page shown) opens the review of the pages on it (design M4 A), where its
 * tools are (left, right, crop, colour, delete): the page opened only shows it (A23 of 21b, asked
 * by the user; in the top bar, left of "share": A25). An imported PDF has "Edit" too: in the review
 * it has only "Delete" (Q5), and its place in the order. Its title touched asks for the number of a
 * page and goes there, inside an imported PDF too ([PageViewerActions.goToPage]; A27 of 21b, asked
 * by the user).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentPageViewer(
    pages: List<NotePage>,
    texts: Map<String, PageTextFile>,
    startPageId: String,
    images: PageImages,
    actions: PageViewerActions,
    work: Map<String, PageWork> = emptyMap(),
    onEdit: (NotePage) -> Unit = {},
) {
    if (pages.isEmpty()) return
    val start = pages.indexOfFirst { it.id == startPageId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    val current = pages[pager.currentPage.coerceIn(0, pages.size - 1)]
    val numbers = remember(pages) { pages.firstPageNumbers() }
    val total = pages.sumOf { it.pageCount.coerceAtLeast(1) }
    val number = numbers[pages.indexOf(current)]
    val colors = ArdoiseTheme.colors
    val ink = documentInk(null)
    // "Go to page" (A27 of 21b): the page of each PDF in view, and the page of a PDF to scroll to
    val pdfShown = remember { mutableStateMapOf<String, Int>() }
    var pdfJump by remember { mutableStateOf<PdfJump?>(null) }
    val scope = rememberCoroutineScope()
    val shownNumber =
        number + if (current.kind == NotePageKind.PDF) pdfShown[current.id] ?: 0 else 0
    fun goTo(wanted: Int) {
        val target = wanted.coerceIn(1, total)
        val entry = numbers.indexOfLast { it <= target }.coerceAtLeast(0)
        pdfJump =
            if (pages[entry].kind == NotePageKind.PDF)
                PdfJump(pages[entry].id, target - numbers[entry])
            else null
        scope.launch { pager.scrollToPage(entry) }
    }
    // Swiped to another page: a PDF shown again stays where it was left
    LaunchedEffect(current.id) { if (pdfJump?.pageId != current.id) pdfJump = null }
    // The text of the pages folded at first, whatever the device (A30 of 21b, asked by the user);
    // as it was left from a page to the next
    var textUnfolded by rememberSaveable { mutableStateOf(false) }
    // Every line of the text, not only its readable ones: kept from a page to the next as well
    var textShowsAll by rememberSaveable { mutableStateOf(false) }
    val goToPage = stringResource(R.string.go_to_page)
    Column(
        Modifier.fillMaxSize()
            .background(colors.bg)
            // Not the keyboard (A29 of 21b): nothing to type here; that of "Go to page" going away
            // changed the size of the pages at each frame, each drawn again, grey meanwhile
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        TopAppBar(
            title = {
                // Touched: "Go to page" (A27 of 21b, asked by the user)
                val touched =
                    if (total > 1)
                        Modifier.clickable(onClickLabel = goToPage) {
                            actions.goToPage(shownNumber, total, ::goTo)
                        }
                    else Modifier
                if (current.kind == NotePageKind.PDF) {
                    // Its name cut, never the page shown, said under it (A30 of 21b: a long name
                    // left "contrat-de-loc… · pa…"), as in the viewer of a PDF attached
                    Column(touched) {
                        Text(pdfName(current), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.page_of, shownNumber, total),
                            style = ArdoiseTheme.textStyles.caption,
                            color = colors.inkSecondary,
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.page_of, number, total),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = touched,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = actions::close) {
                    Icon(
                        painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(CommonsR.string.back),
                    )
                }
            },
            actions = {
                // "Edit" left of "share" (A25 of 21b, asked by the user)
                IconButton(onClick = { onEdit(current) }) {
                    Icon(
                        painterResource(R.drawable.edit),
                        contentDescription = stringResource(CommonsR.string.edit),
                    )
                }
                if (current.kind == NotePageKind.IMAGE && images.image(current) != null) {
                    IconButton(onClick = { actions.share(current) }) {
                        Icon(
                            painterResource(R.drawable.share),
                            contentDescription = stringResource(CommonsR.string.share),
                        )
                    }
                }
            },
            colors = ardoiseTopAppBarColors(),
            windowInsets = WindowInsets(0),
        )
        HorizontalPager(
            state = pager,
            key = { pages[it].id },
            // A page zoomed stays in its place: it covered the bar above it (A1 of 21b). The page
            // stands on the background of the screen (design M5 D, `.vstage`: MA10 of 21d)
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
        ) { index ->
            val shown = pages[index]
            ZoomablePage(
                shown,
                images,
                ink,
                working = shown.wheelOnPage(work),
                onPdfPageShown = { pdfShown[shown.id] = it },
                pdfJump = pdfJump?.takeIf { it.pageId == shown.id },
            )
        }
        PageTextPanel(
            current,
            texts,
            busy = work[current.id] != null,
            actions,
            unfolded = textUnfolded,
            onToggle = { textUnfolded = !textUnfolded },
            showAll = textShowsAll,
            onShowAll = { textShowsAll = it },
        )
    }
}

/**
 * A page in large, zoomed with two fingers; [working]: the phone works on it (processed, worked
 * again, its text read), a wheel in its corner.
 */
@Composable
internal fun ZoomablePage(
    page: NotePage,
    images: PageImages,
    ink: DocumentInk,
    working: Boolean = false,
    onPdfPageShown: (index: Int) -> Unit = {},
    pdfJump: PdfJump? = null,
) {
    if (page.kind == NotePageKind.PDF) {
        PdfPagesColumn(page, images, ink, working, onPdfPageShown, pdfJump)
        return
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(ArdoiseTheme.spacing.s4),
        contentAlignment = Alignment.Center,
    ) {
        // Drawn for the place it had first, while its width stays: the text of the page unfolded or
        // folded under it changes its height at each frame of its animation, and each page in
        // view was drawn again for each one, grey meanwhile (A30 of 21b, as the keyboard of A29)
        val density = LocalDensity.current
        val side = remember(maxWidth) { with(density) { maxOf(maxWidth, maxHeight).roundToPx() } }
        val image = images.image(page)
        val bitmap = if (page.kind == NotePageKind.IMAGE) rememberPageBitmap(image, side) else null
        val zoom = rememberZoomState(maxScale = 5f)
        LaunchedEffect(bitmap) {
            bitmap?.let { zoom.setContentSize(Size(it.width.toFloat(), it.height.toFloat())) }
        }
        val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: (210f / 297f)
        val wide = ratio >= maxWidth / maxHeight
        PageSheet(
            page = page,
            image = image,
            maxSide = side,
            ink = ink,
            contentScale = ContentScale.Fit,
            modifier =
                Modifier.size(
                        if (wide) maxWidth else maxHeight * ratio,
                        if (wide) maxWidth / ratio else maxHeight,
                    )
                    .zoomable(
                        zoom,
                        scrollGesturePropagation = ScrollGesturePropagation.NotZoomed,
                    ),
        )
        if (working) {
            WorkIndicator(
                Modifier.align(Alignment.TopEnd)
                    .testTag(PAGE_WORKING_TAG)
                    .padding(ArdoiseTheme.spacing.s2)
                    .background(ArdoiseTheme.colors.surfaceRaised, CircleShape)
                    .padding(6.dp)
                    .size(18.dp)
            )
        }
    }
}

/**
 * The pages of an imported PDF, one under the other (it is one block, Q5: one entry of the
 * document), each drawn from the PDF when it comes on screen (sous-étape 13) and zoomed with two
 * fingers; [working]: its text is taken out of it, a wheel in the corner. [onPageShown]: the page
 * most in view, each time it changes (the one "Delete" of the review takes out, P9 of 21c).
 */
@Composable
private fun PdfPagesColumn(
    page: NotePage,
    images: PageImages,
    ink: DocumentInk,
    working: Boolean,
    onPageShown: (index: Int) -> Unit,
    jump: PdfJump? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Drawn for the place it had first, while its width stays: the text of the page unfolded or
        // folded under it changes its height at each frame of its animation, and each page in
        // view was drawn again for each one, grey meanwhile (A30 of 21b, as the keyboard of A29)
        val density = LocalDensity.current
        val side = remember(maxWidth) { with(density) { maxOf(maxWidth, maxHeight).roundToPx() } }
        val name = pdfName(page)
        val listState = rememberLazyListState()
        val shown by rememberUpdatedState(onPageShown)
        LaunchedEffect(listState) {
            snapshotFlow { listState.layoutInfo.mostVisibleItem() }.collect { shown(it) }
        }
        // A page chosen by its number ("Go to page", A27 of 21b)
        LaunchedEffect(jump) { jump?.let { images.goTo(page, it.index, side, listState) } }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(ArdoiseTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s3),
            // Says there is more to scroll to (A30 of 21b, asked by the user)
            modifier = Modifier.fillMaxSize().verticalScrollbar(listState),
        ) {
            items(page.pageCount.coerceAtLeast(1)) { index ->
                val bitmap = rememberPdfPageBitmap(images, page, index, side)
                val zoom = rememberZoomState(maxScale = 5f)
                LaunchedEffect(bitmap) {
                    bitmap?.let {
                        zoom.setContentSize(Size(it.width.toFloat(), it.height.toFloat()))
                    }
                }
                val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: (210f / 297f)
                val description = stringResource(R.string.pdf_page, name, index + 1)
                Box(
                    Modifier.fillMaxWidth()
                        .aspectRatio(ratio)
                        .paper()
                        .background(ink.well)
                        .semantics { contentDescription = description }
                        .zoomable(
                            zoom,
                            scrollGesturePropagation = ScrollGesturePropagation.NotZoomed,
                        )
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painterResource(R.drawable.picture_as_pdf),
                            contentDescription = null,
                            tint = ink.inkSecondary,
                            modifier =
                                Modifier.align(Alignment.Center).size(ArdoiseTheme.sizes.iconEmpty),
                        )
                    }
                }
            }
        }
        if (working) {
            WorkIndicator(
                Modifier.align(Alignment.TopEnd)
                    .testTag(PAGE_WORKING_TAG)
                    .padding(ArdoiseTheme.spacing.s2)
                    .background(ArdoiseTheme.colors.surfaceRaised, CircleShape)
                    .padding(6.dp)
                    .size(18.dp)
            )
        }
    }
}

/**
 * The page [index] (from 0) of the imported PDF [pageId] to scroll to, chosen by its number ("Go to
 * page", A27 of 21b). Each choice is a new one, even of the same page (compared by identity).
 */
class PdfJump(val pageId: String, val index: Int)

/**
 * Scrolls [list] (the pages of the PDF [page], drawn with [maxSide] pixels) to its page [index],
 * made ready first when it is kept (A29 of 21b: a page drawn before shows at once, not grey a
 * moment; a page never drawn is not waited for).
 */
internal suspend fun PageImages.goTo(
    page: NotePage,
    index: Int,
    maxSide: Int,
    list: LazyListState,
) {
    withContext(Dispatchers.IO) { keptPdfPage(page, index, maxSide) }
    list.scrollToItem(index)
}

/**
 * The index of the item of which most is in view (the first one of two alike), 0 when none is: the
 * page of a PDF a reader of PDF says it is on.
 */
internal fun LazyListLayoutInfo.mostVisibleItem(): Int =
    visibleItemsInfo
        .maxByOrNull { item ->
            minOf(item.offset + item.size, viewportEndOffset) -
                maxOf(item.offset, viewportStartOffset)
        }
        ?.index ?: 0

/**
 * Whether the wheel of [work] is on the page: while its image is made (processed, worked again),
 * and while its text is read the first time. A text read again has its wheel in the panel of the
 * text, which stays meanwhile (A18 of 21b).
 */
private fun NotePage.wheelOnPage(work: Map<String, PageWork>): Boolean =
    when (work[id]) {
        PageWork.PROCESSING -> true
        PageWork.READING -> text == null
        null -> false
    }

/** The colour modes of a page, in the order of their choice: automatic first. */
private val COLOR_MODES: List<PageColorMode?> =
    listOf(null, PageColorMode.COLOR, PageColorMode.GRAYSCALE, PageColorMode.BLACK_AND_WHITE)

/**
 * The tools of a page in the review (design M4 A): left, right, crop, colour, delete. "Colour"
 * shows the choice of the colour mode under them (automatic, colour, gray, black and white), the
 * mode of the page chosen; it stays open to compare, until "Colour" is touched again or the page
 * changes ([colorModesShown]: open at first).
 */
@Composable
internal fun PageTools(
    page: NotePage,
    actions: PageViewerActions,
    modifier: Modifier = Modifier,
    colorModesShown: Boolean = false,
    pdfIndex: Int = 0,
) {
    // An imported PDF is kept as it is (D4, Q5): turned, cropped, coloured never
    val image = page.kind == NotePageKind.IMAGE
    var colors by remember(page.id) { mutableStateOf(colorModesShown) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            PageTool(R.drawable.rotate_left, R.string.rotate_left, enabled = image) {
                actions.rotate(page, false)
            }
            PageTool(R.drawable.rotate_right, R.string.rotate_right, enabled = image) {
                actions.rotate(page, true)
            }
            PageTool(R.drawable.crop, R.string.crop_page, enabled = image) { actions.crop(page) }
            PageTool(R.drawable.auto_fix, R.string.page_color, enabled = image, selected = colors) {
                colors = !colors
            }
            // On an imported PDF, the page of it shown (P9 of 21c)
            PageTool(R.drawable.delete, CommonsR.string.delete) {
                if (image) actions.delete(page) else actions.deletePdfPage(page, pdfIndex)
            }
        }
        if (colors && image) {
            val labels =
                listOf(
                    stringResource(R.string.color_mode_auto),
                    stringResource(R.string.color_mode_color),
                    stringResource(R.string.color_mode_gray),
                    stringResource(R.string.color_mode_black_and_white),
                )
            ArdoiseSegmentedControl(
                options = labels,
                selectedIndex = COLOR_MODES.indexOf(page.settings?.colorMode).coerceAtLeast(0),
                onSelect = { actions.setColorMode(page, COLOR_MODES[it]) },
                label = stringResource(R.string.color_mode),
                modifier =
                    Modifier.padding(
                        horizontal = ArdoiseTheme.spacing.screen,
                        vertical = ArdoiseTheme.spacing.s1,
                    ),
            )
        }
    }
}

/**
 * A tool of a page: its icon over its label. [description] tells it apart when two tools have the
 * same label (the rotations of the crop); [working] shows a wheel in place of the icon.
 */
@Composable
internal fun PageTool(
    icon: Int,
    label: Int,
    enabled: Boolean = true,
    description: Int? = null,
    selected: Boolean = false,
    working: Boolean = false,
    onClick: () -> Unit,
) {
    val text = stringResource(label)
    val said = description?.let { stringResource(it) }
    val colors = ArdoiseTheme.colors
    val active = enabled && !working
    // White as the design (M3 B, M4 A, M5 D): the icon in ink, its label in ink-2; never of the
    // accent (A20 of 21b). Chosen ("Colour" open): on the soft accent.
    TextButton(
        onClick = onClick,
        enabled = active,
        colors =
            if (selected) {
                ButtonDefaults.textButtonColors(
                    containerColor = colors.accentSoft,
                    contentColor = colors.onAccentSoft,
                )
            } else ButtonDefaults.textButtonColors(contentColor = colors.ink),
        modifier = if (said != null) Modifier.semantics { contentDescription = said } else Modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (working) {
                WorkIndicator(Modifier.size(24.dp).padding(2.dp))
            } else {
                Icon(painterResource(icon), contentDescription = null)
            }
            Text(
                text,
                style = ArdoiseTheme.textStyles.caption,
                fontWeight = FontWeight.SemiBold,
                color = if (active && !selected) colors.inkSecondary else Color.Unspecified,
            )
        }
    }
}

/**
 * What the panel of the text of a page shows: the text ([text] whole, its [readable] lines,
 * [hidden] lines left out), the file it was read from.
 */
private class PanelText(
    val text: String,
    val readable: String,
    val hidden: Int,
    val file: PageTextFile,
    val fromPdf: Boolean,
) {
    fun shown(showAll: Boolean) = if (showAll) text else readable
}

/** The text of [page] read from its file in [texts], `null` when none is there or it is empty. */
private fun panelText(page: NotePage, texts: Map<String, PageTextFile>): PanelText? {
    val file = page.text?.file?.let(texts::get) ?: return null
    // Each page of a PDF, the readable lines of each
    val read = listOf(page).recognizedTexts(texts)
    if (read.isEmpty()) return null
    val readable = read.map { it.readable }.filter { it.isNotBlank() }.joinToString("\n\n")
    // (its pages without text, left to the OCR, left out)
    val fromPdf =
        file.pages
            .filter { it.origin != PageTextOrigin.NONE }
            .all { it.origin == PageTextOrigin.PDF }
    return PanelText(
        read.joinToString("\n\n") { it.text },
        readable,
        read.sumOf { it.hidden },
        file,
        fromPdf,
    )
}

/** How long the wheel of the panel stays after the work, not to blink between two works. */
private const val TEXT_WHEEL_LINGER_MS = 400L

/**
 * The panel "Recognized text" of the page (design M5 D): its title; [unfolded], its text, languages
 * and date, and "Copy" (A32 of 21b: no longer beside its title folded). Folded at first (A30 of
 * 21b, asked by the user), its title touched unfolds or folds it ([onToggle]). Unfolded, the whole
 * panel scrolls its text, its title too, with a discreet scrollbar (A30: only the text under the
 * finger scrolled). While the page is worked on and its text read again ([busy]), and until the
 * file of its new text is read, the text shown stays, a little dimmed, a wheel in its title; the
 * new one comes in softly (A18 of 21b: the panel went a moment and the whole screen moved).
 */
@Composable
private fun PageTextPanel(
    page: NotePage,
    texts: Map<String, PageTextFile>,
    busy: Boolean,
    actions: PageViewerActions,
    unfolded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onShowAll: (Boolean) -> Unit,
) {
    val current = panelText(page, texts)
    // The text shown last for this page, kept while the next one is on its way
    val last = remember(page.id) { arrayOfNulls<PanelText>(1) }
    if (current != null) last[0] = current
    val waiting = page.text?.file?.let { it.isNotEmpty() && it !in texts } == true
    val working = busy || waiting
    val shown = current ?: last[0]?.takeIf { working } ?: return
    val wheel by
        produceState(working, working) {
            if (working) value = true
            else {
                delay(TEXT_WHEEL_LINGER_MS)
                value = false
            }
        }
    val textAlpha by animateFloatAsState(if (wheel) 0.6f else 1f, label = "page text")
    // Its readable lines only, unless all is asked for
    val text = shown.shown(showAll)
    val file = shown.file
    val fromPdf = shown.fromPdf
    val colors = ArdoiseTheme.colors
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth()
            .background(colors.surfaceRaised)
            .animateContentSize()
            // A finger anywhere on the panel scrolls its text (A30 of 21b); on the text itself,
            // its own scroll takes it first
            .scrollable(scroll, Orientation.Vertical, enabled = unfolded, reverseDirection = true)
            .navigationBarsPadding()
            .padding(
                start = ArdoiseTheme.spacing.s4,
                end = ArdoiseTheme.spacing.s2,
                bottom = if (unfolded) 4.dp else 0.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            // As tall as when "Copy" was beside it (A32 of 21b)
            Modifier.fillMaxWidth()
                .heightIn(min = ArdoiseTheme.sizes.touchMin)
                .clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.recognized_text),
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(ArdoiseTheme.sizes.iconSmall),
            )
            Text(
                stringResource(if (fromPdf) R.string.text_of_pdf else R.string.recognized_text),
                style = ArdoiseTheme.textStyles.label,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                modifier = Modifier.weight(1f).padding(start = ArdoiseTheme.spacing.s2),
            )
            if (wheel) {
                WorkIndicator(
                    Modifier.testTag(PAGE_TEXT_WORKING_TAG)
                        .padding(horizontal = ArdoiseTheme.spacing.s2)
                        .size(16.dp)
                )
            }
            val turn by animateFloatAsState(if (unfolded) 180f else 0f, label = "chevron")
            Icon(
                painterResource(R.drawable.expand_more),
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier =
                    Modifier.padding(horizontal = ArdoiseTheme.spacing.s2)
                        .size(ArdoiseTheme.sizes.iconSmall)
                        .rotate(turn),
            )
        }
        if (unfolded) {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = PAGE_TEXT_MAX_HEIGHT)
                    .verticalScrollbar(scroll, endInset = 2.dp)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (text.isNotBlank()) {
                    SelectionContainer {
                        Crossfade(text, label = "page text") { shownText ->
                            Text(
                                shownText,
                                style = ArdoiseTheme.textStyles.subtext,
                                color = colors.inkSecondary,
                                modifier =
                                    Modifier.padding(end = ArdoiseTheme.spacing.s3).graphicsLayer {
                                        alpha = textAlpha
                                    },
                            )
                        }
                    }
                }
                HiddenLines(
                    hidden = shown.hidden,
                    showAll = showAll,
                    nothingReadable = shown.readable.isBlank(),
                    onShowAll = onShowAll,
                    color = colors.inkTertiary,
                    modifier = Modifier.padding(end = ArdoiseTheme.spacing.s3),
                )
            }
            // Its languages and date, and "Copy": in the panel unfolded only, not beside its title
            // (A32 of 21b, asked by the user: "too conspicuous"); kept in view while the text
            // scrolls
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val date =
                    if (file.timestamp > 0 && !fromPdf) {
                        stringResource(
                            R.string.recognized_on,
                            DateFormat.getDateInstance(DateFormat.MEDIUM)
                                .format(Date(file.timestamp)),
                        )
                    } else null
                val about = languageNames(file.languages) + listOfNotNull(date)
                Text(
                    about.joinToString(" · ").replaceFirstChar { it.uppercase() },
                    style = ArdoiseTheme.textStyles.caption,
                    color = colors.inkTertiary,
                    modifier = Modifier.weight(1f),
                )
                // Copies what is shown; nothing to copy while no line is
                if (text.isNotBlank()) {
                    TextButton(onClick = { actions.copy(text) }) {
                        Icon(
                            painterResource(R.drawable.content_copy),
                            contentDescription = null,
                            modifier = Modifier.size(ArdoiseTheme.sizes.iconSmall),
                        )
                        Text(
                            stringResource(CommonsR.string.copy),
                            modifier = Modifier.padding(start = ArdoiseTheme.spacing.s1),
                        )
                    }
                }
            }
        }
    }
}

/** The most the text of a page unfolded takes of the screen: it scrolls beyond. */
private val PAGE_TEXT_MAX_HEIGHT = 200.dp
