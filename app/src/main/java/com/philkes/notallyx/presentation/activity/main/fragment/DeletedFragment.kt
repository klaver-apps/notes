package com.philkes.notallyx.presentation.activity.main.fragment

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.presentation.add
import com.philkes.notallyx.presentation.getQuantityString
import com.philkes.notallyx.presentation.setCancelButton
import com.philkes.notallyx.presentation.viewmodel.main.fragment.DeletedViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class DeletedFragment : NotesFragment() {

    private val deletedViewModel: DeletedViewModel by viewModel()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.DELETED)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.add(R.string.empty_bin, R.drawable.delete_all) { deleteAllNotes() }
    }

    private fun deleteAllNotes() {
        val count = deletedViewModel.deletedNotes.value.count { it is BaseNote }
        if (count == 0) return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(requireContext().getQuantityString(R.plurals.empty_bin_title, count))
            .setMessage(R.string.cannot_be_undone)
            .setPositiveButton(R.string.delete) { _, _ ->
                deletedViewModel.deleteAllTrashedBaseNotes()
            }
            .setCancelButton()
            .show()
    }

    override fun getBackground() = R.drawable.delete

    override fun getEmptyTitle() = getString(R.string.empty_deleted_title)

    override fun getEmptyMessage() = getString(R.string.empty_deleted_message)

    override fun getFlow() = deletedViewModel.deletedNotes
}
