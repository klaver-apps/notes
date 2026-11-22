package com.klaver.notes.presentation.viewmodel

import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.utils.MIME_TYPE_JSON

enum class ExportMimeType(val mimeType: String, val fileExtension: String) {
    TXT("text/plain", "txt"),
    MD("text/markdown", "md"),
    PDF("application/pdf", "pdf"),
    JSON(MIME_TYPE_JSON, "json"),
    HTML("text/html", "html");

    /**
     * Whether the export of [notes] in this format goes to a folder chosen, not to a file: several
     * notes, or a document in a text format, whose PDF goes beside its file (D29). The PDF of one
     * document is a file, as the PDF of one note.
     */
    fun needsFolder(notes: Collection<BaseNote>): Boolean =
        notes.size != 1 || (this != PDF && notes.first().type == Type.DOCUMENT)
}
