package com.philkes.notallyx.presentation.activity.main.fragment.settings

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.philkes.notallyx.databinding.PopupChoiceItemBinding
import com.philkes.notallyx.databinding.PreferenceBinding
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.getColorFromAttr

/** Option of a [showChoicePopup] menu, with an optional explanation below its label. */
data class Choice(val label: String, val description: String? = null)

/**
 * Preference with mutually exclusive values: the current value is displayed below the title, and
 * tapping the row opens a menu anchored to it (no dialog: the rest of the screen stays visible).
 */
fun PreferenceBinding.setupChoice(
    title: String,
    choices: List<Choice>,
    checkedIndex: Int,
    footer: String? = null,
    enabled: Boolean = true,
    onSelect: (index: Int) -> Unit,
) {
    Title.text = title
    // The current value is displayed at the end of the row, with ▾
    Value.isVisible = false
    TrailingValue.text = choices.getOrNull(checkedIndex)?.label?.removeSuffix("…") ?: ""
    TrailingValue.isVisible = true
    root.isEnabled = enabled
    root.alpha = if (enabled) 1f else 0.38f
    root.setOnClickListener { showChoicePopup(root, choices, checkedIndex, footer, onSelect) }
}

/** Anchored menu of mutually exclusive [choices], the [checkedIndex] one has a check mark. */
fun showChoicePopup(
    anchor: View,
    choices: List<Choice>,
    checkedIndex: Int,
    footer: String? = null,
    onSelect: (index: Int) -> Unit,
) {
    val context = anchor.context
    val popup =
        ListPopupWindow(context, null, androidx.appcompat.R.attr.listPopupWindowStyle).apply {
            anchorView = anchor
            isModal = true
            width = POPUP_WIDTH.dp
            // Aligned with the end of the row
            horizontalOffset = (anchor.width - POPUP_WIDTH.dp - 8.dp).coerceAtLeast(0)
        }
    popup.setAdapter(
        object : BaseAdapter() {
            override fun getCount() = choices.size

            override fun getItem(position: Int) = choices[position]

            override fun getItemId(position: Int) = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val binding =
                    convertView?.let { PopupChoiceItemBinding.bind(it) }
                        ?: PopupChoiceItemBinding.inflate(
                            LayoutInflater.from(parent.context),
                            parent,
                            false,
                        )
                val choice = choices[position]
                binding.Label.text = choice.label
                binding.Description.text = choice.description
                binding.Description.isVisible = choice.description != null
                binding.Check.isInvisible = position != checkedIndex
                binding.root.isSelected = position == checkedIndex
                return binding.root
            }
        }
    )
    footer?.let { text ->
        popup.setPromptView(
            TextView(context).apply {
                this.text = text
                setTextAppearance(
                    com.google.android.material.R.style.TextAppearance_Material3_BodySmall
                )
                setTextColor(
                    context.getColorFromAttr(
                        com.google.android.material.R.attr.colorOnSurfaceVariant
                    )
                )
                setPadding(44.dp, 8.dp, 20.dp, 12.dp)
            }
        )
        popup.promptPosition = ListPopupWindow.POSITION_PROMPT_BELOW
    }
    popup.setOnItemClickListener { _, _, position, _ ->
        popup.dismiss()
        if (position != checkedIndex) {
            onSelect(position)
        }
    }
    popup.show()
}

private const val POPUP_WIDTH = 296
