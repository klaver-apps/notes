package com.philkes.notallyx.presentation.view.misc

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.philkes.notallyx.R
import com.philkes.notallyx.databinding.PopupChoiceItemBinding
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.getColorFromAttr

/**
 * Menu anchored to a button (pull-down / pop-up): an optional segmented row, section headers,
 * options with a check mark on the left and dividers between groups. It closes after a choice.
 */
class AnchoredMenu(private val anchor: View, private val width: Int = DEFAULT_WIDTH) {

    private val context = anchor.context
    private val inflater = LayoutInflater.from(context)
    private val content =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 6.dp, 0, 6.dp)
        }
    private val popup =
        PopupWindow(content, width.dp, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = 8.dp.toFloat()
            isOutsideTouchable = true
            setBackgroundDrawable(
                MaterialShapeDrawable(
                        ShapeAppearanceModel.builder().setAllCornerSizes(16.dp.toFloat()).build()
                    )
                    .apply {
                        fillColor =
                            ColorStateList.valueOf(
                                context.getColorFromAttr(
                                    com.google.android.material.R.attr.colorSurfaceContainer
                                )
                            )
                    }
            )
            animationStyle = android.R.style.Animation_Dialog
        }

    /** Row of mutually exclusive options with an icon and a label (e.g. List / Grid). */
    fun segmented(
        options: List<Pair<Int, Int>>,
        selectedIndex: Int,
        onSelect: (index: Int) -> Unit,
    ): AnchoredMenu {
        val row =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(7.dp, 2.dp, 7.dp, 4.dp)
            }
        val selectedBackground =
            context.getColorFromAttr(com.google.android.material.R.attr.colorSecondaryContainer)
        val selectedForeground =
            context.getColorFromAttr(com.google.android.material.R.attr.colorOnSecondaryContainer)
        val background =
            context.getColorFromAttr(
                com.google.android.material.R.attr.colorSurfaceContainerHighest
            )
        val foreground = context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface)
        options.forEachIndexed { index, (labelResId, iconResId) ->
            val selected = index == selectedIndex
            val button =
                inflater.inflate(R.layout.anchored_menu_segment, row, false) as MaterialButton
            button.apply {
                setText(labelResId)
                setIconResource(iconResId)
                backgroundTintList =
                    ColorStateList.valueOf(if (selected) selectedBackground else background)
                val color = if (selected) selectedForeground else foreground
                setTextColor(color)
                iconTint = ColorStateList.valueOf(color)
                isSelected = selected
                setOnClickListener {
                    popup.dismiss()
                    if (!selected) onSelect(index)
                }
            }
            row.addView(button)
        }
        content.addView(row)
        return this
    }

    /** Small title of the following options ("Sort by"). */
    fun header(textResId: Int): AnchoredMenu {
        content.addView(
            TextView(context).apply {
                setText(textResId)
                setTextAppearance(
                    com.google.android.material.R.style.TextAppearance_Material3_LabelMedium
                )
                setTextColor(
                    context.getColorFromAttr(
                        com.google.android.material.R.attr.colorOnSurfaceVariant
                    )
                )
                setPadding(44.dp, 8.dp, 16.dp, 4.dp)
            }
        )
        return this
    }

    /** Option displaying a check mark when [checked]. */
    fun item(
        label: CharSequence,
        checked: Boolean,
        description: String? = null,
        onClick: () -> Unit,
    ): AnchoredMenu {
        val binding = PopupChoiceItemBinding.inflate(inflater, content, false)
        binding.apply {
            Label.text = label
            Description.text = description
            Description.isVisible = description != null
            Check.isInvisible = !checked
            root.isSelected = checked
            root.setBackgroundResource(
                context.theme
                    .obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                    .let { attributes ->
                        attributes.getResourceId(0, 0).also { attributes.recycle() }
                    }
            )
            root.setOnClickListener {
                popup.dismiss()
                if (!checked) onClick()
            }
        }
        content.addView(binding.root)
        return this
    }

    fun divider(): AnchoredMenu {
        content.addView(
            View(context).apply {
                layoutParams =
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1.dp).apply {
                        setMargins(0, 6.dp, 0, 6.dp)
                    }
                setBackgroundColor(
                    context.getColorFromAttr(com.google.android.material.R.attr.colorOutlineVariant)
                )
            }
        )
        return this
    }

    /** Aligned with the end of the [anchor], just below it. */
    fun show() {
        popup.showAsDropDown(anchor, 0, 0, Gravity.END)
    }

    companion object {
        private const val DEFAULT_WIDTH = 264
    }
}
