package com.klaver.notes.presentation.activity.note

import android.Manifest
import android.app.Activity
import android.app.Activity.RESULT_OK
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ColorString
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.createNoteUrl
import com.klaver.notes.presentation.activity.note.NoteActionHandler.Companion.REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS
import com.klaver.notes.presentation.activity.note.PickNoteActivity.Companion.EXTRA_EXCLUDE_NOTE_ID
import com.klaver.notes.presentation.activity.note.PickNoteActivity.Companion.EXTRA_PICKED_NOTE_ID
import com.klaver.notes.presentation.activity.note.PickNoteActivity.Companion.EXTRA_PICKED_NOTE_TITLE
import com.klaver.notes.presentation.activity.note.PickNoteActivity.Companion.EXTRA_PICKED_NOTE_TYPE
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.checkNotificationPermission
import com.klaver.notes.presentation.isLightColor
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.note.action.ExportBottomSheet
import com.klaver.notes.presentation.view.note.action.LabelsBottomSheet
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.utils.PinnedNotificationManager
import com.klaver.notes.utils.backup.exportNote
import com.klaver.notes.utils.backup.exportToFolder
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.editor
import com.klaver.notes.utils.openNote
import com.klaver.notes.utils.security.HiddenNotes
import com.klaver.notes.utils.shareNote
import com.klaver.notes.utils.showColorSelectDialog
import com.klaver.notes.utils.wrapWithChooser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteActionHandler(
    private val activity: EditActivity,
    private val noteModel: EditActivityViewModel,
) {
    lateinit var recordAudioActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var addImagesActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var viewImagesActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var playAudioActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var attachFilesActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var exportFileActivityResultLauncher: ActivityResultLauncher<Intent>
    /** The folder of the export of a document in a text format, its PDF beside its file (D29). */
    lateinit var exportFolderActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var pickNoteNewActivityResultLauncher: ActivityResultLauncher<Intent>
    lateinit var pickNoteUpdateActivityResultLauncher: ActivityResultLauncher<Intent>

    lateinit var selectedSpan: URLSpan

    fun setupActivityResultLaunchers() {
        recordAudioActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    noteModel.addAudio()
                }
            }
        addImagesActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    val uri = result.data?.data
                    val clipData = result.data?.clipData
                    if (uri != null) {
                        val uris = arrayOf(uri)
                        noteModel.addImages(uris)
                    } else if (clipData != null) {
                        val uris =
                            Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
                        noteModel.addImages(uris)
                    }
                }
            }
        viewImagesActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    val list =
                        result.data?.let {
                            IntentCompat.getParcelableArrayListExtra(
                                it,
                                ViewImageActivity.EXTRA_DELETED_IMAGES,
                                FileAttachment::class.java,
                            )
                        }
                    if (!list.isNullOrEmpty()) {
                        noteModel.deleteImages(list)
                    }
                }
            }
        playAudioActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    val audio =
                        result.data?.let {
                            IntentCompat.getParcelableExtra(
                                it,
                                PlayAudioActivity.EXTRA_AUDIO,
                                Audio::class.java,
                            )
                        }
                    if (audio != null) {
                        noteModel.deleteAudio(audio)
                    }
                }
            }
        attachFilesActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    val uri = result.data?.data
                    val clipData = result.data?.clipData
                    if (uri != null) {
                        val uris = arrayOf(uri)
                        noteModel.addFiles(uris)
                    } else if (clipData != null) {
                        val uris =
                            Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
                        noteModel.addFiles(uris)
                    }
                }
            }
        exportFileActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    result.data?.data?.let { uri ->
                        noteModel.exportNoteToFile(
                            uri,
                            noteModel.getBaseNote(),
                            activity.binding.root,
                        )
                    }
                }
            }
        exportFolderActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == AppCompatActivity.RESULT_OK) {
                    result.data?.data?.let { uri ->
                        noteModel.exportNoteToFolder(
                            uri,
                            noteModel.getBaseNote(),
                            activity.binding.root,
                        )
                    }
                }
            }
        pickNoteNewActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == RESULT_OK) {
                    try {
                        val (title, url, emptyTitle) =
                            requireNotNull(
                                    result.data,
                                    { "result.data is null for pickNoteNewActivityResultLauncher" },
                                )
                                .getPickedNoteData()
                        if (emptyTitle) {
                            activity.binding.EnterBody.showAddLinkDialog(
                                activity,
                                presetDisplayText = title,
                                presetUrl = url,
                                isNewUnnamedLink = true,
                            )
                        } else {
                            activity.binding.EnterBody.addSpans(
                                title,
                                listOf(UnderlineSpan(), URLSpan(url)),
                            )
                        }
                    } catch (_: IllegalArgumentException) {}
                }
            }
        pickNoteUpdateActivityResultLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                result ->
                if (result.resultCode == RESULT_OK) {
                    try {
                        val (title, url, emptyTitle) =
                            requireNotNull(
                                    result.data,
                                    {
                                        "result.data is null for pickNoteUpdateActivityResultLauncher"
                                    },
                                )
                                .getPickedNoteData()
                        val newSpan = URLSpan(url)
                        activity.binding.EnterBody.updateSpan(selectedSpan, newSpan, title)
                        if (emptyTitle) {
                            activity.binding.EnterBody.showEditDialog(
                                newSpan,
                                isNewUnnamedLink = true,
                            )
                        }
                    } catch (_: IllegalArgumentException) {}
                }
            }
    }

    fun handleAction(action: EditAction) {
        when (action) {
            EditAction.SEARCH -> activity.startSearch()
            EditAction.PIN -> pin()
            EditAction.PIN_TO_STATUS -> pinToStatus()
            EditAction.REMINDERS -> changeReminders()
            EditAction.LABELS -> changeLabels()
            EditAction.CHANGE_COLOR -> changeColor()
            EditAction.DUPLICATE -> duplicate()
            EditAction.EXPORT -> {
                ExportBottomSheet(activity.colorInt, ExportMimeType.entries, ::export)
                    .show(activity.supportFragmentManager, ExportBottomSheet.TAG)
            }
            EditAction.SHARE -> share()
            EditAction.DELETE -> delete()
            EditAction.ARCHIVE -> archive()
            EditAction.CONVERT -> convertTo()
            EditAction.DELETE_FOREVER -> deleteForever()
            EditAction.RESTORE -> restore()
            EditAction.HIDE -> hide()
        }
    }

    /**
     * Hides the note, or shows it again: it leaves the list it was opened from, which offers to
     * undo it (NotesFragment). Only on a phone with a screen lock, without which the note could not
     * be opened again.
     */
    private fun hide() {
        val hidden = !noteModel.hidden
        val apply = {
            if (hidden) PinnedNotificationManager.cancel(activity, noteModel.id)
            val resultIntent =
                activity.resultData.apply {
                    putExtra(EditActivity.EXTRA_NOTE_ID, noteModel.id)
                    putExtra(EditActivity.EXTRA_HIDDEN_TO, hidden)
                }
            noteModel.hidden = hidden
            activity.setResult(AppCompatActivity.RESULT_OK, resultIntent)
            activity.finish()
        }
        if (hidden) HiddenNotes.checkCanHide(activity) { apply() } else apply()
    }

    private fun pin() {
        noteModel.pinned = !noteModel.pinned
        activity.bindPinned()
    }

    fun pinToStatus() {
        if (!noteModel.isPinnedToStatus) {
            activity.checkNotificationPermission(
                REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS,
                alsoCheckAlarmPermission = false,
            ) {
                noteModel.isPinnedToStatus = true
                activity.bindPinned()
                activity.refreshStatusBarPin(noteModel.getBaseNote())
            }
        } else {
            noteModel.isPinnedToStatus = false
            activity.bindPinned()
            activity.refreshStatusBarPin(noteModel.getBaseNote())
        }
    }

    private fun changeReminders() {
        activity.lifecycleScope.launch {
            val noteId =
                if (noteModel.id != 0L) {
                    noteModel.id
                } else {
                    noteModel.id = activity.saveNote(false)
                    noteModel.id
                }
            val intent = Intent(activity, RemindersActivity::class.java)
            intent.putExtra(RemindersActivity.NOTE_ID, noteId)
            activity.startActivity(intent)
        }
    }

    private fun changeLabels() {
        val fragmentManager = activity.supportFragmentManager
        if (fragmentManager.findFragmentByTag(LabelsBottomSheet.TAG) == null) {
            LabelsBottomSheet().show(fragmentManager, LabelsBottomSheet.TAG)
        }
    }

    /** Applies [color] to the note, e.g. selected in the "more options" sheet. */
    fun applyColor(color: String) {
        if (color == noteModel.color) return
        noteModel.color = color
        activity.setColor()
        activity.resetIdleTimer()
    }

    private fun changeColor() {
        activity.lifecycleScope.launch {
            val database = NotesDatabase.getDatabase(activity).value ?: return@launch
            val colors: MutableSet<ColorString> =
                withContext(Dispatchers.IO) {
                        database.getBaseNoteDao().getAllColors().toMutableSet()
                    }
                    .toMutableSet()
            if (colors.none { it == noteModel.color }) {
                colors.add(noteModel.color)
            }
            activity.showColorSelectDialog(
                colors,
                noteModel.color,
                activity.colorInt.isLightColor(),
                { selectedColor, oldColor ->
                    if (oldColor != null) {
                        noteModel.changeColor(oldColor, selectedColor)
                    }
                    noteModel.color = selectedColor
                    activity.setColor()
                    activity.resetIdleTimer()
                },
            ) { colorToDelete, newColor ->
                noteModel.changeColor(colorToDelete, newColor)
                if (colorToDelete == noteModel.color) {
                    noteModel.color = newColor
                    activity.setColor()
                }
                activity.resetIdleTimer()
            }
        }
    }

    private fun duplicate() {
        activity.lifecycleScope.launch {
            activity.saveNote(true)
            val duplicateId = noteModel.duplicateNote(noteModel.getBaseNote())
            activity.openNote(duplicateId, noteModel.type, clearBackStack = true)
        }
    }

    /** A document: its screen "Export" (design M6 B2), its PDF or its pages, not its text. */
    private fun share() {
        val documentEditor = activity as? EditDocumentActivity
        if (documentEditor != null) documentEditor.openExport()
        else activity.shareNote(noteModel.getBaseNote())
    }

    private fun export(mimeType: ExportMimeType) {
        // Read when the picker answers: the file written in this format (BUG-10-06)
        noteModel.selectedExportMimeType = mimeType
        val note = noteModel.getBaseNote()
        if (mimeType.needsFolder(listOf(note))) {
            // A document in a text format: a folder, its PDF beside its file (D29)
            activity.exportToFolder(exportFolderActivityResultLauncher)
        } else {
            activity.exportNote(note, mimeType, exportFileActivityResultLauncher)
        }
    }

    private fun delete() {
        moveNote(Folder.DELETED)
    }

    private fun restore() {
        moveNote(Folder.NOTES)
    }

    private fun archive() {
        if (noteModel.folder == Folder.ARCHIVED) {
            restore()
        } else {
            moveNote(Folder.ARCHIVED)
        }
    }

    private fun moveNote(toFolder: Folder) {
        if (toFolder != Folder.NOTES) {
            this.activity.cancelPinAndReminders(noteModel.id, noteModel.reminders.value)
        }
        val resultIntent =
            activity.resultData.apply {
                putExtra(EditActivity.EXTRA_NOTE_ID, noteModel.id)
                putExtra(EditActivity.EXTRA_FOLDER_FROM, noteModel.folder.name)
                putExtra(EditActivity.EXTRA_FOLDER_TO, toFolder.name)
            }
        noteModel.folder = toFolder
        activity.setResult(AppCompatActivity.RESULT_OK, resultIntent)
        activity.finish()
    }

    private fun deleteForever() {
        activity
            .alertDialogBuilder()
            .setMessage(R.string.delete_note_forever)
            .setPositiveButton(CommonsR.string.delete) { _, _ ->
                activity.lifecycleScope.launch {
                    noteModel.deleteBaseNote()
                    activity.finishAfterDeleteForever()
                }
            }
            .setCancelButton()
            .show()
    }

    private fun convertTo() {
        // A document is never converted, in any direction
        if (noteModel.type == Type.DOCUMENT) return
        activity.updateModel()
        activity.lifecycleScope.launch {
            val type = if (noteModel.type == Type.LIST) Type.NOTE else Type.LIST
            noteModel.convertTo(type)
            val intent = Intent(activity, type.editor)
            intent.putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, noteModel.id)
            activity.startActivity(intent)
            activity.finish()
        }
    }

    fun recordAudio() {
        val permission = Manifest.permission.RECORD_AUDIO
        if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            if (activity.shouldShowRequestPermissionRationale(permission)) {
                activity
                    .alertDialogBuilder()
                    .setMessage(R.string.please_grant_app_audio)
                    .setCancelButton()
                    .setPositiveButton(R.string.continue_) { _, _ ->
                        activity.requestPermissions(
                            arrayOf(permission),
                            EditActivity.REQUEST_AUDIO_PERMISSION,
                        )
                    }
                    .show()
            } else
                activity.requestPermissions(
                    arrayOf(permission),
                    EditActivity.REQUEST_AUDIO_PERMISSION,
                )
        } else startRecordAudioActivity()
    }

    fun startRecordAudioActivity() {
        if (noteModel.audioRoot != null) {
            val intent = Intent(activity, RecordAudioActivity::class.java)
            recordAudioActivityResultLauncher.launch(intent)
        } else activity.showToast(R.string.insert_an_sd_card_audio)
    }

    fun addImages() {
        if (noteModel.imageRoot != null) {
            val intent =
                Intent(Intent.ACTION_GET_CONTENT)
                    .apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        addCategory(Intent.CATEGORY_OPENABLE)
                    }
                    .wrapWithChooser(activity)
            addImagesActivityResultLauncher.launch(intent)
        } else activity.showToast(R.string.insert_an_sd_card_images)
    }

    fun attachFiles() {
        if (noteModel.filesRoot != null) {
            val intent =
                Intent(Intent.ACTION_GET_CONTENT)
                    .apply {
                        type = "*/*"
                        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        addCategory(Intent.CATEGORY_OPENABLE)
                    }
                    .wrapWithChooser(activity)
            attachFilesActivityResultLauncher.launch(intent)
        } else activity.showToast(R.string.insert_an_sd_card_files)
    }

    fun addNoteLink() {
        linkNote(pickNoteNewActivityResultLauncher)
    }

    fun updateNoteLink(span: URLSpan) {
        selectedSpan = span
        linkNote(pickNoteUpdateActivityResultLauncher)
    }

    private fun linkNote(activityResultLauncher: ActivityResultLauncher<Intent>) {
        val intent =
            Intent(activity, PickNoteActivity::class.java).apply {
                putExtra(EXTRA_EXCLUDE_NOTE_ID, noteModel.id)
            }
        activityResultLauncher.launch(intent)
    }

    private fun Intent.getPickedNoteData(): Triple<String, String, Boolean> {
        val noteId = getLongExtra(EXTRA_PICKED_NOTE_ID, -1L)
        if (noteId == -1L) {
            throw IllegalArgumentException("Invalid note picked!")
        }
        var emptyTitle = false
        val noteTitle =
            (getStringExtra(EXTRA_PICKED_NOTE_TITLE) ?: "").ifEmpty {
                emptyTitle = true
                activity.getString(R.string.note)
            }
        val noteType = Type.valueOf(getStringExtra(EXTRA_PICKED_NOTE_TYPE)!!)
        val noteUrl = noteId.createNoteUrl(noteType)
        return Triple(noteTitle, noteUrl, emptyTitle)
    }

    companion object {
        const val REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS = 37
    }
}

fun Activity.refreshStatusBarPin(note: BaseNote) {
    val refresh = {
        if (note.isPinnedToStatus) {
            PinnedNotificationManager.notify(this, note)
        } else {
            PinnedNotificationManager.cancel(this, note.id)
        }
    }
    if (note.isPinnedToStatus) {
        checkNotificationPermission(
            REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS,
            alsoCheckAlarmPermission = false,
        ) {
            refresh()
        }
    } else {
        refresh()
    }
}

fun Activity.handleRejection(msgResId: Int) {
    this.alertDialogBuilder()
        .setMessage(msgResId)
        .setCancelButton()
        .setPositiveButton(CommonsR.string.settings) { _, _ ->
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            intent.data = Uri.parse("package:${this.packageName}")
            startActivity(intent)
        }
        .show()
}
