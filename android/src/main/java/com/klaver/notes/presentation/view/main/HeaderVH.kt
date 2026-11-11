package com.klaver.notes.presentation.view.main

import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.klaver.notes.data.model.Header
import com.klaver.notes.databinding.RecyclerHeaderBinding
import com.klaver.notes.presentation.dp

class HeaderVH(private val binding: RecyclerHeaderBinding) : RecyclerView.ViewHolder(binding.root) {

    init {
        val params = binding.root.layoutParams
        if (params is StaggeredGridLayoutManager.LayoutParams) {
            params.isFullSpan = true
        }
    }

    fun bind(header: Header) {
        binding.root.apply {
            text = header.label
            val icon =
                header.iconResId
                    .takeIf { it != 0 }
                    ?.let { ContextCompat.getDrawable(context, it)?.mutate() }
                    ?.apply {
                        setBounds(0, 0, ICON_SIZE.dp, ICON_SIZE.dp)
                        setTint(currentTextColor)
                    }
            setCompoundDrawablesRelative(icon, null, null, null)
            compoundDrawablePadding = 6.dp
        }
    }

    companion object {
        private const val ICON_SIZE = 16
    }
}
