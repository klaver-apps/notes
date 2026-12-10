package com.klaver.notes.presentation.view.note.action

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import com.klaver.notes.R
import com.klaver.notes.presentation.activity.note.EditDocumentActivity
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.view.main.DocumentSource

/**
 * Sheet "Add pages" of the editor of a document (design M5 E), opened by "add" of its bottom bar
 * and by "Add pages" under its pages: Scan, Images of the gallery, PDF file. Each row goes to
 * [EditDocumentActivity.addPages].
 */
class AddPagesBottomSheet : EditorActionBottomSheet() {

    override fun actions() = rows

    override fun color() = noteColor

    override fun createHeaderView(inflater: LayoutInflater, parent: ViewGroup) =
        TextView(requireContext()).apply {
            setText(R.string.add_pages)
            setTextAppearance(com.klaver.commons.R.style.TextAppearance_Ardoise_Title)
            setPadding(16.dp, 0, 16.dp, 8.dp)
        }

    companion object {
        const val TAG = "AddPagesBottomSheet"

        private fun row(label: Int, icon: Int, summary: Int, source: DocumentSource) =
            Action(label, icon, summaryResId = summary) { sheet ->
                (sheet.activity as? EditDocumentActivity)?.addPages(source)
                true
            }

        private val rows =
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
