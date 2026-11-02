package com.philkes.notallyx.presentation.view.note.action

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.children
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.presentation.activity.note.NoteActionHandler
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.extractColor
import com.philkes.notallyx.presentation.getColorFromAttr
import com.philkes.notallyx.presentation.getContrastFontColor
import com.philkes.notallyx.presentation.viewmodel.edit.NoteModel
import com.philkes.notallyx.presentation.viewmodel.preference.EditAction
import com.philkes.notallyx.presentation.withAlpha

/**
 * "More options" sheet of the editor: a row of colors followed by all the note actions in fixed
 * groups (independent of the actions configured in the top bar, so that they are easy to find).
 */
open class MoreNoteBottomSheet(
    private val model: NoteModel,
    private val actionHandler: NoteActionHandler,
    extraActions: List<Action> = listOf(),
) : ActionBottomSheet(createActions(model, actionHandler) + extraActions) {

    override fun createHeaderView(inflater: LayoutInflater, parent: ViewGroup): View? {
        if (model.folder == Folder.DELETED) {
            return null
        }
        val context = requireContext()
        val row =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(10.dp, 4.dp, 10.dp, 12.dp)
            }
        val predefinedColors = Color.allColorStrings()
        val colors =
            if (model.color in predefinedColors) predefinedColors
            else predefinedColors + model.color
        colors.forEach { color -> row.addView(createSwatch(color, color == model.color)) }
        // Custom colors, color management
        row.addView(
            createSwatch(null, false).apply {
                contentDescription = getString(R.string.other_colors)
                TooltipCompat.setTooltipText(this, contentDescription)
                setOnClickListener {
                    dismiss()
                    actionHandler.handleAction(EditAction.CHANGE_COLOR)
                }
            }
        )
        return HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
            // Makes sure the current color is visible
            post {
                row.children
                    .firstOrNull { it.isSelected }
                    ?.let { selected -> smoothScrollTo(selected.left - width / 2, 0) }
            }
        }
    }

    /** @param color the color to apply, or null for the "other colors" swatch. */
    private fun createSwatch(color: String?, isSelected: Boolean): View {
        val context = requireContext()
        val fillColor =
            when (color) {
                null,
                BaseNote.COLOR_DEFAULT ->
                    context.getColorFromAttr(
                        com.google.android.material.R.attr.colorSurfaceContainerHighest
                    )
                else -> context.extractColor(color)
            }
        val onSurface = context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface)
        val primary = context.getColorFromAttr(androidx.appcompat.R.attr.colorPrimary)
        val shape = ShapeAppearanceModel.builder().setAllCornerSizes(SWATCH_SIZE.dp / 2f).build()
        return FrameLayout(context).apply {
            layoutParams =
                LinearLayout.LayoutParams(SWATCH_SIZE.dp, SWATCH_SIZE.dp).apply {
                    setMargins(4.dp, 0, 4.dp, 0)
                }
            background =
                MaterialShapeDrawable(shape).apply {
                    this.fillColor = ColorStateList.valueOf(fillColor)
                    strokeWidth = if (isSelected) 2.dp.toFloat() else 1.dp.toFloat()
                    strokeColor =
                        ColorStateList.valueOf(
                            if (isSelected) primary else onSurface.withAlpha(0.18f)
                        )
                }
            val iconResId =
                when {
                    color == null -> R.drawable.change_color
                    isSelected -> R.drawable.check
                    else -> null
                }
            iconResId?.let {
                addView(
                    ImageView(context).apply {
                        setImageResource(it)
                        imageTintList =
                            ColorStateList.valueOf(context.getContrastFontColor(fillColor))
                        layoutParams =
                            FrameLayout.LayoutParams(20.dp, 20.dp).apply {
                                gravity = Gravity.CENTER
                            }
                    }
                )
            }
            if (color != null) {
                contentDescription =
                    if (color == BaseNote.COLOR_DEFAULT) getString(R.string.default_color)
                    else Color.entries.find { it.toColorString() == color }?.name ?: color
                isSelected.let { selected -> this.isSelected = selected }
                setOnClickListener {
                    actionHandler.applyColor(color)
                    dismiss()
                }
            }
            isClickable = true
            isFocusable = true
        }
    }

    companion object {
        const val TAG = "MoreNoteBottomSheet"
        private const val SWATCH_SIZE = 36

        internal fun createActions(
            model: NoteModel,
            actionHandler: NoteActionHandler,
        ): List<Action> {
            val groups =
                listOf(
                    listOf(EditAction.SEARCH, EditAction.TOGGLE_VIEW_MODE, EditAction.CONVERT),
                    listOf(EditAction.PIN, EditAction.REMINDERS, EditAction.LABELS),
                    listOf(
                        EditAction.DUPLICATE,
                        EditAction.SHARE,
                        EditAction.EXPORT,
                        EditAction.PIN_TO_STATUS,
                    ),
                    if (model.folder == Folder.DELETED) {
                        listOf(EditAction.RESTORE, EditAction.DELETE_FOREVER)
                    } else {
                        listOf(EditAction.ARCHIVE, EditAction.DELETE)
                    },
                )
            return groups.flatMapIndexed { groupIndex, group ->
                group.mapIndexed { index, editAction ->
                    val (title, icon) =
                        editAction.getTitleAndIcon(
                            model.pinned,
                            model.viewMode.value,
                            model.folder,
                            model.type,
                            model.isPinnedToStatus,
                        )
                    Action(
                        title,
                        icon,
                        showDividerAbove = groupIndex > 0 && index == 0,
                        isDanger =
                            editAction == EditAction.DELETE ||
                                editAction == EditAction.DELETE_FOREVER,
                    ) { _ ->
                        actionHandler.handleAction(editAction)
                        true
                    }
                }
            }
        }
    }
}
