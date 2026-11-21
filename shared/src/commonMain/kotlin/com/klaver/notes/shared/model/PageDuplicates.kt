package com.klaver.notes.shared.model

import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonArray

/**
 * The pages of two documents in the check for duplicates of a restore or an import (Android
 * `DuplicateNotes`, Linux app `NoteDuplicates`), the same on both apps.
 *
 * Two documents are duplicates if, besides all that is compared for a note, they have the same
 * pages in the same order: the same kind, number of pages and settings, the same files (original,
 * processed page: by their content, their names change at each restore) and the same text read from
 * each page, whether it is to read again or not. The identities of the pages, the names of their
 * files and the details of the files of their texts (date, engine, place of the words) are left
 * out. When in doubt (a file missing), they are not duplicates.
 */
object PageDuplicates {
    /**
     * What [pages] are, without the names of their files, for the key of the contents of the check:
     * [size] is the size of the file of that kind and name, -1 if there is none.
     */
    fun key(pages: List<NotePage>, size: (AttachmentKind, String) -> Long): String =
        buildJsonArray {
            for (page in pages) {
                addJsonArray {
                    add(page.kind.name)
                    add(page.pageCount)
                    add(
                        page.settings?.let {
                            JsonPrimitive(
                                SyncFormat.json.encodeToString(PageSettings.serializer(), it)
                            )
                        } ?: JsonNull
                    )
                    val original = page.original
                    if (original == null) add(JsonNull)
                    else
                        addJsonArray {
                            add(original.originalName)
                            add(original.mimeType)
                            add(size(page.originalKind, original.localName))
                        }
                    add(page.processed?.let { size(AttachmentKind.IMAGE, it) })
                    add(page.text != null)
                    add(page.needsText)
                }
            }
        }
        .toString()

    /**
     * Whether the pages [a] and [b], with the same [key], have the same files and the same texts.
     * [sameFile] tells whether two files of that kind have the same content (`false` if one is
     * missing); [texts] reads the text of each page ([textsByPage]).
     */
    fun sameFiles(
        a: List<NotePage>,
        b: List<NotePage>,
        sameFile: (AttachmentKind, String, String) -> Boolean,
        texts: (List<NotePage>) -> List<String>,
    ): Boolean {
        if (a.size != b.size) return false
        for (index in a.indices) {
            val one = a[index]
            val other = b[index]
            if (one.kind != other.kind) return false
            if (
                !same(
                    one.originalKind,
                    one.original?.localName,
                    other.original?.localName,
                    sameFile,
                )
            )
                return false
            if (!same(AttachmentKind.IMAGE, one.processed, other.processed, sameFile)) return false
        }
        return a.isEmpty() || texts(a) == texts(b)
    }

    private fun same(
        kind: AttachmentKind,
        one: String?,
        other: String?,
        sameFile: (AttachmentKind, String, String) -> Boolean,
    ): Boolean =
        when {
            one == null || other == null -> one == other
            else -> sameFile(kind, one, other)
        }

    private val NotePage.originalKind: AttachmentKind
        get() = if (kind == NotePageKind.PDF) AttachmentKind.FILE else AttachmentKind.IMAGE
}
