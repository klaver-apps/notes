package com.klaver.notes.presentation.view.note.action

import android.app.Dialog
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.annotation.ColorInt
import androidx.appcompat.widget.PopupMenu
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.klaver.commons.R as CommonsR
import com.klaver.commons.dialogs.ConfirmationDialog
import com.klaver.notes.R
import com.klaver.notes.databinding.BottomSheetLabelsBinding
import com.klaver.notes.presentation.displayEditLabelDialog
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.getSlightContrastColor
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.viewmodel.main.fragment.LabelsViewModel
import com.klaver.notes.presentation.withAlpha
import java.text.Normalizer
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.activityViewModel

/**
 * "Labels" sheet: the labels as filter chips, checked when the notes have them, and a field that
 * filters them or creates the label typed. A change applies at once to the notes, there is nothing
 * to save. A long press on a chip renames or deletes the label.
 *
 * It changes the notes of its [Target], given by its activity ([Host]): the note of the editor, or
 * the notes selected on the main screen, where a label of only some of them is "partial". Without
 * arguments, it is recreated as is after a rotation or the death of the app.
 */
class LabelsBottomSheet : BottomSheetDialogFragment() {

    /** What the sheet changes: the labels of one or several notes. */
    interface Target {
        /** Labels of each note, in their order. */
        val labelsOfNotes: List<List<String>>

        /** Applies [labels] (one list per note, in the order of [labelsOfNotes]) now. */
        fun setLabelsOfNotes(labels: List<List<String>>)

        /** Color of the sheet, the one of the note; `null` for the color of the theme. */
        @get:ColorInt val color: Int?

        /** The sheet is closed by the person (not recreated). */
        fun onClosed() {}
    }

    /** Activity that opens the sheet. */
    interface Host {
        /** `null` when there is nothing to change anymore, e.g. the selection is gone. */
        fun labelsTarget(): Target?
    }

    // Scoped to the activity: a rename or a deletion still ends if the sheet is closed meanwhile
    private val labelsModel: LabelsViewModel by activityViewModel()

    private val target: Target?
        get() = (activity as? Host)?.labelsTarget()

    private var binding: BottomSheetLabelsBinding? = null

    /**
     * Labels displayed first: those of the note when the sheet opened, then those created in it.
     * Fixed while the sheet is open, so that checking a label never moves the chips.
     */
    private lateinit var firstLabels: ArrayList<String>

    /** Every label, in their order, `null` until they are read. */
    private var allLabels: List<String>? = null

    private var keyboardShown = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        BottomSheetDialog(requireContext()).apply {
            // The field stays above the keyboard
            @Suppress("DEPRECATION")
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            behavior.apply {
                state = BottomSheetBehavior.STATE_EXPANDED
                skipCollapsed = true
                maxWidth = resources.getDimensionPixelSize(CommonsR.dimen.ardoise_reading_max_width)
            }
        }

    /** Color of the note, the sheet takes it like the other sheets of the editor. */
    private val noteColor: Int?
        get() = target?.color

    override fun onStart() {
        super.onStart()
        val color = noteColor ?: return
        (dialog as? BottomSheetDialog)?.setSheetColor(color)
        val binding = binding ?: return
        binding.root.setControlsContrastColorForAllViews(color, overwriteBackground = false)
        val ink = ColorStateList.valueOf(requireContext().getContrastFontColor(color))
        binding.QueryField.backgroundTintList =
            ColorStateList.valueOf(color.getSlightContrastColor())
        binding.SearchIcon.imageTintList = ink
        binding.ClearQuery.imageTintList = ink
        // The chips are created with the colors of the note
        render()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val binding = BottomSheetLabelsBinding.inflate(inflater, container, false)
        this.binding = binding
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val target = target
        if (target == null || target.labelsOfNotes.isEmpty()) {
            dismissAllowingStateLoss()
            return
        }
        firstLabels =
            savedInstanceState?.getStringArrayList(KEY_FIRST_LABELS)
                ?: ArrayList(target.labelsOfNotes.flatten().distinct())
        keyboardShown = savedInstanceState != null
        val binding = requireNotNull(binding)
        binding.Query.apply {
            doAfterTextChanged { render() }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    submitQuery()
                    true
                } else false
            }
        }
        binding.ClearQuery.setOnClickListener { binding.Query.text.clear() }
        binding.CreateLabel.setOnClickListener { createLabel(query()) }

        viewLifecycleOwner.repeatOnLifecycleScope {
            labelsModel.loadedLabels.collect { labels ->
                allLabels = labels?.map { it.value }
                render()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::firstLabels.isInitialized) {
            outState.putStringArrayList(KEY_FIRST_LABELS, firstLabels)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (activity?.isChangingConfigurations != true) target?.onClosed()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun query() = binding?.Query?.text?.toString()?.trim().orEmpty()

    /** Displays the labels matching the text typed, and the row to create it if none is it. */
    private fun render() {
        val binding = binding ?: return
        if (!::firstLabels.isInitialized) return
        val allLabels = allLabels ?: return
        val query = query()
        binding.ClearQuery.isVisible = binding.Query.text.isNotEmpty()

        val labelsOfNotes = target?.labelsOfNotes.orEmpty()
        // Nothing to change anymore, e.g. the selection is gone
        if (labelsOfNotes.isEmpty()) {
            dismissAllowingStateLoss()
            return
        }
        // A label of a note missing from the labels (e.g. imported) is displayed too
        val known = allLabels + labelsOfNotes.flatten().distinct().filter { it !in allLabels }
        val ordered = firstLabels.filter { it in known } + known.filter { it !in firstLabels }
        val needle = query.normalized()
        val displayed = ordered.filter { needle.isEmpty() || it.normalized().contains(needle) }

        binding.Chips.removeAllViews()
        displayed.forEach { label ->
            val count = labelsOfNotes.count { label in it }
            val state =
                when (count) {
                    labelsOfNotes.size -> State.CHECKED
                    0 -> State.UNCHECKED
                    else -> State.PARTIAL
                }
            binding.Chips.addView(createChip(label, state))
        }
        binding.Chips.isVisible = displayed.isNotEmpty()

        val exists = known.any { it.equals(query, ignoreCase = true) }
        binding.CreateLabel.apply {
            isVisible = query.isNotEmpty() && !exists
            text = getString(R.string.create_label_named, query)
        }
        binding.EmptyState.isVisible = known.isEmpty() && query.isEmpty()

        // Without any label, the only thing to do is to type the first one
        if (known.isEmpty() && !keyboardShown) {
            keyboardShown = true
            binding.Query.apply {
                requestFocus()
                post { windowInsetsController?.show(WindowInsets.Type.ime()) }
            }
        }
    }

    private fun createChip(label: String, state: State): Chip {
        val chips = requireNotNull(binding).Chips
        val chip = layoutInflater.inflate(R.layout.filter_chip, chips, false) as Chip
        return chip.apply {
            text = label
            isChecked = state == State.CHECKED
            noteColor?.let { setNoteColor(it) }
            // Partial: a "−" instead of the check mark; touching it gives the label to every note
            setPartial(state == State.PARTIAL)
            setOnCheckedChangeListener { view, isChecked ->
                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                setPartial(false)
                setLabelChecked(label, isChecked)
            }
            setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showLabelOptions(view, label)
                true
            }
            // TalkBack says what the long press does
            ViewCompat.setAccessibilityDelegate(
                this,
                object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: AccessibilityNodeInfoCompat,
                    ) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.addAction(
                            AccessibilityActionCompat(
                                AccessibilityNodeInfoCompat.ACTION_LONG_CLICK,
                                getString(R.string.label_options, label),
                            )
                        )
                    }
                },
            )
        }
    }

    private fun Chip.setPartial(partial: Boolean) {
        if (partial) setChipIconResource(CommonsR.drawable.ardoise_ic_remove)
        isChipIconVisible = partial
        stateDescription = if (partial) getString(R.string.label_partial) else null
    }

    /** Checked chips stand out from the others on the color of the note. */
    private fun Chip.setNoteColor(@ColorInt color: Int) {
        val ink = requireContext().getContrastFontColor(color)
        val checkedState = intArrayOf(android.R.attr.state_checked)
        setTextColor(ink)
        checkedIconTint = ColorStateList.valueOf(ink)
        chipIconTint = ColorStateList.valueOf(ink)
        chipBackgroundColor =
            ColorStateList(
                arrayOf(checkedState, intArrayOf()),
                intArrayOf(
                    ColorUtils.compositeColors(ink.withAlpha(0.22f), color),
                    color.getSlightContrastColor(),
                ),
            )
        chipStrokeColor =
            ColorStateList(
                arrayOf(checkedState, intArrayOf()),
                intArrayOf(Color.TRANSPARENT, ink.withAlpha(0.3f)),
            )
    }

    /** Gives [label] to every note when [checked], removes it from every note otherwise. */
    private fun setLabelChecked(label: String, checked: Boolean) = updateLabels { labels ->
        if (checked) {
            if (label in labels) labels else labels + label
        } else labels - label
    }

    /** Applies [change] to the labels of each note now. */
    private fun updateLabels(change: (List<String>) -> List<String>) {
        val target = target
        val before = target?.labelsOfNotes.orEmpty()
        if (target == null || before.isEmpty()) {
            dismissAllowingStateLoss()
            return
        }
        val after = before.map(change)
        if (after != before) target.setLabelsOfNotes(after)
    }

    /** Enter: checks the label typed if it exists, creates it otherwise. */
    private fun submitQuery() {
        val query = query()
        if (query.isEmpty()) return
        val existing = allLabels.orEmpty().firstOrNull { it.equals(query, ignoreCase = true) }
        if (existing != null) {
            setLabelChecked(existing, true)
            binding?.Query?.text?.clear()
        } else createLabel(query)
    }

    private fun createLabel(value: String) {
        if (value.isEmpty()) return
        labelsModel.insertLabel(value) { success ->
            if (!success) {
                context?.showToast(R.string.label_exists)
                return@insertLabel
            }
            if (value !in firstLabels) firstLabels.add(value)
            setLabelChecked(value, true)
            binding?.Query?.text?.clear()
        }
    }

    private fun showLabelOptions(anchor: View, label: String) {
        PopupMenu(anchor.context, anchor).apply {
            menu.add(Menu.NONE, MENU_RENAME, 0, CommonsR.string.rename)
            menu.add(Menu.NONE, MENU_DELETE, 1, R.string.delete_ellipsis)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_RENAME -> renameLabel(label)
                    MENU_DELETE -> confirmDeletion(label)
                }
                true
            }
            show()
        }
    }

    private fun renameLabel(label: String) {
        requireContext().displayEditLabelDialog(label, labelsModel, layoutInflater) {
            oldLabel,
            newLabel ->
            firstLabels.replaceAll { if (it == oldLabel) newLabel else it }
            // The label keeps its place among those of each note
            updateLabels { labels -> labels.map { if (it == oldLabel) newLabel else it } }
            render()
        }
    }

    private fun confirmDeletion(label: String) {
        val activity = requireActivity()
        lifecycleScope.launch {
            val noteCount = labelsModel.countNotesWithLabel(label)
            ConfirmationDialog(
                activity,
                message =
                    if (noteCount > 0) {
                        activity.getQuantityString(R.plurals.delete_label_impact, noteCount)
                    } else getString(R.string.your_notes_associated),
                positive = CommonsR.string.delete,
                dialogTitle = getString(R.string.delete_label_named, label),
                destructive = true,
            ) {
                labelsModel.deleteLabel(label)
                firstLabels.remove(label)
                updateLabels { labels -> labels - label }
                render()
            }
        }
    }

    private enum class State {
        CHECKED,
        PARTIAL,
        UNCHECKED,
    }

    companion object {
        const val TAG = "LabelsBottomSheet"
        private const val KEY_FIRST_LABELS = "firstLabels"
        private const val MENU_RENAME = 1
        private const val MENU_DELETE = 2

        /** Lower case without accents: « été » is found by typing « ete ». */
        private fun String.normalized(): String =
            Normalizer.normalize(this, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .lowercase()
    }
}
