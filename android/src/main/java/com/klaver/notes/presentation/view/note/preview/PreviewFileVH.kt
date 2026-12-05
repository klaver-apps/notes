package com.klaver.notes.presentation.view.note.preview

import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.R
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.databinding.RecyclerPreviewFileBinding
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.utils.MIME_TYPE_ZIP

class PreviewFileVH(
    private val binding: RecyclerPreviewFileBinding,
    onClick: (position: Int) -> Unit,
    onLongClick: (position: Int) -> Boolean,
) : RecyclerView.ViewHolder(binding.root) {

    init {
        binding.FileName.apply {
            setOnClickListener { onClick(absoluteAdapterPosition) }
            setOnLongClickListener { onLongClick(absoluteAdapterPosition) }
        }
    }

    fun bind(fileAttachment: FileAttachment, color: Int?) {
        binding.FileName.apply {
            text = fileAttachment.originalName
            setChipIconResource(getIconForMimeType(fileAttachment.mimeType))
            color?.let { setControlsContrastColorForAllViews(it) }
        }
    }

    private fun getIconForMimeType(mimeType: String): Int {
        return when {
            mimeType.startsWith("image/") -> R.drawable.add_images
            mimeType.startsWith("video/") -> R.drawable.video
            mimeType.startsWith("audio/") -> R.drawable.record_audio
            mimeType.startsWith(MIME_TYPE_ZIP) -> R.drawable.archive
            // The icon of the PDFs of the tab Documents: it opens in the viewer of Notes (A26)
            mimeType.equals("application/pdf", ignoreCase = true) -> R.drawable.picture_as_pdf
            else -> R.drawable.text_file
        }
    }
}
