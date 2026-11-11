package com.klaver.notes.presentation.viewmodel.progress

import com.klaver.notes.R
import com.klaver.notes.presentation.view.misc.Progress

open class BackupProgress(
    current: Int = 0,
    total: Int = 0,
    inProgress: Boolean = true,
    indeterminate: Boolean = false,
    countSuffix: String? = null,
) : Progress(R.string.export_backup, current, total, inProgress, indeterminate, countSuffix)
