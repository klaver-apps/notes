package com.klaver.notes.presentation.activity.main

import android.view.Menu
import android.view.MenuItem
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.snackbar.Snackbar
import com.klaver.commons.R as CommonsR
import com.klaver.commons.dialogs.ConfirmationDialog
import com.klaver.commons.extensions.showUndoSnackbar
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.presentation.activity.note.NoteActionHandler
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.checkNotificationPermission
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.movedToResId
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.undoSnackbarAnchor
import com.klaver.notes.presentation.view.main.ColorBottomSheet
import com.klaver.notes.presentation.view.misc.tristatecheckbox.setMultiChoiceTriStateItems
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.shareNote
import com.klaver.notes.utils.showColorSelectDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ModelFolderObserver(
    private val activity: MainActivity,
    private val menu: Menu,
    private val model: NotesFragmentViewModel,
) : Observer<Folder> {

    override fun onChanged(value: Folder) {
        menu.clear()

        menu.add(
            CommonsR.string.select_all,
            R.drawable.select_all,
            showAsAction =
                if (value == Folder.NOTES) MenuItem.SHOW_AS_ACTION_NEVER
                else MenuItem.SHOW_AS_ACTION_ALWAYS,
        ) {
            activity.getCurrentFragmentNotes?.invoke()?.let { model.actionMode.add(it) }
        }
        when (value) {
            Folder.NOTES -> initNotesFolderMenu()
            Folder.ARCHIVED -> initArchivedFolderMenu()
            Folder.DELETED -> initDeletedFolderMenu()
        }
    }

    private fun initNotesFolderMenu() {
        // Frequent actions are visible, the others are in the overflow menu
        val pinned = menu.addPinned(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.addChangeColor(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.addLabels(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.add(R.string.archive, R.drawable.archive, MenuItem.SHOW_AS_ACTION_ALWAYS) {
            moveNotes(Folder.ARCHIVED)
        }
        menu.addDelete(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.add(R.string.duplicate, R.drawable.content_copy) { model.duplicateSelectedBaseNotes() }
        val pinnedToStatus = menu.addPinnedToStatus(MenuItem.SHOW_AS_ACTION_NEVER)
        val share = menu.addShare(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.addExportMenu(MenuItem.SHOW_AS_ACTION_NEVER)
        model.actionMode.count.observeCountAndPinned(activity, share, pinned, pinnedToStatus)
    }

    private fun initArchivedFolderMenu() {
        menu.add(R.string.unarchive, R.drawable.unarchive, MenuItem.SHOW_AS_ACTION_ALWAYS) {
            moveNotes(Folder.NOTES)
        }
        menu.addDelete(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.add(R.string.duplicate, R.drawable.content_copy) { model.duplicateSelectedBaseNotes() }
        menu.addExportMenu(MenuItem.SHOW_AS_ACTION_ALWAYS)
        val pinned = menu.addPinned()
        menu.addLabels()
        menu.addChangeColor()
        val share = menu.addShare()
        model.actionMode.count.observeCountAndPinned(activity, share, pinned, null)
    }

    private fun initDeletedFolderMenu() {
        menu.add(R.string.restore, R.drawable.restore, MenuItem.SHOW_AS_ACTION_ALWAYS) {
            moveNotes(Folder.NOTES)
        }
        menu.add(R.string.delete_forever, R.drawable.delete, MenuItem.SHOW_AS_ACTION_ALWAYS) {
            deleteForever()
        }
        menu.addExportMenu()
        menu.addChangeColor()
        val share = menu.add(CommonsR.string.share, R.drawable.share) { share() }
        model.actionMode.count.observeCount(activity, share)
    }

    private fun Menu.addPinned(showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM): MenuItem {
        return add(R.string.pin_note, R.drawable.pin, showAsAction) {}
    }

    private fun Menu.addPinnedToStatus(
        showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM
    ): MenuItem {
        return add(R.string.pin_to_status_bar, R.drawable.pinboard, showAsAction) {}
    }

    private fun Menu.addLabels(showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM): MenuItem {
        return add(R.string.labels, R.drawable.label, showAsAction) { label() }
    }

    private fun Menu.addChangeColor(showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM): MenuItem {
        return add(CommonsR.string.change_color, R.drawable.change_color, showAsAction) {
            // Show color as selected only if all selected notes have the same color
            val currentColor =
                model.actionMode.selectedNotes.values
                    .map { it.color }
                    .distinct()
                    .takeIf { it.size == 1 }
                    ?.firstOrNull()
            ColorBottomSheet(
                    currentColor,
                    onColorSelected = { model.colorBaseNote(it) },
                    onOtherColors = { showColorDialog(currentColor) },
                )
                .show(activity.supportFragmentManager, ColorBottomSheet.TAG)
        }
    }

    /** Full color dialog, to pick or manage custom colors. */
    private fun showColorDialog(currentColor: String?) {
        activity.lifecycleScope.launch {
            val database = NotesDatabase.getDatabase(activity).value ?: return@launch
            val colors =
                withContext(Dispatchers.IO) { database.getBaseNoteDao().getAllColors().toSet() }
            activity.showColorSelectDialog(
                colors,
                currentColor,
                null,
                { selectedColor, oldColor ->
                    if (oldColor != null) {
                        model.changeColor(oldColor, selectedColor)
                    }
                    model.colorBaseNote(selectedColor)
                },
            ) { colorToDelete, newColor ->
                model.changeColor(colorToDelete, newColor)
            }
        }
    }

    private fun Menu.addDelete(showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM): MenuItem {
        return add(CommonsR.string.delete, R.drawable.delete, showAsAction) { moveToBin() }
    }

    /** Moves the selected notes to the bin once confirmed (they can be restored from there). */
    private fun moveToBin() {
        val count = model.actionMode.selectedNotes.size
        if (count == 0) {
            return
        }
        ConfirmationDialog(
            activity,
            message = activity.getString(R.string.move_to_bin_consequence),
            positive = CommonsR.string.delete,
            dialogTitle = activity.getQuantityString(R.plurals.move_notes_to_bin_title, count),
        ) {
            moveNotes(Folder.DELETED)
        }
    }

    private fun Menu.addShare(showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM): MenuItem {
        return add(CommonsR.string.share, R.drawable.share, showAsAction) { share() }
    }

    private fun Menu.addExportMenu(showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM): MenuItem {
        return addSubMenu(R.string.export)
            .apply {
                setIcon(R.drawable.export)
                item.setShowAsAction(showAsAction)
                ExportMimeType.entries.forEach {
                    add(it.name).onClick { activity.exportSelectedNotes(it) }
                }
            }
            .item
    }

    fun MenuItem.onClick(function: () -> Unit) {
        setOnMenuItemClickListener {
            function()
            return@setOnMenuItemClickListener false
        }
    }

    private fun StateFlow<Int>.observeCount(
        lifecycleOwner: LifecycleOwner,
        share: MenuItem,
        onCountChange: ((Int) -> Unit)? = null,
    ) {
        collectIn(lifecycleOwner) { count ->
            // Only the count is displayed (M3), the full text is announced to accessibility
            // services
            activity.binding.ActionMode.apply {
                title = count.toString()
                val description = activity.getQuantityString(R.plurals.notes_selected, count)
                contentDescription = description
                if (count > 0) announceForAccessibility(description)
            }
            onCountChange?.invoke(count)
            share.isVisible = count == 1
        }
    }

    private fun StateFlow<Int>.observeCountAndPinned(
        lifecycleOwner: LifecycleOwner,
        share: MenuItem,
        pinned: MenuItem,
        pinnedToStatus: MenuItem?,
    ) {
        observeCount(lifecycleOwner, share) {
            val baseNotes = model.actionMode.selectedNotes.values
            if (baseNotes.any { !it.pinned }) {
                pinned.setTitle(R.string.pin_note).setIcon(R.drawable.pin).onClick {
                    model.pinBaseNotes(true)
                }
            } else {
                pinned.setTitle(R.string.unpin).setIcon(R.drawable.unpin).onClick {
                    model.pinBaseNotes(false)
                }
            }
            pinnedToStatus?.let {
                if (baseNotes.any { !it.isPinnedToStatus }) {
                    pinnedToStatus
                        .setTitle(R.string.pin_to_status_bar)
                        .setIcon(R.drawable.pinboard)
                        .onClick {
                            activity.checkNotificationPermission(
                                NoteActionHandler.REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS,
                                alsoCheckAlarmPermission = false,
                            ) {
                                model.pinBaseNotesToStatusBar(activity, true)
                            }
                        }
                } else {
                    pinnedToStatus
                        .setTitle(R.string.unpin_from_status_bar)
                        .setIcon(R.drawable.pinboard_filled)
                        .onClick { model.pinBaseNotesToStatusBar(activity, false) }
                }
            }
        }
    }

    internal fun moveNotes(folderTo: Folder) {
        if (model.actionMode.isLoading() || model.actionMode.isEmpty()) {
            return
        }
        try {
            model.actionMode.setLoading(true)
            // Each note as it was: the view of a label shows active and archived notes together,
            // and "Annuler" must give each one back its own folder (moving an archived note to the
            // notes, or an active one to the archive, which cancels its reminders), and its date of
            // modification (set by a move to the deleted notes)
            val notesBefore = model.actionMode.selectedNotes.values.toList()
            val ids = model.moveBaseNotes(folderTo) { model.actionMode.setLoading(false) }
            // Archivage, corbeille, restauration : « Annuler » de Commons (10 s au moins, au-dessus
            // du FAB)
            activity.showUndoSnackbar(
                activity.getQuantityString(folderTo.movedToResId(), ids.size),
                anchor = activity.undoSnackbarAnchor(),
            ) {
                model.moveBaseNotesBack(notesBefore, folderTo)
            }
        } catch (_: Exception) {
            model.actionMode.setLoading(false)
        }
    }

    internal fun share() {
        val baseNote = model.actionMode.getFirstNote()
        activity.shareNote(baseNote)
    }

    internal fun deleteForever() {
        val count = model.actionMode.selectedNotes.size
        // Confirmation de Commons : seul « Supprimer » (en rouge) supprime définitivement
        ConfirmationDialog(
            activity,
            message = activity.getString(R.string.delete_forever_consequence),
            positive = CommonsR.string.delete,
            dialogTitle = activity.getQuantityString(R.plurals.delete_notes_forever_title, count),
            destructive = true,
        ) {
            val removedNotes = model.actionMode.selectedNotes.values.toList()
            activity.lifecycleScope.launch {
                val deletedNotes = model.deleteSelectedBaseNotes()
                activity
                    .showUndoSnackbar(
                        activity.getQuantityString(
                            R.plurals.deleted_selected_notes,
                            removedNotes.size,
                        ),
                        anchor = activity.undoSnackbarAnchor(),
                    ) {
                        model.saveNotes(removedNotes)
                    }
                    .addCallback(
                        object : Snackbar.Callback() {
                            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                                if (event != DISMISS_EVENT_ACTION) {
                                    val app = activity.application
                                    // Reads the database to keep the files still in use
                                    model.viewModelScope.launch(Dispatchers.IO) {
                                        app.deleteAttachments(deletedNotes, model.progress)
                                    }
                                }
                            }
                        }
                    )
            }
        }
    }

    internal fun label() {
        val baseNotes = model.actionMode.selectedNotes.values
        activity.lifecycleScope.launch {
            val labels = model.getAllLabels()
            if (labels.isNotEmpty()) {
                displaySelectLabelsDialog(labels, baseNotes)
            } else {
                model.actionMode.close(true)
                activity.navigateWithAnimation(R.id.Labels)
            }
        }
    }

    private fun displaySelectLabelsDialog(labels: Array<String>, baseNotes: Collection<BaseNote>) {
        val checkedPositions =
            labels
                .map { label ->
                    if (baseNotes.all { it.labels.contains(label) }) {
                        MaterialCheckBox.STATE_CHECKED
                    } else if (baseNotes.any { it.labels.contains(label) }) {
                        MaterialCheckBox.STATE_INDETERMINATE
                    } else {
                        MaterialCheckBox.STATE_UNCHECKED
                    }
                }
                .toIntArray()

        activity
            .alertDialogBuilder()
            .setTitle(R.string.labels)
            .setCancelButton()
            .setMultiChoiceTriStateItems(activity, labels, checkedPositions) { idx, state ->
                checkedPositions[idx] = state
            }
            .setPositiveButton(CommonsR.string.save) { _, _ ->
                val checkedLabels =
                    checkedPositions.toList().mapIndexedNotNull { index, checked ->
                        if (checked == MaterialCheckBox.STATE_CHECKED) {
                            labels[index]
                        } else null
                    }
                val uncheckedLabels =
                    checkedPositions.toList().mapIndexedNotNull { index, checked ->
                        if (checked == MaterialCheckBox.STATE_UNCHECKED) {
                            labels[index]
                        } else null
                    }
                val updatedBaseNotesLabels = baseNotes.map { baseNote ->
                    val noteLabels = baseNote.labels.toMutableList()
                    checkedLabels.forEach { checkedLabel ->
                        if (!noteLabels.contains(checkedLabel)) {
                            noteLabels.add(checkedLabel)
                        }
                    }
                    uncheckedLabels.forEach { uncheckedLabel ->
                        if (noteLabels.contains(uncheckedLabel)) {
                            noteLabels.remove(uncheckedLabel)
                        }
                    }
                    noteLabels
                }
                baseNotes.zip(updatedBaseNotesLabels).forEach { (baseNote, updatedLabels) ->
                    model.updateBaseNoteLabels(updatedLabels, baseNote.id)
                }
            }
            .show()
    }
}
