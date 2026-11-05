package com.klaver.notes.presentation.view.note.image

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.databinding.RecyclerImageBinding
import com.klaver.notes.utils.attachmentFileOrNull
import java.io.File

class ImageAdapter(private val mediaRoot: File?, val items: ArrayList<FileAttachment>) :
    RecyclerView.Adapter<ImageVH>() {

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ImageVH, position: Int) {
        val image = items[position]
        val file = mediaRoot?.attachmentFileOrNull(image.localName)
        holder.bind(file)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageVH {
        val inflater = LayoutInflater.from(parent.context)
        val binding = RecyclerImageBinding.inflate(inflater, parent, false)
        return ImageVH(binding)
    }
}
