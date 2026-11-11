package com.klaver.notes.presentation.view.main.label

import android.annotation.SuppressLint
import android.view.Menu
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat
import androidx.recyclerview.widget.RecyclerView
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.databinding.RecyclerLabelBinding
import com.klaver.notes.presentation.getQuantityString

@SuppressLint("ClickableViewAccessibility")
class LabelVH(private val binding: RecyclerLabelBinding, listener: LabelListener) :
    RecyclerView.ViewHolder(binding.root) {

    private var visibleInNavigation = true

    init {
        binding.apply {
            Row.setOnClickListener { listener.onClick(absoluteAdapterPosition) }
            Row.setOnLongClickListener { _ ->
                listener.onStartDrag(this@LabelVH)
                true
            }
            MoreButton.setOnClickListener { view ->
                PopupMenu(view.context, view).apply {
                    menu.add(Menu.NONE, MENU_RENAME, 0, CommonsR.string.rename)
                    menu.add(
                        Menu.NONE,
                        MENU_VISIBILITY,
                        1,
                        if (visibleInNavigation) R.string.hide_in_navigation
                        else R.string.show_in_navigation,
                    )
                    menu.add(Menu.NONE, MENU_DELETE, 2, CommonsR.string.delete)
                    setOnMenuItemClickListener { item ->
                        when (item.itemId) {
                            MENU_RENAME -> listener.onEdit(absoluteAdapterPosition)
                            MENU_VISIBILITY -> listener.onToggleVisibility(absoluteAdapterPosition)
                            MENU_DELETE -> listener.onDelete(absoluteAdapterPosition)
                        }
                        true
                    }
                    show()
                }
            }
        }
    }

    fun bind(value: LabelData) {
        visibleInNavigation = value.visibleInNavigation
        binding.apply {
            LabelText.text = value.value
            val count = root.context.getQuantityString(R.plurals.notes_count, value.noteCount)
            LabelCount.text =
                if (value.visibleInNavigation) count
                else root.context.getString(R.string.label_hidden_in_navigation, count)
            Icon.setImageResource(
                if (value.visibleInNavigation) R.drawable.label else R.drawable.visibility_off
            )
            val alpha = if (value.visibleInNavigation) 1f else HIDDEN_ALPHA
            LabelText.alpha = alpha
            Icon.alpha = alpha
            MoreButton.contentDescription =
                root.context.getString(R.string.label_options, value.value)
            TooltipCompat.setTooltipText(MoreButton, MoreButton.contentDescription)
        }
    }

    companion object {
        private const val MENU_RENAME = 0
        private const val MENU_VISIBILITY = 1
        private const val MENU_DELETE = 2
        private const val HIDDEN_ALPHA = 0.6f
    }
}
