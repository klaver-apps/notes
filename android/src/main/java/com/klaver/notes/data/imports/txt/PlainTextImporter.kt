package com.klaver.notes.data.imports.txt

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.klaver.notes.data.imports.ExternalImporter
import com.klaver.notes.data.imports.markdown.parseBodyAndSpansFromMarkdown
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.utils.MIME_TYPE_JSON
import com.klaver.notes.utils.log
import com.klaver.notes.utils.readFileContents
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

class PlainTextImporter : ExternalImporter {

    override fun import(
        app: Application,
        source: Uri,
        destination: File,
        progress: MutableStateFlow<Progress?>?,
    ): Pair<List<BaseNote>, File?> {
        val notes = mutableListOf<BaseNote>()
        fun readTxtFiles(file: DocumentFile) {
            when {
                file.isDirectory -> {
                    file.listFiles().forEach { readTxtFiles(it) }
                }

                file.isFile -> {
                    if (file.type?.isTextMimeType == false) {
                        return
                    }
                    val fileNameWithoutExtension = file.name?.substringBeforeLast(".") ?: ""
                    var content = app.contentResolver.readFileContents(file.uri)
                    val listItems = mutableListOf<ListItem>()
                    // A file whose every line with text has a list marker is imported as a LIST
                    // If its markdown there could only be a headerline, ignore it for LISTs
                    val listContent =
                        if (file.isMarkdownFile() && content.startsWith("#")) {
                            content.lines().drop(1).joinToString("\n")
                        } else content
                    listContent.findListSyntaxRegex()?.let { listSyntaxRegex ->
                        listItems.addAll(listContent.extractListItems(listSyntaxRegex))
                        // Only markers without text: the file is kept as a text note
                        if (listItems.isNotEmpty()) content = ""
                    }
                    val timestamp = System.currentTimeMillis()

                    val (body, spans) =
                        if (file.isMarkdownFile() && listItems.isEmpty()) {
                            // Parse Markdown into body + spans, ignoring unsupported formatting
                            try {
                                parseBodyAndSpansFromMarkdown(content)
                            } catch (e: Exception) {
                                app.log(
                                    TAG,
                                    msg =
                                        "Parsing from Markdown content failed, will import as raw text. Markdown Content:\n$content",
                                    throwable = e,
                                )
                                // Fallback to plain text if parser fails
                                Pair(content, emptyList())
                            }
                        } else Pair(content, emptyList())

                    notes.add(
                        BaseNote(
                            id = 0L, // Auto-generated
                            type = if (listItems.isEmpty()) Type.NOTE else Type.LIST,
                            folder = Folder.NOTES,
                            color = BaseNote.COLOR_DEFAULT,
                            title = fileNameWithoutExtension,
                            pinned = false,
                            timestamp = timestamp,
                            modifiedTimestamp = timestamp,
                            labels = listOf(),
                            body = if (listItems.isEmpty()) body else "",
                            spans = if (listItems.isEmpty()) spans else listOf(),
                            items = listItems,
                            images = listOf(),
                            files = listOf(),
                            audios = listOf(),
                            reminders = listOf(),
                            NoteViewMode.EDIT,
                            false,
                        )
                    )
                }
            }
        }
        val file =
            if (source.pathSegments.firstOrNull() == "tree") {
                DocumentFile.fromTreeUri(app, source)
            } else DocumentFile.fromSingleUri(app, source)
        file?.let { readTxtFiles(it) }
        return Pair(notes, null)
    }

    private fun DocumentFile.isMarkdownFile(): Boolean {
        return (type?.equals(ExportMimeType.MD.mimeType, ignoreCase = true) == true) ||
            (name
                ?.substringAfterLast('.', "")
                ?.equals(ExportMimeType.MD.fileExtension, ignoreCase = true) == true)
    }

    companion object {
        private const val TAG = "PlainTextImporter"
    }
}

val APPLICATION_TEXT_MIME_TYPES =
    arrayOf(
        MIME_TYPE_JSON,
        "application/xml",
        "application/javascript",
        "application/xhtml+xml",
        "application/yaml",
    )

/** A type of file whose content is a text: `text/...`, or one of [APPLICATION_TEXT_MIME_TYPES]. */
val String.isTextMimeType: Boolean
    get() = startsWith("text/") || this in APPLICATION_TEXT_MIME_TYPES
