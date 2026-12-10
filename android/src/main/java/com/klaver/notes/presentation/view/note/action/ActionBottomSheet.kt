package com.klaver.notes.presentation.view.note.action

import android.app.Dialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.core.widget.TextViewCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetBehavior.BottomSheetCallback
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.bottomsheet.BottomSheetDragHandleView
import com.klaver.notes.databinding.BottomSheetActionBinding
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.isLightColor
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.presentation.setLightStatusAndNavBar

/**
 * Helper to create [BottomSheetDialogFragment] to display actions.
 *
 * The system recreates a sheet left open (rotation, theme, size of the window, death of the app)
 * with its constructor without arguments: a sheet whose rows or color depend on its activity gives
 * them with [actions] and [color], read when its view is created, not with this constructor.
 */
open class ActionBottomSheet(
    private val actions: Collection<Action> = listOf(),
    @ColorInt private val color: Int? = null,
) : BottomSheetDialogFragment() {

    /** The rows of the sheet, read when its view is created. */
    protected open fun actions(): Collection<Action> = actions

    /** Color of the sheet, `null` for the one of the theme. */
    @ColorInt protected open fun color(): Int? = color

    lateinit var layout: LinearLayout
    lateinit var inflater: LayoutInflater

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        this.inflater = inflater
        val scrollView =
            NestedScrollView(requireContext()).apply {
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                isFillViewport = true
            }
        layout =
            LinearLayout(context).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
                orientation = LinearLayout.VERTICAL
                setPadding(8.dp, 0, 8.dp, 8.dp)
            }
        scrollView.addView(layout)
        // M3 drag handle
        layout.addView(
            BottomSheetDragHandleView(requireContext()).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
            }
        )
        createHeaderView(inflater, layout)?.let { layout.addView(it) }
        val dangerColor = requireContext().getColorFromAttr(androidx.appcompat.R.attr.colorError)
        actions().forEach { action ->
            if (action.showDividerAbove) {
                val divider =
                    View(context).apply {
                        layoutParams =
                            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                                .apply { setMargins(8.dp, 4.dp, 8.dp, 8.dp) }
                        setBackgroundColor(
                            context.getColorFromAttr(
                                com.google.android.material.R.attr.colorOutlineVariant
                            )
                        )
                    }
                layout.addView(divider)
            }
            val textView =
                BottomSheetActionBinding.inflate(inflater, layout, false).root.apply {
                    val label = action.label ?: getString(action.labelResId!!)
                    text = action.summaryResId?.let { withSummary(label, getString(it)) } ?: label
                    val drawable =
                        action.drawableResId?.let { ContextCompat.getDrawable(context, it) }
                    setCompoundDrawablesWithIntrinsicBounds(drawable, null, null, null)
                    setOnClickListener {
                        if (action.callback(this@ActionBottomSheet)) {
                            dismiss()
                        }
                    }
                    isSelected = action.isSelected
                    if (action.isDanger) {
                        setTextColor(dangerColor)
                        TextViewCompat.setCompoundDrawableTintList(
                            this,
                            ColorStateList.valueOf(dangerColor),
                        )
                    }
                }
            layout.addView(textView)
        }

        // The sheet itself is painted in onStart(): its rounded top and the area behind the
        // navigation bar take the color too
        color()?.let { layout.setControlsContrastColorForAllViews(it, overwriteBackground = false) }
        return scrollView
    }

    override fun onStart() {
        super.onStart()
        color()?.let { (dialog as? BottomSheetDialog)?.setSheetColor(it) }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog =
            // Thème de feuille de Commons (bottomSheetDialogTheme d'AppTheme.Ardoise)
            BottomSheetDialog(requireContext()).apply {
                window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            }
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let {
                bottomSheet ->
                BottomSheetBehavior.from(bottomSheet).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    isHideable = true
                    // Disable dragging changes to allow nested scroll
                    setBottomSheetCallback(
                        object : BottomSheetCallback() {
                            override fun onStateChanged(bottomSheet: View, newState: Int) {
                                if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                                    dismiss()
                                }
                            }

                            override fun onSlide(bottomSheet: View, slideOffset: Float) {}
                        }
                    )
                }
            }
        }
        return dialog
    }

    /** [label] above [summary], smaller and in the secondary color of the text. */
    private fun withSummary(label: String, summary: String): CharSequence =
        SpannableStringBuilder(label).apply {
            append("\n")
            val start = length
            append(summary)
            setSpan(RelativeSizeSpan(SUMMARY_SIZE), start, length, SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(
                ForegroundColorSpan(
                    requireContext()
                        .getColorFromAttr(com.google.android.material.R.attr.colorOnSurfaceVariant)
                ),
                start,
                length,
                SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }

    /** Optional view displayed at the top of the sheet, below the drag handle. */
    protected open fun createHeaderView(inflater: LayoutInflater, parent: ViewGroup): View? = null

    fun hide() {
        (dialog as? BottomSheetDialog)?.behavior?.state = STATE_HIDDEN
    }

    override fun dismiss() {
        if (isAdded) {
            super.dismiss()
        }
    }

    private companion object {
        /** Size of the summary of an action, relative to its label. */
        const val SUMMARY_SIZE = 0.86f
    }
}

/**
 * Paints the sheet of this dialog with [color], e.g. the one of the note: the container, which has
 * the rounded top and goes behind the navigation bar, not only its content.
 */
fun BottomSheetDialog.setSheetColor(@ColorInt color: Int) {
    findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.backgroundTintList =
        ColorStateList.valueOf(color)
    window?.setLightStatusAndNavBar(color.isLightColor())
}

data class Action(
    val labelResId: Int,
    val drawableResId: Int? = null,
    /** A line below the label, that tells more of the action. */
    val summaryResId: Int? = null,
    val label: String? = null,
    val showDividerAbove: Boolean = false,
    val isSelected: Boolean = false,
    /** Destructive action, displayed with the error color. */
    val isDanger: Boolean = false,
    /**
     * On click callback.
     *
     * @returns whether or not the BottomSheet should be hidden
     */
    val callback: (actionBottomSheet: ActionBottomSheet) -> Boolean,
)
