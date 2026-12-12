package com.klaver.notes.presentation.activity.note

import android.content.Context
import android.content.Intent
import android.content.Intent.ACTION_CREATE_DOCUMENT
import android.content.Intent.CATEGORY_OPENABLE
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.Editable
import android.util.Log
import android.view.View.GONE
import android.view.View.VISIBLE
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.BundleCompat
import androidx.lifecycle.lifecycleScope
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.SharedNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.addIconButton
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.showKeyboard
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.utils.changehistory.ChangeHistory
import com.klaver.notes.utils.findAllOccurrences
import com.klaver.notes.utils.getFileName
import com.klaver.notes.utils.log
import com.klaver.notes.utils.writeWhole
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activity for editing plain text files without formatting options. This editor provides a simple
 * text editing experience with change history but without any text formatting or attachment
 * capabilities.
 */
class EditTextPlainActivity : EditActivity(Type.NOTE) {

    private var searchResultIndices: List<Pair<Int, Int>>? = null
    private var converting = false
    private lateinit var saveAsActivityResultLauncher: ActivityResultLauncher<Intent>
    val originalFileUri: StateFlow<Uri?>
        field = MutableStateFlow<Uri?>(null)

    /**
     * The file opened, when it is longer than a note: shown cut, it is not saved over (its end
     * would be lost), only to another file.
     */
    private var truncatedFileUri: Uri? = null

    /** Name of the file that keeps a text too big for the saved state (see [saveUnsavedBody]). */
    private lateinit var draftName: String

    /**
     * The state the editor was restored from: until its text is read back (the file of the cache
     * read off the main thread), it is the text to keep if the editor is stopped again.
     */
    private var restoredState: Bundle? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // Store the original URI if this is a txt file being opened
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            originalFileUri.value = intent.data
        }
        // The file saved to last ("Save to device") before the editor was recreated
        savedInstanceState
            ?.let { BundleCompat.getParcelable(it, EXTRA_FILE_URI, Uri::class.java) }
            ?.let { originalFileUri.value = it }
        truncatedFileUri = savedInstanceState?.let {
            BundleCompat.getParcelable(it, EXTRA_TRUNCATED_FILE_URI, Uri::class.java)
        }
        draftName = savedInstanceState?.getString(EXTRA_DRAFT_NAME) ?: UUID.randomUUID().toString()
        restoredState = savedInstanceState
        draftsInUse += draftName
        setupActivityResultLaunchers()
        super.onCreate(savedInstanceState)
        // The text is kept by onSaveInstanceState, which also keeps a text too big for the saved
        // state: not by the view, which would put it whole in the saved state
        binding.EnterBody.isSaveEnabled = false
    }

    override fun onDestroy() {
        super.onDestroy()
        draftsInUse -= draftName
        if (isFinishing) {
            val draft = draftFile(draftName)
            draftScope.launch { draft.delete() }
        }
    }

    private fun setupActivityResultLaunchers() {
        saveAsActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri -> saveToUri(uri) }
                }
            }
    }

    override suspend fun checkSave() {}

    // A text file keeps what is typed as it is: "->" stays "->"
    override val typesArrows: Boolean
        get() = false

    // A file edited in place: a note is only created when converted to a text note
    override val createsNoteInDatabase: Boolean
        get() = false

    override fun configureUI() {
        // Set the file name as the title and make it non-editable
        originalFileUri.collectIn(this) { uri ->
            uri?.let {
                val fileName = getFileName(it)
                if (!fileName.isNullOrEmpty()) {
                    noteModel.title = fileName
                    binding.EnterTitle.setText(fileName)
                    binding.EnterTitle.isEnabled = false
                }
            }
        }

        binding.EnterTitle.setOnNextAction { binding.EnterBody.requestFocus() }

        if (noteModel.isNewNote) {
            binding.EnterBody.requestFocus()
        }
        // Disable text formatting by providing a null callback
        binding.EnterBody.customSelectionActionModeCallback = null
        binding.ContentLayout.setOnClickListener {
            binding.EnterBody.apply {
                requestFocus()
                setSelection(length())
                showKeyboard(this)
            }
        }
    }

    /**
     * The state of the view, of the results expected from other apps (the file chosen to save to),
     * and the text: the file is edited in place, there is no note in the database to come back to
     * after the process is killed in the background.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.apply {
            originalFileUri.value?.let { putParcelable(EXTRA_FILE_URI, it) }
            truncatedFileUri?.let { putParcelable(EXTRA_TRUNCATED_FILE_URI, it) }
            putString(EXTRA_DRAFT_NAME, draftName)
        }
        if (isNoteLoaded) {
            outState.putInt(EXTRA_SELECTION_START, binding.EnterBody.selectionStart)
            outState.putInt(EXTRA_SELECTION_END, binding.EnterBody.selectionEnd)
            saveUnsavedBody(outState)
        } else keepRestoredBody(outState)
    }

    /**
     * Stopped again before its text is shown (the user leaves the app right after coming back to
     * it, or turns the phone, while the text kept in the cache is read): the text restored is kept
     * as it was, the file of the cache with it (only deleted when the editor is closed). Opened for
     * the first time instead, there is nothing to keep: the file is read again.
     */
    private fun keepRestoredBody(outState: Bundle) {
        val state = restoredState ?: return
        state.getString(EXTRA_TEXT)?.let { outState.putString(EXTRA_TEXT, it) }
        if (state.getBoolean(EXTRA_TEXT_IN_DRAFT)) outState.putBoolean(EXTRA_TEXT_IN_DRAFT, true)
        if (state.containsKey(EXTRA_SELECTION_START)) {
            outState.putInt(EXTRA_SELECTION_START, state.getInt(EXTRA_SELECTION_START))
            outState.putInt(EXTRA_SELECTION_END, state.getInt(EXTRA_SELECTION_END))
        }
    }

    /**
     * Keeps the text in [outState], or, when too big for it (the saved state of the app is sent to
     * the system, and makes it fail beyond about 1 MB), in a file of the cache named in it.
     */
    private fun saveUnsavedBody(outState: Bundle) {
        val text = noteModel.body.toString()
        if (text.length <= MAX_TEXT_IN_SAVED_STATE) {
            outState.putString(EXTRA_TEXT, text)
        } else {
            outState.putBoolean(EXTRA_TEXT_IN_DRAFT, true)
            val draft = draftFile(draftName)
            // Not cancelled with the editor (destroyed right after when the system needs memory)
            draftScope.launch {
                try {
                    val written = File(draft.parentFile, "${draft.name}.tmp")
                    draft.parentFile?.mkdirs()
                    written.writeText(text)
                    written.renameTo(draft)
                } catch (e: IOException) {
                    log(
                        TAG,
                        msg = "Keeping the text of the plain text editor failed",
                        throwable = e,
                    )
                }
            }
        }
    }

    override fun onSharedNoteLoaded(sharedNote: SharedNote) {
        if (sharedNote.truncated) truncatedFileUri = intent.data
    }

    override suspend fun restoreUnsavedBody(savedInstanceState: Bundle?): Editable? {
        val state = savedInstanceState ?: return null
        val text =
            state.getString(EXTRA_TEXT)
                ?: if (state.getBoolean(EXTRA_TEXT_IN_DRAFT)) {
                    withContext(Dispatchers.IO) {
                        try {
                            draftFile(draftName).takeIf { it.exists() }?.readText()
                        } catch (e: IOException) {
                            log(TAG, msg = "Reading the kept text failed", throwable = e)
                            null
                        }
                    }
                } else null
        // Without it (the cache emptied by the system), the file is read again
        return text?.let { Editable.Factory.getInstance().newEditable(it) }
    }

    private fun draftFile(name: String) = draftsFolder(this).resolve(name)

    override suspend fun highlightSearchResults(search: String): Int {
        binding.EnterBody.clearHighlights()
        if (search.isEmpty()) {
            return 0
        }
        val text = noteModel.body.toString()
        val occurrences = withContext(Dispatchers.Default) { text.findAllOccurrences(search) }
        binding.EnterBody.highlight(occurrences, -1)
        searchResultIndices = occurrences
        return searchResultIndices!!.size
    }

    override fun selectSearchResult(resultPos: Int) {
        if (resultPos < 0) {
            binding.EnterBody.unselectHighlight()
            return
        }
        searchResultIndices?.get(resultPos)?.let { (startIdx, endIdx) ->
            val selectedLineTop = binding.EnterBody.select(startIdx, endIdx)
            selectedLineTop?.let { binding.ScrollView.scrollTo(0, it) }
        }
    }

    override fun setupListeners() {
        super.setupListeners()
        binding.EnterBody.initHistory(changeHistory) { text ->
            val textChanged = !noteModel.body.toString().contentEquals(text)
            noteModel.body = text
            if (textChanged) {
                updateSearchResults(search.query)
            }
        }
    }

    override fun resetToolbars() {
        binding.Toolbar.setNavigationOnClickListener { finish() }
        binding.Toolbar.setNavigationIcon(R.drawable.close)
        updateTopActions(listOf(EditAction.SEARCH))
    }

    override fun setStateFromModel(savedInstanceState: Bundle?) {
        super.setStateFromModel(savedInstanceState)
        // Remove the modified time display
        binding.Date.visibility = GONE

        updateEditText()
        savedInstanceState?.let {
            val selectionStart = it.getInt(EXTRA_SELECTION_START, -1)
            val selectionEnd = it.getInt(EXTRA_SELECTION_END, -1)
            if (selectionStart > -1) {
                binding.EnterBody.focusAndSelect(selectionStart, selectionEnd)
            }
        }
    }

    private fun updateEditText() {
        binding.EnterBody.text = noteModel.body
    }

    override fun initBottomMenu() {
        super.initBottomMenu()
        binding.BottomAppBarCenter.visibility = VISIBLE
        binding.BottomAppBarLeft.apply {
            removeAllViews()
            addIconButton(R.string.convert_to_text_note, R.drawable.convert_to_text, colorInt) {
                convertToTextNote()
            }
        }
        binding.BottomAppBarRight.apply {
            removeAllViews()
            addIconButton(CommonsR.string.save, R.drawable.save, colorInt) {
                originalFileUri.value?.let { uri ->
                    if (uri == truncatedFileUri) {
                        alertDialogBuilder()
                            .setMessage(R.string.file_too_long_to_save)
                            .setPositiveButton(R.string.save_to_device) { _, _ -> saveAs() }
                            .setCancelButton()
                            .show()
                    } else saveToUri(uri)
                }
            }
            addIconButton(R.string.save_to_device, R.drawable.save_as, colorInt) { saveAs() }
        }
        setBottomAppBarColor(barColor)
    }

    override fun setupAdditionalListeners() {}

    override fun initChangeHistory() {
        changeHistory =
            ChangeHistory().apply {
                canUndo.collectIn(this@EditTextPlainActivity) { canUndo ->
                    undo?.isEnabled = canUndo
                }
                canRedo.collectIn(this@EditTextPlainActivity) { canRedo ->
                    redo?.isEnabled = canRedo
                }
            }
    }

    private fun saveAs() {
        val intent =
            Intent(ACTION_CREATE_DOCUMENT).apply {
                addCategory(CATEGORY_OPENABLE)
                this.type = "text/*"
            }
        saveAsActivityResultLauncher.launch(intent)
    }

    private fun saveToUri(uri: Uri) {
        lifecycleScope.launch {
            try {
                val bytes = noteModel.body.toString().toByteArray()
                withContext(Dispatchers.IO) { contentResolver.writeWhole(uri, bytes) }
                originalFileUri.value = uri
                showToast(R.string.saved_to_device)
            } catch (e: Exception) {
                this@EditTextPlainActivity.alertDialogBuilder()
                    .setTitle(R.string.something_went_wrong)
                    .setMessage(e.message)
                    .setCancelButton()
                    .show()
            }
        }
    }

    // We can't override createNoteTypeActions, so we'll add a button to convert to regular note
    // in the bottom menu instead
    private fun convertToTextNote() {
        // Converted once: a second tap before the editor of the note opens does nothing
        if (converting) return
        converting = true
        lifecycleScope.launch {
            // Save the current note
            val noteId = saveNote(checkAutoSave = false)

            // Create a new intent to open the note in EditNoteActivity
            val intent = Intent(this@EditTextPlainActivity, EditNoteActivity::class.java)
            intent.putExtra(EXTRA_SELECTED_BASE_NOTE, noteId)
            startActivity(intent)
            finish()
        }
    }

    companion object {
        private const val TAG = "EditTextPlainActivity"
        private const val EXTRA_SELECTION_START = "notallyx.intent.extra.EXTRA_SELECTION_START"
        private const val EXTRA_SELECTION_END = "notallyx.intent.extra.EXTRA_SELECTION_END"
        private const val EXTRA_TEXT = "notes.intent.extra.PLAIN_TEXT"
        private const val EXTRA_TEXT_IN_DRAFT = "notes.intent.extra.PLAIN_TEXT_IN_DRAFT"
        private const val EXTRA_DRAFT_NAME = "notes.intent.extra.PLAIN_TEXT_DRAFT_NAME"
        private const val EXTRA_FILE_URI = "notes.intent.extra.PLAIN_TEXT_FILE_URI"
        private const val EXTRA_TRUNCATED_FILE_URI =
            "notes.intent.extra.PLAIN_TEXT_TRUNCATED_FILE_URI"
        private const val DRAFTS_FOLDER = "plain_text_drafts"

        /** The files of the texts kept are written and deleted one at a time, in order. */
        private val draftScope =
            CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

        /** The drafts of the editors of this process: never deleted by [deleteOrphanDrafts]. */
        private val draftsInUse: MutableSet<String> = ConcurrentHashMap.newKeySet()

        /** Age beyond which a draft no editor uses is deleted, see [deleteOrphanDrafts]. */
        internal const val ORPHAN_DRAFT_AGE_MS = 7L * 24 * 60 * 60 * 1000

        private fun draftsFolder(context: Context) = File(context.cacheDir, DRAFTS_FOLDER)

        /**
         * Deletes the drafts that no editor will read again: the text typed in a file, kept in
         * clear in the cache, should not stay there once useless. A draft is only deleted by its
         * editor once closed: it stays when the app crashes, or when the task is removed from the
         * recent apps while the process is dead (the editor never comes back). Deleted at the start
         * of the app, unless used by an editor of this process: a draft written before the device
         * started (a saved state does not survive a restart), or not written again for
         * [ORPHAN_DRAFT_AGE_MS] (each stop of its editor writes it again). The files of a writing
         * cut ("<name>.tmp") too.
         */
        fun deleteOrphanDrafts(context: Context): Job {
            val folder = draftsFolder(context)
            return draftScope.launch {
                val now = System.currentTimeMillis()
                val bootTime = now - SystemClock.elapsedRealtime()
                folder.listFiles()?.forEach { draft ->
                    val modified = draft.lastModified()
                    val orphan =
                        draft.name.removeSuffix(".tmp") !in draftsInUse &&
                            (modified < bootTime || now - modified > ORPHAN_DRAFT_AGE_MS)
                    if (orphan && !draft.delete()) {
                        Log.w(TAG, "Deleting a draft left failed")
                    }
                }
            }
        }

        /**
         * Characters of text kept in the saved state, about 2 bytes each: beyond, the text is kept
         * in a file (the whole saved state of the app should stay well under 1 MB).
         */
        internal const val MAX_TEXT_IN_SAVED_STATE = 20_000
    }
}
