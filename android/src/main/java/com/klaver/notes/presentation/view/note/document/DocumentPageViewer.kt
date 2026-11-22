package com.klaver.notes.presentation.view.note.document

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import java.text.DateFormat
import java.util.Date
import net.engawapg.lib.zoomable.ScrollGesturePropagation
import net.engawapg.lib.zoomable.rememberZoomState
import net.engawapg.lib.zoomable.zoomable

/**
 * What the page viewer (design M5 D) asks of the editor. The tools that work a page again
 * (rotation, crop, colour) are those of sous-étape 11.
 */
interface PageViewerActions {
    fun close()

    fun share(page: NotePage)

    fun rotate(page: NotePage, clockwise: Boolean)

    fun crop(page: NotePage)

    fun changeColor(page: NotePage)

    fun delete(page: NotePage)

    fun copy(text: String)
}

/**
 * A page of the document opened in large (design M5 D, R1): "Page 2 of 4", the page (zoom with two
 * fingers, the next page by a swipe), its tools (left, right, crop, colour, delete) and the text
 * read from it, copyable, with its languages and its date. The pages of an imported PDF are one
 * block (Q5): its own tools are greyed but "Delete", which deletes the whole PDF.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentPageViewer(
    pages: List<NotePage>,
    texts: Map<String, PageTextFile>,
    startPageId: String,
    images: PageImages,
    actions: PageViewerActions,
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
    Column(
        Modifier.fillMaxSize().background(colors.bg).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopAppBar(
            title = {
                Text(
                    if (current.kind == NotePageKind.PDF) {
                        stringResource(
                            R.string.pdf_pages_range,
                            pdfName(current),
                            number,
                            number + current.pageCount.coerceAtLeast(1) - 1,
                        )
                    } else stringResource(R.string.page_of, number, total),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
            modifier = Modifier.weight(1f).fillMaxWidth().background(colors.surface),
        ) { index ->
            ZoomablePage(pages[index], images, ink)
        }
        PageTools(current, actions)
        PageTextPanel(current, texts, actions)
    }
}

@Composable
private fun ZoomablePage(page: NotePage, images: PageImages, ink: DocumentInk) {
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(ArdoiseTheme.spacing.s4),
        contentAlignment = Alignment.Center,
    ) {
        val side = with(LocalDensity.current) { maxOf(maxWidth, maxHeight).roundToPx() }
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
    }
}

@Composable
private fun PageTools(page: NotePage, actions: PageViewerActions) {
    // An imported PDF is kept as it is (D4, Q5): turned, cropped, coloured never
    val image = page.kind == NotePageKind.IMAGE
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Tool(R.drawable.rotate_left, R.string.rotate_left, image) { actions.rotate(page, false) }
        Tool(R.drawable.rotate_right, R.string.rotate_right, image) { actions.rotate(page, true) }
        Tool(R.drawable.crop, R.string.crop_page, image) { actions.crop(page) }
        Tool(R.drawable.auto_fix, R.string.page_color, image) { actions.changeColor(page) }
        Tool(R.drawable.delete, CommonsR.string.delete, true) { actions.delete(page) }
    }
}

@Composable
private fun Tool(icon: Int, label: Int, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null)
            Text(
                stringResource(label),
                style = ArdoiseTheme.textStyles.caption,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** The panel "Recognized text" of the page (design M5 D): its text, "Copy", languages and date. */
@Composable
private fun PageTextPanel(
    page: NotePage,
    texts: Map<String, PageTextFile>,
    actions: PageViewerActions,
) {
    val file = page.text?.file?.let(texts::get) ?: return
    val text =
        if (page.kind == NotePageKind.PDF) {
            listOf(page).recognizedTexts(texts).joinToString("\n\n") { it.text }
        } else file.pages.firstOrNull()?.text?.trim().orEmpty()
    if (text.isBlank()) return
    val colors = ArdoiseTheme.colors
    val fromPdf = file.pages.all { it.origin == PageTextOrigin.PDF }
    Column(
        Modifier.fillMaxWidth()
            .background(colors.surfaceRaised)
            .navigationBarsPadding()
            .padding(
                start = ArdoiseTheme.spacing.s4,
                end = ArdoiseTheme.spacing.s2,
                bottom = 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
        SelectionContainer(Modifier.heightIn(max = 140.dp).verticalScroll(rememberScrollState())) {
            Text(
                text,
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
                modifier = Modifier.padding(end = ArdoiseTheme.spacing.s2),
            )
        }
        val date =
            if (file.timestamp > 0 && !fromPdf) {
                stringResource(
                    R.string.recognized_on,
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.timestamp)),
                )
            } else null
        val about = languageNames(file.languages) + listOfNotNull(date)
        if (about.isNotEmpty()) {
            Text(
                about.joinToString(" · ").replaceFirstChar { it.uppercase() },
                style = ArdoiseTheme.textStyles.caption,
                color = colors.inkTertiary,
            )
        }
    }
}
