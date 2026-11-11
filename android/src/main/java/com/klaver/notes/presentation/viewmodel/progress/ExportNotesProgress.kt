package com.klaver.notes.presentation.viewmodel.progress

import com.klaver.notes.R
import com.klaver.notes.presentation.view.misc.Progress

open class ExportNotesProgress(
    current: Int = 0,
    total: Int = 0,
    inProgress: Boolean = true,
    indeterminate: Boolean = false,
) : Progress(R.string.export, current, total, inProgress, indeterminate)
