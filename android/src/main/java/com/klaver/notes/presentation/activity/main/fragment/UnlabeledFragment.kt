package com.klaver.notes.presentation.activity.main.fragment

import android.os.Bundle
import android.view.View
import com.klaver.notes.R
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.presentation.viewmodel.main.fragment.UnlabeledViewModel
import kotlinx.coroutines.flow.Flow
import org.koin.androidx.viewmodel.ext.android.viewModel

class UnlabeledFragment : NotesFragment() {

    private val unlabeledViewModel: UnlabeledViewModel by viewModel()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.NOTES)
    }

    override fun getBackground() = R.drawable.label_off

    override fun getEmptyTitle() = getString(R.string.empty_unlabeled_title)

    override fun getFlow(): Flow<List<Item>> {
        return unlabeledViewModel.unlabeledNotes
    }
}
