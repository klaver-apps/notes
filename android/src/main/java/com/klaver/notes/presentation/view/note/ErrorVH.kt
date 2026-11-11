package com.klaver.notes.presentation.view.note

import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.databinding.ErrorBinding
import com.klaver.notes.utils.FileError

class ErrorVH(private val binding: ErrorBinding) : RecyclerView.ViewHolder(binding.root) {

    fun bind(error: FileError) {
        binding.Name.text = error.name
        binding.Description.text = error.description
    }
}
