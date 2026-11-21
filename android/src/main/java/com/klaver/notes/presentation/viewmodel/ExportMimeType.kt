package com.klaver.notes.presentation.viewmodel

import com.klaver.notes.data.model.Type
import com.klaver.notes.utils.MIME_TYPE_JSON

enum class ExportMimeType(val mimeType: String, val fileExtension: String) {
    TXT("text/plain", "txt"),
    MD("text/markdown", "md"),
    PDF("application/pdf", "pdf"),
    JSON(MIME_TYPE_JSON, "json"),
    HTML("text/html", "html");

    companion object {
        /**
         * The formats offered to export notes of [types]. No PDF when a document is among them: the
         * PDF of a note is its page printed, while the PDF of a document is made of its pages, by
         * the sous-étape 15; until then, never a PDF that is not the document.
         */
        fun offeredFor(types: Collection<Type>): List<ExportMimeType> =
            if (Type.DOCUMENT in types) entries - PDF else entries
    }
}
