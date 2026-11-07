package com.klaver.notes.presentation.activity.main.fragment

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import com.klaver.commons.R as CommonsR
import com.klaver.commons.dialogs.ConfirmationDialog
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.viewmodel.main.fragment.DeletedViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class DeletedFragment : NotesFragment() {

    private val deletedViewModel: DeletedViewModel by viewModel()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.DELETED, showsHiddenNotes)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.add(R.string.empty_bin, R.drawable.delete_all) { deleteAllNotes() }
    }

    private fun deleteAllNotes() {
        val count = deletedViewModel.deletedNotes.value.count { it is BaseNote }
        if (count == 0) return
        // Confirmation de Commons : seul « Supprimer » (en rouge) vide la corbeille
        ConfirmationDialog(
            requireActivity(),
            message = getString(R.string.delete_forever_consequence),
            positive = CommonsR.string.delete,
            dialogTitle = requireContext().getQuantityString(R.plurals.empty_bin_title, count),
            destructive = true,
        ) {
            deletedViewModel.deleteAllTrashedBaseNotes()
        }
    }

    // Secondary screen: it slides in with the header, see MainActivity.navigateWithAnimation()
    override fun postponesEnter() = false

    override fun getBackground() = R.drawable.delete

    override fun getEmptyTitle() = getString(R.string.empty_deleted_title)

    override fun getEmptyMessage() = getString(R.string.empty_deleted_message)

    override fun getFlow() = deletedViewModel.deletedNotes
}
