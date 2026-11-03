package com.klaver.notes.presentation.activity.main.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.klaver.commons.R as CommonsR
import com.klaver.commons.dialogs.ConfirmationDialog
import com.klaver.notes.R
import com.klaver.notes.data.model.Label
import com.klaver.notes.databinding.DialogInputBinding
import com.klaver.notes.databinding.FragmentNotesBinding
import com.klaver.notes.databinding.PreferenceSeekbarBinding
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.displayEditLabelDialog
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.showAndFocus
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.main.label.LabelAdapter
import com.klaver.notes.presentation.view.main.label.LabelData
import com.klaver.notes.presentation.view.main.label.LabelListener
import com.klaver.notes.presentation.viewmodel.main.MainActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.LabelsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class LabelsFragment : Fragment(), LabelListener {

    private var labelAdapter: LabelAdapter? = null
    private var binding: FragmentNotesBinding? = null
    private var itemTouchHelper: ItemTouchHelper? = null

    private val model: LabelsViewModel by viewModel()
    private val mainActivityViewModel: MainActivityViewModel by activityViewModel()

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
        labelAdapter = null
        itemTouchHelper = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        labelAdapter = LabelAdapter(this)

        binding?.MainListView?.apply {
            layoutManager = LinearLayoutManager(requireContext())
            setPadding(0, 0, 0, resources.getDimensionPixelSize(R.dimen.fab_clearance))
            adapter = labelAdapter
            binding?.setEmptyState(
                R.drawable.label,
                getString(R.string.empty_labels_title),
                getString(R.string.empty_labels_message),
            )
            setupItemTouchHelper(this)
        }

        setupObserver()
    }

    private fun setupItemTouchHelper(recyclerView: RecyclerView) {
        val itemTouchHelperCallback =
            object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {

                private var currentList = labelAdapter?.currentList
                private var didReorder = false

                override fun onMove(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder,
                ): Boolean {
                    val fromPosition = viewHolder.bindingAdapterPosition
                    val toPosition = target.bindingAdapterPosition
                    currentList = labelAdapter?.onItemMove(fromPosition, toPosition)
                    didReorder = fromPosition != toPosition
                    return didReorder
                }

                override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

                override fun isLongPressDragEnabled(): Boolean = true

                override fun clearView(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                ) {
                    super.clearView(recyclerView, viewHolder)
                    if (!didReorder) return

                    currentList?.let { list ->
                        val size = list.size
                        val updatedLabels = list.mapIndexed { index, labelData ->
                            Label(labelData.value, size - 1 - index)
                        }
                        model.updateLabels(updatedLabels)
                    }
                    didReorder = false
                }
            }
        itemTouchHelper = ItemTouchHelper(itemTouchHelperCallback)
        itemTouchHelper?.attachToRecyclerView(recyclerView)
    }

    override fun onStartDrag(viewHolder: RecyclerView.ViewHolder) {
        itemTouchHelper?.startDrag(viewHolder)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        setHasOptionsMenu(true)
        binding = FragmentNotesBinding.inflate(inflater)
        return binding?.root
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        // Option of this screen rather than of the settings: it only affects the labels
        menu.add(R.string.labels_in_drawer, R.drawable.label, MenuItem.SHOW_AS_ACTION_NEVER) {
            displayMaxLabelsDialog()
        }
    }

    /** How many labels the navigation drawer displays (the others are behind "More"). */
    private fun displayMaxLabelsDialog() {
        val preference = model.preferences.maxLabels
        val layout = PreferenceSeekbarBinding.inflate(layoutInflater, null, false)
        var newValue = preference.value.coerceIn(0, MAX_LABELS_IN_DRAWER)
        layout.Title.setText(R.string.max_labels_to_display)
        layout.Slider.apply {
            valueFrom = 0f
            valueTo = MAX_LABELS_IN_DRAWER.toFloat()
            value = newValue.toFloat()
            contentDescription = getString(R.string.max_labels_to_display)
            addOnChangeListener { _, value, _ -> newValue = value.toInt() }
        }
        requireContext()
            .alertDialogBuilder()
            .setTitle(R.string.labels_in_drawer)
            .setView(layout.root)
            .setPositiveButton(CommonsR.string.save) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    preference.save(newValue)
                }
            }
            .setCancelButton()
            .show()
    }

    override fun onResume() {
        super.onResume()
        // The extended FAB of the activity creates labels on this screen
        (activity as? MainActivity)?.showCustomFab(
            R.string.new_label,
            R.drawable.add,
            R.string.add_label,
        ) {
            displayAddLabelDialog()
        }
    }

    override fun onClick(position: Int) {
        labelAdapter?.currentList?.get(position)?.let { labelData ->
            val bundle = Bundle()
            bundle.putString(EXTRA_DISPLAYED_LABEL, labelData.value)
            findNavController().navigate(R.id.LabelsToDisplayLabel, bundle)
        }
    }

    override fun onEdit(position: Int) {
        labelAdapter?.currentList?.get(position)?.let { labelData ->
            displayEditLabelDialog(labelData.value, model)
        }
    }

    override fun onDelete(position: Int) {
        labelAdapter?.currentList?.get(position)?.let { labelData ->
            confirmDeletion(labelData.value)
        }
    }

    override fun onToggleVisibility(position: Int) {
        labelAdapter?.currentList?.get(position)?.let { value ->
            val hiddenLabels = model.preferences.labelsHidden.value.toMutableSet()
            if (value.visibleInNavigation) {
                hiddenLabels.add(value.value)
            } else {
                hiddenLabels.remove(value.value)
            }
            model.savePreference(model.preferences.labelsHidden, hiddenLabels)
        }
    }

    private fun setupObserver() {
        viewLifecycleOwner.repeatOnLifecycleScope {
            combine(
                    model.labels,
                    model.preferences.labelsHidden.flow,
                    mainActivityViewModel.navigationCounts,
                ) { labels, hiddenLabels, counts ->
                    labels.map { label ->
                        LabelData(
                            label.value,
                            !hiddenLabels.contains(label.value),
                            label.order,
                            counts.labels[label.value] ?: 0,
                        )
                    }
                }
                .collect { labelsData ->
                    labelAdapter?.submitList(labelsData)
                    binding?.EmptyState?.isVisible = labelsData.isEmpty()
                }
        }
    }

    private fun displayAddLabelDialog() {
        val inflater = LayoutInflater.from(requireContext())
        val dialogBinding = DialogInputBinding.inflate(inflater)

        requireContext()
            .alertDialogBuilder()
            .setTitle(R.string.add_label)
            .setView(dialogBinding.root)
            .setCancelButton()
            .setPositiveButton(CommonsR.string.save) { dialog, _ ->
                val value = dialogBinding.EditText.text.toString().trim()
                if (value.isNotEmpty()) {
                    model.insertLabel(value) { success: Boolean ->
                        if (success) {
                            dialog.dismiss()
                        } else {
                            showToast(R.string.label_exists)
                        }
                    }
                }
            }
            .showAndFocus(dialogBinding.EditText, allowFullSize = true) { positiveButton ->
                dialogBinding.EditText.doAfterTextChanged { text ->
                    positiveButton.isEnabled = !text.isNullOrEmpty()
                }
                positiveButton.isEnabled = false
            }
    }

    private fun confirmDeletion(value: String) {
        val noteCount = mainActivityViewModel.navigationCounts.value.labels[value] ?: 0
        ConfirmationDialog(
            requireActivity(),
            message =
                if (noteCount > 0) {
                    requireContext().getQuantityString(R.plurals.delete_label_impact, noteCount)
                } else getString(R.string.your_notes_associated),
            positive = CommonsR.string.delete,
            dialogTitle = getString(R.string.delete_label_named, value),
            destructive = true,
        ) {
            model.deleteLabel(value)
        }
    }

    companion object {
        private const val MAX_LABELS_IN_DRAWER = 30
    }
}
