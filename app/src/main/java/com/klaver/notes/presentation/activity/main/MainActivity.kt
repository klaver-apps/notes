package com.klaver.notes.presentation.activity.main

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.Menu.CATEGORY_CONTAINER
import android.view.Menu.CATEGORY_SYSTEM
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.forEach
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.drawerlayout.widget.DrawerLayout
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import com.google.android.material.appbar.AppBarLayout
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.appLaunched
import com.klaver.commons.helpers.ArdoiseColor
import com.klaver.commons.helpers.getArdoiseColor
import com.klaver.notes.BuildConfig
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ConverterErrorReporter
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Type
import com.klaver.notes.databinding.ActivityMainBinding
import com.klaver.notes.presentation.activity.DatabaseTransitionActivity
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.klaver.notes.presentation.activity.main.fragment.NotesFragment
import com.klaver.notes.presentation.activity.main.fragment.SearchFragment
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
import com.klaver.notes.presentation.setupProgressDialog
import com.klaver.notes.presentation.showKeyboard
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.tintIcons
import com.klaver.notes.presentation.view.misc.AnchoredMenu
import com.klaver.notes.presentation.view.misc.withArrowIcons
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.main.MainActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.NavigationCounts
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
import com.klaver.notes.utils.LATEST_DATA_SCHEMA
import com.klaver.notes.utils.backup.exportNotes
import com.klaver.notes.utils.log
import com.klaver.notes.utils.runMigrations
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.showErrorDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : LockedActivity<ActivityMainBinding>() {

    private val notesFragmentModel: NotesFragmentViewModel by viewModel()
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

    override fun onSupportNavigateUp(): Boolean {
        when (navController.currentDestination?.id) {
            R.id.Search -> {
                closeSearch()
                return true
            }
            // the loupe of the search bar, see updateSearchBarIcon()
            R.id.Notes -> {
                openSearch()
                return true
            }
        }
        notesFragmentModel.keyword = ""
        return navController.navigateUp(configuration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.Toolbar)
        // ⋮ icon of Commons, as in the search bar of the other apps
        binding.Toolbar.overflowIcon =
            ContextCompat.getDrawable(this, R.drawable.more_vert)?.mutate()?.apply {
                setTint(getColorFromAttr(androidx.appcompat.R.attr.colorControlNormal))
            }
        configureEdgeToEdgeInsets()
        binding.AppBar.addOnOffsetChangedListener(::onAppBarOffsetChanged)

        setupFAB()
        setupSearchField()
        setupMenu()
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
                    if (navController.currentDestination?.id == R.id.Search) {
                        // Collapses the search back into the search bar it was opened from
                        closeSearch()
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
            mainActivityViewModel.startObserving()
            val fragmentIdToLoad = intent.getIntExtra(EXTRA_FRAGMENT_TO_OPEN, -1)
            if (fragmentIdToLoad != -1) {
                navController.navigate(fragmentIdToLoad, intent.extras)
            } else if (savedInstanceState == null) {
                navigateToStartView()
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
     * On the notes overview and in the search the top bar is displayed as a search bar (M3 "search
     * bar"): a pill containing the navigation button, the search field and an action. Between both
     * screens the pill stays in place, only its field becomes editable, see [setSearchFieldActive].
     */
    private fun setSearchBarMode(enabled: Boolean) {
        if (enabled != isSearchBarMode && binding.Toolbar.isLaidOut) {
            // The bar turns into a pill (and back) instead of jumping, the large title fades in or
            // out
            TransitionManager.beginDelayedTransition(
                binding.Toolbar.parent as ViewGroup,
                TransitionSet()
                    .addTransition(ChangeBounds().addTarget(binding.Toolbar))
                    .addTransition(Fade().addTarget(binding.LargeTitle))
                    .setDuration(SEARCH_BAR_TRANSITION_MS)
                    .setInterpolator(FastOutSlowInInterpolator()),
            )
        }
        if (enabled && !isSearchBarMode) {
            // back on the overview from another screen: the title is displayed in full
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
        updateToolbarMargins()
    }

    /**
     * Icône de gauche de la barre de recherche, comme MySearchMenu de Commons (Contacts) : loupe
     * sur la vue d'ensemble, flèche retour dans la recherche. Le tiroir s'ouvre alors depuis le
     * menu ⋮ de la barre. Appelée après l'écouteur de la navigation, qui remet sinon le hamburger.
     */
    private fun updateSearchBarIcon(destinationId: Int) {
        val (iconResId, descriptionResId) =
            when (destinationId) {
                R.id.Notes -> CommonsR.drawable.ic_search_vector to CommonsR.string.search
                R.id.Search -> CommonsR.drawable.ic_arrow_left_vector to CommonsR.string.back
                else -> return
            }
        val icon =
            ContextCompat.getDrawable(this, iconResId)?.mutate()?.apply {
                setTint(getArdoiseColor(ArdoiseColor.INK_SECONDARY))
            }
        supportActionBar?.apply {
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
     * Grand titre Ardoise (le nom de l'app) au-dessus de la barre de recherche, comme dans Contacts
     * : sur la vue d'ensemble et dans la recherche. Il reste affiché en mode sélection, dont la
     * barre remplace seulement celle de recherche (même hauteur) : la liste ne saute pas quand la
     * sélection commence ou se termine (changer la couleur d'une note, par exemple).
     *
     * Le titre fait partie de la barre du haut ([binding.AppBar]) et se replie en suivant le doigt
     * (défilement imbriqué de la liste) : la liste est seulement décalée, jamais redimensionnée.
     */
    private fun updateLargeTitleVisibility() {
        val visible = isSearchBarMode
        if (visible && !binding.LargeTitle.isVisible) {
            // back on the overview: the title stays folded if the list is not at its top
            val folded =
                navController.currentDestination?.id == R.id.Notes && isOverviewAtTop == false
            binding.AppBar.setExpanded(!folded, false)
        }
        binding.LargeTitle.isVisible = visible
        updateToolbarMargins()
    }

    /**
     * Le grand titre puis le sélecteur Notes / Listes se replient, seule la barre de recherche (ou
     * celle du mode sélection) reste en haut.
     *
     * Dans un AppBarLayout, seuls les premiers enfants peuvent se replier : le sélecteur est donc
     * placé avant la barre et dessiné en dessous d'elle par décalage. Pendant que le titre se
     * replie, la barre monte avec lui ; ensuite elle reste en haut et le sélecteur glisse sous elle
     * en s'effaçant.
     */
    private fun onAppBarOffsetChanged(appBar: AppBarLayout, offset: Int) {
        val tabs = binding.OverviewTabs.root
        val tabsHeight = if (tabs.isVisible) tabs.heightWithMargins() else 0
        val titleHeight = appBar.totalScrollRange - tabsHeight
        // height of the folding part still displayed
        val shown = appBar.totalScrollRange + offset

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
                !searchesNotesOverview -> CommonsR.string.search
                fabType == Type.LIST -> R.string.search_lists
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

    private fun navigateToStartView() {
        val (id, bundle) = getStartViewNavigation()
        navController.navigate(id, bundle)
    }

    /** Type of note created by the FAB, follows the selected tab of the notes overview. */
    private var fabType: Type = Type.NOTE

    private fun setupFAB() {
        binding.TakeNote.apply {
            setOnClickListener { customFabAction?.invoke() ?: startNewNote(fabType) }
            // Long press offers to create the other type of note
            setOnLongClickListener { view ->
                if (customFabAction != null) return@setOnLongClickListener false
                PopupMenu(this@MainActivity, view).apply {
                    menu.add(Menu.NONE, 0, 0, R.string.new_note).setIcon(R.drawable.edit)
                    menu.add(Menu.NONE, 1, 1, R.string.new_list).setIcon(R.drawable.checkbox)
                    setOnMenuItemClickListener { item ->
                        startNewNote(if (item.itemId == 0) Type.NOTE else Type.LIST)
                        true
                    }
                    show()
                }
                true
            }
        }
        repeatOnLifecycleScope {
            launch {
                preferences.overviewTab.flow.collect { tab ->
                    setFabType(Type.entries.firstOrNull { it.name == tab } ?: Type.NOTE)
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
        fabType = type
        updateSearchHint()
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
            }
            contentDescription = text
            TooltipCompat.setTooltipText(this, text)
        }
    }

    /** Shrinks the FAB while scrolling down a list of notes, extends it again when scrolling up. */
    internal fun onNotesScrolled(dy: Int, atTop: Boolean) {
        binding.TakeNote.apply {
            if (dy > SCROLL_THRESHOLD && isExtended) shrink()
            else if (dy < -SCROLL_THRESHOLD && !isExtended) extend()
        }
        // The finger already folds and unfolds the large title (nested scrolling). Like in
        // Contacts, it is also unfolded in full once the overview list is back at its top (fling,
        // scroll to the top) and folded when the list leaves it.
        if (navController.currentDestination?.id == R.id.Notes && atTop != isOverviewAtTop) {
            isOverviewAtTop = atTop
            binding.AppBar.setExpanded(atTop, true)
        }
    }

    private fun startNewNote(type: Type) {
        val activity =
            when (type) {
                Type.NOTE -> EditNoteActivity::class.java
                Type.LIST -> EditListActivity::class.java
            }
        startActivity(prepareNewNoteIntent(Intent(this, activity)))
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

    private var labelsMenuItems: List<MenuItem> = listOf()
    private var labelsMoreMenuItem: MenuItem? = null
    private var unlabeledMenuItem: MenuItem? = null
    private var remindersMenuItem: MenuItem? = null
    private var labels: List<Label> = listOf()
    private var navigationCounts = NavigationCounts()

    /**
     * Navigation drawer: Home, Reminders | "Labels" section (with an "Edit" action opening the
     * labels management), labels, unlabeled | Archived, Deleted | Settings. Without header.
     */
    private fun setupMenu() {
        binding.NavigationView.menu.apply {
            add(0, R.id.Notes, 0, R.string.home_page).setCheckable(true).setIcon(R.drawable.home)
            remindersMenuItem =
                add(0, R.id.Reminders, 1, R.string.reminders)
                    .setCheckable(true)
                    .setIcon(R.drawable.notifications)

            addStaticLabelsMenuItems(0)

            add(2, R.id.Archived, CATEGORY_SYSTEM + 1, R.string.archived)
                .setCheckable(true)
                .setIcon(R.drawable.archive)
            add(2, R.id.Deleted, CATEGORY_SYSTEM + 2, R.string.deleted)
                .setCheckable(true)
                .setIcon(R.drawable.delete)
            add(3, R.id.Settings, CATEGORY_SYSTEM + 4, CommonsR.string.settings)
                .setCheckable(true)
                .setIcon(R.drawable.settings)
        }
        repeatOnLifecycleScope {
            launch {
                mainActivityViewModel.labels.collect { labels ->
                    this@MainActivity.labels = labels
                    binding.NavigationView.menu.setupLabelsMenuItems(
                        labels,
                        mainActivityViewModel.preferences.maxLabels.value,
                    )
                }
            }
            launch {
                mainActivityViewModel.preferences.labelsHidden.flow.collect { hiddenLabels ->
                    hideLabelsInNavigation(
                        hiddenLabels,
                        mainActivityViewModel.preferences.maxLabels.value,
                    )
                }
            }
            launch {
                mainActivityViewModel.preferences.maxLabels.flow.collect { maxLabels ->
                    binding.NavigationView.menu.setupLabelsMenuItems(labels, maxLabels)
                }
            }
            launch {
                mainActivityViewModel.navigationCounts.collect { counts ->
                    navigationCounts = counts
                    updateNavigationCounts()
                }
            }
        }
    }

    private fun updateNavigationCounts() {
        // Reminders stay discreet for people who don't use them: the entry only appears once a
        // note has a reminder (they are added from the "More options" sheet of the editor)
        remindersMenuItem?.isVisible =
            navigationCounts.hasReminders || remindersMenuItem?.isChecked == true
        remindersMenuItem?.setCount(navigationCounts.reminders)
        unlabeledMenuItem?.setCount(navigationCounts.unlabeled)
        labelsMenuItems.forEach { item ->
            item.setCount(navigationCounts.labels[item.title.toString()] ?: 0)
        }
    }

    /** Displays [count] at the end of the menu item (nothing if 0). */
    private fun MenuItem.setCount(count: Int) {
        val countView =
            (actionView as? TextView)
                ?: createNavigationTextView(isAction = false).also { actionView = it }
        countView.text = if (count > 0) count.toString() else null
    }

    private fun createNavigationTextView(isAction: Boolean): TextView {
        return AppCompatTextView(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp, 0, 0, 0)
            val textAppearance = TypedValue()
            theme.resolveAttribute(
                com.google.android.material.R.attr.textAppearanceLabelLarge,
                textAppearance,
                true,
            )
            TextViewCompat.setTextAppearance(this, textAppearance.resourceId)
            setTextColor(
                getColorFromAttr(
                    if (isAction) androidx.appcompat.R.attr.colorPrimary
                    else com.google.android.material.R.attr.colorOnSurfaceVariant
                )
            )
        }
    }

    private fun Menu.addStaticLabelsMenuItems(labelsCount: Int) {
        // Section header with an "Edit" action: opens the labels management
        add(1, R.id.Labels, CATEGORY_CONTAINER, sectionTitle(R.string.labels)).apply {
            actionView =
                createNavigationTextView(isAction = true).apply { setText(CommonsR.string.edit) }
            contentDescription = getString(R.string.edit_labels)
        }
        unlabeledMenuItem =
            add(1, R.id.Unlabeled, CATEGORY_CONTAINER + labelsCount + 2, R.string.unlabeled)
                .setCheckable(true)
                .setChecked(notesFragmentModel.currentLabel == CURRENT_LABEL_NONE)
                .setIcon(R.drawable.label_off)
    }

    /** Title of a section of the navigation drawer: smaller and secondary. */
    private fun sectionTitle(titleResId: Int): CharSequence {
        return SpannableString(getString(titleResId)).apply {
            setSpan(
                ForegroundColorSpan(
                    getColorFromAttr(com.google.android.material.R.attr.colorOnSurfaceVariant)
                ),
                0,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            setSpan(RelativeSizeSpan(0.9f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun Menu.setupLabelsMenuItems(labels: List<Label>, maxLabelsToDisplay: Int) {
        removeGroup(1)
        addStaticLabelsMenuItems(labels.size)
        labelsMenuItems =
            labels
                .mapIndexed { index, label ->
                    add(1, R.id.DisplayLabel, CATEGORY_CONTAINER + index + 1, label.value)
                        .setCheckable(true)
                        .setChecked(notesFragmentModel.currentLabel == label.value)
                        .setVisible(index < maxLabelsToDisplay)
                        .setIcon(R.drawable.label)
                        .setOnMenuItemClickListener {
                            navigateToLabel(label.value)
                            false
                        }
                }
                .toList()

        labelsMoreMenuItem =
            if (labelsMenuItems.size > maxLabelsToDisplay) {
                add(
                        1,
                        R.id.Labels,
                        CATEGORY_CONTAINER + labelsMenuItems.size + 1,
                        getString(R.string.more, labelsMenuItems.size - maxLabelsToDisplay),
                    )
                    .setCheckable(true)
                    .setIcon(R.drawable.label_more)
            } else null
        hideLabelsInNavigation(
            mainActivityViewModel.preferences.labelsHidden.value,
            maxLabelsToDisplay,
        )
        updateNavigationCounts()
    }

    private fun navigateToLabel(label: String) {
        val bundle = Bundle().apply { putString(EXTRA_DISPLAYED_LABEL, label) }
        navController.navigate(R.id.DisplayLabel, bundle, navOptions { fadeThroughAnimations() })
    }

    private fun hideLabelsInNavigation(hiddenLabels: Set<String>, maxLabelsToDisplay: Int) {
        var visibleLabels = 0
        labelsMenuItems.forEach { menuItem ->
            val visible =
                !hiddenLabels.contains(menuItem.title) && visibleLabels < maxLabelsToDisplay
            menuItem.setVisible(visible)
            if (visible) {
                visibleLabels++
            }
        }
        labelsMoreMenuItem?.setTitle(getString(R.string.more, labels.size - visibleLabels))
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
            binding.DrawerLayout.setDrawerLockMode(
                if (enabled) DrawerLayout.LOCK_MODE_LOCKED_CLOSED
                else DrawerLayout.LOCK_MODE_UNDEFINED
            )
            actionModeCancelCallback.isEnabled = enabled
        }

        val menu = binding.ActionMode.menu
        val folderObserver = ModelFolderObserver(this, menu, notesFragmentModel)
        repeatOnLifecycleScope {
            launch {
                notesFragmentModel.folder.collect { folder ->
                    folderObserver.onChanged(folder)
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
        notesFragmentModel.selectedExportMimeType = mimeType
        exportNotes(
            notesFragmentModel.actionMode.selectedNotes.values,
            mimeType,
            exportFileActivityResultLauncher,
            exportNotesActivityResultLauncher,
        )
    }

    private fun setupNavigation() {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.NavHostFragment) as NavHostFragment
        navController = navHostFragment.navController
        // Destinations of the drawer (hamburger instead of the up arrow), fixed: set up once, the
        // listener of the navigation stays before ours (updateSearchBarIcon() comes after it)
        configuration = AppBarConfiguration(DRAWER_DESTINATIONS, binding.DrawerLayout)
        setupActionBarWithNavController(navController, configuration)

        var fragmentIdToLoad: Int? = null
        binding.NavigationView.setNavigationItemSelectedListener { item ->
            fragmentIdToLoad = item.itemId
            binding.DrawerLayout.closeDrawer(GravityCompat.START)
            return@setNavigationItemSelectedListener true
        }

        // Navigates once the drawer is closed: creating some screens (e.g. settings) blocks the
        // main thread for a moment, which would freeze the drawer animation
        binding.DrawerLayout.addDrawerListener(
            object : DrawerLayout.SimpleDrawerListener() {
                override fun onDrawerClosed(drawerView: View) {
                    val id = fragmentIdToLoad ?: return
                    if (id != R.id.DisplayLabel && navController.currentDestination?.id != id) {
                        navigateWithAnimation(id)
                    }
                }
            }
        )

        navController.addOnDestinationChangedListener { _, destination, bundle ->
            fragmentIdToLoad = destination.id
            when (fragmentIdToLoad) {
                R.id.DisplayLabel ->
                    bundle?.getString(EXTRA_DISPLAYED_LABEL)?.let {
                        notesFragmentModel.currentLabel = it
                        binding.NavigationView.menu.children
                            .find { menuItem -> menuItem.title == it }
                            ?.let { menuItem -> menuItem.isChecked = true }
                    }
                R.id.Unlabeled -> {
                    notesFragmentModel.currentLabel = CURRENT_LABEL_NONE
                    binding.NavigationView.setCheckedItem(destination.id)
                }
                else -> {
                    notesFragmentModel.currentLabel = CURRENT_LABEL_EMPTY
                    binding.NavigationView.setCheckedItem(destination.id)
                }
            }
            when (destination.id) {
                R.id.Notes,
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
            // the overview list is laid out again: its first scroll event updates the large title
            if (destination.id == R.id.Notes) isOverviewAtTop = null
            binding.OverviewTabs.root.isVisible = destination.id == R.id.Notes
            setSearchBarMode(destination.id == R.id.Notes || destination.id == R.id.Search)
            setSearchFieldActive(destination.id == R.id.Search)
            updateSearchBarIcon(destination.id)
            updateSearchHint()
            invalidateOptionsMenu()
            isStartViewFragment = isStartViewFragment(destination.id, bundle)
        }
    }

    private fun isStartViewFragment(id: Int, bundle: Bundle?): Boolean {
        val (startViewId, startViewBundle) = getStartViewNavigation()
        return startViewId == id &&
            startViewBundle.getString(EXTRA_DISPLAYED_LABEL) ==
                bundle?.getString(EXTRA_DISPLAYED_LABEL)
    }

    internal fun navigateWithAnimation(id: Int) {
        val options = navOptions {
            launchSingleTop = true
            fadeThroughAnimations()
            popUpTo(navController.graph.startDestinationId) { inclusive = false }
        }
        navController.navigate(id, null, options)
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
        if (currentDestinationId == R.id.Notes) {
            // The search bar replaces the search icon, it offers the "View" menu instead, with the
            // sort icon of the other apps (File Manager)
            menu
                .add(Menu.NONE, ACTION_TOGGLE_VIEW, Menu.NONE, R.string.view_and_sort)
                .setIcon(R.drawable.sort)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            // The loupe takes the place of the hamburger (as in the other apps): the drawer opens
            // from the ⋮ menu, or by swiping from the edge
            menu
                .add(
                    Menu.NONE,
                    ACTION_OPEN_DRAWER,
                    Menu.NONE,
                    androidx.navigation.ui.R.string.nav_app_bar_open_drawer_description,
                )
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
        }

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            // BaseSimpleActivity ferme l'écran sur « home » : ici, c'est le tiroir ou le retour de
            // la navigation
            android.R.id.home -> onSupportNavigateUp()
            ACTION_TOGGLE_VIEW -> {
                showViewOptionsMenu()
                true
            }
            ACTION_OPEN_DRAWER -> {
                binding.DrawerLayout.openDrawer(GravityCompat.START)
                true
            }
            ACTION_SEARCH -> {
                val currentFragment =
                    supportFragmentManager
                        .findFragmentById(R.id.NavHostFragment)
                        ?.childFragmentManager
                        ?.fragments
                        ?.firstOrNull()

                if (currentFragment is NotesFragment) {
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
        private const val ACTION_OPEN_DRAWER = 1003
        private const val SEARCH_BAR_TRANSITION_MS = 220L

        /** Pill of 48dp in the bar of 64dp, as MySearchMenu of Commons (ardoise_touch_min). */
        private const val SEARCH_BAR_VERTICAL_MARGIN = 8

        /** Destinations of the navigation drawer, see setupMenu(). */
        private val DRAWER_DESTINATIONS =
            setOf(
                R.id.Notes,
                R.id.Reminders,
                R.id.Labels,
                R.id.DisplayLabel,
                R.id.Unlabeled,
                R.id.Archived,
                R.id.Deleted,
                R.id.Settings,
            )
        private const val SCROLL_THRESHOLD = 8
        val ACTIVITES_WITHOUT_SEARCH = setOf(R.id.Settings, R.id.Reminders, R.id.Labels)
    }
}
