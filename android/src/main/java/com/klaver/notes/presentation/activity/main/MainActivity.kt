package com.klaver.notes.presentation.activity.main

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils.loadInterpolator
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.forEach
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.chip.Chip
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.appLaunched
import com.klaver.commons.helpers.ArdoiseColor
import com.klaver.commons.helpers.getArdoiseColor
import com.klaver.notes.BuildConfig
import com.klaver.notes.R
import com.klaver.notes.data.EditorNewNotes
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ConverterErrorReporter
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Type
import com.klaver.notes.databinding.ActivityMainBinding
import com.klaver.notes.presentation.activity.DatabaseTransitionActivity
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.klaver.notes.presentation.activity.main.fragment.NotesFragment
import com.klaver.notes.presentation.activity.main.fragment.NotesOverviewFragment
import com.klaver.notes.presentation.activity.main.fragment.SearchFragment
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditDocumentActivity
import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.activity.note.NoteActionHandler
import com.klaver.notes.presentation.activity.note.handleRejection
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.hideKeyboard
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.setEnabledSecureFlag
import com.klaver.notes.presentation.setupProgressDialog
import com.klaver.notes.presentation.showKeyboard
import com.klaver.notes.presentation.showOptionalIcons
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.tintIcons
import com.klaver.notes.presentation.view.main.BaseNoteAdapter
import com.klaver.notes.presentation.view.main.DocumentSource
import com.klaver.notes.presentation.view.main.NewDocumentBottomSheet
import com.klaver.notes.presentation.view.misc.AnchoredMenu
import com.klaver.notes.presentation.view.misc.withArrowIcons
import com.klaver.notes.presentation.view.note.action.LabelsBottomSheet
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.main.MainActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel.Companion.CURRENT_LABEL_EMPTY
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel.Companion.CURRENT_LABEL_NONE
import com.klaver.notes.presentation.viewmodel.preference.NOTES_SORT_BY_MENU_ORDER
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.START_VIEW_DEFAULT
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.START_VIEW_UNLABELED
import com.klaver.notes.presentation.viewmodel.preference.NotesSort
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.presentation.viewmodel.preference.defaultDirection
import com.klaver.notes.presentation.viewmodel.preference.directionLabels
import com.klaver.notes.presentation.viewmodel.preference.labelResId
import com.klaver.notes.presentation.viewmodel.progress.MigrationProgress
import com.klaver.notes.utils.HomeScrollLog
import com.klaver.notes.utils.LATEST_DATA_SCHEMA
import com.klaver.notes.utils.Probe
import com.klaver.notes.utils.backup.exportNotes
import com.klaver.notes.utils.log
import com.klaver.notes.utils.runMigrations
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import com.klaver.notes.utils.showErrorDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : LockedActivity<ActivityMainBinding>(), LabelsBottomSheet.Host {

    private val notesFragmentModel: NotesFragmentViewModel by viewModel()

    /** The labels sheet changes the selected notes, the selection closes with it. */
    override fun labelsTarget(): LabelsBottomSheet.Target? {
        val actionMode = notesFragmentModel.actionMode
        if (actionMode.isEmpty()) return null
        return object : LabelsBottomSheet.Target {
            private val ids
                get() = actionMode.selectedIds.toList()

            override val labelsOfNotes: List<List<String>>
                get() = ids.mapNotNull { actionMode.selectedNotes[it]?.labels }

            override fun setLabelsOfNotes(labels: List<List<String>>) {
                notesFragmentModel.setLabelsOfSelectedNotes(ids.zip(labels).toMap())
            }

            override val color: Int? = null

            override fun onClosed() = notesFragmentModel.onLabelsSheetClosed()
        }
    }

    private val mainActivityViewModel: MainActivityViewModel by viewModel()

    private lateinit var navController: NavController
    private lateinit var configuration: AppBarConfiguration
    private lateinit var exportFileActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var exportNotesActivityResultLauncher: ActivityResultLauncher<Intent>

    private var isStartViewFragment = false
    private val actionModeCancelCallback =
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                notesFragmentModel.actionMode.close(true)
            }
        }

    var getCurrentFragmentNotes: (() -> Collection<BaseNote>?)? = null

    /**
     * Cards of notes shared by the screens of the notes (overview and its pages, hidden notes,
     * archived, deleted, labels, search): a screen that comes back takes the cards of the one it
     * replaces instead of creating them again. Creating a card is slow (about 20 ms on a Pixel 9a
     * in debug): the overview created its cards again each time it came back, the screen froze
     * about half a second.
     */
    val notesViewPool =
        RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(BaseNoteAdapter.VIEW_TYPE_HEADER, 10)
            setMaxRecycledViews(BaseNoteAdapter.VIEW_TYPE_NOTE, 60)
        }

    override fun onSupportNavigateUp(): Boolean {
        when (navController.currentDestination?.id) {
            R.id.Search -> {
                closeSearch()
                return true
            }
        }
        // the loupe of the search bar of the root screens, see updateSearchBarIcon()
        if (navController.currentDestination?.id in ROOT_DESTINATIONS) {
            openSearch()
            return true
        }
        notesFragmentModel.keyword = ""
        return navController.navigateUp(configuration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Probe.install(this)
        setSupportActionBar(binding.Toolbar)
        // ⋮ icon of Commons, as in the search bar of the other apps
        binding.Toolbar.overflowIcon =
            ContextCompat.getDrawable(this, R.drawable.more_vert)?.mutate()?.apply {
                setTint(getColorFromAttr(androidx.appcompat.R.attr.colorControlNormal))
            }
        configureEdgeToEdgeInsets()
        binding.AppBar.addOnOffsetChangedListener(::onAppBarOffsetChanged)
        HomeScrollLog.attachAppBar(binding.AppBar)
        HomeScrollLog.attachLayout(binding.AppBar, "AppBar")
        HomeScrollLog.attachLayout(binding.LargeTitle, "LargeTitle")
        HomeScrollLog.attachLayout(binding.OverviewControls, "OverviewControls")
        HomeScrollLog.attachLayout(binding.Toolbar, "Toolbar")
        HomeScrollLog.attachLayout(binding.NavHostFragment, "NavHost")

        setupFAB()
        setupSearchField()
        setupFilterChips()
        setupActionMode()
        setupNavigation()

        setupActivityResultLaunchers()

        // Commons : chemin de stockage, appId (À propos, export des réglages), compteur de
        // lancements
        appLaunched(BuildConfig.APPLICATION_ID)
        checkForMigrations(savedInstanceState)

        ConverterErrorReporter.errors.collectIn(this@MainActivity) { throwable ->
            if (throwable == null) {
                return@collectIn
            }
            application.log("Converters", throwable = throwable)
            if (ConverterErrorReporter.activeDialogs.isEmpty()) {
                showErrorDialog(
                        throwable,
                        R.string.error_title,
                        getString(R.string.error_loading_data, getString(R.string.clean_up)),
                        neutralButtonTextResId = R.string.clean_up,
                        neutralButtonClickListener = { dialog, _ ->
                            ConverterErrorReporter.dismissAllDialogs()
                            mainActivityViewModel.cleanupDatabase {
                                showToast(getString(R.string.cleanup_finished_title))
                            }
                        },
                    )
                    ?.let { ConverterErrorReporter.registerDialog(it) }
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (notesFragmentModel.actionMode.enabled.value) {
                        return
                    }
                    val destinationId = navController.currentDestination?.id
                    if (destinationId == R.id.Search) {
                        // Collapses the search back into the search bar it was opened from
                        closeSearch()
                    } else if (destinationId !in ROOT_DESTINATIONS) {
                        // Secondary screen: back to the screen it was opened from
                        Probe.log("back from ${destinationName(destinationId)}")
                        if (!navController.popBackStack()) finish()
                    } else if (
                        !isStartViewFragment &&
                            !intent.getBooleanExtra(EXTRA_SKIP_START_VIEW_ON_BACK, false)
                    ) {
                        navigateToStartView()
                    } else {
                        finish()
                    }
                }
            },
        )
        onBackPressedDispatcher.addCallback(this, actionModeCancelCallback)

        mainActivityViewModel.progress.setupProgressDialog(this)
        notesFragmentModel.progress.setupProgressDialog(this)
    }

    override fun initViewModel() {
        // Observers are started in checkForMigrations -> proceed()
    }

    /**
     * Whether the hidden notes are displayed: one of their screens, or the search opened from them
     * (their overview is then below it).
     */
    private fun isInHiddenNotes(): Boolean {
        if (!::navController.isInitialized) return false
        if (navController.currentDestination?.id in HIDDEN_DESTINATIONS) return true
        return try {
            navController.getBackStackEntry(R.id.Hidden)
            true
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    override fun showsHiddenNotes() = isInHiddenNotes()

    /** The hidden notes were not unlocked: back to the screen they were opened from. */
    override fun onHiddenNotesNotUnlocked() {
        leaveHiddenNotes()
        show()
    }

    private fun leaveHiddenNotes() {
        if (notesFragmentModel.actionMode.isEnabled()) notesFragmentModel.actionMode.close(true)
        if (!navController.popBackStack(R.id.Hidden, true)) navigateToStartView(animate = false)
    }

    override fun onResume() {
        super.onResume()
        // Back from a hidden note opened outside of the hidden notes (a link, a notification): they
        // are locked again
        if (::navController.isInitialized && !isInHiddenNotes()) HiddenNotes.lock()
    }

    /**
     * The padlock of the hidden notes: locked at once, back to the screen they were opened from.
     */
    private fun lockHiddenNotes() {
        HiddenNotes.lock()
        leaveHiddenNotes()
    }

    /** Opens the hidden notes, once unlocked with the screen lock of the phone. */
    private fun openHiddenNotes() {
        HiddenNotes.unlock(
            this,
            R.string.unlock_hidden_notes,
            onUnlocked = { navigateWithAnimation(R.id.Hidden) },
        )
    }

    override val hasSearchShortcut = true

    /** Ctrl+F (clavier physique, BaseSimpleActivity) : ouvre la recherche, ou y remet le focus. */
    override fun onSearchShortcut(): Boolean {
        if (!::navController.isInitialized || notesFragmentModel.actionMode.enabled.value) {
            return false
        }
        if (navController.currentDestination?.id != R.id.Search) {
            openSearch()
        }
        return true
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            NoteActionHandler.REQUEST_NOTIFICATION_PERMISSION_PIN_TO_STATUS -> {
                if (
                    grantResults.isNotEmpty() &&
                        grantResults[0] == PackageManager.PERMISSION_GRANTED
                ) {
                    val baseNotes = notesFragmentModel.actionMode.selectedNotes.values
                    notesFragmentModel.pinBaseNotesToStatusBar(
                        this@MainActivity,
                        baseNotes.any { !it.isPinnedToStatus },
                    )
                } else handleRejection(R.string.to_pin_note_status_bar)
            }
        }
    }

    private fun checkForMigrations(savedInstanceState: Bundle?) {
        // Run migrations first (blocking dialog), then proceed with initial navigation
        val proceed: () -> Unit = {
            // The new notes left empty by editors killed with the app: deleted at its next start
            // (A6 of 21e), once in the process, the database migrated
            EditorNewNotes.deleteEmptyLeft(application)
            mainActivityViewModel.startObserving()
            val fragmentIdToLoad = intent.getIntExtra(EXTRA_FRAGMENT_TO_OPEN, -1)
            if (fragmentIdToLoad != -1) {
                navController.navigate(fragmentIdToLoad, intent.extras)
            } else if (savedInstanceState == null) {
                navigateToStartView(animate = false)
            }
        }
        if (preferences.dataSchemaId.value < LATEST_DATA_SCHEMA) {
            migrationProgress.setupProgressDialog(this)
            lifecycleScope.launch {
                // Initial title
                setMigrationProgress(
                    MigrationProgress(R.string.migrating_data, indeterminate = true)
                )
                val migrationResult = application.runMigrations { titleId ->
                    setMigrationProgress(MigrationProgress(titleId, indeterminate = true))
                }
                // Dismiss
                setMigrationProgress(MigrationProgress(R.string.migrating_data, inProgress = false))
                if (migrationResult.showBiometricWarning) {
                    showBiometricEncryptionWarningDialog()
                }
                proceed()
            }
        } else {
            proceed()
        }
    }

    private fun showBiometricEncryptionWarningDialog() {
        this.alertDialogBuilder()
            .setTitle(R.string.biometric_lock)
            .setMessage(R.string.biometric_encryption_experimental_warning)
            .setPositiveButton(R.string.decrypt) { _, _ ->
                AuthenticatorProvider.instance.authenticate(
                    this,
                    preferences.iv.value,
                    isForDecrypt = true,
                    onSuccess = { cipher ->
                        DatabaseTransitionActivity.start(
                            this,
                            enableBiometricLock = true,
                            encryptDatabase = false,
                            cipher = cipher,
                        )
                    },
                ) {}
            }
            .setNegativeButton(android.R.string.ok, null)
            .show()
    }

    private fun configureEdgeToEdgeInsets() {
        val navHostFragment = binding.NavHostFragment
        ViewCompat.setOnApplyWindowInsetsListener(binding.Coordinator) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            HomeScrollLog.log {
                "insets systemBars top=${systemBarsInsets.top} bottom=${systemBarsInsets.bottom}" +
                    " ime=${imeInsets.bottom}"
            }

            // The status bar is left free by the app bar (MyAppBarLayout from Commons pads itself)

            // TakeNote FAB is at the very bottom
            binding.TakeNote.apply {
                val marginLayoutParams = layoutParams as ViewGroup.MarginLayoutParams
                marginLayoutParams.bottomMargin = 16.dp + systemBarsInsets.bottom + imeInsets.bottom
                marginLayoutParams.marginEnd = 16.dp
                requestLayout()
            }

            // The ActionMode toolbar's position will naturally be below the Toolbar,
            // so its top offset is handled by the Toolbar's adjustment.

            // The main content (NavHostFragment) needs bottom padding to avoid
            // being obscured by the system navigation bar and the keyboard.
            // If NavHostFragment contains a ScrollView/RecyclerView, you might apply
            // this padding to that scrollable view instead for better behavior.
            navHostFragment.apply {
                setPadding(
                    paddingLeft,
                    paddingTop,
                    paddingRight,
                    systemBarsInsets.bottom + imeInsets.bottom,
                )
            }
            insets
        }
    }

    private var isSearchBarMode = false
    private val toolbarHeight by lazy { binding.Toolbar.layoutParams.height }

    /**
     * On the root screens (notes overview and its filters) and in the search the top bar is
     * displayed as a search bar (M3 "search bar"): a pill containing the loupe, the search field
     * and the actions. Between these screens the pill stays in place, only its field becomes
     * editable, see [setSearchFieldActive].
     */
    private fun setSearchBarMode(enabled: Boolean) {
        if (enabled && !isSearchBarMode) {
            // back on the overview from another screen: the title is displayed in full
            HomeScrollLog.log { "setExpanded(true, animate=false) by setSearchBarMode" }
            binding.AppBar.setExpanded(true, false)
        }
        isSearchBarMode = enabled
        updateLargeTitleVisibility()
        binding.Toolbar.apply {
            if (enabled) {
                setBackgroundResource(CommonsR.drawable.search_menu_background)
            } else background = null
        }
        binding.SearchField.isVisible = enabled
        // the title of a filter (a label…) is its chip, the field takes the whole pill
        supportActionBar?.setDisplayShowTitleEnabled(!enabled)
        updateToolbarMargins()
    }

    /**
     * Icône de gauche de la barre de recherche, comme MySearchMenu de Commons (Contacts) : loupe
     * sur les écrans racine, flèche retour dans la recherche. Appelée après l'écouteur de la
     * navigation, qui retire sinon l'icône des écrans racine.
     */
    private fun updateSearchBarIcon(destinationId: Int) {
        val (iconResId, descriptionResId) =
            when (destinationId) {
                R.id.Search -> CommonsR.drawable.ic_arrow_left_vector to CommonsR.string.back
                in ROOT_DESTINATIONS -> CommonsR.drawable.ic_search_vector to CommonsR.string.search
                else -> return
            }
        val icon =
            ContextCompat.getDrawable(this, iconResId)?.mutate()?.apply {
                setTint(getArdoiseColor(ArdoiseColor.INK_SECONDARY))
            }
        supportActionBar?.apply {
            // the root screens have no up button for the navigation
            setDisplayHomeAsUpEnabled(true)
            setHomeAsUpIndicator(icon)
            setHomeActionContentDescription(descriptionResId)
        }
    }

    private fun updateToolbarMargins() {
        binding.Toolbar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            // Same total height in both modes, so that the content below does not jump when
            // navigating between the overview (search bar) and the other screens (toolbar)
            height =
                if (isSearchBarMode) toolbarHeight - 2 * SEARCH_BAR_VERTICAL_MARGIN.dp
                else toolbarHeight
            topMargin = if (isSearchBarMode) SEARCH_BAR_VERTICAL_MARGIN.dp else 0
            bottomMargin = if (isSearchBarMode) SEARCH_BAR_VERTICAL_MARGIN.dp else 0
            marginStart = if (isSearchBarMode) 16.dp else 0
            marginEnd = if (isSearchBarMode) 16.dp else 0
        }
    }

    /** Whether the overview list was at its top, `null` until its next scroll event. */
    private var isOverviewAtTop: Boolean? = null

    /**
     * Grand titre Ardoise (le nom de l'app) et bouton des Réglages au-dessus de la barre de
     * recherche, comme dans Contacts : sur les écrans racine et dans la recherche. Il reste affiché
     * en mode sélection, dont la barre remplace seulement celle de recherche (même hauteur) : la
     * liste ne saute pas quand la sélection commence ou se termine (changer la couleur d'une note,
     * par exemple).
     *
     * Le titre fait partie de la barre du haut ([binding.AppBar]) et se replie en suivant le doigt
     * (défilement imbriqué de la liste) : la liste est seulement décalée, jamais redimensionnée.
     */
    private fun updateLargeTitleVisibility() {
        val visible = isSearchBarMode
        if (visible && !binding.LargeTitle.isVisible) {
            // back on a root screen: the title stays folded if the list is not at its top
            val folded =
                navController.currentDestination?.id in ROOT_DESTINATIONS &&
                    isOverviewAtTop == false
            HomeScrollLog.log {
                "setExpanded(${!folded}, animate=false) by updateLargeTitleVisibility"
            }
            binding.AppBar.setExpanded(!folded, false)
        }
        binding.LargeTitle.isVisible = visible
        updateToolbarMargins()
    }

    /**
     * Le grand titre puis le sélecteur Notes / Listes et les puces de filtre se replient, seule la
     * barre de recherche (ou celle du mode sélection) reste en haut.
     *
     * Dans un AppBarLayout, seuls les premiers enfants peuvent se replier : sélecteur et puces sont
     * donc placés avant la barre et dessinés en dessous d'elle par décalage. Pendant que le titre
     * se replie, la barre monte avec lui ; ensuite elle reste en haut et sélecteur et puces
     * glissent sous elle en s'effaçant.
     */
    private fun onAppBarOffsetChanged(appBar: AppBarLayout, offset: Int) {
        val tabs = binding.OverviewControls
        val tabsHeight = if (tabs.isVisible) tabs.heightWithMargins() else 0
        val titleHeight = appBar.totalScrollRange - tabsHeight
        // height of the folding part still displayed
        val shown = appBar.totalScrollRange + offset
        HomeScrollLog.log {
            "appBar offset=$offset/-${appBar.totalScrollRange} shown=$shown tabs=$tabsHeight" +
                " title=$titleHeight appBarBottom=${appBar.bottom}"
        }

        binding.LargeTitle.alpha =
            if (titleHeight > 0) ((shown - tabsHeight).toFloat() / titleHeight).coerceIn(0f, 1f)
            else 1f

        val bar = if (binding.ActionMode.isVisible) binding.ActionMode else binding.Toolbar
        val barShift = -shown.coerceIn(0, tabsHeight).toFloat()
        binding.Toolbar.translationY = barShift
        binding.ActionMode.translationY = barShift
        tabs.translationY = if (tabsHeight > 0) bar.heightWithMargins().toFloat() else 0f
        tabs.alpha = if (tabsHeight > 0) (shown.toFloat() / tabsHeight).coerceIn(0f, 1f) else 1f
    }

    private fun View.heightWithMargins(): Int {
        val params = layoutParams as ViewGroup.MarginLayoutParams
        return height + params.topMargin + params.bottomMargin
    }

    private var isSearchFieldActive = false

    private fun setupSearchField() {
        binding.EnterSearchKeyword.apply {
            // On the overview the field is a button opening the search
            setOnClickListener { if (!isSearchFieldActive) openSearch() }
            doAfterTextChanged { text ->
                binding.ClearSearch.isVisible = isSearchFieldActive && !text.isNullOrEmpty()
                if (!isSearchFieldActive) return@doAfterTextChanged
                val keyword = text?.toString().orEmpty()
                if (notesFragmentModel.keyword != keyword) {
                    notesFragmentModel.keyword = keyword
                }
            }
            setOnEditorActionListener { view, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    // Results are updated while typing: the key only reveals all of them
                    hideKeyboard(view)
                    true
                } else false
            }
        }
        binding.ClearSearch.setOnClickListener {
            binding.EnterSearchKeyword.setText("")
            focusSearchField()
        }
    }

    /**
     * In the search the field of the search bar is editable and focused with the keyboard open, on
     * the overview it only displays the hint.
     */
    private fun setSearchFieldActive(active: Boolean) {
        if (active == isSearchFieldActive) return
        isSearchFieldActive = active
        binding.EnterSearchKeyword.apply {
            isFocusable = active
            isFocusableInTouchMode = active
            isCursorVisible = active
            if (active) {
                val keyword = notesFragmentModel.keyword
                if (text?.toString() != keyword) {
                    setText(keyword)
                    setSelection(keyword.length)
                }
                focusSearchField()
            } else {
                hideKeyboard(this)
                setText("")
                clearFocus()
            }
        }
    }

    /** Focuses the field of the search bar and opens the keyboard, while the search is open. */
    internal fun focusSearchField() {
        if (!isSearchFieldActive) return
        binding.EnterSearchKeyword.apply {
            requestFocus()
            // Once the field is focusable and attached to the window
            post { if (isSearchFieldActive && hasFocus()) showKeyboard(this) }
        }
    }

    /** Hint of the search field: what the search bar of the overview searches. */
    private fun updateSearchHint() {
        val searchesNotesOverview =
            when (navController.currentDestination?.id) {
                R.id.Notes -> true
                R.id.Search -> navController.previousBackStackEntry?.destination?.id == R.id.Notes
                else -> false
            }
        binding.EnterSearchKeyword.setHint(
            when {
                isInHiddenNotes() -> R.string.search_hidden_notes
                !searchesNotesOverview -> CommonsR.string.search
                fabType == Type.LIST -> R.string.search_lists
                fabType == Type.DOCUMENT -> R.string.search_documents
                else -> R.string.search_notes
            }
        )
    }

    /**
     * Opens the search from the current screen. From the notes overview the search bar stays in
     * place and becomes editable while the results fade in over the notes, like an M3 search view,
     * without any blank frame between both screens.
     */
    private fun openSearch() {
        navController.navigate(
            R.id.Search,
            Bundle().apply {
                putSerializable(
                    SearchFragment.EXTRA_INITIAL_FOLDER,
                    notesFragmentModel.folder.value,
                )
                putSerializable(
                    SearchFragment.EXTRA_INITIAL_LABEL,
                    notesFragmentModel.currentLabel,
                )
                putBoolean(HiddenNotes.EXTRA_HIDDEN, isInHiddenNotes())
            },
            navOptions {
                anim {
                    // When opening, the incoming search is drawn above the outgoing screen, which
                    // stays in place below it until it is covered. When going back the outgoing
                    // search is drawn above: it fades out, revealing the screen below it
                    enter = R.anim.search_enter
                    exit = R.anim.search_hold
                    popEnter = R.anim.search_hold
                    popExit = R.anim.search_exit
                }
            },
        )
    }

    /** Leaves the search, back to the screen it was opened from. */
    private fun closeSearch() {
        notesFragmentModel.keyword = ""
        navController.popBackStack()
    }

    /**
     * "View" menu of the overview: layout (list/grid), sort criterion and direction. Sorting is a
     * task-specific option, so it is changed where its result is visible rather than in the
     * settings.
     */
    private fun showViewOptionsMenu() {
        val anchor = findViewById<View>(ACTION_TOGGLE_VIEW) ?: binding.Toolbar
        val currentView = preferences.notesView.value
        val currentSort = preferences.notesSorting.value
        val save: (suspend () -> Unit) -> Unit = { action ->
            lifecycleScope.launch(Dispatchers.IO) { action() }
        }
        AnchoredMenu(anchor)
            .segmented(
                listOf(
                    CommonsR.string.list to R.drawable.view_agenda,
                    CommonsR.string.grid to R.drawable.grid_view,
                ),
                if (currentView == NotesView.GRID) 1 else 0,
            ) { index ->
                val view = if (index == 1) NotesView.GRID else NotesView.LIST
                save { preferences.notesView.save(view) }
            }
            .divider()
            .header(CommonsR.string.sort_by)
            .apply {
                NOTES_SORT_BY_MENU_ORDER.forEach { sortBy ->
                    item(getString(sortBy.labelResId), sortBy == currentSort.sortedBy) {
                        save {
                            preferences.notesSorting.save(
                                NotesSort(sortBy, sortBy.defaultDirection)
                            )
                        }
                    }
                }
            }
            .divider()
            .apply {
                currentSort.sortedBy.directionLabels().forEach { (direction, labelResId) ->
                    item(
                        getText(labelResId).withArrowIcons(this@MainActivity),
                        direction == currentSort.sortDirection,
                    ) {
                        save {
                            preferences.notesSorting.save(
                                currentSort.copy(sortDirection = direction)
                            )
                        }
                    }
                }
            }
            .show()
    }

    private fun getStartViewNavigation(): Pair<Int, Bundle> {
        return when (val startView = preferences.startView.value) {
            START_VIEW_DEFAULT -> Pair(R.id.Notes, Bundle())
            START_VIEW_UNLABELED -> Pair(R.id.Unlabeled, Bundle())
            else -> {
                val bundle = Bundle().apply { putString(EXTRA_DISPLAYED_LABEL, startView) }
                Pair(R.id.DisplayLabel, bundle)
            }
        }
    }

    private fun navigateToStartView(animate: Boolean = true) {
        val (id, bundle) = getStartViewNavigation()
        navigateToRoot(id, bundle, animate)
    }

    /** Type of note created by the FAB, follows the selected tab of the notes overview. */
    private val fabType: Type
        get() =
            if (
                ::navController.isInitialized && navController.currentDestination?.id == R.id.Hidden
            ) {
                hiddenOverviewType
            } else overviewType

    /** Selected tab of the notes overview, and of the hidden notes (their own). */
    private var overviewType: Type = Type.NOTE
    private var hiddenOverviewType: Type = Type.NOTE

    private fun setupFAB() {
        binding.TakeNote.apply {
            setOnClickListener { customFabAction?.invoke() ?: startNewNote(fabType) }
            // Long press offers to create the other types of note
            setOnLongClickListener { view ->
                if (customFabAction != null) return@setOnLongClickListener false
                PopupMenu(this@MainActivity, view).apply {
                    menu.add(Menu.NONE, 0, 0, R.string.new_note).setIcon(R.drawable.edit)
                    menu.add(Menu.NONE, 1, 1, R.string.new_list).setIcon(R.drawable.checkbox)
                    menu.add(Menu.NONE, 2, 2, R.string.new_document).setIcon(R.drawable.document)
                    setOnMenuItemClickListener { item ->
                        startNewNote(
                            when (item.itemId) {
                                0 -> Type.NOTE
                                1 -> Type.LIST
                                else -> Type.DOCUMENT
                            }
                        )
                        true
                    }
                    show()
                }
                true
            }
        }
        repeatOnLifecycleScope {
            launch {
                combine(preferences.overviewTab.flow, preferences.hiddenOverviewTab.flow) {
                        tab,
                        hiddenTab ->
                        tab to hiddenTab
                    }
                    .collect { (tab, hiddenTab) ->
                        overviewType = Type.entries.firstOrNull { it.name == tab } ?: Type.NOTE
                        hiddenOverviewType =
                            Type.entries.firstOrNull { it.name == hiddenTab } ?: Type.NOTE
                        setFabType(fabType)
                    }
            }
        }
    }

    /** Custom action of the FAB, used by screens that do not create notes (e.g. labels). */
    private var customFabAction: (() -> Unit)? = null

    internal fun showCustomFab(
        textResId: Int,
        iconResId: Int,
        contentDescriptionResId: Int,
        action: () -> Unit,
    ) {
        customFabAction = action
        binding.TakeNote.apply {
            setText(textResId)
            setIconResource(iconResId)
            contentDescription = getString(contentDescriptionResId)
            extend()
            show()
        }
    }

    private fun setFabType(type: Type) {
        updateSearchHint()
        updateFilterChips()
        binding.TakeNote.apply {
            when (type) {
                Type.NOTE -> {
                    setText(R.string.new_note)
                    setIconResource(R.drawable.edit)
                }
                Type.LIST -> {
                    setText(R.string.new_list)
                    setIconResource(R.drawable.checkbox)
                }
                // Design M1, Q2: the sheet Scanner / Images of the gallery / PDF file
                Type.DOCUMENT -> {
                    setText(R.string.new_document)
                    setIconResource(R.drawable.add)
                }
            }
            contentDescription = text
            TooltipCompat.setTooltipText(this, text)
        }
    }

    /** Shrinks the FAB while scrolling down a list of notes, extends it again when scrolling up. */
    /**
     * Places the large title of the overview for a list jumped to [atTop] or away from it while
     * hidden (see [NotesFragment]): without animation, the screen appears directly in its new
     * state.
     */
    internal fun onNotesJumped(atTop: Boolean) {
        if (navController.currentDestination?.id !in ROOT_DESTINATIONS) return
        isOverviewAtTop = atTop
        HomeScrollLog.log { "setExpanded($atTop, animate=false) by onNotesJumped" }
        binding.AppBar.setExpanded(atTop, false)
    }

    /**
     * The overview list scrolled by [dy], [atTop] if it is now at its top, [dragged] if the finger
     * is on it (RecyclerView.SCROLL_STATE_DRAGGING).
     */
    internal fun onNotesScrolled(dy: Int, atTop: Boolean, dragged: Boolean) {
        HomeScrollLog.log {
            "onNotesScrolled dy=$dy atTop=$atTop wasAtTop=$isOverviewAtTop dragged=$dragged" +
                " root=${navController.currentDestination?.id in ROOT_DESTINATIONS}"
        }
        binding.TakeNote.apply {
            if (dy > SCROLL_THRESHOLD && isExtended) {
                HomeScrollLog.log { "FAB shrink" }
                shrink()
            } else if (dy < -SCROLL_THRESHOLD && !isExtended) {
                HomeScrollLog.log { "FAB extend" }
                extend()
            }
        }
        // The finger already folds and unfolds the large title (nested scrolling). While it is on
        // the list, nothing else moves the header: an animation would move the list under the
        // finger, which the list reads as moves of the finger (its touches are local to it). It
        // folded the header again while it came back, and flung itself towards its bottom at the
        // release while the finger went down. The header is placed once the list is at rest
        // again (onNotesScrollEnded); a fling after the release scrolls it with dragged false.
        if (dragged) return
        placeHeaderForListTop(atTop, by = "onNotesScrolled")
    }

    /**
     * The overview list is at rest after a drag or a fling, at its top if [atTop]: the header is
     * unfolded in full if the list came back to its top while the finger was on it, folded if it
     * left it.
     */
    internal fun onNotesScrollEnded(atTop: Boolean) {
        HomeScrollLog.log { "onNotesScrollEnded atTop=$atTop wasAtTop=$isOverviewAtTop" }
        placeHeaderForListTop(atTop, by = "onNotesScrollEnded")
    }

    /**
     * Like in Contacts, the large title is unfolded in full once the overview list is back at its
     * top (fling, scroll to the top, drag) and folded when the list leaves it.
     */
    private fun placeHeaderForListTop(atTop: Boolean, by: String) {
        if (navController.currentDestination?.id in ROOT_DESTINATIONS && atTop != isOverviewAtTop) {
            isOverviewAtTop = atTop
            HomeScrollLog.log { "setExpanded($atTop, animate=true) by $by" }
            binding.AppBar.setExpanded(atTop, true)
        }
    }

    private fun startNewNote(type: Type) {
        val activity =
            when (type) {
                Type.NOTE -> EditNoteActivity::class.java
                Type.LIST -> EditListActivity::class.java
                Type.DOCUMENT -> {
                    if (
                        supportFragmentManager.findFragmentByTag(NewDocumentBottomSheet.TAG) == null
                    ) {
                        NewDocumentBottomSheet()
                            .show(supportFragmentManager, NewDocumentBottomSheet.TAG)
                    }
                    return
                }
            }
        val intent = prepareNewNoteIntent(Intent(this, activity))
        // A note created among the hidden notes is hidden
        if (navController.currentDestination?.id == R.id.Hidden) {
            intent.putExtra(HiddenNotes.EXTRA_HIDDEN, true)
        }
        startActivity(intent)
    }

    /**
     * The one entry point of a new document, from a row of the sheet "New document" (design M1,
     * Q2): the editor of the documents opens on a new document and adds its first pages from
     * [source] ([EditDocumentActivity.addPages], where the scan of 10 and 11 and the imports of 13
     * are branched). A document left empty is not kept.
     */
    internal fun startNewDocument(source: DocumentSource) {
        val intent =
            prepareNewNoteIntent(Intent(this, EditDocumentActivity::class.java))
                .putExtra(EditActivity.EXTRA_DOCUMENT_SOURCE, source.name)
        // A document created among the hidden notes is hidden
        if (navController.currentDestination?.id == R.id.Hidden) {
            intent.putExtra(HiddenNotes.EXTRA_HIDDEN, true)
        }
        startActivity(intent)
    }

    private fun prepareNewNoteIntent(intent: Intent): Intent {
        return supportFragmentManager
            .findFragmentById(R.id.NavHostFragment)
            ?.childFragmentManager
            ?.fragments
            ?.firstOrNull()
            ?.let { fragment ->
                return if (fragment is NotesFragment) {
                    fragment.prepareNewNoteIntent(intent)
                } else intent
            } ?: intent
    }

    private var labels: List<Label> = listOf()
    private var hiddenLabels: Set<String> = setOf()
    private var hasReminders = false
    private var labelsByType: Map<Type, Set<String>> = emptyMap()
    private var foldersOfHiddenNotes: Set<Folder> = emptySet()

    /**
     * Filter chips of the root screens, below the search bar. Ardoise: a single-purpose app has no
     * navigation drawer, the variants of its content are filters (reminders, the labels), the rare
     * functions (archived and deleted notes, labels management) and the settings are in the ⋮ menu
     * of the search bar.
     */
    private fun setupFilterChips() {
        repeatOnLifecycleScope {
            launch {
                mainActivityViewModel.labels.collect { labels ->
                    this@MainActivity.labels = labels
                    updateFilterChips()
                }
            }
            launch {
                preferences.labelsHidden.flow.collect { hiddenLabels ->
                    this@MainActivity.hiddenLabels = hiddenLabels
                    updateFilterChips()
                }
            }
            launch {
                mainActivityViewModel.foldersOfHiddenNotes.collect { folders ->
                    foldersOfHiddenNotes = folders
                    updateFilterChips()
                }
            }
            launch {
                mainActivityViewModel.navigationCounts.collect { counts ->
                    hasReminders = counts.hasReminders
                    labelsByType = counts.labelsByType
                    updateFilterChips()
                }
            }
        }
    }

    /** A filter chip: the root screen it displays and, for a label, the label. */
    private data class RootFilter(
        val destinationId: Int,
        val title: String,
        val label: String? = null,
    )

    private var displayedFilters: List<RootFilter> = listOf()
    private var checkedFilter: RootFilter? = null

    /** Label displayed by the current screen, `null` if it does not display a label. */
    private fun displayedLabel(): String? =
        if (navController.currentDestination?.id == R.id.DisplayLabel) {
            navController.currentBackStackEntry?.arguments?.getString(EXTRA_DISPLAYED_LABEL)
        } else null

    /** Updates the chips (labels, reminders…) and checks the one of the displayed screen. */
    private fun updateFilterChips() {
        if (!::navController.isInitialized) return
        val destinationId = navController.currentDestination?.id
        val displayedLabel = displayedLabel()
        val filters =
            if (destinationId in HIDDEN_DESTINATIONS) hiddenNotesFilters(destinationId)
            else rootFilters(destinationId, displayedLabel)
        showFilterChips(filters, destinationId, displayedLabel)
    }

    /** Chips of the root screens: the reminders, the labels of the selected tab. */
    private fun rootFilters(destinationId: Int?, displayedLabel: String?) = buildList {
        // Reminders stay discreet for people who don't use them: the chip only appears once a
        // note has a reminder (they are added from the "More options" sheet of the editor)
        if (hasReminders || destinationId == R.id.Reminders) {
            add(RootFilter(R.id.Reminders, getString(R.string.reminders)))
        }
        // The labels of the selected tab of the overview: those of the notes, or of the lists
        val labelsOfType = labelsByType[fabType].orEmpty()
        labels
            .filter { label ->
                label.value == displayedLabel ||
                    (label.value !in hiddenLabels && label.value in labelsOfType)
            }
            .forEach { label -> add(RootFilter(R.id.DisplayLabel, label.value, label.value)) }
        // The notes without label are only displayed when chosen as start view (settings):
        // their chip then shows the filter and leads back to all the notes
        if (destinationId == R.id.Unlabeled) {
            add(RootFilter(R.id.Unlabeled, getString(R.string.unlabeled)))
        }
    }

    /**
     * Chips of the hidden notes: their archived and deleted notes, only when they have some (or
     * displayed). They have no chips of labels nor of reminders.
     */
    private fun hiddenNotesFilters(destinationId: Int?) = buildList {
        if (Folder.ARCHIVED in foldersOfHiddenNotes || destinationId == R.id.HiddenArchived) {
            add(RootFilter(R.id.HiddenArchived, getString(R.string.archived_chip)))
        }
        if (Folder.DELETED in foldersOfHiddenNotes || destinationId == R.id.HiddenDeleted) {
            add(RootFilter(R.id.HiddenDeleted, getString(R.string.deleted_chip)))
        }
    }

    /** Displays the chips [filters], the one of the displayed screen checked. */
    private fun showFilterChips(
        filters: List<RootFilter>,
        destinationId: Int?,
        displayedLabel: String?,
    ) {
        val group = binding.FilterChips
        if (filters != displayedFilters) {
            displayedFilters = filters
            group.removeAllViews()
            filters.forEach { filter ->
                val chip = layoutInflater.inflate(R.layout.filter_chip, group, false) as Chip
                chip.text = filter.title
                chip.setOnClickListener { onFilterChipClicked(filter) }
                group.addView(chip)
            }
        }
        val checked = filters.firstOrNull {
            it.destinationId == destinationId && it.label == displayedLabel
        }
        filters.forEachIndexed { index, filter ->
            (group.getChildAt(index) as Chip).isChecked = filter == checked
        }
        if (checked != null && checked != checkedFilter) {
            // The checked chip is scrolled into view (e.g. a label opened from its management)
            val chip = group.getChildAt(filters.indexOf(checked))
            binding.FilterChipsScroll.post {
                chip.requestRectangleOnScreen(Rect(0, 0, chip.width, chip.height), false)
            }
        }
        checkedFilter = checked
    }

    /** Displays the screen of [filter], or all the notes again if it is already displayed. */
    private fun onFilterChipClicked(filter: RootFilter) {
        if (notesFragmentModel.actionMode.isEnabled()) {
            notesFragmentModel.actionMode.close(true)
        }
        if (filter.destinationId in HIDDEN_DESTINATIONS) {
            onHiddenNotesChipClicked(filter)
            return
        }
        if (filter == checkedFilter) {
            navigateToRoot(R.id.Notes)
        } else {
            val arguments = filter.label?.let { label -> bundleOf(EXTRA_DISPLAYED_LABEL to label) }
            navigateToRoot(filter.destinationId, arguments)
        }
        // the tapped chip toggled itself, the chips follow the displayed screen
        updateFilterChips()
    }

    /**
     * The archived or deleted hidden notes, or all the hidden notes again if already displayed.
     * Above the hidden notes, so that the back gesture leads to them.
     */
    private fun onHiddenNotesChipClicked(filter: RootFilter) {
        if (filter == checkedFilter) {
            navController.popBackStack(R.id.Hidden, false)
        } else {
            navController.navigate(
                filter.destinationId,
                null,
                navOptions {
                    popUpTo(R.id.Hidden) { inclusive = false }
                    fadeThroughAnimations()
                },
            )
        }
        updateFilterChips()
    }

    private fun setupActionMode() {
        binding.ActionMode.setNavigationOnClickListener {
            notesFragmentModel.actionMode.close(true)
        }

        notesFragmentModel.actionMode.enabled.collectIn(this) { enabled ->
            val (shown, hidden) =
                if (enabled) binding.ActionMode to binding.Toolbar
                else binding.Toolbar to binding.ActionMode
            crossFadeTopBar(shown, hidden)
            actionModeCancelCallback.isEnabled = enabled
        }

        val menu = binding.ActionMode.menu
        val folderObserver = ModelFolderObserver(this, menu, notesFragmentModel)
        repeatOnLifecycleScope {
            launch {
                combine(notesFragmentModel.folder, notesFragmentModel.hidden) { folder, hidden ->
                        folder to hidden
                    }
                    .collect { (folder, hidden) ->
                        folderObserver.onChanged(folder, hidden)
                        // Icônes de la barre de sélection en ink, comme l'ActionMode de Commons
                        val ink = getArdoiseColor(ArdoiseColor.INK)
                        menu.forEach { it.icon?.mutate()?.setTint(ink) }
                        binding.ActionMode.overflowIcon?.mutate()?.setTint(ink)
                    }
            }
        }
        notesFragmentModel.actionMode.loading.collectIn(this@MainActivity) { loading ->
            menu.setGroupEnabled(Menu.NONE, !loading)
        }
    }

    /**
     * Replaces the search bar with the selection bar (or back): the bar that appears fades in at
     * the same place.
     *
     * Not a TransitionManager fade: it suppresses the layout of the top bar while the other bar
     * fades out, and a layout during that time (the list updated after changing the color of a
     * note) applied the offset of the folded large title a second time, the search bar then left
     * the screen for a moment.
     */
    private fun crossFadeTopBar(shown: View, hidden: View) {
        hidden.animate().cancel()
        hidden.visibility = View.GONE
        hidden.alpha = 1f
        if (shown.isVisible) return
        shown.alpha = 0f
        shown.visibility = View.VISIBLE
        shown
            .animate()
            .alpha(1f)
            .setDuration(resources.getInteger(CommonsR.integer.ardoise_duration_state).toLong())
            .start()
    }

    internal fun exportSelectedNotes(mimeType: ExportMimeType) {
        exportNotes(
            notesFragmentModel.prepareExport(mimeType),
            mimeType,
            exportFileActivityResultLauncher,
            exportNotesActivityResultLauncher,
        )
    }

    private fun setupNavigation() {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.NavHostFragment) as NavHostFragment
        navController = navHostFragment.navController
        // Root screens (without up arrow), fixed: set up once, the listener of the navigation stays
        // before ours (updateSearchBarIcon() comes after it)
        configuration = AppBarConfiguration(ROOT_DESTINATIONS)
        setupActionBarWithNavController(navController, configuration)

        navController.addOnDestinationChangedListener { _, destination, bundle ->
            notesFragmentModel.currentLabel =
                when (destination.id) {
                    R.id.DisplayLabel ->
                        bundle?.getString(EXTRA_DISPLAYED_LABEL) ?: CURRENT_LABEL_EMPTY
                    R.id.Unlabeled -> CURRENT_LABEL_NONE
                    else -> CURRENT_LABEL_EMPTY
                }
            // Leaving the hidden notes locks them again. Their screens are never in the recent apps
            // nor in captures
            Probe.log("destination ${destinationName(destination.id)}")
            val inHiddenNotes = Probe.time("  isInHiddenNotes") { isInHiddenNotes() }
            if (!inHiddenNotes) Probe.time("  lock") { HiddenNotes.lock() }
            Probe.time("  secure flag ${preferences.secureFlag.value || inHiddenNotes}") {
                setEnabledSecureFlag(preferences.secureFlag.value || inHiddenNotes)
            }
            when (destination.id) {
                R.id.Notes,
                R.id.Hidden,
                R.id.DisplayLabel,
                R.id.Unlabeled -> {
                    customFabAction = null
                    setFabType(fabType)
                    binding.TakeNote.extend()
                    binding.TakeNote.show()
                }

                else -> {
                    customFabAction = null
                    binding.TakeNote.hide()
                }
            }
            // the list is laid out again: its first scroll event updates the large title
            if (destination.id in ROOT_DESTINATIONS) isOverviewAtTop = null
            isStartViewFragment = isStartViewFragment(destination.id, bundle)
            Probe.time("  header") { onHeaderDestinationChanged(destination.id) }
            // Displayed while locked: unlocked first. A screen restored is checked once resumed
            if (inHiddenNotes && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                checkHiddenNotesLock()
            }
        }
    }

    /** Set while the header fades out to change between the search bar and a regular top bar. */
    private var isHeaderFading = false

    /** Destination whose header is displayed, see [updateHeader]. */
    private var headerDestinationId: Int? = null

    /**
     * Between a root screen (large title, search bar, chips) and a secondary screen (regular top
     * bar) the header changes with the screen, like it (Material "shared axis" X, see
     * navigateWithAnimation()): it moves to the start while fading out, changes once invisible,
     * then comes from the end while fading in. Going back it moves the other way.
     */
    private fun onHeaderDestinationChanged(destinationId: Int) {
        // the header follows the last destination once it has faded out
        if (isHeaderFading) return
        val searchBarMode = destinationId in ROOT_DESTINATIONS || destinationId == R.id.Search
        if (searchBarMode == isSearchBarMode || !binding.AppBar.isLaidOut) {
            updateHeader(destinationId)
            return
        }
        isHeaderFading = true
        val forward = depthOf(destinationId) > depthOf(headerDestinationId)
        val shift = binding.AppBar.width * SHARED_AXIS_SHIFT * if (forward) 1 else -1
        binding.AppBar.animate().cancel()
        binding.AppBar.animate()
            .alpha(0f)
            .translationX(-shift * SHARED_AXIS_OUT_FRACTION)
            .setDuration(SHARED_AXIS_FADE_OUT_MS)
            .setInterpolator(loadInterpolator(this, CommonsR.interpolator.ardoise_accelerate))
            .withEndAction {
                Probe.log("header faded out, changed")
                isHeaderFading = false
                navController.currentDestination?.id?.let(::updateHeader)
                binding.AppBar.translationX = shift * SHARED_AXIS_IN_FRACTION
                binding.AppBar.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(SHARED_AXIS_FADE_IN_MS)
                    .setInterpolator(
                        loadInterpolator(this, CommonsR.interpolator.ardoise_decelerate)
                    )
                    .start()
            }
            .start()
    }

    /** Name of the screen [id] for the probes. */
    private fun destinationName(id: Int?) =
        id?.let { runCatching { resources.getResourceEntryName(it) }.getOrNull() } ?: "$id"

    /** Depth of a screen: the root screens, the secondary screens above them, then the search. */
    private fun depthOf(destinationId: Int?) =
        when (destinationId) {
            in ROOT_DESTINATIONS -> 0
            R.id.Search -> 2
            else -> 1
        }

    /** Top bar of [destinationId]: search bar, large title and chips of the root screens, menu. */
    private fun updateHeader(destinationId: Int) {
        // Into the hidden notes: their tabs and chips are displayed in full
        if (destinationId in HIDDEN_DESTINATIONS && headerDestinationId !in HIDDEN_DESTINATIONS) {
            HomeScrollLog.log { "setExpanded(true, animate=false) by updateHeader" }
            binding.AppBar.setExpanded(true, false)
        }
        headerDestinationId = destinationId
        val isRoot = destinationId in ROOT_DESTINATIONS
        // The hidden notes have the tabs and chips of the overview, below a regular top bar
        binding.OverviewControls.isVisible = isRoot || destinationId in HIDDEN_DESTINATIONS
        binding.OverviewTabs.root.isVisible =
            destinationId == R.id.Notes || destinationId == R.id.Hidden
        updateFilterChips()
        setSearchBarMode(isRoot || destinationId == R.id.Search)
        setSearchFieldActive(destinationId == R.id.Search)
        updateSearchBarIcon(destinationId)
        updateSearchHint()
        invalidateOptionsMenu()
    }

    private fun isStartViewFragment(id: Int, bundle: Bundle?): Boolean {
        val (startViewId, startViewBundle) = getStartViewNavigation()
        return startViewId == id &&
            startViewBundle.getString(EXTRA_DISPLAYED_LABEL) ==
                bundle?.getString(EXTRA_DISPLAYED_LABEL)
    }

    /**
     * Opens a secondary screen (settings, labels management, archived or deleted notes) above the
     * current one: the back gesture comes back to it.
     */
    internal fun navigateWithAnimation(id: Int) {
        val options = navOptions {
            launchSingleTop = true
            // Material "shared axis" X: a deeper screen, the header moves with it (see
            // onHeaderDestinationChanged())
            anim {
                enter = R.anim.shared_axis_enter
                exit = R.anim.shared_axis_exit
                popEnter = R.anim.shared_axis_pop_enter
                popExit = R.anim.shared_axis_pop_exit
            }
        }
        navController.navigate(id, null, options)
    }

    /**
     * Displays a root screen: the notes overview, or one of its filters (reminders, a label…)
     * directly above it. Going from one filter to another replaces it, so that the back gesture
     * always leads to the overview.
     */
    private fun navigateToRoot(id: Int, arguments: Bundle? = null, animate: Boolean = true) {
        if (id == R.id.Notes) {
            if (
                navController.currentDestination?.id != R.id.Notes &&
                    !navController.popBackStack(R.id.Notes, false)
            ) {
                navController.navigate(R.id.Notes)
            }
            return
        }
        val options = navOptions {
            popUpTo(R.id.Notes) { inclusive = false }
            if (animate) fadeThroughAnimations()
        }
        navController.navigate(id, arguments, options)
    }

    /** Material "fade through": short fade out, then fade + slight scale in. */
    private fun NavOptionsBuilder.fadeThroughAnimations() {
        anim {
            enter = R.anim.fade_through_enter
            exit = R.anim.fade_through_exit
            popEnter = R.anim.fade_through_enter
            popExit = R.anim.fade_through_exit
        }
    }

    private fun setupActivityResultLaunchers() {
        exportFileActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        notesFragmentModel.exportSelectedNoteToFile(uri, binding.root)
                    }
                }
            }
        exportNotesActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        notesFragmentModel.exportSelectedNotesToFolder(uri, binding.root)
                    }
                }
            }
    }

    /** Icônes du menu (y compris celles des fragments) teintées comme les contrôles du thème. */
    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val result = super.onPrepareOptionsMenu(menu)
        menu.tintIcons(this)
        return result
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val currentDestinationId = navController.currentDestination?.id
        if (currentDestinationId in ROOT_DESTINATIONS) {
            // The search bar replaces the search icon, it offers the "View" menu instead, with the
            // sort icon of the other apps (File Manager). Reminders have their own order.
            if (currentDestinationId != R.id.Reminders) {
                menu
                    .add(Menu.NONE, ACTION_TOGGLE_VIEW, Menu.NONE, R.string.view_and_sort)
                    .setIcon(R.drawable.sort)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            }
            // Rare functions (Ardoise): in the ⋮ menu of the search bar, each with its icon left
            // of its words (G1 of 21g), those of the PC's menu on the left
            menu.showOptionalIcons()
            menu
                .add(Menu.NONE, ACTION_EDIT_LABELS, Menu.NONE, R.string.edit_labels)
                .setIcon(R.drawable.label)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            menu
                .add(Menu.NONE, ACTION_OPEN_ARCHIVED, Menu.NONE, R.string.archived)
                .setIcon(R.drawable.archive)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            menu
                .add(Menu.NONE, ACTION_OPEN_DELETED, Menu.NONE, R.string.deleted_chip)
                .setIcon(R.drawable.delete)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            // Always there, whether there are hidden notes or not: it tells nothing about them
            menu
                .add(Menu.NONE, ACTION_OPEN_HIDDEN, Menu.NONE, R.string.hidden_notes)
                .setIcon(R.drawable.visibility_off)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            menu
                .add(Menu.NONE, ACTION_OPEN_SETTINGS, Menu.NONE, CommonsR.string.settings)
                .setIcon(R.drawable.settings)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        } else if (
            currentDestinationId != R.id.Search &&
                !ACTIVITES_WITHOUT_SEARCH.contains(currentDestinationId)
        ) {
            // In the search the arrow of the search bar closes it, see updateSearchBarIcon()
            menu
                .add(Menu.NONE, ACTION_SEARCH, Menu.NONE, CommonsR.string.search)
                .setIcon(R.drawable.search)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            // The hidden notes: a padlock after the search locks them at once (design M11 1, A2
            // of 21e)
            if (currentDestinationId in HIDDEN_DESTINATIONS) {
                menu
                    .add(Menu.NONE, ACTION_LOCK_HIDDEN, Menu.NONE, R.string.lock_hidden_notes)
                    .setIcon(R.drawable.lock)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            }
        }

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            // BaseSimpleActivity ferme l'écran sur « home » : ici, c'est la loupe de la barre de
            // recherche ou le retour de la navigation
            android.R.id.home -> onSupportNavigateUp()
            ACTION_TOGGLE_VIEW -> {
                showViewOptionsMenu()
                true
            }
            ACTION_EDIT_LABELS -> {
                navigateWithAnimation(R.id.Labels)
                true
            }
            ACTION_OPEN_ARCHIVED -> {
                navigateWithAnimation(R.id.Archived)
                true
            }
            ACTION_OPEN_DELETED -> {
                navigateWithAnimation(R.id.Deleted)
                true
            }
            ACTION_OPEN_SETTINGS -> {
                navigateWithAnimation(R.id.Settings)
                true
            }
            ACTION_OPEN_HIDDEN -> {
                openHiddenNotes()
                true
            }
            ACTION_LOCK_HIDDEN -> {
                lockHiddenNotes()
                true
            }
            ACTION_SEARCH -> {
                val currentFragment =
                    supportFragmentManager
                        .findFragmentById(R.id.NavHostFragment)
                        ?.childFragmentManager
                        ?.fragments
                        ?.firstOrNull()

                if (currentFragment is NotesFragment || currentFragment is NotesOverviewFragment) {
                    openSearch()
                }
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    companion object {
        const val EXTRA_FRAGMENT_TO_OPEN = "notallyx.intent.extra.FRAGMENT_TO_OPEN"
        const val EXTRA_SKIP_START_VIEW_ON_BACK = "notallyx.intent.extra.SKIP_START_VIEW_ON_BACK"
        private const val ACTION_SEARCH = 1001
        private const val ACTION_TOGGLE_VIEW = 1002
        private const val ACTION_EDIT_LABELS = 1003
        private const val ACTION_OPEN_DELETED = 1004
        private const val ACTION_OPEN_SETTINGS = 1005
        private const val ACTION_OPEN_ARCHIVED = 1006
        private const val ACTION_OPEN_HIDDEN = 1007
        private const val ACTION_LOCK_HIDDEN = 1008
        /** Header between root and secondary screens, same timing as anim/shared_axis_*. */
        private const val SHARED_AXIS_FADE_OUT_MS = 100L
        private const val SHARED_AXIS_FADE_IN_MS = 200L
        /**
         * Horizontal move of the screens, as a fraction of their width (8% in anim/shared_axis_*).
         */
        private const val SHARED_AXIS_SHIFT = 0.08f
        /** Part of the move done while fading out, and left to do while fading in. */
        private const val SHARED_AXIS_OUT_FRACTION = 0.5f
        private const val SHARED_AXIS_IN_FRACTION = 0.5f

        /** Pill of 48dp in the bar of 64dp, as MySearchMenu of Commons (ardoise_touch_min). */
        private const val SEARCH_BAR_VERTICAL_MARGIN = 8

        /**
         * Root screens: the notes overview and its filters (chips below the search bar). They share
         * the large title and the search bar, the other screens are opened above them.
         */
        private val ROOT_DESTINATIONS =
            setOf(R.id.Notes, R.id.Reminders, R.id.DisplayLabel, R.id.Unlabeled)
        /**
         * Screens of the hidden notes: their overview, their archived and deleted notes (chips).
         * Secondary screens, opened above the root screens once unlocked.
         */
        private val HIDDEN_DESTINATIONS =
            setOf(R.id.Hidden, R.id.HiddenArchived, R.id.HiddenDeleted)
        private const val SCROLL_THRESHOLD = 8
        val ACTIVITES_WITHOUT_SEARCH =
            setOf(R.id.Settings, R.id.Labels, R.id.Devices, R.id.OcrLanguages)
    }
}
