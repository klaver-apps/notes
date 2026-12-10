package com.klaver.notes.data.document.imports

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.klaver.notes.utils.getMimeType
import java.io.InputStream

/*
 * The files that come into a document from outside (sous-étape 13 of archive/document-scanning, D7):
 * images of the gallery, PDFs, and what another app shares to Notes (`SEND`, `SEND_MULTIPLE`). The
 * files are picked by the selectors of the system (no permission of the storage) and copied among
 * the attachments of Notes (D16); an image is processed as a photo of the camera, a PDF kept as it
 * is (D4).
 */

/** What a file becomes in a document. */
enum class ImportKind {
    /** A page, processed as a photo of the camera (detection, crop). */
    IMAGE,
    /** An imported PDF, one block of pages kept as it is (D4, Q5). */
    PDF,
}

/**
 * The kind of a file of the type [mimeType] in a document, `null` when a document can't take it.
 */
fun importKindOf(mimeType: String?): ImportKind? {
    val type = mimeType?.substringBefore(';')?.trim()?.lowercase() ?: return null
    return when {
        type == MIME_PDF -> ImportKind.PDF
        // A drawing of vectors is no page of paper (and nothing decodes it)
        type.startsWith("image/") && type != "image/svg+xml" -> ImportKind.IMAGE
        else -> null
    }
}

/** A file to import: [open] gives its bytes (`null` when it can't be read any more). */
class ImportFile(
    val kind: ImportKind,
    val mimeType: String,
    /** The name the user knows it by, `null` when unknown. */
    val name: String?,
    val open: () -> InputStream?,
)

/** A file shared to the app or picked, with what it becomes. */
data class ImportSource(val uri: Uri, val kind: ImportKind, val mimeType: String)

/**
 * The files shared to the app by [this] intent (`SEND`: [Intent.EXTRA_STREAM] alone,
 * `SEND_MULTIPLE`: a list), in their order, with the number of those a document can't take (a
 * video, a text…). [mimeOf] gives the type of a file (the content resolver), the type of the intent
 * and then the name of the file being the next guesses.
 */
fun Intent.sharedFiles(mimeOf: (Uri) -> String?): SharedFiles {
    val uris =
        when (action) {
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
                    .orEmpty()
            Intent.ACTION_SEND ->
                listOfNotNull(
                    IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
                )
            else -> emptyList()
        }.distinct()
    // The type of the intent is that of each file only when it is a whole type (not "image/*")
    val intentType = type?.takeIf { !it.endsWith("/*") }
    val sources = ArrayList<ImportSource>(uris.size)
    var refused = 0
    uris.forEach { uri ->
        val mimeType =
            mimeOf(uri)
                ?: intentType
                ?: uri.lastPathSegment?.getMimeType()
                ?: type?.takeIf { it == "image/*" }
        val kind = importKindOf(mimeType)
        if (kind == null || mimeType == null) refused++
        else sources += ImportSource(uri, kind, mimeType)
    }
    return SharedFiles(sources, refused)
}

/** The files of a share a document takes, and how many it left out. */
data class SharedFiles(val sources: List<ImportSource>, val refused: Int) {
    val images: List<ImportSource>
        get() = sources.filter { it.kind == ImportKind.IMAGE }

    val pdfs: List<ImportSource>
        get() = sources.filter { it.kind == ImportKind.PDF }
}

const val MIME_PDF = "application/pdf"
