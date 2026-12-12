package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.Spanned
import android.text.style.URLSpan
import android.util.Log
import android.view.Gravity
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.View.GONE
import android.view.View.INVISIBLE
import android.view.ViewGroup.LayoutParams
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.VISIBLE
import android.view.ViewTreeObserver
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.PopupWindow
import androidx.activity.OnBackPressedCallback
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.ChangeBounds
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.showUndoSnackbar
import com.klaver.commons.helpers.ArdoiseMotion
import com.klaver.commons.helpers.getAccentRoles
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.SharedNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.generateBaseNote
import com.klaver.notes.databinding.ActivityEditBinding
import com.klaver.notes.databinding.PopupRemoveLabelBinding
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.addIconButton
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.bindLabels
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.displayEditLabelDialog
import com.klaver.notes.presentation.doOnWindowFocus
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.extractColor
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.getSlightContrastColor
import com.klaver.notes.presentation.isLightColor
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.replaceDifference
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setCompoundDrawableTint
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.presentation.setEnabledSecureFlag
import com.klaver.notes.presentation.setLightStatusAndNavBar
import com.klaver.notes.presentation.setTextSizeSp
import com.klaver.notes.presentation.setupProgressDialog
import com.klaver.notes.presentation.setupReminderChip
import com.klaver.notes.presentation.showKeyboard
import com.klaver.notes.presentation.tintIcons
import com.klaver.notes.presentation.view.misc.EditTextWithWatcher
import com.klaver.notes.presentation.view.misc.SlideFromBottomEdge
import com.klaver.notes.presentation.view.misc.bindColorSwatches
import com.klaver.notes.presentation.view.misc.showSpellCheckOnlyWithFocus
import com.klaver.notes.presentation.view.note.ErrorAdapter
import com.klaver.notes.presentation.view.note.action.AddBottomSheet
import com.klaver.notes.presentation.view.note.action.LabelsBottomSheet
import com.klaver.notes.presentation.view.note.action.MoreNoteBottomSheet
import com.klaver.notes.presentation.view.note.audio.AudioAdapter
import com.klaver.notes.presentation.view.note.document.pageCountBadgeColor
import com.klaver.notes.presentation.view.note.preview.PreviewFileAdapter
import com.klaver.notes.presentation.view.note.preview.PreviewImageAdapter
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.edit.NoteModel
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.presentation.viewmodel.preference.displaySmallerSize
import com.klaver.notes.presentation.viewmodel.preference.editBodySize
import com.klaver.notes.presentation.viewmodel.preference.editTitleSize
import com.klaver.notes.presentation.viewmodel.preference.systemTimeFormat
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.presentation.withAlphaOver
import com.klaver.notes.utils.FileError
import com.klaver.notes.utils.Probe
import com.klaver.notes.utils.attachmentFileOrNull
import com.klaver.notes.utils.changeStatusAndNavigationBarColor
import com.klaver.notes.utils.changehistory.ChangeHistory
import com.klaver.notes.utils.findWebUrls
import com.klaver.notes.utils.getUriForFile
import com.klaver.notes.utils.isInLandscapeMode
import com.klaver.notes.utils.log
import com.klaver.notes.utils.openNote
import com.klaver.notes.utils.security.HiddenNotes
import com.klaver.notes.utils.textMaxLengthFilter
import com.klaver.notes.utils.wrapWithChooser
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.viewModel

abstract class EditActivity(private val type: Type) :
    LockedActivity<ActivityEditBinding>(), LabelsBottomSheet.Host {
    private lateinit var audioAdapter: AudioAdapter
    private lateinit var fileAdapter: PreviewFileAdapter
    protected var search = Search()

    internal val noteModel: EditActivityViewModel by viewModel()
    internal val actionHandler: NoteActionHandler by lazy { NoteActionHandler(this, noteModel) }

    internal lateinit var changeHistory: ChangeHistory
    protected var undo: View? = null
    protected var redo: View? = null
    protected var jumpToTop: View? = null
    protected var jumpToBottom: View? = null

    internal var colorInt: Int = -1
    protected var inputMethodManager: InputMethodManager? = null

    private var wasImeVisible = false
    private var scrollToCursorPending = false
    private var colorPaletteBackCallbackRegistered = false
    private val colorPaletteBackCallback =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                toggleColorPalette(false)
            }
        }

    private val autoSaveHandler = Handler(Looper.getMainLooper())
    /** Whether the note is loaded and shown (the file of a new note read, for one). */
    protected var isNoteLoaded = false
        private set

    private val noteChangedRunnable = Runnable {
        if (isFinishing) return@Runnable
        updateModel()
        val modified = noteModel.isModified()
        isNoteChanged.value = noteModel.isEdited || modified
        // Nothing changed after all (a change undone, the history reset): given back at once
        if (!modified) noteModel.releaseIfSaved()
    }
    private val autoSaveRunnable = Runnable {
        lifecycleScope.launch(Dispatchers.Main) {
            updateModel()
            if (noteModel.isModified()) {
                Log.d(TAG, "Auto-saving note...")
                saveNote(checkAutoSave = false)
            } else {
                noteModel.releaseIfSaved()
            }
        }
    }

    /** Result returned to the screen that opened the note, see [EXTRA_NOTE_EDITED]. */
    internal val resultData = Intent()

    override fun finish() {
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            if (!closeWithoutSaving) checkSave()
            // Moved from the editor: the date "Annuler" gives back to the note
            if (resultData.hasExtra(EXTRA_NOTE_ID)) {
                noteModel.modifiedTimestampWithoutMove?.let {
                    resultData.putExtra(EXTRA_MODIFIED_TIMESTAMP, it)
                }
            }
            isNoteChanged.value = noteModel.isEdited
            if (noteModel.isEdited) {
                resultData.putExtra(EXTRA_NOTE_EDITED, true)
                setResult(RESULT_OK, resultData)
            }
            super.finish()
        }
    }

    protected open suspend fun checkSave() {
        if (noteModel.isEmpty()) {
            noteModel.deleteBaseNote(checkAutoSave = false)
        } else if (noteModel.isModified()) {
            saveNote()
        } else {
            noteModel.checkBackupOnSave()
        }
    }

    /**
     * Set when the app crashes while the note is open: [updateModel] then only takes what is safe
     * to save, the crash can have left the note half changed.
     */
    protected var crashing = false

    /** What to log about the note when the app crashes, without any of its content. */
    protected open fun describeOnCrash(): String? = null

    internal open fun updateModel() {
        noteModel.modifiedTimestamp = System.currentTimeMillis()
    }

    /**
     * Whether a new note is created in the database when the editor opens, so that it has an id to
     * come back to after the process is killed (see [onSaveInstanceState]). Not for a file only
     * edited in [EditTextPlainActivity].
     */
    protected open val createsNoteInDatabase: Boolean
        get() = true

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // A file edited in place has no note in the database: the editor keeps its text itself
        // (see EditTextPlainActivity), and must not create a note here
        if (!createsNoteInDatabase) return
        outState.putLong("id", noteModel.id)
        if (noteModel.isModified()) {
            lifecycleScope.launch { saveNote() }
        }
    }

    open suspend fun saveNote(checkAutoSave: Boolean = true): Long {
        updateModel()
        val folder = noteModel.folder
        return noteModel.saveNote(checkAutoSave).also {
            WidgetProvider.sendBroadcast(application, longArrayOf(it))
            // Written in while in the bin, it left it (B3 of 21f): its labels and actions follow
            if (folder != noteModel.folder && isNoteLoaded && !isFinishing && !crashing) {
                bindLabels()
                updateTopActions()
            }
            // Everything saved: what another device sent for the note meanwhile can be written,
            // and shown here (sous-étape 27)
            if (isNoteLoaded && !isFinishing && !crashing) {
                updateModel()
                noteModel.releaseIfSaved()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val selectedId = intent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, -1L)
        if (selectedId != -1L) {
            lifecycleScope.launch {
                checkSave()
                loadNote(selectedId, null, null, false)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Debug builds: what blocks the screen of the editor (logcat NotesProbe)
        Probe.install(this)
        actionHandler.setupActivityResultLaunchers()
        inputMethodManager =
            ContextCompat.getSystemService(baseContext, InputMethodManager::class.java)
        // The type of the editor, until a note is read: recreated (rotation, theme) with its
        // ViewModel kept, the note is not read again (setState) and keeps its own type (a document
        // in the editor of the notes, a note in the editor of the documents: never converted, D27)
        if (noteModel.originalNote == null) noteModel.type = type
        // A note opened (not created nor recreated): read while the screen is created
        val openedId = intent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, 0L)
        if (savedInstanceState == null && openedId != 0L) noteModel.prefetch(openedId)
        initialiseBinding()

        setContentView(binding.root)
        configureEdgeToEdgeInsets()
        drawOnceNoteLoaded()

        initChangeHistory()
        // The note followed in the database: a version received from another device is shown
        // (sous-étape 27)
        lifecycleScope.launch { noteModel.storedSignals.collect { showStoredChange() } }
        lifecycleScope.launch {
            val persistedId = savedInstanceState?.getLong("id")
            val selectedId = intent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, 0L)
            val id = persistedId ?: selectedId
            loadNote(id, persistedId, savedInstanceState, true)
        }
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                crashing = true
                try {
                    describeOnCrash()?.let { log(TAG, msg = "Note on crash (no text):\n$it") }
                } catch (e: Exception) {
                    log(TAG, msg = "Describing note on crash failed", throwable = e)
                }
                runBlocking(Dispatchers.IO) { saveNote() }
            } catch (e: Exception) {
                log(TAG, msg = "Saving note on Crash failed", throwable = e)
            } finally {
                // Let the system handle the crash
                DEFAULT_EXCEPTION_HANDLER?.uncaughtException(thread, throwable)
            }
        }
    }

    /**
     * The first frame waits for the note to be loaded (at most [FIRST_DRAW_TIMEOUT_MS]): the
     * opening transition shows the note with its color, not an empty window.
     */
    private fun drawOnceNoteLoaded() {
        val start = SystemClock.uptimeMillis()
        binding.root.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val draw =
                        isNoteLoaded || SystemClock.uptimeMillis() - start > FIRST_DRAW_TIMEOUT_MS
                    if (draw) binding.root.viewTreeObserver.removeOnPreDrawListener(this)
                    return draw
                }
            }
        )
    }

    private suspend fun loadNote(
        id: Long,
        persistedId: Long?,
        savedInstanceState: Bundle?,
        initListeners: Boolean,
    ) {
        changeHistory.reset()
        // Recreated (rotation, change of theme, multi-window) with its ViewModel kept: the note is
        // already loaded, with what the user typed or changed since it was opened
        val alreadyLoaded = savedInstanceState != null && noteModel.originalNote != null
        val newNote = !alreadyLoaded && id == 0L
        // What a new note not in the database had before the process was killed
        val restoredBody = if (newNote) restoreUnsavedBody(savedInstanceState) else null
        // Shared text and files, or file opened: read off the main thread (a file can be big, or
        // be downloaded first)
        val sharedNote =
            if (newNote && restoredBody == null && intent.action in SHARED_ACTIONS) {
                withContext(Dispatchers.IO) { intent.generateBaseNote(this@EditActivity) }
            } else null
        // A file opened that can't be read (deleted since, a file of a cloud offline): the editor
        // is closed, without a note left empty in the database
        val unreadable = sharedNote?.fileUnreadable == true && sharedNote.isEmpty()
        if (!alreadyLoaded) {
            // A new note of the hidden notes is hidden
            if (newNote) noteModel.hidden = intent.getBooleanExtra(HiddenNotes.EXTRA_HIDDEN, false)
            noteModel.setState(id, createInDb = createsNoteInDatabase && !unreadable)
        }
        // A hidden note is displayed once unlocked, and never in the recent apps nor in captures
        setEnabledSecureFlag(preferences.secureFlag.value || noteModel.hidden)
        checkHiddenNotesLock()
        // The initial content of a new note (shared text and files, file opened, label of the
        // view) only once, when the note is created: after a recreation, the current content
        // comes from the ViewModel kept, or from the note saved before the process was killed
        // (onSaveInstanceState saves it and keeps its id)
        if (!alreadyLoaded && noteModel.isNewNote) {
            when {
                restoredBody != null -> noteModel.body = restoredBody
                sharedNote != null ->
                    if (!unreadable) {
                        handleSharedNote(sharedNote)
                        onSharedNoteLoaded(sharedNote)
                    }
                intent.action !in SHARED_ACTIONS ->
                    intent.getStringExtra(EXTRA_DISPLAYED_LABEL)?.let {
                        noteModel.setLabels(listOf(it))
                    }
            }
        }

        initBottomMenu()
        resetToolbars()
        // There is no read-only mode anymore: notes saved in read-only mode by older versions are
        // editable again (the value is still stored for backward compatibility)
        noteModel.setViewMode(NoteViewMode.EDIT)
        if (initListeners) setupListeners()
        setStateFromModel(savedInstanceState)
        if (initListeners) configureUI()
        contentScroller.visibility = VISIBLE
        setupEditNoteReminderChip()
        isNoteLoaded = true
        if (unreadable) {
            closeWithoutSaving = true
            finish()
            return
        }
        // Shown: followed in the database from now on, and given back to the synchronisation
        // while nothing is to save
        noteModel.followStored()
        updateModel()
        noteModel.releaseIfSaved()
    }

    /**
     * Shows what changed the note in the database since the version the editor shows (sous-étape
     * 27): a version received from another device (written while the editor did not hold the note,
     * see [NoteModel.releaseIfSaved]), a reminder changed on its screen. It is merged with what the
     * editor shows, changes not saved yet included (`mergeNote`, as the synchronisation merges two
     * devices): nothing typed on either side is lost. The cursor stays on its text, the keyboard as
     * it is. The history of "Undo" starts again when the title, the text or the items change: its
     * steps were made on a text that is not there any more.
     */
    protected suspend fun showStoredChange() {
        if (!isNoteLoaded || isFinishing || crashing) return
        val change = noteModel.storedChange() ?: return
        if (!isNoteLoaded || isFinishing || crashing) return
        updateModel()
        val stored = change.stored
        if (stored == null) {
            // Deleted for good on another device: the editor closes, unless it has changes of
            // its own, saved then (the note comes back, as a note changed on one device and
            // deleted on the other)
            if (!noteModel.isModified()) {
                closeWithoutSaving = true
                finish()
            }
            return
        }
        val shown = noteModel.getBaseNote()
        val merge = noteModel.merge(change.base, shown, stored)
        val merged = merge.note
        if (!noteModel.rebased(change)) return
        noteModel.insertCopies(merge.copies)
        if (merged.type != noteModel.type) {
            // Converted on the other device: opened again in the editor of its type
            noteModel.takeMerged(merged)
            noteModel.type = merged.type
            if (merged != stored) noteModel.saveNote(checkBackupOnSave = false)
            closeWithoutSaving = true
            openNote(noteModel.id, merged.type)
            finish()
            return
        }
        if (merged != shown && !noteModel.sameNote(merged, shown)) {
            // Nothing of the note in the log: only that the editor followed it
            Log.i(TAG, "Open note: a version written in the database is shown")
            showMerged(shown, merged)
        }
        if (merged == stored || noteModel.sameNote(merged, stored)) {
            updateModel()
            noteModel.releaseIfSaved()
        } else {
            // Changes of this editor not saved yet: saved soon, the note held until then
            resetIdleTimer()
        }
    }

    /**
     * Shows [merged] in place of [shown], the note of the editor: the model takes it, the fields
     * follow (see [showStoredChange]).
     */
    protected open fun showMerged(shown: BaseNote, merged: BaseNote) {
        noteModel.takeMerged(merged)
        if (merged.title != shown.title) {
            binding.EnterTitle.showText(merged.title)
        }
        if (merged.labels != shown.labels || merged.folder != shown.folder) bindLabels()
        if (merged.color != shown.color) setColor()
        if (merged.pinned != shown.pinned) bindPinned()
        if (merged.hidden != shown.hidden) {
            setEnabledSecureFlag(preferences.secureFlag.value || noteModel.hidden)
        }
        setupEditNoteReminderChip()
        if (
            merged.title != shown.title ||
                merged.body != shown.body ||
                merged.spans != shown.spans ||
                merged.items != shown.items
        ) {
            changeHistory.reset()
            if (isInSearchMode()) updateSearchResults(search.query)
        }
    }

    /**
     * Replaces the text of this field by [text], only where they differ and without the history:
     * the cursor stays on the text around it, the keyboard as it is.
     */
    protected fun EditTextWithWatcher.showText(text: String) {
        val before = getTextClone().toString()
        if (before == text) return
        keepingCursorBefore {
            var at = 0
            changeText { editable -> at = editable.replaceDifference(before, text) }
            at
        }
        if (hasFocus()) inputMethodManager?.restartInput(this)
    }

    /**
     * Runs [change], which returns where it changed the text of this field. What it added right at
     * the cursor goes after the cursor: the cursor stays at the end of what the user is writing,
     * the next keys don't go to the end of a line of the other device (sous-étape 28).
     */
    protected fun EditTextWithWatcher.keepingCursorBefore(change: () -> Int) {
        val cursor = selectionStart.takeIf { it >= 0 && it == selectionEnd }
        val at = change()
        if (cursor != null && cursor == at && selectionStart != cursor) {
            setSelection(cursor.coerceAtMost(length()))
        }
    }

    /**
     * The text of a new note not saved in the database, as it was when the process was killed (see
     * [EditTextPlainActivity]), or `null`.
     */
    protected open suspend fun restoreUnsavedBody(savedInstanceState: Bundle?): Editable? = null

    /** Called once the shared note or the file opened is in the new note. */
    protected open fun onSharedNoteLoaded(sharedNote: SharedNote) {}

    /** Closed without anything to save: a file opened that could not be read. */
    private var closeWithoutSaving = false

    override fun showsHiddenNotes() = noteModel.hidden

    /**
     * The hidden note is hidden behind the prompt of the screen lock (back to the app, screen
     * turned on): saved at once, the user may close the app rather than unlock it to see the note
     * again.
     */
    override fun onHiddenNotesLocked() {
        if (!isNoteLoaded || isFinishing) return
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        updateModel()
        if (noteModel.isModified()) {
            Log.d(TAG, "Saving the hidden note before asking for the screen lock")
            lifecycleScope.launch(Dispatchers.Main) { saveNote(checkAutoSave = false) }
        }
    }

    override val hiddenNotesPromptTitle = R.string.unlock_hidden_note

    override fun onRestart() {
        super.onRestart()
        // Back from the reminders of the note (written in the database): shown as any change
        lifecycleScope.launch {
            showStoredChange()
            setupEditNoteReminderChip()
        }
    }

    override fun onStart() {
        super.onStart()
        // If launched with an initial search query (from global search), auto-start in-note search
        intent.getStringExtra(EXTRA_INITIAL_SEARCH_QUERY)?.let { initialQuery ->
            if (initialQuery.isNotBlank()) {
                binding.EnterSearchKeyword.postOnAnimation {
                    startSearch()
                    binding.EnterSearchKeyword.setText(initialQuery)
                    binding.EnterSearchKeyword.setSelection(initialQuery.length)
                }
            }
            intent.removeExtra(EXTRA_INITIAL_SEARCH_QUERY)
        }
    }

    private fun configureEdgeToEdgeInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainContentLayout) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // The bottom padding follows the bottom bar position (see below)
            view.updatePadding(
                left = systemBarsInsets.left,
                top = systemBarsInsets.top,
                right = systemBarsInsets.right,
            )
            val isImeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isImeVisible && !wasImeVisible) {
                toggleColorPalette(false)
                scrollToCursorPending = true
            }
            if (isImeVisible != wasImeVisible) {
                wasImeVisible = isImeVisible
                onImeVisibilityChanged(isImeVisible)
            }
            insets
        }
        // The BottomAppBar pads itself with the bottom window insets (keyboard included), so it
        // always sits right above the keyboard / navigation bar. The content ends exactly where
        // the bar starts: the scroll view's visible area is then the really visible one, which
        // lets it scroll the cursor into view
        binding.BottomAppBarLayout.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            bottomBarTop = top
            updateContentBottomPadding()
        }
    }

    /** Whether the keyboard is open. */
    protected val isImeVisible: Boolean
        get() = wasImeVisible

    /** Called when the keyboard opens or closes. */
    protected open fun onImeVisibilityChanged(visible: Boolean) {}

    private var bottomBarTop = -1

    /**
     * Height of a panel displayed over the content, right above the bottom bar (e.g. "Aa"): the
     * content ends above it, so that the cursor and the selected text are scrolled above it too.
     */
    protected var contentOverlayHeight = 0
        set(value) {
            if (field == value) return
            field = value
            scrollToCursorPending = true
            updateContentBottomPadding()
        }

    private fun updateContentBottomPadding() {
        if (bottomBarTop < 0) return
        val contentBottomPadding = binding.root.height - bottomBarTop + contentOverlayHeight
        if (binding.mainContentLayout.paddingBottom != contentBottomPadding) {
            val update = {
                binding.mainContentLayout.updatePadding(bottom = contentBottomPadding)
                if (scrollToCursorPending) {
                    scrollToCursorPending = false
                    scrollToCursorAfterLayout()
                }
            }
            // Posted when called during a layout pass (e.g. from a layout listener), else applied
            // right away: when "Aa" closes as the color row opens, the row must open at its final
            // place, not above the closing panel first
            if (binding.root.isInLayout) binding.mainContentLayout.post { update() } else update()
        }
    }

    /**
     * Once the content has been resized for the keyboard, scrolls the focused text field so that
     * the cursor is visible instead of hidden behind the keyboard.
     */
    private fun scrollToCursorAfterLayout() {
        contentScroller.doOnNextLayout { scrollToCursor() }
    }

    /**
     * The view that scrolls the content of the note: the scroll view of a note, the list of a list
     * (see [EditListActivity]).
     */
    protected open val contentScroller: View
        get() = binding.ScrollView

    /** The views of the content whose controls take the colors of the note, see [setColor]. */
    protected open val contentParts: List<View>
        get() = listOf(binding.ScrollView)

    /**
     * Top of [ActivityEditBinding.NoteHeader] (title, progress of a list...) from the top of the
     * visible area of the content: negative once scrolled up out of view. Null while not laid out.
     */
    protected open fun noteHeaderTop(): Int? =
        binding.ContentLayout.top + binding.NoteHeader.top - binding.ScrollView.scrollY

    /** Scrolls the cursor into view, or the start of the selected text. */
    private fun scrollToCursor() {
        val editText = currentFocus as? EditText ?: return
        editText.post {
            val start = editText.selectionStart.coerceAtLeast(0)
            val end = editText.selectionEnd.coerceAtLeast(0)
            editText.bringPointIntoView(end)
            if (start != end) editText.bringPointIntoView(start)
        }
    }

    /** Button of the bottom bar toggling [ActivityEditBinding.ColorPalette]. */
    private var colorPaletteButton: View? = null

    /** Whether the current gesture started outside the color row and closed it. */
    private var swallowGesture = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // Like a menu, the color row closes when touching anywhere else, and that touch goes no
        // further: it doesn't move the cursor nor open the keyboard. Its own button toggles it
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            swallowGesture =
                ::binding.isInitialized &&
                    binding.ColorPalette.isVisible &&
                    !binding.ColorPalette.containsRawPoint(event) &&
                    colorPaletteButton?.containsRawPoint(event) != true
            if (swallowGesture) toggleColorPalette(false)
        }
        if (swallowGesture) {
            if (
                event.actionMasked == MotionEvent.ACTION_UP ||
                    event.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                swallowGesture = false
            }
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun View.containsRawPoint(event: MotionEvent): Boolean {
        if (!isShown) return false
        val location = IntArray(2)
        getLocationOnScreen(location)
        val x = event.rawX
        val y = event.rawY
        return x >= location[0] &&
            x < location[0] + width &&
            y >= location[1] &&
            y < location[1] + height
    }

    private fun toggleColorPalette(show: Boolean = !binding.ColorPalette.isVisible) {
        if (show == binding.ColorPalette.isVisible) return
        if (show) {
            if (!colorPaletteBackCallbackRegistered) {
                // Registered last so that it takes precedence over the other back callbacks
                onBackPressedDispatcher.addCallback(this, colorPaletteBackCallback)
                colorPaletteBackCallbackRegistered = true
            }
            bindColorPalette()
            onColorPaletteShown()
        }
        // The row slides from behind the bottom bar while the content shrinks, at the same pace
        // (AutoTransition would resize the content first, then fade the colors in)
        TransitionManager.beginDelayedTransition(
            binding.mainContentLayout,
            TransitionSet()
                .setOrdering(TransitionSet.ORDERING_TOGETHER)
                .addTransition(
                    ChangeBounds()
                        .excludeTarget(binding.ColorPalette, true)
                        .excludeChildren(binding.ColorPalette, true)
                )
                .addTransition(SlideFromBottomEdge().addTarget(binding.ColorPalette))
                .setDuration(250)
                .setInterpolator(FastOutSlowInInterpolator()),
        )
        binding.ColorPalette.isVisible = show
        updateBarDividers()
        colorPaletteBackCallback.isEnabled = show
    }

    /** Called when the color row opens, to close the other panels above the bottom bar. */
    protected open fun onColorPaletteShown() {}

    /**
     * Predefined colors, the current custom color (if any) and a last "Other colors…" swatch that
     * opens the custom color picker.
     */
    private fun bindColorPalette() {
        binding.ColorPaletteItems.bindColorSwatches(
            noteModel.color,
            getContrastFontColor(colorInt),
            onColorSelected = { colorString ->
                actionHandler.applyColor(colorString)
                bindColorPalette()
            },
            onOtherColors = {
                toggleColorPalette(false)
                actionHandler.handleAction(EditAction.CHANGE_COLOR)
            },
        )
    }

    /**
     * Called once the listeners are set up. Notes always open without the keyboard (reading),
     * touching the text places the cursor and opens it (writing), see [configureUI] for new notes.
     */
    protected open fun initEditor() {
        binding.EnterTitle.setCanEdit(true)
    }

    override fun onResume() {
        super.onResume()
        // Commons (EdgeToEdgeActivity.onResume) puts the icons of the system bars back on the
        // background colour of the app at each return: here they follow the colour of the note
        if (colorInt != -1) {
            window.setLightStatusAndNavBar(colorInt.isLightColor())
        }
    }

    override fun onDestroy() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        autoSaveHandler.removeCallbacks(noteChangedRunnable)
        super.onDestroy()
    }

    internal fun resetIdleTimer() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        // Every change of the note goes through here (not the first call, before it is loaded)
        if (isNoteLoaded) {
            // Held until saved: what another device sends meanwhile waits (sous-étape 27)
            noteModel.holdWhileChanged()
            autoSaveHandler.removeCallbacks(noteChangedRunnable)
            autoSaveHandler.postDelayed(noteChangedRunnable, NOTE_CHANGED_DELAY_MS)
        }
        val idleTime = preferences.autoSaveAfterIdleTime.value
        if (idleTime > -1) {
            autoSaveHandler.postDelayed(autoSaveRunnable, idleTime.toLong() * 1000)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_AUDIO_PERMISSION -> {
                if (
                    grantResults.isNotEmpty() &&
                        grantResults[0] == PackageManager.PERMISSION_GRANTED
                ) {
                    actionHandler.startRecordAudioActivity()
                } else handleRejection(R.string.to_record_audio)
            }
            NoteActionHandler.REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS -> {
                if (
                    grantResults.isNotEmpty() &&
                        grantResults[0] == PackageManager.PERMISSION_GRANTED
                ) {
                    noteModel.isPinnedToStatus = true
                    bindPinned()
                    refreshStatusBarPin(noteModel.getBaseNote())
                } else handleRejection(R.string.to_pin_note_status_bar)
            }
        }
    }

    protected open fun initChangeHistory() {
        changeHistory =
            ChangeHistory().apply {
                canUndo.collectIn(this@EditActivity) { canUndo -> undo?.isEnabled = canUndo }
                canRedo.collectIn(this@EditActivity) { canRedo -> redo?.isEnabled = canRedo }
                // A change of the history, not its state given again each time the editor starts:
                // the note, loaded before, would be held for nothing (a version received then
                // waited until the next save)
                stackPointer.drop(1).collectIn(this@EditActivity) { _ -> resetIdleTimer() }
            }
    }

    fun finishAfterDeleteForever() = super.finish()

    protected open fun resetToolbars() {
        binding.Toolbar.setNavigationOnClickListener { finish() }
        updateTopActions()
    }

    private var searchJob: Job? = null

    /**
     * Searches [query] again: a [newQuery] (typed in the search field) goes to its first result,
     * otherwise (the content changed) the search stays at its result, gone to only if its position
     * changes.
     */
    protected fun updateSearchResults(query: String, newQuery: Boolean = false) {
        val amountBefore = search.results.value
        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            val amount = highlightSearchResults(query)
            search.setResults(amount)
            if (amount > 0) {
                val before = search.resultPos.value
                val pos =
                    when {
                        newQuery || amountBefore < 1 -> 0
                        before >= amount -> amount - 1
                        else -> before
                    }
                // A new query at the same position as the last one ("1/1" as a letter is typed)
                // goes to its result all the same
                if (newQuery || pos != before) goToSearchResult(pos)
            }
        }
    }

    /**
     * Selects the result at [pos], and shows it (unfolded, scrolled to): even if already at [pos],
     * e.g. the only result, scrolled away or folded again by hand ([Search.resultPos] doesn't emit
     * the same position twice).
     */
    private fun goToSearchResult(pos: Int) {
        search.setResultPos(pos)
        selectSearchResult(pos)
    }

    /**
     * Visibly highlights found search results in the UI.
     *
     * @return amount of search results found
     */
    abstract suspend fun highlightSearchResults(search: String): Int

    abstract fun selectSearchResult(resultPos: Int)

    private var navigationIconBeforeSearch: Drawable? = null

    fun startSearch() {
        binding.Toolbar.apply {
            menu.clear()
            search.nextMenuItem =
                menu
                    .add(CommonsR.string.previous, R.drawable.arrow_upward) {
                        val amount = search.results.value
                        if (amount > 0) {
                            val pos = search.resultPos.value
                            goToSearchResult(if (pos > 0) pos - 1 else amount - 1)
                        }
                    }
                    .setEnabled(false)
            search.prevMenuItem =
                menu
                    .add(CommonsR.string.next, R.drawable.arrow_downward) {
                        val amount = search.results.value
                        if (amount > 0) {
                            val pos = search.resultPos.value
                            goToSearchResult(if (pos < amount - 1) pos + 1 else 0)
                        }
                    }
                    .setEnabled(false)
            setNavigationOnClickListener { endSearch() }
            navigationIconBeforeSearch = navigationIcon
            setNavigationIcon(R.drawable.close)
            setControlsContrastColorForAllViews(colorInt, overwriteBackground = false)
        }
        binding.EnterSearchKeyword.apply {
            visibility = VISIBLE
            requestFocus()
            // Once the window has the focus: started from the "More options" sheet, the search
            // would otherwise ask for the keyboard while the sheet still has it, and the keyboard
            // ignores a view of another window
            doOnWindowFocus { if (isInSearchMode() && hasFocus()) showKeyboard(this) }
        }
        binding.SearchResults.apply {
            text = ""
            visibility = VISIBLE
        }
        updateCompactHeader()
    }

    protected fun isInSearchMode(): Boolean = binding.EnterSearchKeyword.visibility == VISIBLE

    protected fun updateJumpButtonsVisibility(manualSize: Int? = null) {
        jumpToTop?.post {
            val show =
                when (noteModel.type) {
                    Type.NOTE,
                    Type.DOCUMENT ->
                        (manualSize ?: binding.EnterBody.lineCount) >
                            (if (isInLandscapeMode) 30 else 75)
                    Type.LIST ->
                        (manualSize ?: noteModel.items.size) > (if (isInLandscapeMode) 15 else 25)
                }
            jumpToTop?.isVisible = show
            jumpToBottom?.isVisible = show
        }
    }

    protected fun endSearch() {
        binding.EnterSearchKeyword.apply {
            visibility = GONE
            setText("")
        }
        binding.SearchResults.apply {
            visibility = GONE
            text = ""
        }
        resetToolbars()
        binding.Toolbar.navigationIcon = navigationIconBeforeSearch
        binding.Toolbar.setControlsContrastColorForAllViews(colorInt, overwriteBackground = false)
        setCompactHeaderColor(barColor)
        updateCompactHeader()
    }

    /**
     * Bottom bar: attach, (formatting,) color | undo, redo. "Jump to top/bottom" is available with
     * the fast scroller of the content. The dates of the note are in the "More options" sheet.
     */
    protected open fun initBottomMenu() {
        binding.BottomAppBarLeft.apply {
            removeAllViews()
            addIconButton(R.string.adding_files, R.drawable.add_circle, colorInt, marginStart = 0) {
                openAddBottomSheet()
            }
            colorPaletteButton =
                addIconButton(CommonsR.string.change_color, R.drawable.change_color, colorInt) {
                    toggleColorPalette()
                }
        }
        binding.BottomAppBarCenter.visibility = VISIBLE
        binding.BottomAppBarRight.apply {
            removeAllViews()
            undo =
                addIconButton(
                        CommonsR.string.undo,
                        R.drawable.undo,
                        colorInt,
                        marginStart = 0,
                        onLongClick = {
                            try {
                                changeHistory.undoAll()
                            } catch (e: ChangeHistory.ChangeHistoryException) {
                                application.log(TAG, throwable = e)
                            }
                            true
                        },
                    ) {
                        try {
                            changeHistory.undo()
                        } catch (e: ChangeHistory.ChangeHistoryException) {
                            application.log(TAG, throwable = e)
                        }
                    }
                    .apply { isEnabled = changeHistory.canUndo.value }

            redo =
                addIconButton(
                        CommonsR.string.redo,
                        R.drawable.redo,
                        colorInt,
                        marginStart = 2,
                        onLongClick = {
                            try {
                                changeHistory.redoAll()
                            } catch (e: ChangeHistory.ChangeHistoryException) {
                                application.log(TAG, throwable = e)
                            }
                            true
                        },
                    ) {
                        try {
                            changeHistory.redo()
                        } catch (e: ChangeHistory.ChangeHistoryException) {
                            application.log(TAG, throwable = e)
                        }
                    }
                    .apply { isEnabled = changeHistory.canRedo.value }
        }
        setBottomAppBarColor(barColor)
    }

    protected open fun openAddBottomSheet() {
        AddBottomSheet().show(supportFragmentManager, AddBottomSheet.TAG)
    }

    protected open fun openMoreOptionsBottomSheet() {
        MoreNoteBottomSheet().show(supportFragmentManager, MoreNoteBottomSheet.TAG)
    }

    abstract fun configureUI()

    /**
     * Whether the alias of an arrow typed in the title and the text (`->`) becomes its arrow (`→`):
     * the content of a note, not a file edited as it is.
     */
    protected open val typesArrows: Boolean
        get() = true

    open fun setupListeners() {
        binding.EnterTitle.initHistory(changeHistory, typedArrows = typesArrows) { text ->
            noteModel.title = text.trim().toString()
        }
        // Its misspelled words underlined only while the cursor is in it (the text keeps its own)
        binding.EnterTitle.showSpellCheckOnlyWithFocus()
        val textMaxLengthFilter = application.textMaxLengthFilter()
        binding.EnterTitle.filters = textMaxLengthFilter
        binding.EnterBody.filters = textMaxLengthFilter

        search.results
            .combine(search.resultPos) { amount, pos -> Pair(amount, pos) }
            .drop(1)
            .collectIn(this) { (amount, pos) ->
                val hasResults = amount > 0
                binding.SearchResults.text = if (hasResults) "${pos + 1}/$amount" else "0"
                search.nextMenuItem?.isEnabled = hasResults
                search.prevMenuItem?.isEnabled = hasResults
            }

        binding.EnterSearchKeyword.apply {
            doAfterTextChanged { text ->
                val textStr = text.toString()
                if (this@EditActivity.search.query != textStr) {
                    this@EditActivity.search.query = textStr
                    updateSearchResults(this@EditActivity.search.query, newQuery = true)
                }
            }
        }
        setupAdditionalListeners()
    }

    protected open fun setupAdditionalListeners() {
        initEditor()
        // A thin line separates the toolbar from the content only while content scrolls below it
        contentScroller.setOnScrollChangeListener { _, _, _, _, _ -> updateBarDividers() }
        contentScroller.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateBarDividers()
        }
        binding.EnterTitle.doAfterTextChanged { updateCompactHeader() }
    }

    private fun updateBarDividers() {
        binding.ToolbarDivider.isInvisible = !contentScroller.canScrollVertically(-1)
        updateCompactHeader()
    }

    private var compactHeaderShown = false

    /** Whether the progress of a list under the title is faded out, see [fadeListProgress]. */
    private var listProgressFaded = false

    /**
     * Top bar of the shared design: once the title of the content has scrolled out of view, it
     * appears in the bar, between "back" and its actions, with the progress of a list (A1 of 21f:
     * without waiting for the progress under the title to leave too; a list without a title waits
     * for its progress). The progress under the title, still in view then, fades out meanwhile
     * ([fadeListProgress]).
     */
    protected fun updateCompactHeader() {
        val header = binding.CompactHeader
        if (isInSearchMode()) {
            header.animate().cancel()
            header.visibility = GONE
            compactHeaderShown = false
            // The search takes the place of the top bar: the progress under the title at once
            fadeListProgress(false, animate = false)
            return
        }
        val title = binding.EnterTitle.text?.toString()?.trim().orEmpty()
        val hasProgress = binding.ListProgressLayout.isVisible
        binding.CompactTitle.apply {
            if (text.toString() != title) text = title
            isVisible = title.isNotEmpty()
        }
        binding.CompactProgressLayout.isVisible = hasProgress
        val lastBottom =
            if (title.isNotEmpty()) binding.EnterTitle.bottom - binding.EnterTitle.paddingBottom
            else binding.ListProgressLayout.bottom
        val headerTop = noteHeaderTop()
        val show =
            (title.isNotEmpty() || hasProgress) && headerTop != null && headerTop + lastBottom <= 0
        // Shown once: in the top bar, not under the title too. Without a title, the top bar waits
        // for the progress to leave the screen, left as it is
        fadeListProgress(show && title.isNotEmpty())
        if (show == compactHeaderShown) {
            if (header.visibility == GONE) header.visibility = if (show) VISIBLE else INVISIBLE
            return
        }
        compactHeaderShown = show
        val offset = 4.dp.toFloat()
        val duration = resources.getInteger(CommonsR.integer.ardoise_duration_state).toLong()
        header.animate().cancel()
        if (show) {
            header.alpha = 0f
            header.translationY = offset
            header.visibility = VISIBLE
            header
                .animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(duration)
                .setInterpolator(ArdoiseMotion.emphasized())
        } else {
            header
                .animate()
                .alpha(0f)
                .translationY(offset)
                .setDuration(duration)
                .setInterpolator(ArdoiseMotion.emphasized())
                .withEndAction { header.visibility = INVISIBLE }
        }
    }

    /**
     * Fades the progress of a list under the title out while the top bar shows it (the title
     * scrolled away, the progress still in view), and back in, with the same duration and curve as
     * [updateCompactHeader]. Alpha only: the header of the list editor is a row whose height the
     * scrollbar remembers (`ListScrollMetrics`); the row keeps its view, and so its alpha, when it
     * is let go of and shown again. Hidden from accessibility while faded: read in the top bar
     * (`CompactProgressText`).
     */
    private fun fadeListProgress(faded: Boolean, animate: Boolean = true) {
        if (faded == listProgressFaded) return
        listProgressFaded = faded
        val progress = binding.ListProgressLayout
        progress.importantForAccessibility =
            if (faded) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        progress.animate().cancel()
        val alpha = if (faded) 0f else 1f
        if (!animate) {
            progress.alpha = alpha
            return
        }
        progress
            .animate()
            .alpha(alpha)
            .setDuration(resources.getInteger(CommonsR.integer.ardoise_duration_state).toLong())
            .setInterpolator(ArdoiseMotion.emphasized())
    }

    /** Colors of the progress of a list, on [background] (the note or its top bar). */
    protected fun LinearProgressIndicator.setListProgressColors(@ColorInt background: Int) {
        val controlsColor = getContrastFontColor(background)
        setIndicatorColor(
            if (noteModel.color == BaseNote.COLOR_DEFAULT)
                getColorFromAttr(androidx.appcompat.R.attr.colorPrimary)
            else controlsColor.withAlphaOver(0.75f, background)
        )
        trackColor = controlsColor.withAlphaOver(0.14f, background)
    }

    private fun setCompactHeaderColor(@ColorInt color: Int) {
        binding.CompactProgress.setListProgressColors(color)
        binding.CompactProgressText.setTextColor(getContrastFontColor(color).withAlpha(0.72f))
    }

    open fun setStateFromModel(savedInstanceState: Bundle?) {
        // The dates of the note are displayed in the "More options" sheet
        binding.Date.visibility = GONE
        binding.EnterTitle.setText(noteModel.title)
        bindLabels()
        setColor()
    }

    /** Labels as tonal tags, followed by a "+" tag to change them. */
    internal fun bindLabels() {
        binding.LabelGroup.bindLabels(
            noteModel.labels,
            noteModel.textSize,
            paddingTop = true,
            colorInt,
            large = true,
            onAdd =
                if (noteModel.folder != Folder.DELETED) {
                    { actionHandler.handleAction(EditAction.LABELS) }
                } else null,
            onClick =
                if (noteModel.folder != Folder.DELETED) {
                    { tag, label -> showRemoveLabelButton(tag, label) }
                } else null,
            onLongClick = { label ->
                displayEditLabelDialog(label, noteModel) { oldLabel, newLabel ->
                    noteModel.setLabels(noteModel.labels - oldLabel + newLabel)
                    bindLabels()
                }
            },
        )
    }

    /** The labels sheet changes the note, its tags under the title follow. */
    override fun labelsTarget() =
        object : LabelsBottomSheet.Target {
            override val labelsOfNotes: List<List<String>>
                get() = listOf(noteModel.labels.toList())

            override fun setLabelsOfNotes(labels: List<List<String>>) {
                noteModel.setLabels(labels.single())
                bindLabels()
                resetIdleTimer()
            }

            override val color: Int?
                get() = colorInt.takeIf { it != -1 }
        }

    /**
     * Small "Remove" button just below the label [tag]: removes [label] from the note at once, a
     * snackbar gives it back ("Undo").
     */
    private fun showRemoveLabelButton(tag: View, label: String) {
        val button =
            PopupRemoveLabelBinding.inflate(layoutInflater).root.apply {
                contentDescription = getString(R.string.remove_label_named, label)
                if (colorInt != -1) {
                    val ink = ColorStateList.valueOf(getContrastFontColor(colorInt))
                    backgroundTintList = ColorStateList.valueOf(colorInt.getSlightContrastColor())
                    setTextColor(ink)
                    iconTint = ink
                }
            }
        val popup =
            PopupWindow(button, WRAP_CONTENT, WRAP_CONTENT, true).apply {
                isOutsideTouchable = true
                elevation = 6.dp.toFloat()
                animationStyle = android.R.style.Animation_Dialog
            }
        button.setOnClickListener {
            popup.dismiss()
            removeLabel(label)
        }
        // The button has 6dp of transparent inset above its visible part (48dp touch target):
        // its visible part starts 4dp below the label
        popup.showAsDropDown(tag, 0, (-2).dp, Gravity.START)
    }

    private fun removeLabel(label: String) {
        val labelsBefore = noteModel.labels.toList()
        if (label !in labelsBefore) return
        noteModel.setLabels(labelsBefore - label)
        bindLabels()
        resetIdleTimer()
        showUndoSnackbar(
            getString(R.string.label_removed_from_note, label),
            anchor = binding.BottomAppBarLayout,
        ) {
            noteModel.setLabels(labelsBefore)
            bindLabels()
            resetIdleTimer()
        }
    }

    /** Puts what was shared to the app (or the file opened with it) into the new note. */
    protected open fun handleSharedNote(baseNote: SharedNote) {
        noteModel.apply {
            body =
                Editable.Factory.getInstance().newEditable(baseNote.text).apply {
                    findWebUrls().forEach { (urlStart, urlEnd) ->
                        setSpan(
                            URLSpan(baseNote.text.substring(urlStart, urlEnd)),
                            urlStart,
                            urlEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                    }
                }
            title = baseNote.title
            addImages(baseNote.images.map { Uri.parse(it.originalName) }.toTypedArray())
            addFiles(baseNote.files.map { Uri.parse(it.originalName) }.toTypedArray())
        }
    }

    private fun setupImages() {
        val imageAdapter =
            PreviewImageAdapter(noteModel.imageRoot) { position ->
                val intent =
                    Intent(this, ViewImageActivity::class.java).apply {
                        putExtra(ViewImageActivity.EXTRA_POSITION, position)
                        putExtra(EXTRA_SELECTED_BASE_NOTE, noteModel.id)
                    }
                actionHandler.viewImagesActivityResultLauncher.launch(intent)
            }

        imageAdapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {

                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                    binding.ImagePreview.scrollToPosition(positionStart)
                    showImagePosition(positionStart, imageAdapter.itemCount)
                }
            }
        )
        binding.ImagePreview.apply {
            setHasFixedSize(true)
            adapter = imageAdapter
            layoutManager = LinearLayoutManager(this@EditActivity, RecyclerView.HORIZONTAL, false)

            val pagerSnapHelper = PagerSnapHelper()
            pagerSnapHelper.attachToRecyclerView(this)
            // The image the most shown, while it is swiped and after a layout (an image added,
            // scrollToPosition): dx and dy are then 0
            addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        val snappedView = pagerSnapHelper.findSnapView(layoutManager) ?: return
                        val position = recyclerView.getChildAdapterPosition(snappedView)
                        if (position != RecyclerView.NO_POSITION) {
                            showImagePosition(position, imageAdapter.itemCount)
                        }
                    }
                }
            )
        }

        repeatOnLifecycleScope {
            launch {
                noteModel.images.collect { list ->
                    imageAdapter.submitList(list)
                    binding.ImagePreview.isVisible = list.isNotEmpty()
                    // A single image: neither dots nor its place (G2 of 21g)
                    binding.ImagePreviewPosition.isVisible = list.size > 1
                    binding.ImagePreviewDots.isVisible = list.size > 1
                    binding.ImagePreviewDots.count = list.size
                    showImagePosition(
                        binding.ImagePreviewDots.current.coerceAtMost(list.size - 1),
                        list.size,
                    )
                }
            }
        }
    }

    /**
     * The image shown among those of the note (G2 of 21g): its dot in the accent color, "2 / 5" in
     * the corner of the image, always visible as soon as there are several.
     */
    private fun showImagePosition(position: Int, count: Int) {
        if (position < 0 || count < 1) return
        binding.ImagePreviewDots.current = position
        binding.ImagePreviewPosition.text = getString(R.string.count, position + 1, count)
    }

    /**
     * The badge "2 / 5" on the image, as the one of the number of pages of a document: the scrim of
     * the dark theme in both themes, white words, whatever the color of the note.
     */
    private fun paintImageBadges() {
        binding.ImagePreviewPosition.apply {
            setTextColor(android.graphics.Color.WHITE)
            setCompoundDrawableTint(android.graphics.Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(pageCountBadgeColor())
        }
        binding.ImagePreviewDots.apply {
            activeColor = getAccentRoles().accent
            inactiveColor = getContrastFontColor(colorInt).withAlpha(0.3f)
        }
    }

    private fun setupFiles() {
        fileAdapter =
            PreviewFileAdapter({ fileAttachment ->
                val file =
                    noteModel.filesRoot?.attachmentFileOrNull(fileAttachment.localName)
                        ?: return@PreviewFileAdapter
                // A PDF opens in the viewer of Notes (A26 of 21b), the other files in another app
                if (ViewPdfActivity.shows(fileAttachment)) {
                    startActivity(
                        ViewPdfActivity.intent(this, file, fileAttachment, noteModel.hidden)
                    )
                    return@PreviewFileAdapter
                }
                val intent =
                    Intent(Intent.ACTION_VIEW)
                        .apply {
                            val uri = this@EditActivity.getUriForFile(file)
                            setDataAndType(uri, fileAttachment.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        .wrapWithChooser(this@EditActivity)
                startActivity(intent)
            }) { fileAttachment ->
                this.alertDialogBuilder()
                    .setMessage(getString(R.string.delete_file, fileAttachment.originalName))
                    .setCancelButton()
                    .setPositiveButton(CommonsR.string.delete) { _, _ ->
                        noteModel.deleteFiles(arrayListOf(fileAttachment))
                    }
                    .show()
                return@PreviewFileAdapter true
            }

        binding.FilesPreview.apply {
            setHasFixedSize(true)
            adapter = fileAdapter
            layoutManager =
                LinearLayoutManager(this@EditActivity, LinearLayoutManager.HORIZONTAL, false)
        }
        repeatOnLifecycleScope {
            launch {
                noteModel.files.collect { list ->
                    fileAdapter.submitList(list)
                    val visible = list.isNotEmpty()
                    binding.FilesPreview.apply {
                        isVisible = visible
                        if (visible) {
                            post {
                                scrollToPosition(fileAdapter.itemCount)
                                requestLayout()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun displayFileErrors(errors: List<FileError>) {
        val recyclerView =
            RecyclerView(this).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                adapter = ErrorAdapter(errors)
                layoutManager = LinearLayoutManager(this@EditActivity)

                scrollIndicators = View.SCROLL_INDICATOR_TOP or View.SCROLL_INDICATOR_BOTTOM
            }

        val message =
            if (errors.isNotEmpty() && errors[0].fileType == NoteModel.FileType.IMAGE) {
                R.plurals.cant_add_images
            } else {
                R.plurals.cant_add_files
            }
        val title = getQuantityString(message, errors.size)
        this.alertDialogBuilder()
            .setTitle(title)
            .setView(recyclerView)
            .setCancelButton()
            .setCancelable(false)
            .show()
    }

    private fun setupAudios() {
        audioAdapter = AudioAdapter { position: Int ->
            if (position != -1) {
                val audio = noteModel.audios.value[position]
                val intent = Intent(this, PlayAudioActivity::class.java)
                intent.putExtra(PlayAudioActivity.EXTRA_AUDIO, audio)
                actionHandler.playAudioActivityResultLauncher.launch(intent)
            }
        }
        binding.AudioRecyclerView.apply {
            adapter = audioAdapter
            // As tall as its recordings: never scrolled itself, the content scrolls when dragged
            // over it (in a list, its rows are rows of the list, which doesn't take part in nested
            // scrolling)
            layoutManager =
                object : LinearLayoutManager(this@EditActivity) {
                    override fun canScrollVertically() = false
                }
        }

        repeatOnLifecycleScope {
            launch {
                noteModel.audios.collect { list ->
                    audioAdapter.submitList(list)
                    binding.AudioHeader.isVisible = list.isNotEmpty()
                    binding.AudioRecyclerView.isVisible = list.isNotEmpty()
                }
            }
        }
    }

    open fun setColor() {
        colorInt = extractColor(noteModel.color)
        changeStatusAndNavigationBarColor(colorInt)
        window.setLightStatusAndNavBar(colorInt.isLightColor())
        binding.apply {
            ScrollView.setBackgroundColor(colorInt)
            contentParts.forEach { it.setControlsContrastColorForAllViews(colorInt) }
            root.setBackgroundColor(colorInt)
            MainListView.setBackgroundColor(colorInt)
            EditNoteReminderChip.setControlsContrastColorForAllViews(colorInt)
        }
        paintImageBadges()
        setTopActionBarColor(barColor)
        setBottomAppBarColor(barColor)
        if (::fileAdapter.isInitialized) fileAdapter.setColor(colorInt)
        if (::audioAdapter.isInitialized) audioAdapter.setColor(colorInt)
    }

    protected fun setTopActionBarColor(@ColorInt color: Int) {
        binding.Toolbar.apply {
            backgroundTintList = ColorStateList.valueOf(color)
            setControlsContrastColorForAllViews(color)
            // White symbols of Commons: tinted as the other controls of the bar
            menu.tintIcons(context, getContrastFontColor(color))
        }
        setCompactHeaderColor(color)
        setBarDividersColor(color)
    }

    /** Applied after the bars are tinted, which would otherwise make the lines opaque. */
    private fun setBarDividersColor(@ColorInt color: Int) {
        val dividerColor = getContrastFontColor(color).withAlpha(0.14f)
        listOf(binding.ToolbarDivider, binding.BottomAppBarDivider, binding.ColorPaletteDivider)
            .forEach { divider ->
                divider.backgroundTintList = null
                divider.setBackgroundColor(dividerColor)
            }
    }

    protected fun setBottomAppBarColor(@ColorInt color: Int) {
        binding.apply {
            BottomAppBar.setBackgroundColor(color)
            BottomAppBar.setControlsContrastColorForAllViews(color)
            BottomAppBarLayout.backgroundTint = ColorStateList.valueOf(color)
            ColorPalette.setBackgroundColor(color)
            if (ColorPalette.isVisible) bindColorPalette()
        }
        setBarDividersColor(color)
    }

    private fun initialiseBinding() {
        binding = ActivityEditBinding.inflate(layoutInflater)
        when (type) {
            Type.NOTE,
            Type.DOCUMENT -> binding.ListFooter.visibility = GONE
            Type.LIST -> binding.EnterBody.visibility = GONE
        }

        binding.EnterTitle.setTextSizeSp(noteModel.textSize.editTitleSize)
        binding.Date.setTextSizeSp(noteModel.textSize.displaySmallerSize)
        binding.EnterBody.setTextSizeSp(noteModel.textSize.editBodySize)

        setupImages()
        setupFiles()
        setupAudios()
        noteModel.addingFiles.setupProgressDialog(this)
        repeatOnLifecycleScope {
            launch {
                noteModel.eventBus.collect { event ->
                    event?.handle { errors -> displayFileErrors(errors) }
                }
            }
        }

        binding.root.isSaveFromParentEnabled = false
    }

    fun bindPinned() {
        updateTopActions()
    }

    /** The actions of the top bar before "more options": pin. */
    protected open val topActions: List<EditAction>
        get() = TOP_ACTIONS

    /** Fixed top bar: back, pin and "more options" (all the other actions are in the sheet). */
    protected fun updateTopActions(actions: List<EditAction> = topActions) {
        binding.Toolbar.menu.apply {
            clear()
            actions.forEachIndexed { idx, action ->
                val (title, icon) =
                    action.getTitleAndIcon(
                        noteModel.pinned,
                        noteModel.folder,
                        noteModel.type,
                        noteModel.isPinnedToStatus,
                    )
                add(title, icon, MenuItem.SHOW_AS_ACTION_ALWAYS, itemId = idx) {
                    actionHandler.handleAction(action)
                }
            }
            // All actions are available in the "more options" sheet
            add(
                R.string.tap_for_more_options,
                R.drawable.more_vert,
                MenuItem.SHOW_AS_ACTION_ALWAYS,
                itemId = MORE_OPTIONS_ITEM_ID,
            ) {
                openMoreOptionsBottomSheet()
            }
        }
        setTopActionBarColor(barColor)
    }

    /**
     * Note without colour: bars on the design token `bar`; otherwise, the colour of the note. The
     * token is translucent: it is composited over the background of the note to be opaque,
     * otherwise the layers painted one over the other (bottom bar and its content, palette) do not
     * have the same tint.
     */
    protected val barColor: Int
        get() =
            if (noteModel.color == BaseNote.COLOR_DEFAULT)
                ColorUtils.compositeColors(getColorFromAttr(CommonsR.attr.ardoiseBar), colorInt)
            else colorInt

    fun setupEditNoteReminderChip() {
        noteModel.originalNote?.let { note ->
            binding.EditNoteReminderChip.setupReminderChip(
                note,
                DateFormat.MEDIUM,
                systemTimeFormat(),
                noteModel.textSize.displaySmallerSize,
            )
            binding.EditNoteReminderChip.setOnClickListener {
                val intent =
                    Intent(this@EditActivity, RemindersActivity::class.java)
                        .putExtra(RemindersActivity.NOTE_ID, note.id)
                startActivity(intent)
            }
        }
    }

    class Search(
        var query: String = "",
        var prevMenuItem: MenuItem? = null,
        var nextMenuItem: MenuItem? = null,
    ) {
        val resultPos: StateFlow<Int>
            field = MutableStateFlow(-1)
        val results: StateFlow<Int>
            field = MutableStateFlow(-1)

        fun setResultPos(pos: Int) {
            resultPos.value = pos
        }

        fun setResults(res: Int) {
            results.value = res
        }
    }

    companion object {
        private const val TAG = "EditActivity"
        private const val MORE_OPTIONS_ITEM_ID = 100
        /** How long the first frame waits for the note at most, see [drawOnceNoteLoaded]. */
        private const val FIRST_DRAW_TIMEOUT_MS = 1_000L
        private val TOP_ACTIONS = listOf(EditAction.PIN)
        /** The actions of a note shared to the app or of a file opened with it. */
        private val SHARED_ACTIONS =
            setOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE, Intent.ACTION_VIEW)
        const val REQUEST_AUDIO_PERMISSION = 36

        const val EXTRA_SELECTED_BASE_NOTE = "notallyx.intent.extra.SELECTED_BASE_NOTE"
        const val EXTRA_NOTE_ID = "notallyx.intent.extra.NOTE_ID"
        /**
         * Where a new document starts from ([EditDocumentActivity]): the name of a
         * [com.klaver.notes.presentation.view.main.DocumentSource], see
         * [com.klaver.notes.presentation.activity.main.MainActivity.startNewDocument].
         */
        const val EXTRA_DOCUMENT_SOURCE = "notes.intent.extra.DOCUMENT_SOURCE"
        const val EXTRA_FOLDER_FROM = "notallyx.intent.extra.FOLDER_FROM"
        const val EXTRA_FOLDER_TO = "notallyx.intent.extra.FOLDER_TO"
        /** The note has been hidden (`true`) or shown again (`false`) from its editor. */
        const val EXTRA_HIDDEN_TO = "notes.intent.extra.HIDDEN_TO"
        /** The date of modification of a note moved from its editor, without the move. */
        const val EXTRA_MODIFIED_TIMESTAMP = "notes.intent.extra.MODIFIED_TIMESTAMP"
        /** Whether the note has been changed: the list it was opened from goes back to its top. */
        const val EXTRA_NOTE_EDITED = "notes.intent.extra.NOTE_EDITED"

        /**
         * Whether the note being edited differs from when it was opened, updated while editing. The
         * list it was opened from, hidden meanwhile, goes back to its top before appearing again,
         * including in the preview of the back gesture (before [EXTRA_NOTE_EDITED] is returned).
         */
        val isNoteChanged = MutableStateFlow(false)

        private const val NOTE_CHANGED_DELAY_MS = 200L
        const val EXTRA_INITIAL_SEARCH_QUERY = "notallyx.intent.extra.INITIAL_SEARCH_QUERY"

        val DEFAULT_EXCEPTION_HANDLER = Thread.getDefaultUncaughtExceptionHandler()
    }
}
