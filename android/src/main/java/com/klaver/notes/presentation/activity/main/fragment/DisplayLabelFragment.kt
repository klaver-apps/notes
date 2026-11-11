package com.klaver.notes.presentation.activity.main.fragment

import android.content.Intent
import android.os.Bundle
import android.view.View
import com.klaver.notes.R
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.presentation.viewmodel.main.fragment.DisplayLabelViewModel
import kotlinx.coroutines.flow.Flow
import org.koin.androidx.viewmodel.ext.android.viewModel

class DisplayLabelFragment : NotesFragment() {

    private val displayLabelViewModel: DisplayLabelViewModel by viewModel()
    private lateinit var label: String

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model.setFolder(Folder.NOTES)
    }

    override fun getBackground() = R.drawable.label

    override fun getEmptyTitle() = getString(R.string.empty_label_title)

    override fun getFlow(): Flow<List<Item>> {
        label =
            requireNotNull(
                requireArguments().getString(EXTRA_DISPLAYED_LABEL),
                { "DisplayLabelFragment does not have '$EXTRA_DISPLAYED_LABEL' arg" },
            )
        return displayLabelViewModel.getNotesByLabel(label)
    }

    override fun prepareNewNoteIntent(intent: Intent): Intent {
        return intent.putExtra(EXTRA_DISPLAYED_LABEL, label)
    }

    companion object {
        const val EXTRA_DISPLAYED_LABEL = "notallyx.intent.extra.DISPLAYED_LABEL"
    }
}
