package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.components.ardoise.ArdoiseDropdownMenu
import com.klaver.commons.compose.components.ardoise.ArdoiseMenuItem
import com.klaver.commons.compose.components.ardoise.ArdoiseSegmentedControl
import com.klaver.commons.compose.components.ardoise.ArdoiseTextField
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.data.document.export.DocumentExportFormat
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.shared.model.NotePage

/** The size of [bytes] as the phone says it ("2.4 MB"). */
fun Context.exportSize(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)

/**
 * The screen "Export" of a document (sous-étape 15 of `feat/document-scanning`, design M6 B2), from
 * the icon "share" of the editor: a preview (first page, number of pages, "recognized text
 * included", size), the name of the file, the format (PDF | JPEG images), the quality in a menu on
 * one line (Low, Balanced, High with the size and the use of each, the one of the settings first,
 * M8 A), then "Share", "Save" (the selector of the system) and "Open with another app".
 *
 * @param firstPage the page of the preview, `null` without page
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentExportScreen(
    state: DocumentExportState,
    firstPage: NotePage?,
    images: PageImages,
    onBack: () -> Unit,
    onFileName: (String) -> Unit,
    onFormat: (DocumentExportFormat) -> Unit,
    onQuality: (DocumentExportQuality) -> Unit,
    onQualityMenu: (open: Boolean) -> Unit,
    onAction: (ExportAction) -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val spacing = ArdoiseTheme.spacing
    Column(
        Modifier.fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.export)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(CommonsR.string.back),
                    )
                }
            },
            colors = ardoiseTopAppBarColors(),
            windowInsets = WindowInsets(0),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Preview(state, firstPage, images)
            ArdoiseTextField(
                value = state.fileName,
                onValueChange = onFileName,
                label = stringResource(R.string.export_file_name),
                placeholder = DocumentExports.fileName(state.title),
                helper = exportedNames(state),
                modifier = Modifier.padding(horizontal = spacing.screen),
            )
            Column(
                Modifier.padding(horizontal = spacing.screen),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                val label = stringResource(R.string.export_format)
                Text(label, style = ArdoiseTheme.textStyles.label, color = colors.inkSecondary)
                ArdoiseSegmentedControl(
                    options =
                        listOf(
                            stringResource(R.string.document_pdf_badge),
                            stringResource(R.string.export_format_jpeg),
                        ),
                    selectedIndex = state.format.ordinal,
                    onSelect = { onFormat(DocumentExportFormat.entries[it]) },
                    label = label,
                )
            }
            QualityField(state, onQuality, onQualityMenu)
            if (state.missingFiles) {
                Text(
                    stringResource(R.string.export_missing_files),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = colors.danger,
                    modifier = Modifier.padding(horizontal = spacing.screen),
                )
            }
        }
        Actions(state, onAction)
    }
}

/** The names of the files of the export, under the field of the name. */
@Composable
private fun exportedNames(state: DocumentExportState): String {
    val name = DocumentExports.fileName(state.fileName, fallback = state.title)
    return when {
        state.format == DocumentExportFormat.PDF -> "$name.pdf"
        state.pageCount <= 1 -> "$name.jpg"
        else -> {
            val names = DocumentExports.jpegNames(name, state.pageCount)
            stringResource(R.string.export_jpeg_names, names.first(), names.last())
        }
    }
}

@Composable
private fun Preview(state: DocumentExportState, firstPage: NotePage?, images: PageImages) {
    val colors = ArdoiseTheme.colors
    val spacing = ArdoiseTheme.spacing
    val context = LocalContext.current
    Row(
        Modifier.padding(horizontal = spacing.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(ArdoiseTheme.radius.lg))
            .background(colors.surface)
            .padding(spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        val ink = documentInk(null)
        if (firstPage != null) {
            PageSheet(
                page = firstPage,
                image = images.image(firstPage),
                maxSide = PREVIEW_SIDE,
                ink = ink,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(52.dp).aspectRatio(210f / 297f),
                images = images,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                state.title.ifBlank { stringResource(R.string.new_document) },
                style = ArdoiseTheme.textStyles.body,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val pages =
                pluralStringResource(R.plurals.pages_count, state.pageCount, state.pageCount)
            Text(
                if (state.textIncluded) stringResource(R.string.export_text_included, pages)
                else pages,
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
            )
            Text(
                state.size?.let { stringResource(R.string.export_size, context.exportSize(it)) }
                    ?: stringResource(R.string.export_size_unknown),
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
            )
        }
    }
}

/**
 * The quality on one line ("Balanced · ≈ 2.4 MB"); touched, the menu of the three qualities with
 * the size and the use of each (design M6 B2).
 */
@Composable
private fun QualityField(
    state: DocumentExportState,
    onQuality: (DocumentExportQuality) -> Unit,
    onMenu: (open: Boolean) -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val spacing = ArdoiseTheme.spacing
    val context = LocalContext.current
    val expanded = state.qualityMenuOpen
    val label = stringResource(R.string.export_quality)
    val shape = RoundedCornerShape(ArdoiseTheme.radius.md)
    Box(Modifier.padding(horizontal = spacing.screen)) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = ArdoiseTheme.sizes.controlLg)
                .clip(shape)
                .background(colors.surface)
                .border(
                    if (expanded) 2.dp else 1.dp,
                    if (expanded) colors.accent else colors.lineStrong,
                    shape,
                )
                .clickable(role = Role.DropdownList) { onMenu(true) }
                .semantics { contentDescription = label }
                .padding(horizontal = spacing.s4, vertical = spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = ArdoiseTheme.textStyles.caption, color = colors.inkSecondary)
                Text(
                    qualityLine(context, state.quality, state.size(state.quality)),
                    style = ArdoiseTheme.textStyles.body,
                    color = colors.ink,
                )
            }
            Icon(
                painterResource(R.drawable.expand_more),
                contentDescription = null,
                tint = colors.inkSecondary,
            )
        }
        ArdoiseDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onMenu(false) },
            modifier = Modifier.width(MENU_WIDTH),
            groups =
                listOf(
                    DocumentExportQuality.entries.map { quality ->
                        ArdoiseMenuItem(
                            label = context.getString(quality.textResId),
                            supportingText = qualitySupport(context, quality, state.size(quality)),
                            selected = quality == state.quality,
                            onClick = { onQuality(quality) },
                        )
                    }
                ),
        )
    }
}

/** "Balanced · ≈ 2.4 MB" (the size once known). */
private fun qualityLine(context: Context, quality: DocumentExportQuality, size: Long?): String {
    val name = context.getString(quality.textResId)
    return if (size == null) name
    else context.getString(R.string.export_quality_line, name, context.exportSize(size))
}

/** "≈ 0.6 MB · for e-mail", the use alone while the size is not known. */
private fun qualitySupport(context: Context, quality: DocumentExportQuality, size: Long?): String {
    val use = context.getString(quality.summaryResId)
    return if (size == null) use
    else context.getString(R.string.export_quality_menu_line, context.exportSize(size), use)
}

/**
 * "Share" (filled), "Save" (the selector of the system), "Open with another app" (design M6 B2).
 */
@Composable
private fun Actions(state: DocumentExportState, onAction: (ExportAction) -> Unit) {
    val spacing = ArdoiseTheme.spacing
    val enabled = !state.missingFiles && state.pageCount > 0
    Column(
        Modifier.fillMaxWidth()
            .background(ArdoiseTheme.colors.bg)
            .padding(horizontal = spacing.screen, vertical = spacing.s3),
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
            ArdoiseButton(
                text = stringResource(CommonsR.string.share),
                onClick = { onAction(ExportAction.SHARE) },
                icon = painterResource(R.drawable.share),
                enabled = enabled && state.busy == null,
                loading = state.busy == ExportAction.SHARE,
                modifier = Modifier.weight(1f),
                block = true,
            )
            ArdoiseButton(
                text = stringResource(R.string.export_save),
                onClick = { onAction(ExportAction.SAVE) },
                variant = ArdoiseButtonVariant.Secondary,
                icon = painterResource(R.drawable.export_folder),
                enabled = enabled && state.busy == null,
                loading = state.busy == ExportAction.SAVE,
                modifier = Modifier.weight(1f),
                block = true,
            )
        }
        if (state.canOpen) {
            ArdoiseButton(
                text = stringResource(R.string.export_open_with),
                onClick = { onAction(ExportAction.OPEN) },
                variant = ArdoiseButtonVariant.Plain,
                icon = painterResource(R.drawable.open_in_new),
                enabled = enabled && state.busy == null,
                loading = state.busy == ExportAction.OPEN,
                block = true,
            )
        }
    }
}

private const val PREVIEW_SIDE = 320

/** The menu of the quality: wide enough for "≈ 7.9 MB · All the sharpness of the scan". */
private val MENU_WIDTH = 300.dp
