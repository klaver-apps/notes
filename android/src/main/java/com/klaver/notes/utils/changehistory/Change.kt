package com.klaver.notes.utils.changehistory

interface Change {
    fun redo()

    fun undo()
}
