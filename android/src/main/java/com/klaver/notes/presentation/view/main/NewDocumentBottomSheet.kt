package com.klaver.notes.presentation.view.main

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import com.klaver.notes.R
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.view.note.action.Action
import com.klaver.notes.presentation.view.note.action.ActionBottomSheet

/** Where a new document starts from: the rows of the sheet "New document" (design M1, Q2). */
enum class DocumentSource {
    /** The camera (sous-étapes 10 and 11). */
    SCAN,
    /** Images of the gallery, a page per image (sous-étape 13). */
    GALLERY,
    /** A PDF file, kept as it is (sous-étape 13). */
    PDF,
}

/**
 * Sheet of the button "New document" of the tab Documents (design M1, Q2): Scanner, Images of the
 * gallery, PDF file. Each row creates the document, through [MainActivity.startNewDocument].
 */
class NewDocumentBottomSheet : ActionBottomSheet(actions) {

    override fun createHeaderView(inflater: LayoutInflater, parent: ViewGroup) =
        TextView(requireContext()).apply {
            setText(R.string.new_document)
            setTextAppearance(com.klaver.commons.R.style.TextAppearance_Ardoise_Title)
            setPadding(16.dp, 0, 16.dp, 8.dp)
        }

    companion object {
        const val TAG = "NewDocumentBottomSheet"

        private fun row(label: Int, icon: Int, summary: Int, source: DocumentSource) =
            Action(label, icon, summaryResId = summary) { sheet ->
                (sheet.activity as? MainActivity)?.startNewDocument(source)
                true
            }

        private val actions =
            listOf(
                row(
                    R.string.new_document_scan,
                    R.drawable.photo_camera,
                    R.string.new_document_scan_summary,
                    DocumentSource.SCAN,
                ),
                row(
                    R.string.new_document_images,
                    R.drawable.image,
                    R.string.new_document_images_summary,
                    DocumentSource.GALLERY,
                ),
                row(
                    R.string.new_document_pdf,
                    R.drawable.picture_as_pdf,
                    R.string.new_document_pdf_summary,
                    DocumentSource.PDF,
                ),
            )
    }
}
