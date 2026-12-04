package com.klaver.notes.desktop.editor.document

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseSectionCaption
import com.klaver.notes.desktop.ardoise.ArdoiseSegmentedControl
import com.klaver.notes.desktop.ardoise.ArdoiseTextField
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_export_confirm
import com.klaver.notes.desktop.resources.desktop_export_pdf_title
import com.klaver.notes.desktop.resources.desktop_export_searchable
import com.klaver.notes.desktop.resources.desktop_open_with_default_app
import com.klaver.notes.desktop.resources.desktop_size_kb
import com.klaver.notes.desktop.resources.desktop_size_mb
import com.klaver.notes.desktop.resources.export_file_name
import com.klaver.notes.desktop.resources.export_quality
import com.klaver.notes.desktop.resources.export_quality_balanced
import com.klaver.notes.desktop.resources.export_quality_balanced_summary
import com.klaver.notes.desktop.resources.export_quality_high
import com.klaver.notes.desktop.resources.export_quality_high_summary
import com.klaver.notes.desktop.resources.export_quality_line
import com.klaver.notes.desktop.resources.export_quality_low
import com.klaver.notes.desktop.resources.export_quality_low_summary
import com.klaver.notes.desktop.resources.export_size_unknown
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.scancore.ScanQuality
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EXPORT_DIALOG_TAG = "document-export-dialog"
const val EXPORT_QUALITY_TAG = "document-export-quality"
const val EXPORT_SIZE_TAG = "document-export-size"

/**
 * The dialog "Export as PDF" (design P5 B): the name of the file, the quality as segments Low |
 * Balanced | High (as the segments Notes | Lists | Documents), a line with what the quality chosen
 * is for, its size once measured, and that the recognized text is in the PDF. Then "Open with the
 * default app" apart, "Cancel" and "Export…", which opens the file dialog of the system.
 */
@Composable
internal fun DocumentExportDialog(
    title: String,
    request: ExportRequest,
    onQuality: (ScanQuality) -> Unit,
    onOpen: () -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    ArdoiseDialog(
        title = stringResource(Res.string.desktop_export_pdf_title),
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(Res.string.desktop_export_confirm),
        onConfirm = onExport,
        neutralLabel = stringResource(Res.string.desktop_open_with_default_app),
        onNeutral = onOpen,
        neutralIcon = NotesIcons.OpenInNew,
        // "Export…" filled, the others in ink (`.ddlg .dact` of P5 B, 21d MP3)
        confirmFilled = true,
        modifier = Modifier.width(DIALOG_WIDTH).testTag(EXPORT_DIALOG_TAG),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            // The name of the file in a field (`.fld`), shown, not changed: the file dialog of the
            // system names the file
            ArdoiseTextField(
                value = DocumentExports.pdfFileName(title),
                onValueChange = {},
                label = stringResource(Res.string.export_file_name),
                readOnly = true,
            )
            ArdoiseSectionCaption(stringResource(Res.string.export_quality))
            val label = stringResource(Res.string.export_quality)
            ArdoiseSegmentedControl(
                options = ScanQuality.entries.map { qualityLabel(it) },
                selectedIndex = ScanQuality.entries.indexOf(request.quality),
                onSelect = { onQuality(ScanQuality.entries[it]) },
                label = label,
                modifier = Modifier.testTag(EXPORT_QUALITY_TAG),
            )
            val size = request.sizes[request.quality]
            Text(
                text =
                    if (size != null) {
                        stringResource(
                            Res.string.export_quality_line,
                            qualitySummary(request.quality),
                            fileSizeText(size),
                        )
                    } else {
                        qualitySummary(request.quality) +
                            " · " +
                            stringResource(Res.string.export_size_unknown)
                    },
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
                modifier = Modifier.testTag(EXPORT_SIZE_TAG),
            )
            Text(
                text = stringResource(Res.string.desktop_export_searchable),
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
            )
        }
    }
}

/** The name of a quality of export: Low, Balanced, High (the words of Android). */
@Composable
fun qualityLabel(quality: ScanQuality): String =
    stringResource(
        when (quality) {
            ScanQuality.LOW -> Res.string.export_quality_low
            ScanQuality.BALANCED -> Res.string.export_quality_balanced
            ScanQuality.HIGH -> Res.string.export_quality_high
        }
    )

/** What a quality is for: "Light, for e-mail"… (the words of Android, M8 A). */
@Composable
internal fun qualitySummary(quality: ScanQuality): String =
    stringResource(
        when (quality) {
            ScanQuality.LOW -> Res.string.export_quality_low_summary
            ScanQuality.BALANCED -> Res.string.export_quality_balanced_summary
            ScanQuality.HIGH -> Res.string.export_quality_high_summary
        }
    )

/**
 * [bytes] as a short size, as Android writes it (`formatShortFileSize`, units of 1000): "600 kB",
 * "2.4 MB", the number as the session writes numbers ([SystemFormats.decimal]).
 */
@Composable
internal fun fileSizeText(bytes: Long): String =
    if (bytes < MEGA) {
        stringResource(Res.string.desktop_size_kb, SystemFormats.decimal(bytes / KILO, 0))
    } else {
        stringResource(
            Res.string.desktop_size_mb,
            SystemFormats.decimal(bytes / MEGA, if (bytes < TEN_MEGA) 1 else 0),
        )
    }

private const val KILO = 1_000.0
private const val MEGA = 1_000_000.0
private const val TEN_MEGA = 10_000_000.0
/** The dialog 520 wide (`.ddlg`). */
private val DIALOG_WIDTH = 520.dp
