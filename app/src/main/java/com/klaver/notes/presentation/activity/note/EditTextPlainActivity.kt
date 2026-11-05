package com.klaver.notes.presentation.activity.note

import android.annotation.SuppressLint
import android.content.Intent
import android.content.Intent.ACTION_CREATE_DOCUMENT
import android.content.Intent.CATEGORY_OPENABLE
import android.net.Uri
import android.os.Bundle
import android.view.View.GONE
import android.view.View.VISIBLE
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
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
import java.io.IOException
import kotlinx.coroutines.Dispatchers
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

    override fun onCreate(savedInstanceState: Bundle?) {
        // Store the original URI if this is a txt file being opened
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            originalFileUri.value = intent.data
        }
        setupActivityResultLaunchers()
        super.onCreate(savedInstanceState)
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

    @SuppressLint("MissingSuperCall")
    override fun onSaveInstanceState(outState: Bundle) {
        outState.apply {
            putInt(EXTRA_SELECTION_START, binding.EnterBody.selectionStart)
            putInt(EXTRA_SELECTION_END, binding.EnterBody.selectionEnd)
        }
    }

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
                originalFileUri.value?.let { uri -> saveToUri(uri) }
            }
            addIconButton(R.string.save_to_device, R.drawable.save_as, colorInt) {
                val intent =
                    Intent(ACTION_CREATE_DOCUMENT).apply {
                        addCategory(CATEGORY_OPENABLE)
                        this.type = "text/*"
                    }
                saveAsActivityResultLauncher.launch(intent)
            }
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

    private fun saveToUri(uri: Uri) {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val outputStream =
                        contentResolver.openOutputStream(uri)
                            ?: throw IOException("Failed to open output stream for URI: $uri")
                    outputStream.use { it.write(noteModel.body.toString().toByteArray()) }
                }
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
        private const val EXTRA_SELECTION_START = "notallyx.intent.extra.EXTRA_SELECTION_START"
        private const val EXTRA_SELECTION_END = "notallyx.intent.extra.EXTRA_SELECTION_END"
    }
}
