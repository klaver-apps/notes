package com.klaver.notes.presentation.activity.main.fragment

import android.os.Bundle
import android.view.View
import com.klaver.notes.R
import com.klaver.notes.data.model.Folder
import com.klaver.notes.presentation.viewmodel.main.fragment.ArchivedViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class ArchivedFragment : NotesFragment() {

    private val archivedViewModel: ArchivedViewModel by viewModel()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.ARCHIVED, showsHiddenNotes)
    }

    // Secondary screen: it slides in with the header, see MainActivity.navigateWithAnimation()
    override fun postponesEnter() = false

    override fun getBackground() = R.drawable.archive

    override fun getEmptyTitle() = getString(R.string.empty_archived_title)

    override fun getFlow() = archivedViewModel.archivedNotes
}
