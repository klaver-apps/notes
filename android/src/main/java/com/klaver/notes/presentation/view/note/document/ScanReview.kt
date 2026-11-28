package com.klaver.notes.presentation.view.note.document

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * The review of the pages at the end of a scan (design M4 A, sous-étape 11 of
 * `feat/document-scanning`): the page chosen in large, "2 / 3" above it, its tools under it (left,
 * right, crop, colour, delete: [PageTools], those of the page opened in the editor, Q3), the band
 * of all the pages of the document (touch to choose, touch and hold then drag to change the order,
 * "+" to add pages), "Scan again" and "Done". The pages are in the document already (Q1): "Done"
 * only closes the review, on the document.
 *
 * @param startPageId the page shown first: the first one of the scan
 * @param colorModesShown the choice of the colour mode open at first (images of the tests)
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
) {
    if (pages.isEmpty()) return
    val start = pages.indexOfFirst { it.id == startPageId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    val scope = rememberCoroutineScope()
    val current = pages[pager.currentPage.coerceIn(0, pages.size - 1)]
    val numbers = remember(pages) { pages.firstPageNumbers() }
    val total = pages.sumOf { it.pageCount.coerceAtLeast(1) }
    val number = numbers[pages.indexOf(current)]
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
        Column(
            Modifier.weight(1f).fillMaxWidth().background(colors.surface),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.padding(top = ArdoiseTheme.spacing.s2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s2),
            ) {
                Text(
                    stringResource(R.string.page_position, number, total),
                    style = ArdoiseTheme.textStyles.label,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkSecondary,
                )
                if (work[current.id] == PageWork.PROCESSING) {
                    Text(
                        stringResource(R.string.page_processing, number),
                        style = ArdoiseTheme.textStyles.caption,
                        color = colors.inkSecondary,
                    )
                }
            }
            HorizontalPager(
                state = pager,
                key = { pages[it].id },
                // A page zoomed stays in its place, as in the page opened (A1 of 21b)
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            ) { index ->
                ZoomablePage(pages[index], images, ink, working = work[pages[index].id] != null)
            }
        }
        PageTools(current, actions, colorModesShown = colorModesShown)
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
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = ArdoiseTheme.spacing.screen, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    val shape = RoundedCornerShape(ArdoiseTheme.radius.sm)
    Column(
        Modifier.width(BAND_PAGE_WIDTH),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        PageSheet(
            page = page,
            image = images.image(page),
            maxSide = BAND_IMAGE_SIDE,
            ink = ink,
            contentScale = ContentScale.Crop,
            images = images,
            modifier =
                modifier
                    .fillMaxWidth()
                    .aspectRatio(SHEET_RATIO)
                    .then(
                        if (selected) Modifier.border(2.dp, ArdoiseTheme.colors.accent, shape)
                        else Modifier
                    )
                    .semantics { contentDescription = description },
        )
        Text(
            number.toString(),
            style = ArdoiseTheme.textStyles.caption,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) ArdoiseTheme.colors.ink else ArdoiseTheme.colors.inkSecondary,
        )
    }
}

private const val BAND_IMAGE_SIDE = 160

/** The tile "+" at the end of the band: add pages. */
@Composable
private fun AddTile(ink: DocumentInk, onAdd: () -> Unit) {
    val shape = RoundedCornerShape(ArdoiseTheme.radius.sm)
    val label = stringResource(R.string.add_pages)
    Box(
        Modifier.width(BAND_PAGE_WIDTH)
            .aspectRatio(SHEET_RATIO)
            .clip(shape)
            .background(ink.well)
            .border(1.dp, ink.line, shape)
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
