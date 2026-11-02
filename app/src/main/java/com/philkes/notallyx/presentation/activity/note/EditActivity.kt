package com.philkes.notallyx.presentation.activity.note

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.Spanned
import android.text.format.DateUtils
import android.text.style.URLSpan
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.view.View.GONE
import android.view.ViewGroup.LayoutParams
import android.view.ViewGroup.VISIBLE
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.annotation.ColorInt
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.generateBaseNote
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.databinding.ActivityEditBinding
import com.philkes.notallyx.presentation.activity.LockedActivity
import com.philkes.notallyx.presentation.activity.main.MainActivity
import com.philkes.notallyx.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.philkes.notallyx.presentation.activity.main.MainActivity.Companion.EXTRA_SKIP_START_VIEW_ON_BACK
import com.philkes.notallyx.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.philkes.notallyx.presentation.activity.note.reminders.RemindersActivity
import com.philkes.notallyx.presentation.add
import com.philkes.notallyx.presentation.addIconButton
import com.philkes.notallyx.presentation.bindLabels
import com.philkes.notallyx.presentation.collectIn
import com.philkes.notallyx.presentation.displayEditLabelDialog
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.extractColor
import com.philkes.notallyx.presentation.format
import com.philkes.notallyx.presentation.getContrastFontColor
import com.philkes.notallyx.presentation.getQuantityString
import com.philkes.notallyx.presentation.hideKeyboard
import com.philkes.notallyx.presentation.isLightColor
import com.philkes.notallyx.presentation.repeatOnLifecycleScope
import com.philkes.notallyx.presentation.setCancelButton
import com.philkes.notallyx.presentation.setControlsContrastColorForAllViews
import com.philkes.notallyx.presentation.setLightStatusAndNavBar
import com.philkes.notallyx.presentation.setTextSizeSp
import com.philkes.notallyx.presentation.setupProgressDialog
import com.philkes.notallyx.presentation.setupReminderChip
import com.philkes.notallyx.presentation.showKeyboard
import com.philkes.notallyx.presentation.view.note.ErrorAdapter
import com.philkes.notallyx.presentation.view.note.action.ActionSelectionBottomSheet
import com.philkes.notallyx.presentation.view.note.action.AddBottomSheet
import com.philkes.notallyx.presentation.view.note.action.MoreNoteBottomSheet
import com.philkes.notallyx.presentation.view.note.audio.AudioAdapter
import com.philkes.notallyx.presentation.view.note.preview.PreviewFileAdapter
import com.philkes.notallyx.presentation.view.note.preview.PreviewImageAdapter
import com.philkes.notallyx.presentation.viewmodel.edit.EditActivityViewModel
import com.philkes.notallyx.presentation.viewmodel.edit.NoteModel
import com.philkes.notallyx.presentation.viewmodel.preference.DateFormat
import com.philkes.notallyx.presentation.viewmodel.preference.EditAction
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences
import com.philkes.notallyx.presentation.viewmodel.preference.TimeFormat
import com.philkes.notallyx.presentation.viewmodel.preference.displaySmallerSize
import com.philkes.notallyx.presentation.viewmodel.preference.editBodySize
import com.philkes.notallyx.presentation.viewmodel.preference.editTitleSize
import com.philkes.notallyx.presentation.viewmodel.preference.isAutoSortChecked
import com.philkes.notallyx.presentation.widget.WidgetProvider
import com.philkes.notallyx.presentation.withAlpha
import com.philkes.notallyx.utils.FileError
import com.philkes.notallyx.utils.changeStatusAndNavigationBarColor
import com.philkes.notallyx.utils.changehistory.ChangeHistory
import com.philkes.notallyx.utils.findWebUrls
import com.philkes.notallyx.utils.getUriForFile
import com.philkes.notallyx.utils.isInLandscapeMode
import com.philkes.notallyx.utils.log
import com.philkes.notallyx.utils.textMaxLengthFilter
import com.philkes.notallyx.utils.wrapWithChooser
import java.io.File
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.androidx.viewmodel.ext.android.viewModel

abstract class EditActivity(private val type: Type) : LockedActivity<ActivityEditBinding>() {
    private lateinit var audioAdapter: AudioAdapter
    private lateinit var fileAdapter: PreviewFileAdapter
    protected var search = Search()

    internal val notallyModel: EditActivityViewModel by viewModel()
    protected val actionHandler: NoteActionHandler by lazy { NoteActionHandler(this, notallyModel) }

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

    protected val canEdit
        get() = notallyModel.viewMode.value == NoteViewMode.EDIT

    private val autoSaveHandler = Handler(Looper.getMainLooper())
    private val autoSaveRunnable = Runnable {
        lifecycleScope.launch(Dispatchers.Main) {
            updateModel()
            if (notallyModel.isModified()) {
                Log.d(TAG, "Auto-saving note...")
                saveNote(checkAutoSave = false)
            }
        }
    }

    override fun finish() {
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            checkSave()
            super.finish()
        }
    }

    protected open suspend fun checkSave() {
        if (notallyModel.isEmpty()) {
            notallyModel.deleteBaseNote(checkAutoSave = false)
        } else if (notallyModel.isModified()) {
            saveNote()
        } else {
            notallyModel.checkBackupOnSave()
        }
    }

    internal open fun updateModel() {
        notallyModel.modifiedTimestamp = System.currentTimeMillis()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("id", notallyModel.id)
        if (notallyModel.isModified()) {
            lifecycleScope.launch { saveNote() }
        }
    }

    open suspend fun saveNote(checkAutoSave: Boolean = true): Long {
        updateModel()
        return notallyModel.saveNote(checkAutoSave).also {
            WidgetProvider.sendBroadcast(application, longArrayOf(it))
            // Also called from a background thread when the app crashes
            if (Looper.myLooper() == Looper.getMainLooper()) {
                updateModifiedStamp()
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
        actionHandler.setupActivityResultLaunchers()
        inputMethodManager =
            ContextCompat.getSystemService(baseContext, InputMethodManager::class.java)
        notallyModel.type = type
        initialiseBinding()
        setContentView(binding.root)
        configureEdgeToEdgeInsets()

        initChangeHistory()
        // Keeps the relative modification time ("Modified 2 min ago") up to date
        repeatOnLifecycleScope {
            while (isActive) {
                delay(MODIFIED_STAMP_REFRESH_MS)
                updateModifiedStamp()
            }
        }
        lifecycleScope.launch {
            val persistedId = savedInstanceState?.getLong("id")
            val selectedId = intent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, 0L)
            val id = persistedId ?: selectedId
            loadNote(id, persistedId, savedInstanceState, true)
        }
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                updateModel()
                runBlocking(Dispatchers.IO) { saveNote() }
            } catch (e: Exception) {
                log(TAG, msg = "Saving note on Crash failed", throwable = e)
            } finally {
                // Let the system handle the crash
                DEFAULT_EXCEPTION_HANDLER?.uncaughtException(thread, throwable)
            }
        }
    }

    private suspend fun loadNote(
        id: Long,
        persistedId: Long?,
        savedInstanceState: Bundle?,
        initListeners: Boolean,
    ) {
        changeHistory.reset()
        if (persistedId == null || notallyModel.originalNote == null) {
            notallyModel.setState(id, intent.data == null)
        }
        if (notallyModel.isNewNote) {
            when (intent.action) {
                Intent.ACTION_SEND,
                Intent.ACTION_SEND_MULTIPLE,
                Intent.ACTION_VIEW -> handleSharedNote()

                else ->
                    intent.getStringExtra(EXTRA_DISPLAYED_LABEL)?.let {
                        notallyModel.setLabels(listOf(it))
                    }
            }
        }

        initBottomMenu()
        resetToolbars()
        if (initListeners) setupListeners()
        setStateFromModel(savedInstanceState)

        if (
            !notallyModel.isNewNote && notallyModel.type == Type.LIST && savedInstanceState == null
        ) {
            val lastUsedViewMode = notallyModel.viewMode.value
            notallyModel.setViewMode(
                preferences.defaultListNoteViewMode.value.toNoteViewMode(lastUsedViewMode)
            )
        }
        if (initListeners) configureUI()
        binding.ScrollView.visibility = VISIBLE
        setupEditNoteReminderChip()
    }

    override fun onRestart() {
        super.onRestart()
        lifecycleScope.launch {
            notallyModel.refreshOriginalNote()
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
        WindowCompat.setDecorFitsSystemWindows(window, false)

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
            wasImeVisible = isImeVisible
            insets
        }
        // The BottomAppBar pads itself with the bottom window insets (keyboard included), so it
        // always sits right above the keyboard / navigation bar. The content ends exactly where
        // the bar starts: the scroll view's visible area is then the really visible one, which
        // lets it scroll the cursor into view
        binding.BottomAppBarLayout.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            val contentBottomPadding = binding.root.height - top
            if (binding.mainContentLayout.paddingBottom != contentBottomPadding) {
                binding.mainContentLayout.post {
                    binding.mainContentLayout.updatePadding(bottom = contentBottomPadding)
                    if (scrollToCursorPending) {
                        scrollToCursorPending = false
                        scrollToCursorAfterLayout()
                    }
                }
            }
        }
    }

    /**
     * Once the content has been resized for the keyboard, scrolls the focused text field so that
     * the cursor is visible instead of hidden behind the keyboard.
     */
    private fun scrollToCursorAfterLayout() {
        binding.ScrollView.doOnNextLayout {
            val editText = currentFocus as? EditText ?: return@doOnNextLayout
            editText.post { editText.bringPointIntoView(editText.selectionEnd.coerceAtLeast(0)) }
        }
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
        }
        TransitionManager.beginDelayedTransition(
            binding.mainContentLayout,
            AutoTransition().setDuration(200).setInterpolator(FastOutSlowInInterpolator()),
        )
        binding.ColorPalette.isVisible = show
        colorPaletteBackCallback.isEnabled = show
    }

    /** Predefined colors only: custom colors stay available in the "More options" sheet. */
    private fun bindColorPalette() {
        val container = binding.ColorPaletteItems
        container.removeAllViews()
        val ringColor = getContrastFontColor(colorInt)
        Color.entries.forEach { color ->
            val colorString = color.toColorString()
            val swatchColor = extractColor(colorString)
            val selected = notallyModel.color == colorString
            container.addView(
                ImageView(this).apply {
                    layoutParams =
                        LinearLayout.LayoutParams(COLOR_SWATCH_SIZE.dp, COLOR_SWATCH_SIZE.dp)
                            .apply { setMargins(6.dp, 0, 6.dp, 0) }
                    background =
                        GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(swatchColor)
                            if (selected) setStroke(2.dp, ringColor)
                            else setStroke(1.dp, ringColor.withAlpha(0.25f))
                        }
                    scaleType = ImageView.ScaleType.CENTER
                    if (selected) {
                        setImageResource(R.drawable.check)
                        imageTintList = ColorStateList.valueOf(getContrastFontColor(swatchColor))
                    }
                    contentDescription =
                        if (color == Color.DEFAULT) getString(R.string.default_color)
                        else color.name.lowercase().replaceFirstChar { it.uppercase() }
                    TooltipCompat.setTooltipText(this, contentDescription)
                    isSelected = selected
                    setOnClickListener {
                        actionHandler.applyColor(colorString)
                        bindColorPalette()
                    }
                }
            )
        }
    }

    open fun toggleCanEdit(mode: NoteViewMode) {
        binding.EnterTitle.apply {
            if (isFocused) {
                when {
                    mode == NoteViewMode.EDIT -> showKeyboard(this)
                    else -> hideKeyboard(this)
                }
            }
            setCanEdit(mode == NoteViewMode.EDIT)
        }
    }

    override fun onDestroy() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        super.onDestroy()
    }

    internal fun resetIdleTimer() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        val idleTime = preferences.autoSaveAfterIdleTime.value
        if (idleTime > -1) {
            autoSaveHandler.postDelayed(autoSaveRunnable, idleTime.toLong() * 1000)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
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
                    notallyModel.isPinnedToStatus = true
                    bindPinned()
                    refreshStatusBarPin(notallyModel.getBaseNote())
                } else handleRejection(R.string.to_pin_note_status_bar)
            }
        }
    }

    protected open fun initChangeHistory() {
        changeHistory =
            ChangeHistory().apply {
                canUndo.collectIn(this@EditActivity) { canUndo -> undo?.isEnabled = canUndo }
                canRedo.collectIn(this@EditActivity) { canRedo -> redo?.isEnabled = canRedo }
                stackPointer.collectIn(this@EditActivity) { _ -> resetIdleTimer() }
            }
    }

    fun finishAfterDeleteForever() = super.finish()

    private fun showActionSelectionDialog(
        oldAction: EditAction,
        index: Int,
        isBottomBar: Boolean = false,
    ) {
        val actions = EditAction.entries.filter { it != EditAction.RESTORE }
        ActionSelectionBottomSheet(
                actions,
                notallyModel,
                oldAction,
                title = getString(R.string.swap_action),
                onReset = {
                    val prefs = NotallyXPreferences.getInstance(this)
                    if (isBottomBar) {
                        prefs.editNoteActivityBottomAction.save(
                            NotallyXPreferences.DEFAULT_EDIT_NOTE_BOTTOM_ACTION
                        )
                    } else {
                        val currentActions =
                            prefs.getSafeEditNoteActivityTopActions().toMutableList()
                        if (index in currentActions.indices) {
                            currentActions[index] =
                                NotallyXPreferences.DEFAULT_EDIT_NOTE_TOP_ACTIONS[index]
                            prefs.editNoteActivityTopActions.save(currentActions)
                        }
                    }
                },
                colorInt,
            ) { newAction ->
                val prefs = NotallyXPreferences.getInstance(this)
                if (isBottomBar) {
                    prefs.editNoteActivityBottomAction.save(newAction)
                } else {
                    val currentActions = prefs.getSafeEditNoteActivityTopActions().toMutableList()
                    if (index in currentActions.indices) {
                        currentActions[index] = newAction
                        prefs.editNoteActivityTopActions.save(currentActions)
                    }
                }
            }
            .show(supportFragmentManager, ActionSelectionBottomSheet.TAG)
    }

    protected open fun resetToolbars() {
        binding.Toolbar.setNavigationOnClickListener { finish() }
        updateTopActions(preferences.getSafeEditNoteActivityTopActions())
        binding.ReadOnlyChip.setOnClickListener {
            actionHandler.handleAction(EditAction.TOGGLE_VIEW_MODE)
        }
    }

    private var searchJob: Job? = null

    protected fun updateSearchResults(query: String) {
        val amountBefore = search.results.value
        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            val amount = highlightSearchResults(query)
            search.setResults(amount)
            if (amount > 0) {
                search.setResultPos(
                    when {
                        amountBefore < 1 -> 0
                        search.resultPos.value >= amount -> amount - 1
                        else -> search.resultPos.value
                    }
                )
            }
        }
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
                    .add(R.string.previous, R.drawable.arrow_upward) {
                        val pos = search.resultPos.value
                        if (pos > 0) {
                            search.setResultPos(pos - 1)
                        } else {
                            search.setResultPos(search.results.value - 1)
                        }
                    }
                    .setEnabled(false)
            search.prevMenuItem =
                menu
                    .add(R.string.next, R.drawable.arrow_downward) {
                        val pos = search.resultPos.value
                        if (pos < search.results.value - 1) {
                            search.setResultPos(pos + 1)
                        } else {
                            search.setResultPos(0)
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
            showKeyboard(this)
        }
        binding.SearchResults.apply {
            text = ""
            visibility = VISIBLE
        }
    }

    protected fun isInSearchMode(): Boolean = binding.EnterSearchKeyword.visibility == VISIBLE

    protected fun updateJumpButtonsVisibility(manualSize: Int? = null) {
        jumpToTop?.post {
            val show =
                when (notallyModel.type) {
                    Type.NOTE ->
                        (manualSize ?: binding.EnterBody.lineCount) >
                            (if (isInLandscapeMode) 30 else 75)
                    Type.LIST ->
                        (manualSize ?: notallyModel.items.size) >
                            (if (isInLandscapeMode) 15 else 25)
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
    }

    /**
     * Bottom bar: attach, (formatting,) color | last modification time | undo, redo. "Jump to
     * top/bottom" is available with the fast scroller of the content.
     */
    protected open fun initBottomMenu() {
        binding.BottomAppBarLeft.apply {
            removeAllViews()
            addIconButton(R.string.adding_files, R.drawable.add_circle, colorInt, marginStart = 0) {
                openAddBottomSheet()
            }
            addIconButton(R.string.change_color, R.drawable.change_color, colorInt) {
                toggleColorPalette()
            }
        }
        binding.BottomAppBarCenter.visibility = VISIBLE
        updateModifiedStamp()
        binding.BottomAppBarRight.apply {
            removeAllViews()
            undo =
                addIconButton(
                        R.string.undo,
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
                        R.string.redo,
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
        setBottomAppBarColor(colorInt)
    }

    protected open fun openAddBottomSheet() {
        AddBottomSheet(actionHandler, colorInt).show(supportFragmentManager, AddBottomSheet.TAG)
    }

    /** Displays the last modification time ("Modified 14:32") in the bottom bar. */
    protected fun updateModifiedStamp() {
        val timestamp = notallyModel.modifiedTimestamp
        val dateFormat = preferences.dateFormatNoteView.value
        val timeFormat = preferences.timeFormatNoteView.value
        binding.ModifiedStamp.apply {
            if (
                notallyModel.id == 0L ||
                    timestamp <= 0 ||
                    (dateFormat == DateFormat.NONE && timeFormat == TimeFormat.NONE)
            ) {
                visibility = GONE
                return
            }
            visibility = VISIBLE
            val date = Date(timestamp)
            val now = System.currentTimeMillis()
            text =
                when {
                    now - timestamp < DateUtils.MINUTE_IN_MILLIS ->
                        getString(R.string.modified_just_now)
                    DateUtils.isToday(timestamp) ->
                        getString(
                            R.string.modified_relative,
                            DateUtils.getRelativeTimeSpanString(
                                timestamp,
                                now,
                                DateUtils.MINUTE_IN_MILLIS,
                                DateUtils.FORMAT_ABBREV_RELATIVE,
                            ),
                        )
                    DateUtils.isToday(timestamp + DateUtils.DAY_IN_MILLIS) ->
                        getString(R.string.modified_yesterday)
                    else ->
                        getString(
                            R.string.modified_on,
                            date.format(dateFormat, timeFormat, ensureFullFormat = true),
                        )
                }
        }
    }

    protected open fun openMoreOptionsBottomSheet() {
        MoreNoteBottomSheet(notallyModel, actionHandler)
            .show(supportFragmentManager, MoreNoteBottomSheet.TAG)
    }

    fun updateToggleViewMode() {
        updateTopActions(preferences.getSafeEditNoteActivityTopActions())
        val readOnly = notallyModel.viewMode.value == NoteViewMode.READ_ONLY
        binding.ReadOnlyChip.isVisible = readOnly
        bindLabels()
    }

    abstract fun configureUI()

    open fun setupListeners() {
        binding.EnterTitle.initHistory(changeHistory) { text ->
            notallyModel.title = text.trim().toString()
        }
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

        search.resultPos.drop(1).collectIn(this) { pos -> selectSearchResult(pos) }

        binding.EnterSearchKeyword.apply {
            doAfterTextChanged { text ->
                val textStr = text.toString()
                if (this@EditActivity.search.query != textStr) {
                    this@EditActivity.search.query = textStr
                    updateSearchResults(this@EditActivity.search.query)
                }
            }
        }
        setupAdditionalListeners()
    }

    protected open fun setupAdditionalListeners() {
        repeatOnLifecycleScope {
            launch {
                notallyModel.viewMode.collect { value ->
                    updateToggleViewMode()
                    toggleCanEdit(value)
                }
            }
            launch {
                preferences.editNoteActivityTopActions.flow.collect { _ ->
                    updateTopActions(preferences.getSafeEditNoteActivityTopActions())
                }
            }
        }
    }

    open fun setStateFromModel(savedInstanceState: Bundle?) {
        // The modification time is displayed in the bottom bar instead of below the title
        binding.Date.visibility = GONE
        binding.EnterTitle.setText(notallyModel.title)
        bindLabels()
        setColor()
        updateModifiedStamp()
    }

    /** Labels as tonal tags, followed by a "+" tag to change them (in edit mode). */
    internal fun bindLabels() {
        binding.LabelGroup.bindLabels(
            notallyModel.labels,
            notallyModel.textSize,
            paddingTop = true,
            colorInt,
            large = true,
            onAdd =
                if (canEdit && notallyModel.folder != Folder.DELETED) {
                    { actionHandler.handleAction(EditAction.LABELS) }
                } else null,
            onClick = { label ->
                val bundle = Bundle()
                bundle.putString(EXTRA_DISPLAYED_LABEL, label)
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.DisplayLabel)
                        putExtra(EXTRA_DISPLAYED_LABEL, label)
                        putExtra(EXTRA_SKIP_START_VIEW_ON_BACK, true)
                    }
                )
            },
            onLongClick = { label ->
                displayEditLabelDialog(label, notallyModel) { oldLabel, newLabel ->
                    notallyModel.labels.apply {
                        remove(oldLabel)
                        add(newLabel)
                    }
                    bindLabels()
                }
            },
        )
    }

    private fun handleSharedNote() {
        val baseNote = intent.generateBaseNote(this)
        notallyModel.apply {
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
            PreviewImageAdapter(notallyModel.imageRoot) { position ->
                val intent =
                    Intent(this, ViewImageActivity::class.java).apply {
                        putExtra(ViewImageActivity.EXTRA_POSITION, position)
                        putExtra(EXTRA_SELECTED_BASE_NOTE, notallyModel.id)
                    }
                actionHandler.viewImagesActivityResultLauncher.launch(intent)
            }

        imageAdapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {

                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                    binding.ImagePreview.scrollToPosition(positionStart)
                    binding.ImagePreviewPosition.text =
                        "${positionStart + 1}/${imageAdapter.itemCount}"
                }
            }
        )
        binding.ImagePreview.apply {
            setHasFixedSize(true)
            adapter = imageAdapter
            layoutManager = LinearLayoutManager(this@EditActivity, RecyclerView.HORIZONTAL, false)

            val pagerSnapHelper = PagerSnapHelper()
            pagerSnapHelper.attachToRecyclerView(this)
            addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                        super.onScrollStateChanged(recyclerView, newState)
                        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                            val snappedView = pagerSnapHelper.findSnapView(layoutManager)
                            if (snappedView != null) {
                                val position = recyclerView.getChildAdapterPosition(snappedView)
                                binding.ImagePreviewPosition.text =
                                    "${position + 1}/${imageAdapter.itemCount}"
                            }
                        }
                    }
                }
            )
        }

        repeatOnLifecycleScope {
            launch {
                notallyModel.images.collect { list ->
                    imageAdapter.submitList(list)
                    binding.ImagePreview.isVisible = list.isNotEmpty()
                    binding.ImagePreviewPosition.isVisible = list.size > 1
                }
            }
        }
    }

    private fun setupFiles() {
        fileAdapter =
            PreviewFileAdapter({ fileAttachment ->
                if (notallyModel.filesRoot == null) {
                    return@PreviewFileAdapter
                }
                val intent =
                    Intent(Intent.ACTION_VIEW)
                        .apply {
                            val file = File(notallyModel.filesRoot, fileAttachment.localName)
                            val uri = this@EditActivity.getUriForFile(file)
                            setDataAndType(uri, fileAttachment.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        .wrapWithChooser(this@EditActivity)
                startActivity(intent)
            }) { fileAttachment ->
                MaterialAlertDialogBuilder(this)
                    .setMessage(getString(R.string.delete_file, fileAttachment.originalName))
                    .setCancelButton()
                    .setPositiveButton(R.string.delete) { _, _ ->
                        notallyModel.deleteFiles(arrayListOf(fileAttachment))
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
                notallyModel.files.collect { list ->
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
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(recyclerView)
            .setCancelButton()
            .setCancelable(false)
            .show()
    }

    private fun setupAudios() {
        audioAdapter = AudioAdapter { position: Int ->
            if (position != -1) {
                val audio = notallyModel.audios.value[position]
                val intent = Intent(this, PlayAudioActivity::class.java)
                intent.putExtra(PlayAudioActivity.EXTRA_AUDIO, audio)
                actionHandler.playAudioActivityResultLauncher.launch(intent)
            }
        }
        binding.AudioRecyclerView.adapter = audioAdapter

        repeatOnLifecycleScope {
            launch {
                notallyModel.audios.collect { list ->
                    audioAdapter.submitList(list)
                    binding.AudioHeader.isVisible = list.isNotEmpty()
                    binding.AudioRecyclerView.isVisible = list.isNotEmpty()
                }
            }
        }
    }

    open fun setColor() {
        colorInt = extractColor(notallyModel.color)
        changeStatusAndNavigationBarColor(colorInt)
        window.setLightStatusAndNavBar(colorInt.isLightColor())
        binding.apply {
            ScrollView.apply {
                setBackgroundColor(colorInt)
                setControlsContrastColorForAllViews(colorInt)
            }
            root.setBackgroundColor(colorInt)
            MainListView.setBackgroundColor(colorInt)
            CheckedListView.setBackgroundColor(colorInt)
            EditNoteReminderChip.setControlsContrastColorForAllViews(colorInt)
            ReadOnlyChip.setControlsContrastColorForAllViews(colorInt)
        }
        setTopActionBarColor(colorInt)
        setBottomAppBarColor(colorInt)
        if (::fileAdapter.isInitialized) fileAdapter.setColor(colorInt)
        if (::audioAdapter.isInitialized) audioAdapter.setColor(colorInt)
    }

    protected fun setTopActionBarColor(@ColorInt color: Int) {
        binding.Toolbar.apply {
            backgroundTintList = ColorStateList.valueOf(color)
            setControlsContrastColorForAllViews(color)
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
    }

    private fun initialiseBinding() {
        binding = ActivityEditBinding.inflate(layoutInflater)
        when (type) {
            Type.NOTE -> {
                binding.AddItem.visibility = GONE
                binding.MainListView.visibility = GONE
                binding.CheckedListView.visibility = GONE
            }
            Type.LIST -> {
                binding.EnterBody.visibility = GONE
                binding.CheckedListView.visibility =
                    if (preferences.listItemSorting.value.isAutoSortChecked) VISIBLE else GONE
            }
        }

        binding.EnterTitle.setTextSizeSp(notallyModel.textSize.editTitleSize)
        binding.Date.setTextSizeSp(notallyModel.textSize.displaySmallerSize)
        binding.EnterBody.setTextSizeSp(notallyModel.textSize.editBodySize)

        setupImages()
        setupFiles()
        setupAudios()
        notallyModel.addingFiles.setupProgressDialog(this)
        repeatOnLifecycleScope {
            launch {
                notallyModel.eventBus.collect { event ->
                    event?.handle { errors -> displayFileErrors(errors) }
                }
            }
        }

        binding.root.isSaveFromParentEnabled = false
    }

    fun bindPinned() {
        updateTopActions(preferences.getSafeEditNoteActivityTopActions())
    }

    protected fun updateTopActions(topActions: List<EditAction>, changeable: Boolean = true) {
        binding.Toolbar.menu.apply {
            clear()
            topActions.forEachIndexed { idx, action ->
                val (title, icon) =
                    action.getTitleAndIcon(
                        notallyModel.pinned,
                        notallyModel.viewMode.value,
                        notallyModel.folder,
                        notallyModel.type,
                        notallyModel.isPinnedToStatus,
                    )
                add(title, icon, MenuItem.SHOW_AS_ACTION_ALWAYS, itemId = idx) {
                    actionHandler.handleAction(action)
                }
                // Try to get the view for long click
                if (changeable) {
                    binding.Toolbar.post {
                        findViewById<View>(idx)?.setOnLongClickListener {
                            showActionSelectionDialog(action, idx)
                            true
                        }
                    }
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
        setTopActionBarColor(colorInt)
    }

    fun setupEditNoteReminderChip() {
        notallyModel.originalNote?.let { note ->
            binding.EditNoteReminderChip.setupReminderChip(
                note,
                preferences.dateFormatNoteView.value,
                preferences.timeFormatNoteView.value,
                notallyModel.textSize.displaySmallerSize,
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
        private const val COLOR_SWATCH_SIZE = 36
        private const val MODIFIED_STAMP_REFRESH_MS = 30_000L
        const val REQUEST_AUDIO_PERMISSION = 36

        const val EXTRA_SELECTED_BASE_NOTE = "notallyx.intent.extra.SELECTED_BASE_NOTE"
        const val EXTRA_SELECTED_LABELS = "notallyx.intent.extra.SELECTED_LABELS"
        const val EXTRA_NOTE_ID = "notallyx.intent.extra.NOTE_ID"
        const val EXTRA_FOLDER_FROM = "notallyx.intent.extra.FOLDER_FROM"
        const val EXTRA_FOLDER_TO = "notallyx.intent.extra.FOLDER_TO"
        const val EXTRA_INITIAL_SEARCH_QUERY = "notallyx.intent.extra.INITIAL_SEARCH_QUERY"

        val DEFAULT_EXCEPTION_HANDLER = Thread.getDefaultUncaughtExceptionHandler()
    }
}
