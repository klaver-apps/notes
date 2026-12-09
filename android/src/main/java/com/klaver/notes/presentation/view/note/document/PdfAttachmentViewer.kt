package com.klaver.notes.presentation.view.note.document

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.components.ardoise.verticalScrollbar
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import net.engawapg.lib.zoomable.ScrollGesturePropagation
import net.engawapg.lib.zoomable.rememberZoomState
import net.engawapg.lib.zoomable.zoomable

/** What the viewer of a PDF attached to a note shows of it. */
sealed interface AttachedPdf {
    /** Its number of pages is being read. */
    data object Reading : AttachedPdf

    /** It has [pageCount] pages. */
    data class Pages(val pageCount: Int) : AttachedPdf

    /** Notes can't read it (damaged, protected by a password, gone): another app may. */
    data object Unreadable : AttachedPdf
}

/**
 * The viewer of a PDF attached to a note or a list (A26 of 21b, asked by the user; it opened in
 * another app): its name and "Page 1 of N" in the top bar, with "Share" and "Open with another app"
 * (what touching it did before), then its pages one under the other, drawn as the pages of a PDF
 * imported into a document (`PdfPageRenderer`, by [images]: the file [file], named [name]), each
 * zoomed with two fingers. Its pages are kept in memory by [images] while it is on screen only
 * (`PdfPageCache`, A29 of 21b; a hidden note leaves nothing behind it), with a discreet scrollbar
 * (A30 of 21b). Touching its title asks for the number of a page and goes there ([onGoToPage]: "Go
 * to page" of the activity; A27 of 21b, asked by the user), at once when that page was drawn
 * before.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfAttachmentViewer(
    file: NoteFile,
    pdf: AttachedPdf,
    images: PageImages,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenWith: () -> Unit,
    state: LazyListState = rememberLazyListState(),
    onGoToPage: (shown: Int, count: Int, onGo: (Int) -> Unit) -> Unit = { _, _, _ -> },
) {
    val colors = ArdoiseTheme.colors
    val ink = documentInk(null)
    val page =
        NotePage(
            id = file.localName,
            kind = NotePageKind.PDF,
            original = file,
            pageCount = (pdf as? AttachedPdf.Pages)?.pageCount ?: 1,
        )
    val name = pdfName(page)
    val current by remember(state) { derivedStateOf { state.layoutInfo.mostShownItem() } }
    // A page chosen by its number ("Go to page", A27 of 21b)
    var jump by remember { mutableStateOf<PdfJump?>(null) }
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
                Column(
                    if (pdf is AttachedPdf.Pages)
                        Modifier.clickable(onClickLabel = goToPage) {
                            onGoToPage(
                                current.coerceIn(0, pdf.pageCount - 1) + 1,
                                pdf.pageCount,
                            ) { number ->
                                jump = PdfJump(page.id, number - 1)
                            }
                        }
                    else Modifier
                ) {
                    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pdf is AttachedPdf.Pages) {
                        Text(
                            stringResource(
                                R.string.page_of,
                                current.coerceIn(0, pdf.pageCount - 1) + 1,
                                pdf.pageCount,
                            ),
                            style = ArdoiseTheme.textStyles.caption,
                            color = colors.inkSecondary,
                            maxLines = 1,
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(CommonsR.string.back),
                    )
                }
            },
            actions = {
                IconButton(onClick = onShare) {
                    Icon(
                        painterResource(R.drawable.share),
                        contentDescription = stringResource(CommonsR.string.share),
                    )
                }
                IconButton(onClick = onOpenWith) {
                    Icon(
                        painterResource(R.drawable.open_in_new),
                        contentDescription = stringResource(R.string.export_open_with),
                    )
                }
            },
            colors = ardoiseTopAppBarColors(),
            windowInsets = WindowInsets(0),
        )
        when (pdf) {
            AttachedPdf.Reading -> Box(Modifier.weight(1f).fillMaxWidth())
            AttachedPdf.Unreadable ->
                Box(Modifier.weight(1f).fillMaxWidth().padding(ArdoiseTheme.spacing.s6)) {
                    Text(
                        stringResource(R.string.cant_load_file),
                        style = ArdoiseTheme.textStyles.body,
                        color = colors.inkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            is AttachedPdf.Pages ->
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                    val side = with(LocalDensity.current) { maxOf(maxWidth, maxHeight).roundToPx() }
                    LaunchedEffect(jump) { jump?.let { images.goTo(page, it.index, side, state) } }
                    LazyColumn(
                        state = state,
                        contentPadding = PaddingValues(ArdoiseTheme.spacing.s4),
                        verticalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s3),
                        // Says there is more to scroll to (A30 of 21b, asked by the user)
                        modifier = Modifier.fillMaxSize().verticalScrollbar(state),
                    ) {
                        items(pdf.pageCount) { index ->
                            AttachedPdfPage(page, index, name, images, ink, side)
                        }
                    }
                }
        }
    }
}

/** The page [index] of [page], drawn when it comes on screen, zoomed with two fingers. */
@Composable
private fun AttachedPdfPage(
    page: NotePage,
    index: Int,
    name: String,
    images: PageImages,
    ink: DocumentInk,
    side: Int,
) {
    val bitmap = rememberPdfPageBitmap(images, page, index, side)
    val zoom = rememberZoomState(maxScale = 5f)
    LaunchedEffect(bitmap) {
        bitmap?.let { zoom.setContentSize(Size(it.width.toFloat(), it.height.toFloat())) }
    }
    val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: (210f / 297f)
    val description = stringResource(R.string.pdf_page, name, index + 1)
    Box(
        Modifier.fillMaxWidth()
            .aspectRatio(ratio)
            .paper()
            .background(ink.well)
            .semantics { contentDescription = description }
            .zoomable(zoom, scrollGesturePropagation = ScrollGesturePropagation.NotZoomed)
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
                modifier = Modifier.align(Alignment.Center).size(ArdoiseTheme.sizes.iconEmpty),
            )
        }
    }
}

/**
 * The item of which most is in view (the first one of two alike), 0 when none is: the page a reader
 * of PDF says it is on.
 */
private fun LazyListLayoutInfo.mostShownItem(): Int =
    visibleItemsInfo
        .maxByOrNull { item ->
            minOf(item.offset + item.size, viewportEndOffset) -
                maxOf(item.offset, viewportStartOffset)
        }
        ?.index ?: 0
