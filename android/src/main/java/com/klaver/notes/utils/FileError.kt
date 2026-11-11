package com.klaver.notes.utils

import com.klaver.notes.presentation.viewmodel.edit.NoteModel

data class FileError(
    val name: String,
    val description: String,
    val fileType: NoteModel.FileType,
)
