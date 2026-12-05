package com.klaver.notes.desktop.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.editor.document.DocumentPageImages
import com.klaver.notes.desktop.editor.document.DocumentViewerState
import com.klaver.notes.desktop.editor.document.Reader
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.back
import com.klaver.notes.desktop.resources.cant_load_file
import com.klaver.notes.desktop.resources.desktop_attachment_waiting
import com.klaver.notes.desktop.resources.desktop_open_with_default_app
import com.klaver.notes.desktop.resources.page_of
import com.klaver.notes.desktop.resources.save_as
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import org.jetbrains.compose.resources.stringResource

const val PDF_VIEWER_TAG = "pdf-viewer"

/**
 * A PDF joined to a note, in the viewer of Notes (P10 of 21c of `feat/document-scanning`, asked by
 * the user: it opened in the default app), over the editor as [ImageViewer]: its pages one under
 * the other as the reader of a document shows them (the same [Reader]: drawn by PDFBox from the
 * file decrypted in memory, never on the disk; scroll, zoom "− 100 % +", fit to the width), "Page 1
 * of 3" for the page most in view, "Open with the default app" (what a click did before) and "Save
 * as…". Escape or "Back" closes it. The pages of a hidden note are never kept in memory.
 */
@Composable
internal fun PdfViewer(
    file: NoteFile,
    controller: AttachmentsController,
    availability: Availability,
    onClose: () -> Unit,
) {
    val images =
        remember(controller) {
            DocumentPageImages(controller.store, mayKeep = { controller.mayKeep })
        }
    DisposableEffect(images) { onDispose { images.close() } }
    val scope = rememberCoroutineScope()
    // `null` while the PDF is read; 0: it can't be read
    var pageCount by remember(file.localName) { mutableStateOf<Int?>(null) }
    LaunchedEffect(file.localName) { pageCount = images.pdfPageCount(file.localName) ?: 0 }
    val viewer =
        remember(file.localName) {
            DocumentViewerState(
                note = {
                    // The PDF as a document of one imported PDF, which the reader of the documents
                    // shows
                    val count = pageCount ?: 0
                    Note(
                        type = NoteType.DOCUMENT,
                        pages =
                            if (count <= 0) emptyList()
                            else
                                listOf(
                                    NotePage(
                                        id = PDF_ENTRY,
                                        kind = NotePageKind.PDF,
                                        original = file,
                                        pageCount = count,
                                    )
                                ),
                    )
                },
                scope = scope,
            )
        }
    val shown by
        remember(viewer) { derivedStateOf { viewer.readerScroll.layoutInfo.mostVisibleItem() + 1 } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }
    val colors = ArdoiseTheme.colors
    val state = availability.of(AttachmentKind.FILE, file.localName)
    val name = file.originalName.ifEmpty { file.localName }
    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(colors.surfaceHigh)
                .testTag(PDF_VIEWER_TAG)
                // Nothing of the editor under it is touched through it
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        onClose()
                        true
                    } else false
                }
                .focusable()
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(ArdoiseDimens.topBar)
                    .background(colors.surface)
                    .padding(horizontal = ArdoiseDimens.space1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        ) {
            ArdoiseIconButton(ArdoiseIcons.ArrowBack, stringResource(Res.string.back), onClose)
            Icon(
                NotesIcons.Document,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
            )
            Text(
                text = name,
                style = ArdoiseTheme.textStyles.headline,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = ArdoiseDimens.space2),
            )
            pageCount
                ?.takeIf { it > 0 }
                ?.let { count ->
                    Text(
                        text = stringResource(Res.string.page_of, shown.coerceIn(1, count), count),
                        style = ArdoiseTheme.textStyles.subtext,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        modifier =
                            Modifier.padding(horizontal = ArdoiseDimens.space2)
                                .testTag(PDF_VIEWER_PAGE_TAG),
                    )
                }
            ArdoiseIconButton(
                ArdoiseIcons.OpenInNew,
                stringResource(Res.string.desktop_open_with_default_app),
                { controller.openWithDefaultApp(file, state) },
            )
            ArdoiseIconButton(
                NotesIcons.SaveAs,
                stringResource(Res.string.save_as),
                { controller.saveAs(AttachmentKind.FILE, file.localName, name, state) },
            )
        }
        Box(Modifier.fillMaxWidth().height(ArdoiseDimens.lineWidth).background(colors.line))
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (pageCount) {
                null ->
                    ArdoiseProgressIndicator(
                        stringResource(Res.string.desktop_attachment_waiting),
                        Modifier.size(ArdoiseDimens.iconEmpty),
                    )
                0 ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
                    ) {
                        Icon(
                            ArdoiseIcons.BrokenImage,
                            contentDescription = null,
                            tint = colors.inkTertiary,
                            modifier = Modifier.size(ArdoiseDimens.iconEmpty),
                        )
                        Text(
                            stringResource(Res.string.cant_load_file),
                            style = ArdoiseTheme.textStyles.subtext,
                            color = colors.inkSecondary,
                        )
                    }
                else -> Reader(viewer, images)
            }
        }
    }
}

/** The text "Page 1 of 3" of the bar of the viewer, for the tests. */
const val PDF_VIEWER_PAGE_TAG = "pdf-viewer-page"

/** The identity of the only entry of the document the viewer makes of the PDF (never stored). */
private const val PDF_ENTRY = "pdf-viewer-attachment-0000000000"

/**
 * The index of the item of which most is in view (the first one of two alike), 0 when none is: the
 * page a reader of PDF says it is on.
 */
internal fun LazyListLayoutInfo.mostVisibleItem(): Int =
    visibleItemsInfo
        .maxByOrNull { item ->
            minOf(item.offset + item.size, viewportEndOffset) -
                maxOf(item.offset, viewportStartOffset)
        }
        ?.index ?: 0
