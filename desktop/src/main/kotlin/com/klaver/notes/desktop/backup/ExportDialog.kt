package com.klaver.notes.desktop.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseRadioRow
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_export
import com.klaver.notes.desktop.resources.desktop_document_pdfs_not_made
import com.klaver.notes.desktop.resources.desktop_export_failed
import com.klaver.notes.desktop.resources.exported_notes
import com.klaver.notes.desktop.resources.note
import com.klaver.notes.desktop.settings.LocalBackups
import com.klaver.notes.shared.model.Note
import java.io.File
import java.io.IOException
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Tag of the choices of the dialog of the export, followed by the name of the format. */
const val EXPORT_FORMAT_TAG = "export-format-"

/**
 * "Export…" of the selection or of the note of the editor, as Notes Android: the choice of the
 * format, then of the file (one note) or of the folder (several notes, one file each). Nothing is
 * shown without the backups of the app ([LocalBackups]).
 */
@Composable
fun ExportNotesDialog(model: MainModel, notes: List<Note>, onDismiss: () -> Unit) {
    val backups = LocalBackups.current
    if (backups == null || notes.isEmpty()) return
    val picker = LocalFilePicker.current
    val title = stringResource(Res.string.action_export).trimEnd('…', '.', ' ')
    ArdoiseDialog(title = title, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.selectableGroup()) {
            ExportFormat.entries.forEach { format ->
                ArdoiseRadioRow(
                    // The names of the formats, as Android shows them
                    text = format.name,
                    selected = false,
                    onClick = {
                        onDismiss()
                        model.launch { exportNotes(model, backups, picker, notes, format, title) }
                    },
                    modifier = Modifier.testTag(EXPORT_FORMAT_TAG + format.name),
                )
            }
        }
    }
}

/** Asks where, then writes the notes; nothing if the dialog of the files is cancelled. */
suspend fun exportNotes(
    model: MainModel,
    backups: BackupService,
    picker: FilePicker,
    notes: List<Note>,
    format: ExportFormat,
    title: String,
) {
    val untitled = getString(Res.string.note)
    try {
        // What "Open" of the message opens (B1 of 21f): the file, or the folder of several
        val target: File
        val result =
            if (notes.size == 1) {
                // A document alone: its PDF goes beside the file chosen, in its folder (D29)
                val suggested = NoteExport.fileName(notes.single(), format, untitled)
                val file = picker.saveFile(title, suggested) ?: return
                target = file
                backups.exportNote(notes.single(), format, file)
            } else {
                val folder = picker.chooseFolder(title) ?: return
                target = folder
                backups.exportNotes(notes, format, folder, untitled)
            }
        val written = result.files
        model.showExported(
            getPluralString(Res.plurals.exported_notes, written, written.toString()),
            target,
        )
        if (result.pdfsMissing > 0) {
            model.showMessage(
                FeedbackKind.TEXT,
                getPluralString(
                    Res.plurals.desktop_document_pdfs_not_made,
                    result.pdfsMissing,
                    result.pdfsMissing,
                ),
            )
        }
    } catch (e: IOException) {
        AppLog.warning("Export des notes impossible : ${e.message}")
        model.showMessage(FeedbackKind.TEXT, getString(Res.string.desktop_export_failed))
    }
}
