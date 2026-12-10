package com.klaver.notes.presentation.view.note.document

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.theme.ardoise.ArdoiseSizes
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * The review of the pages at the end of a scan (design M4 A, sous-étape 11 of
 * `archive/document-scanning`): the page chosen in large, "2 / 3" above it (on an imported PDF, the
 * page of it most in view, which "Delete" takes out alone: P9 of 21c), its tools under it (left,
 * right, crop, colour, delete: [PageTools]; a page opened in the editor has "Edit" to reach them),
 * the band of all the pages of the document (touch to choose, touch and hold then drag to change
 * the order, "+" to add pages), "Scan again" and "Done". The pages are in the document already
 * (Q1): "Done" only closes the review, on the document.
 *
 * It opens too from "Edit" of a page opened in the editor, on that page (A23 of 21b).
 *
 * @param startPageId the page shown first: the first one of the scan, or the page opened
 * @param colorModesShown the choice of the colour mode open at first (images of the tests)
 * @param onPageShown the page shown in large, each time it changes
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReview(
    title: String,
    pages: List<NotePage>,
    startPageId: String,
    work: Map<String, PageWork>,
    images: PageImages,
    actions: PageViewerActions,
    onMove: (pageId: String, index: Int) -> Unit,
    onAdd: () -> Unit,
    onScanAgain: () -> Unit,
    onDone: () -> Unit,
    colorModesShown: Boolean = false,
    onPageShown: (pageId: String) -> Unit = {},
) {
    if (pages.isEmpty()) return
    val start = pages.indexOfFirst { it.id == startPageId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    val scope = rememberCoroutineScope()
    val current = pages[pager.currentPage.coerceIn(0, pages.size - 1)]
    LaunchedEffect(current.id) { onPageShown(current.id) }
    val numbers = remember(pages) { pages.firstPageNumbers() }
    val total = pages.sumOf { it.pageCount.coerceAtLeast(1) }
    // The page of each imported PDF in view: its number, the page "Delete" takes out (P9 of 21c)
    val pdfPages = remember { mutableStateMapOf<String, Int>() }
    val pdfIndex =
        if (current.kind == NotePageKind.PDF) {
            (pdfPages[current.id] ?: 0).coerceIn(0, current.pageCount.coerceAtLeast(1) - 1)
        } else 0
    val number = numbers[pages.indexOf(current)] + pdfIndex
    val colors = ArdoiseTheme.colors
    val ink = documentInk(null)
    Column(
        Modifier.fillMaxSize().background(colors.bg).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onDone) {
                    Icon(
                        painterResource(R.drawable.close),
                        contentDescription = stringResource(CommonsR.string.close),
                    )
                }
            },
            colors = ardoiseTopAppBarColors(),
            windowInsets = WindowInsets(0),
        )
        // The page stands on the background of the screen (design M4 A, `.stage`: MA10 of 21d),
        // "2 / 3" on a dark pill laid on its top (`.cntp`: MA11)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(
                state = pager,
                key = { pages[it].id },
                // A page zoomed stays in its place, as in the page opened (A1 of 21b)
                modifier = Modifier.fillMaxSize().clipToBounds(),
            ) { index ->
                val page = pages[index]
                ZoomablePage(
                    page,
                    images,
                    ink,
                    working = work[page.id] != null,
                    onPdfPageShown = { pdfPages[page.id] = it },
                )
            }
            Row(
                Modifier.align(Alignment.TopCenter)
                    .padding(top = ArdoiseTheme.spacing.s2)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = COUNTER_SHADE))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s2),
            ) {
                Text(
                    stringResource(R.string.page_position, number, total),
                    style = ArdoiseTheme.textStyles.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                if (work[current.id] == PageWork.PROCESSING) {
                    Text(
                        stringResource(R.string.page_processing, number),
                        style = ArdoiseTheme.textStyles.caption,
                        color = Color.White,
                    )
                }
            }
        }
        PageTools(current, actions, colorModesShown = colorModesShown, pdfIndex = pdfIndex)
        ReviewBand(
            pages = pages,
            selectedId = current.id,
            numbers = numbers,
            images = images,
            ink = ink,
            onSelect = { id ->
                val index = pages.indexOfFirst { it.id == id }
                if (index >= 0) scope.launch { pager.animateScrollToPage(index) }
            },
            onMove = onMove,
            onAdd = onAdd,
        )
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = ArdoiseTheme.spacing.screen)
                .padding(top = ArdoiseTheme.spacing.s2, bottom = ArdoiseTheme.spacing.s3),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s3),
        ) {
            ArdoiseButton(
                text = stringResource(R.string.scan_again),
                onClick = onScanAgain,
                variant = ArdoiseButtonVariant.Secondary,
                icon = painterResource(R.drawable.photo_camera),
                modifier = Modifier.weight(1f),
                block = true,
            )
            ArdoiseButton(
                text = stringResource(R.string.scan_done),
                onClick = onDone,
                icon = painterResource(R.drawable.check),
                modifier = Modifier.weight(1f),
                block = true,
            )
        }
    }
}

/** The shade of the pill "2 / 3" on the page (design M4 A, `.cntp`: `#000000a6`). */
private const val COUNTER_SHADE = 0.65f

/** The width of a page in the band of the review. */
private val BAND_PAGE_WIDTH = 46.dp

/** The ratio of a sheet of paper (A4), the place of a page in the band. */
private const val SHEET_RATIO = 210f / 297f

/**
 * The band of all the pages (design M4 A): the page chosen outlined, its number under each; touch
 * to choose, touch and hold then drag to change the order (written when the page is dropped, as in
 * the band of the editor), "+" at its end to add pages.
 */
@Composable
private fun ReviewBand(
    pages: List<NotePage>,
    selectedId: String,
    numbers: List<Int>,
    images: PageImages,
    ink: DocumentInk,
    onSelect: (String) -> Unit,
    onMove: (pageId: String, index: Int) -> Unit,
    onAdd: () -> Unit,
) {
    // The order shown while a page is dragged: the database takes it when the page is dropped
    var order by remember { mutableStateOf(pages) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(pages) { if (!dragging) order = pages }
    val listState = rememberLazyListState()
    val reorderState =
        rememberReorderableLazyListState(listState) { from, to ->
            // The tile "+" doesn't move, nothing goes after it
            if (to.index < order.size && from.index < order.size) {
                order = order.toMutableList().apply { add(to.index, removeAt(from.index)) }
            }
        }
    val haptics = LocalHapticFeedback.current
    val orderNumbers = remember(order) { order.firstPageNumbers() }
    LaunchedEffect(selectedId) {
        val index = order.indexOfFirst { it.id == selectedId }
        if (index >= 0) listState.animateScrollToItem(index)
    }
    // A line above the band (design M4 A, `.thstrip`: MA13 of 21d)
    HorizontalDivider(thickness = ArdoiseTheme.sizes.line, color = ArdoiseTheme.colors.line)
    LazyRow(
        state = listState,
        // Each page keeps around it the place of the outline of the page chosen
        contentPadding =
            PaddingValues(
                horizontal = ArdoiseTheme.spacing.screen - CHOSEN_MARGIN,
                vertical = 6.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(BAND_GAP - CHOSEN_MARGIN * 2),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(order, key = { it.id }) { page ->
            ReorderableItem(reorderState, key = page.id) { _ ->
                val number = orderNumbers.getOrElse(order.indexOf(page)) { 1 }
                BandPage(
                    page = page,
                    number = number,
                    selected = page.id == selectedId,
                    images = images,
                    ink = ink,
                    modifier =
                        Modifier.longPressDraggableHandle(
                                onDragStarted = {
                                    dragging = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    dragging = false
                                    val before = pages.indexOfFirst { it.id == page.id }
                                    val after = order.indexOfFirst { it.id == page.id }
                                    if (after >= 0 && after != before) onMove(page.id, after)
                                },
                            )
                            .clickable(onClickLabel = stringResource(R.string.choose_page)) {
                                onSelect(page.id)
                            },
                )
            }
        }
        item(key = ADD_TILE) { AddTile(ink, onAdd) }
    }
}

private const val ADD_TILE = "add-pages"

@Composable
private fun BandPage(
    page: NotePage,
    number: Int,
    selected: Boolean,
    images: PageImages,
    ink: DocumentInk,
    modifier: Modifier,
) {
    val description =
        if (page.kind == NotePageKind.PDF) stringResource(R.string.pdf_page, pdfName(page), number)
        else stringResource(R.string.page_number, number)
    val accent = ArdoiseTheme.colors.accent
    Column(
        Modifier.width(BAND_PAGE_WIDTH + CHOSEN_MARGIN * 2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // The page chosen is outlined a little away from it (design M4 A, `outline-offset`: MA13
        // of 21d), as the focus ring of Ardoise
        Box(
            Modifier.drawBehind {
                    if (selected) {
                        val ring = CHOSEN_RING.toPx()
                        val corner = (PAPER_CORNER + CHOSEN_GAP + CHOSEN_RING / 2).toPx()
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(ring / 2, ring / 2),
                            size = Size(size.width - ring, size.height - ring),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(ring),
                        )
                    }
                }
                .padding(CHOSEN_MARGIN)
        ) {
            PageSheet(
                page = page,
                image = images.image(page),
                maxSide = BAND_IMAGE_SIDE,
                ink = ink,
                contentScale = ContentScale.Crop,
                images = images,
                modifier =
                    modifier.width(BAND_PAGE_WIDTH).aspectRatio(SHEET_RATIO).semantics {
                        contentDescription = description
                    },
            )
        }
        Text(
            number.toString(),
            style = ArdoiseTheme.textStyles.caption,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) ArdoiseTheme.colors.ink else ArdoiseTheme.colors.inkSecondary,
        )
    }
}

/** The gap between two pages of the band (design M4 A, `.thstrip{gap:10px}`). */
private val BAND_GAP = 10.dp

/** The outline of the page chosen in the band and its gap: those of the focus ring of Ardoise. */
private val CHOSEN_RING = ArdoiseSizes.focusRing
private val CHOSEN_GAP = ArdoiseSizes.focusRingGap

/** The place kept around each page of the band for the outline of the page chosen. */
private val CHOSEN_MARGIN = CHOSEN_RING + CHOSEN_GAP

private const val BAND_IMAGE_SIDE = 160

/**
 * The tile "+" at the end of the band: add pages. Outlined with dashes on nothing (design M4 A,
 * `.addt`: MA12 of 21d), in the place of a page.
 */
@Composable
private fun AddTile(ink: DocumentInk, onAdd: () -> Unit) {
    val shape = RoundedCornerShape(ADD_TILE_CORNER)
    val label = stringResource(R.string.add_pages)
    val line = ArdoiseTheme.colors.lineStrong
    Box(
        Modifier.padding(CHOSEN_MARGIN)
            .width(BAND_PAGE_WIDTH)
            .aspectRatio(SHEET_RATIO)
            .clip(shape)
            .drawBehind {
                val stroke = ADD_TILE_STROKE.toPx()
                val dash = ADD_TILE_DASH.toPx()
                val corner = ADD_TILE_CORNER.toPx()
                drawRoundRect(
                    color = line,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(corner, corner),
                    style =
                        Stroke(
                            width = stroke,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                        ),
                )
            }
            .clickable(onClickLabel = label, onClick = onAdd)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.add),
            contentDescription = null,
            tint = ink.inkSecondary,
            modifier = Modifier.size(ArdoiseTheme.sizes.iconSmall),
        )
    }
}

/** The tile "+" (design M4 A, `.addt`): its corners, its dashed line. */
private val ADD_TILE_CORNER = 4.dp
private val ADD_TILE_STROKE = 1.5.dp
private val ADD_TILE_DASH = 4.dp
