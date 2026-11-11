package com.klaver.notes.presentation.view.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.ColorString
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.view.misc.bindColorSwatches
import com.klaver.notes.presentation.view.note.action.ActionBottomSheet

/**
 * Color picker of the selection mode of the overview: the same row of swatches as in the editor,
 * applied to all selected notes. "Other colors…" opens the full color dialog (custom colors).
 */
class ColorBottomSheet(
    private val currentColor: ColorString? = null,
    private val onColorSelected: ((ColorString) -> Unit)? = null,
    private val onOtherColors: (() -> Unit)? = null,
) : ActionBottomSheet(listOf()) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The callbacks can't be restored after the Activity was recreated
        if (onColorSelected == null) dismiss()
    }

    override fun createHeaderView(inflater: LayoutInflater, parent: ViewGroup): View {
        val context = requireContext()
        val header = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        header.addView(
            TextView(context).apply {
                setText(CommonsR.string.change_color)
                setTextAppearance(
                    com.google.android.material.R.style.TextAppearance_Material3_TitleMedium
                )
                setTextColor(
                    context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface)
                )
                setPadding(16.dp, 0, 16.dp, 8.dp)
            }
        )
        val row =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(10.dp, 8.dp, 10.dp, 16.dp)
                bindColorSwatches(
                    currentColor,
                    context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface),
                    onColorSelected = { color ->
                        dismiss()
                        onColorSelected?.invoke(color)
                    },
                    onOtherColors = {
                        dismiss()
                        onOtherColors?.invoke()
                    },
                )
            }
        header.addView(
            HorizontalScrollView(context).apply {
                overScrollMode = View.OVER_SCROLL_NEVER
                isHorizontalScrollBarEnabled = false
                addView(row)
            }
        )
        return header
    }

    companion object {
        const val TAG = "ColorBottomSheet"
    }
}
