package com.philkes.notallyx.presentation.activity.main.fragment.settings

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.content.Intent.ACTION_OPEN_DOCUMENT_TREE
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.format.DateUtils
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity.RESULT_OK
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout.END_ICON_PASSWORD_TOGGLE
import com.google.android.material.textview.MaterialTextView
import com.philkes.notallyx.R
import com.philkes.notallyx.cancelAutoRemoveOldDeletedNotes
import com.philkes.notallyx.data.imports.Display
import com.philkes.notallyx.data.imports.FOLDER_OR_FILE_MIMETYPE
import com.philkes.notallyx.data.imports.ImportSource
import com.philkes.notallyx.data.imports.txt.APPLICATION_TEXT_MIME_TYPES
import com.philkes.notallyx.databinding.DialogImportBinding
import com.philkes.notallyx.databinding.FragmentSettingsBinding
import com.philkes.notallyx.databinding.PreferenceBinding
import com.philkes.notallyx.databinding.PreferenceSeekbarBinding
import com.philkes.notallyx.presentation.activity.DatabaseAction
import com.philkes.notallyx.presentation.activity.DatabaseTransitionActivity
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.format
import com.philkes.notallyx.presentation.getQuantityString
import com.philkes.notallyx.presentation.getQuantityStringPlain
import com.philkes.notallyx.presentation.repeatOnLifecycleScope
import com.philkes.notallyx.presentation.setCancelButton
import com.philkes.notallyx.presentation.setEnabledSecureFlag
import com.philkes.notallyx.presentation.setTextSizeSp
import com.philkes.notallyx.presentation.setupImportProgressDialog
import com.philkes.notallyx.presentation.showAndFocus
import com.philkes.notallyx.presentation.showDialog
import com.philkes.notallyx.presentation.showToast
import com.philkes.notallyx.presentation.view.misc.TextWithIconAdapter
import com.philkes.notallyx.presentation.viewmodel.main.fragment.SettingsViewModel
import com.philkes.notallyx.presentation.viewmodel.preference.BasePreference
import com.philkes.notallyx.presentation.viewmodel.preference.BiometricLock
import com.philkes.notallyx.presentation.viewmodel.preference.CardDate
import com.philkes.notallyx.presentation.viewmodel.preference.CardDensity
import com.philkes.notallyx.presentation.viewmodel.preference.CardDensityValues
import com.philkes.notallyx.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.philkes.notallyx.presentation.viewmodel.preference.DateFormat
import com.philkes.notallyx.presentation.viewmodel.preference.ListItemSort
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences.Companion.EMPTY_PATH
import com.philkes.notallyx.presentation.viewmodel.preference.PeriodicBackup
import com.philkes.notallyx.presentation.viewmodel.preference.PeriodicBackup.Companion.BACKUP_MAX_MIN
import com.philkes.notallyx.presentation.viewmodel.preference.PeriodicBackup.Companion.BACKUP_PERIOD_DAYS_MIN
import com.philkes.notallyx.presentation.viewmodel.preference.Theme
import com.philkes.notallyx.presentation.viewmodel.preference.cardDensityValues
import com.philkes.notallyx.presentation.viewmodel.preference.displayBodySize
import com.philkes.notallyx.presentation.viewmodel.preference.displayTitleSize
import com.philkes.notallyx.presentation.viewmodel.preference.saveCardDate
import com.philkes.notallyx.presentation.viewmodel.preference.saveCardDensity
import com.philkes.notallyx.scheduleAutoRemoveOldDeletedNotes
import com.philkes.notallyx.utils.MIME_TYPE_JSON
import com.philkes.notallyx.utils.MIME_TYPE_ZIP
import com.philkes.notallyx.utils.backup.exportPreferences
import com.philkes.notallyx.utils.catchNoBrowserInstalled
import com.philkes.notallyx.utils.copyToClipBoard
import com.philkes.notallyx.utils.getExternalCrashesDirectory
import com.philkes.notallyx.utils.getExtraBooleanFromBundleOrIntent
import com.philkes.notallyx.utils.getLastExceptionLog
import com.philkes.notallyx.utils.getLogFile
import com.philkes.notallyx.utils.getUriForFile
import com.philkes.notallyx.utils.openExternalMediaFolder
import com.philkes.notallyx.utils.reportBug
import com.philkes.notallyx.utils.security.AuthenticatorProvider
import com.philkes.notallyx.utils.viewLogs
import com.philkes.notallyx.utils.wrapWithChooser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.viewModel

class SettingsFragment : Fragment() {

    private val model: SettingsViewModel by viewModel()

    private lateinit var importBackupActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var importRawDatabaseActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var importOtherActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var exportBackupActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var chooseBackupFolderActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var setupLockActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var disableLockActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var exportSettingsActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var importSettingsActivityResultLauncher: ActivityResultLauncher<Intent>

    private lateinit var selectedImportSource: ImportSource

    /** Category displayed by this page, see [SettingsCategory]. */
    private val category: SettingsCategory
        get() =
            arguments?.getString(ARG_CATEGORY)?.let { name ->
                SettingsCategory.entries.firstOrNull { it.name == name }
            } ?: SettingsCategory.APPEARANCE

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val binding = FragmentSettingsBinding.inflate(inflater)
        binding.CategoryTitle.setText(category.titleResId)
        // Only the settings of the displayed category are set up
        model.preferences.apply {
            when (category) {
                SettingsCategory.APPEARANCE -> {
                    binding.SectionAppearance.isVisible = true
                    setupAppearance(binding)
                }
                SettingsCategory.NOTES -> {
                    binding.SectionNotes.isVisible = true
                    setupNotesAndLists(binding)
                }
                SettingsCategory.BACKUPS -> {
                    binding.SectionBackups.isVisible = true
                    setupBackup(binding)
                    setupAutoBackups(binding)
                    setupBackupPassword(binding)
                }
                SettingsCategory.PRIVACY -> {
                    binding.SectionPrivacy.isVisible = true
                    setupSecurity(binding)
                }
                SettingsCategory.ABOUT -> {
                    binding.SectionAbout.isVisible = true
                    setupAbout(binding)
                }
                SettingsCategory.ADVANCED -> {
                    binding.SectionAdvanced.isVisible = true
                    setupSettings(binding)
                }
            }
        }
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupActivityResultLaunchers()
        val showImportBackupsFolder =
            arguments?.getBoolean(EXTRA_SHOW_IMPORT_BACKUPS_FOLDER) == true ||
                getExtraBooleanFromBundleOrIntent(
                    savedInstanceState,
                    EXTRA_SHOW_IMPORT_BACKUPS_FOLDER,
                    false,
                )
        // Handled once (the root page forwards it to the backups category)
        arguments?.remove(EXTRA_SHOW_IMPORT_BACKUPS_FOLDER)
        showImportBackupsFolder.let {
            if (it) {
                model.refreshBackupsFolder(
                    requireContext(),
                    askForUriPermissions = ::askForUriPermissions,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        if (model.showRefreshBackupsFolderAfterThemeChange) {
            outState.putBoolean(EXTRA_SHOW_IMPORT_BACKUPS_FOLDER, true)
        }
    }

    private fun setupActivityResultLaunchers() {
        importBackupActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { importBackup(it) }
                }
            }
        importRawDatabaseActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { model.importRawDatabase(it, false) }
                }
            }
        importOtherActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        model.importFromOtherApp(uri, selectedImportSource)
                    }
                }
            }
        exportBackupActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        model.exportBackup(uri) {
                            // Continue with pending biometric action (enable/disable) after export
                            pendingBiometricContinuation?.invoke()
                            pendingBiometricContinuation = null
                        }
                    }
                } else {
                    // User canceled export picker; do not keep a stale continuation around
                    pendingBiometricContinuation = null
                }
            }
        chooseBackupFolderActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        model.setupBackupsFolder(uri)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            activity?.let {
                                val permission = Manifest.permission.POST_NOTIFICATIONS
                                if (
                                    it.checkSelfPermission(permission) !=
                                        PackageManager.PERMISSION_GRANTED
                                ) {
                                    MaterialAlertDialogBuilder(it)
                                        .setMessage(
                                            R.string.please_grant_notally_notification_auto_backup
                                        )
                                        .setNegativeButton(R.string.skip, null)
                                        .setPositiveButton(R.string.continue_) { _, _ ->
                                            it.requestPermissions(arrayOf(permission), 0)
                                        }
                                        .show()
                                }
                            }
                        }
                    }
                } else {
                    if (
                        model.showRefreshBackupsFolderAfterThemeChange ||
                            model.previousBackupsFolder != null
                    ) {
                        model.cancelFolderSelection()
                    }
                }
            }
        setupLockActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                showEnableBiometricLock()
            }
        disableLockActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                showDisableBiometricLock()
            }
        exportSettingsActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        if (requireContext().exportPreferences(model.preferences, uri)) {
                            showToast(R.string.export_settings_success)
                        } else {
                            showToast(R.string.export_settings_failure)
                        }
                    }
                }
            }
        importSettingsActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri ->
                        model.importPreferences(
                            requireContext(),
                            uri,
                            ::askForUriPermissions,
                            { showToast(R.string.import_settings_success) },
                        ) {
                            showToast(R.string.import_settings_failure)
                        }
                    }
                }
            }
    }

    private fun importBackup(uri: Uri) {
        when (requireContext().contentResolver.getType(uri)) {
            "text/xml" -> {
                model.importXmlBackup(uri)
            }

            MIME_TYPE_ZIP -> {
                val layout = DialogImportBinding.inflate(layoutInflater, null, false)
                val password = model.preferences.backupPassword.value
                layout.InputText.apply {
                    if (password != PASSWORD_EMPTY) {
                        setText(password)
                    }
                    transformationMethod = PasswordTransformationMethod.getInstance()
                }
                layout.InputTextLayout.endIconMode = END_ICON_PASSWORD_TOGGLE
                layout.Message.apply {
                    setText(R.string.import_backup_password_hint)
                    visibility = View.VISIBLE
                }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.backup_password)
                    .setView(layout.root)
                    .setPositiveButton(R.string.import_backup) { dialog, _ ->
                        dialog.cancel()
                        val usedPassword = layout.InputText.text.toString()
                        val checkDuplicates = layout.CheckDuplicates.isChecked
                        model.importZipBackup(uri, usedPassword, checkDuplicates)
                    }
                    .setCancelButton()
                    .show()
            }
        }
    }

    /**
     * Applies a theme preference by recreating the activity (fast, keeps the navigation state)
     * instead of restarting the whole application.
     */
    private fun <T> saveAndRecreate(preference: BasePreference<T>, value: T) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) { preference.save(value) }
            activity?.recreate()
        }
    }

    private fun NotallyXPreferences.setupAppearance(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                theme.flow.collect { themeValue ->
                    binding.Theme.setup(theme, themeValue, requireContext()) { newThemeValue ->
                        // The night mode change recreates the activities (see NotallyXApplication)
                        model.savePreference(theme, newThemeValue)
                    }
                }
            }

            launch {
                useDynamicColors.flow.collect { value ->
                    binding.DynamicColors.root.isVisible = DynamicColors.isDynamicColorAvailable()
                    binding.DynamicColors.setup(
                        useDynamicColors,
                        value,
                        requireContext(),
                        layoutInflater,
                    ) { enabled ->
                        saveAndRecreate(useDynamicColors, enabled)
                    }
                }
            }

            launch {
                combine(theme.flow, amoledBlack.flow) { themeValue, amoledValue ->
                        Pair(themeValue, amoledValue)
                    }
                    .collect { (themeValue, amoledValue) ->
                        binding.AmoledBlack.setup(
                            amoledBlack,
                            amoledValue,
                            requireContext(),
                            layoutInflater,
                            R.string.amoled_black_hint,
                            enabled = themeValue != Theme.LIGHT,
                            disabledTextResId = R.string.amoled_black_disabled,
                        ) { enabled ->
                            saveAndRecreate(amoledBlack, enabled)
                        }
                    }
            }

            launch { textSizeNoteEditor.flow.collect { value -> setupTextSize(binding, value) } }

            launch {
                combine(
                        maxTitle.flow,
                        maxLines.flow,
                        maxItems.flow,
                        labelTagsHiddenInOverview.flow,
                        imagesHiddenInOverview.flow,
                    ) { _, _, _, _, _ ->
                        cardDensityValues
                    }
                    .collect { values -> setupCardDensity(binding, values) }
            }

            launch {
                combine(showDateOnCards.flow, dateFormatOverview.flow) { show, format ->
                        CardDate.of(show, format)
                    }
                    .collect { cardDate -> setupCardDate(binding, cardDate) }
            }
        }
    }

    /**
     * A single text size, with a live preview above the slider: the cards of the overview follow
     * the size of the editor.
     */
    private fun NotallyXPreferences.setupTextSize(binding: FragmentSettingsBinding, value: Float) {
        binding.TextSize.apply {
            setup(
                value.toInt(),
                R.string.text_size,
                textSizeNoteEditor.min.toInt(),
                textSizeNoteEditor.max.toInt(),
                requireContext(),
            ) { newValue ->
                model.savePreference(textSizeNoteEditor, newValue.toFloat())
                model.savePreference(textSizeOverview, newValue.toFloat())
            }
            Title.isVisible = false
            Slider.clearOnChangeListeners()
            Slider.addOnChangeListener { _, newValue, _ ->
                updateTextSizePreview(binding, newValue)
            }
        }
        updateTextSizePreview(binding, value)
    }

    private fun updateTextSizePreview(binding: FragmentSettingsBinding, size: Float) {
        binding.TextSizePreviewTitle.setTextSizeSp(size.displayTitleSize)
        binding.TextSizePreviewBody.setTextSizeSp(size.displayBodySize)
    }

    private var cardPreviewValues: CardDensityValues? = null
    private var cardPreviewDate = CardDate.NONE

    /** The preview card shows what the cards display with the current density and date. */
    private fun updateCardPreview(binding: FragmentSettingsBinding) {
        val values = cardPreviewValues ?: return
        binding.CardPreviewTitle.maxLines = values.maxTitle.coerceAtLeast(1)
        binding.CardPreviewBody.apply {
            isVisible = values.maxLines > 0
            maxLines = values.maxLines.coerceAtLeast(1)
        }
        binding.CardPreviewTags.isVisible = !values.hideLabels
        binding.CardPreviewDate.apply {
            isVisible = cardPreviewDate != CardDate.NONE
            text =
                when (cardPreviewDate) {
                    CardDate.RELATIVE -> getString(R.string.modified_relative_example)
                    else -> DateFormat.MEDIUM.format(Date())
                }
        }
    }

    private fun NotallyXPreferences.setupCardDensity(
        binding: FragmentSettingsBinding,
        values: CardDensityValues,
    ) {
        cardPreviewValues = values
        updateCardPreview(binding)
        val current = CardDensity.of(values)
        binding.CardDensity.setupChoice(
            getString(R.string.card_density),
            CardDensity.entries.map {
                Choice(getString(it.labelResId), getString(it.descriptionResId))
            },
            current.ordinal,
            footer = getString(R.string.density_footer),
        ) { index ->
            val presetValues = CardDensity.entries[index].values
            if (presetValues == null) {
                showCustomCardDensityDialog()
            } else {
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    saveCardDensity(presetValues)
                }
            }
        }
    }

    /** Fine settings of the cards, behind the "Custom…" density. */
    private fun NotallyXPreferences.showCustomCardDensityDialog() {
        val context = requireContext()
        val layout =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(8.dp, 8.dp, 8.dp, 0)
            }
        listOf(maxTitle, maxLines, maxItems).forEach { preference ->
            PreferenceSeekbarBinding.inflate(layoutInflater, layout, true).setup(
                preference,
                context,
            ) { newValue ->
                model.savePreference(preference, newValue)
            }
        }
        listOf(
                labelTagsHiddenInOverview to R.string.labels_hidden_in_overview,
                imagesHiddenInOverview to R.string.images_hidden_in_overview,
            )
            .forEach { (preference, messageResId) ->
                val row = PreferenceBinding.inflate(layoutInflater, layout, true)
                fun bind(value: Boolean) {
                    row.setup(preference, value, context, layoutInflater, messageResId) { newValue
                        ->
                        model.savePreference(preference, newValue)
                        bind(newValue)
                    }
                }
                bind(preference.value)
            }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.card_density)
            .setView(ScrollView(context).apply { addView(layout) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun NotallyXPreferences.setupCardDate(
        binding: FragmentSettingsBinding,
        cardDate: CardDate,
    ) {
        cardPreviewDate = cardDate
        updateCardPreview(binding)
        binding.CardDate.setupChoice(
            getString(R.string.date_on_cards),
            CardDate.entries.map { date ->
                Choice(
                    getString(date.labelResId),
                    when (date) {
                        CardDate.NONE -> null
                        CardDate.RELATIVE -> getString(R.string.card_date_relative_example)
                        CardDate.FULL -> DateFormat.MEDIUM.format(Date())
                    },
                )
            },
            cardDate.ordinal,
        ) { index ->
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                saveCardDate(CardDate.entries[index])
            }
        }
    }

    private fun NotallyXPreferences.setupNotesAndLists(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                combine(startView.flow, model.labels) { startViewValue, labelsValue ->
                        Pair(startViewValue, labelsValue)
                    }
                    .collect { (startViewValue, labelsValue) ->
                        binding.StartView.setupStartView(
                            startView,
                            startViewValue,
                            labelsValue.map { it.value },
                            requireContext(),
                            layoutInflater,
                        ) { newValue ->
                            model.savePreference(startView, newValue)
                        }
                    }
            }

            launch {
                listItemSorting.flow.collect { value ->
                    val entries = ListItemSort.entries
                    binding.CheckedListItemSorting.setupChoice(
                        getString(listItemSorting.titleResId!!),
                        entries.map { Choice(it.getText(requireContext())) },
                        entries.indexOf(value),
                    ) { index ->
                        model.savePreference(listItemSorting, entries[index])
                    }
                }
            }

            launch {
                autoRemoveDeletedNotesAfterDays.flow.collect { value ->
                    val presets = (AUTO_EMPTY_BIN_PRESETS + value).distinct().sorted()
                    binding.AutoEmptyBin.setupChoice(
                        getString(autoRemoveDeletedNotesAfterDays.titleResId!!),
                        presets.map { days -> Choice(autoEmptyBinLabel(days)) },
                        presets.indexOf(value),
                    ) { index ->
                        val newValue = presets[index]
                        model.savePreference(autoRemoveDeletedNotesAfterDays, newValue)
                        val workManager = WorkManager.getInstance(requireContext())
                        if (newValue > 0) {
                            workManager.scheduleAutoRemoveOldDeletedNotes(
                                requireContext() as ContextWrapper
                            )
                        } else {
                            workManager.cancelAutoRemoveOldDeletedNotes()
                        }
                    }
                }
            }
        }
        binding.AutoSaveAfterIdle.setup(
            autoSaveAfterIdleTime,
            requireContext(),
            labelFormatter = { v ->
                if (v == -1) requireContext().getString(R.string.off) else "${v}s"
            },
        ) { newValue ->
            model.savePreference(autoSaveAfterIdleTime, newValue)
        }
    }

    private fun autoEmptyBinLabel(days: Int): String =
        if (days == 0) getString(R.string.never)
        else
            getString(
                R.string.after_duration,
                "$days ${requireContext().getQuantityStringPlain(R.plurals.days, days).lowercase()}",
            )

    private fun NotallyXPreferences.setupBackup(binding: FragmentSettingsBinding) {
        binding.apply {
            ImportBackup.setOnClickListener {
                val intent =
                    Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .apply {
                            type = "*/*"
                            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(MIME_TYPE_ZIP, "text/xml"))
                            addCategory(Intent.CATEGORY_OPENABLE)
                        }
                        .wrapWithChooser(requireContext())
                importBackupActivityResultLauncher.launch(intent)
            }
            ImportOther.setOnClickListener { importFromOtherApp() }
            ExportBackup.setOnClickListener {
                val intent =
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .apply {
                            type = MIME_TYPE_ZIP
                            addCategory(Intent.CATEGORY_OPENABLE)
                            putExtra(Intent.EXTRA_TITLE, buildBackupTitle())
                        }
                        .wrapWithChooser(requireContext())
                exportBackupActivityResultLauncher.launch(intent)
            }
        }
        model.importProgress.setupImportProgressDialog(this@SettingsFragment)
    }

    private fun NotallyXPreferences.setupAutoBackups(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                backupsFolder.flow.collect { value ->
                    binding.BackupsFolder.setupBackupsFolder(
                        value,
                        requireContext(),
                        ::displayChooseBackupFolderDialog,
                    ) {
                        model.disableBackups()
                    }
                }
            }
            launch {
                combine(periodicBackups.flow, backupOnSave.flow, backupsFolder.flow) {
                        periodic,
                        onSave,
                        folder ->
                        Triple(periodic, onSave, folder)
                    }
                    .collect { (periodic, onSave, folder) ->
                        setupAutomaticBackups(binding, periodic, onSave, folder)
                    }
            }
            launch {
                periodicBackupLastExecution.flow.collect { time ->
                    binding.PeriodicBackupLastExecution.apply {
                        isVisible = time != -1L
                        if (time != -1L) {
                            text =
                                getString(
                                    R.string.last_backup,
                                    DateUtils.formatDateTime(
                                        requireContext(),
                                        time,
                                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
                                    ),
                                )
                        }
                    }
                }
            }
        }
    }

    /**
     * "Automatic backups": a switch whose options (frequency, amount kept, when leaving a note) are
     * only displayed while it is enabled.
     */
    private fun NotallyXPreferences.setupAutomaticBackups(
        binding: FragmentSettingsBinding,
        periodic: PeriodicBackup,
        onSave: Boolean,
        folder: String,
    ) {
        val folderSet = folder != EMPTY_PATH
        val periodicEnabled = folderSet && periodic.periodInDays > 0
        val enabled = folderSet && (periodicEnabled || onSave)
        binding.PeriodicBackups.setupSwitch(
            getString(R.string.auto_backup),
            getString(
                if (folderSet) R.string.auto_backup_summary else R.string.auto_backups_folder_set
            ),
            enabled,
            enabled = folderSet,
        ) { enable ->
            if (enable) {
                model.savePreference(
                    periodicBackups,
                    periodic.copy(
                        periodInDays = periodic.periodInDays.coerceAtLeast(BACKUP_PERIOD_DAYS_MIN),
                        maxBackups = periodic.maxBackups.coerceAtLeast(BACKUP_MAX_MIN),
                    ),
                )
            } else {
                model.savePreference(periodicBackups, periodic.copy(periodInDays = 0))
                model.savePreference(backupOnSave, false)
            }
        }
        binding.PeriodicBackupsOptions.isVisible = enabled

        val periods =
            (BACKUP_PERIOD_PRESETS + periodic.periodInDays.takeIf { periodicEnabled })
                .filterNotNull()
                .distinct()
                .sorted() + 0
        binding.BackupFrequency.setupChoice(
            getString(R.string.backup_frequency),
            periods.map { days -> Choice(backupPeriodLabel(days)) },
            periods.indexOf(if (periodicEnabled) periodic.periodInDays else 0),
        ) { index ->
            model.savePreference(
                periodicBackups,
                periodic.copy(
                    periodInDays = periods[index],
                    maxBackups = periodic.maxBackups.coerceAtLeast(BACKUP_MAX_MIN),
                ),
            )
        }
        val amounts = (BACKUPS_TO_KEEP_PRESETS + periodic.maxBackups).distinct().sorted()
        binding.BackupsToKeep.setupChoice(
            getString(R.string.backups_to_keep),
            amounts.map { amount ->
                Choice(requireContext().getQuantityString(R.plurals.n_backups, amount))
            },
            amounts.indexOf(periodic.maxBackups),
            enabled = periodicEnabled,
        ) { index ->
            model.savePreference(periodicBackups, periodic.copy(maxBackups = amounts[index]))
        }
        binding.BackupOnSave.setupSwitch(
            getString(R.string.backup_on_leaving_note),
            null,
            onSave,
        ) { newValue ->
            model.savePreference(backupOnSave, newValue)
        }
    }

    private fun backupPeriodLabel(days: Int): String =
        when (days) {
            0 -> getString(R.string.never)
            1 -> getString(R.string.every_day)
            7 -> getString(R.string.every_week)
            30 -> getString(R.string.every_month)
            else -> getString(R.string.every_n_days, days)
        }

    private fun importFromOtherApp() {
        val notallyItems =
            mutableListOf(
                object : Display {
                    override fun getTextId(): Int {
                        return R.string.notally
                    }

                    override fun getIconId(): Int {
                        return R.drawable.icon_notally
                    }
                },
                object : Display {
                    override fun getTextId(): Int {
                        return R.string.notallyx_raw_database
                    }

                    override fun getIconId(): Int {
                        return R.drawable.database
                    }
                },
            )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.choose_other_app)
            .setAdapter(
                TextWithIconAdapter(
                    requireContext(),
                    notallyItems + ImportSource.entries.toMutableList(),
                    { item -> getString(item.getTextId()) },
                    Display::getIconId,
                )
            ) { _, which ->
                when (which) {
                    0 -> {
                        MaterialAlertDialogBuilder(requireContext())
                            .setMessage(
                                getString(
                                    R.string.import_from_notally,
                                    getString(R.string.import_backup),
                                )
                            )
                            .setPositiveButton(android.R.string.ok) { dialog, _ ->
                                dialog.dismiss()
                            }
                            .show()
                        return@setAdapter
                    }
                    1 -> {
                        importRawDatabaseActivityResultLauncher.launch(
                            Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .apply {
                                    type = "*/*"
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    val mimeTypes =
                                        arrayOf("application/octet-stream", "application/x-sqlite3")
                                    putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
                                }
                                .wrapWithChooser(requireContext())
                        )
                        return@setAdapter
                    }
                }
                selectedImportSource = ImportSource.entries[which - notallyItems.size]
                MaterialAlertDialogBuilder(requireContext())
                    .setMessage(selectedImportSource.helpTextResId)
                    .setPositiveButton(R.string.import_action) { dialog, _ ->
                        dialog.cancel()
                        when (selectedImportSource.mimeType) {
                            FOLDER_OR_FILE_MIMETYPE ->
                                MaterialAlertDialogBuilder(requireContext())
                                    .setTitle(selectedImportSource.displayNameResId)
                                    .setItems(
                                        arrayOf(
                                            getString(R.string.folder),
                                            getString(R.string.single_file),
                                        )
                                    ) { _, which ->
                                        when (which) {
                                            0 ->
                                                importOtherActivityResultLauncher.launch(
                                                    Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                                                        .apply {
                                                            addCategory(Intent.CATEGORY_DEFAULT)
                                                        }
                                                        .wrapWithChooser(requireContext())
                                                )
                                            1 ->
                                                importOtherActivityResultLauncher.launch(
                                                    Intent(Intent.ACTION_OPEN_DOCUMENT)
                                                        .apply {
                                                            type = "text/*"
                                                            addCategory(Intent.CATEGORY_OPENABLE)
                                                            putExtra(
                                                                Intent.EXTRA_MIME_TYPES,
                                                                arrayOf("text/*") +
                                                                    APPLICATION_TEXT_MIME_TYPES,
                                                            )
                                                        }
                                                        .wrapWithChooser(requireContext())
                                                )
                                        }
                                    }
                                    .setCancelButton()
                                    .show()
                            else ->
                                importOtherActivityResultLauncher.launch(
                                    Intent(Intent.ACTION_OPEN_DOCUMENT)
                                        .apply {
                                            type = "application/*"
                                            putExtra(
                                                Intent.EXTRA_MIME_TYPES,
                                                arrayOf(selectedImportSource.mimeType),
                                            )
                                            addCategory(Intent.CATEGORY_OPENABLE)
                                        }
                                        .wrapWithChooser(requireContext())
                                )
                        }
                    }
                    .also {
                        selectedImportSource.documentationUrl?.let<String, Unit> { docUrl ->
                            it.setNegativeButton(R.string.help) { _, _ ->
                                val intent =
                                    Intent(Intent.ACTION_VIEW)
                                        .apply { data = Uri.parse(docUrl) }
                                        .wrapWithChooser(requireContext())
                                startActivity(intent)
                            }
                        }
                    }
                    .setNeutralButton(R.string.cancel) { dialog, _ -> dialog.cancel() }
                    .showAndFocus(allowFullSize = true)
            }
            .setCancelButton()
            .show()
    }

    private fun NotallyXPreferences.setupBackupPassword(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            backupPassword.flow.collect { value ->
                binding.BackupPassword.setupBackupPassword(
                    backupPassword,
                    value,
                    requireContext(),
                    layoutInflater,
                ) { newValue ->
                    model.savePreference(backupPassword, newValue)
                }
            }
        }
    }

    private fun NotallyXPreferences.setupSecurity(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                combine(biometricLock.flow, biometricLockEncryptsDb.flow) { lock, _ -> lock }
                    .collect { value ->
                        binding.BiometricLock.setup(
                            biometricLock,
                            value,
                            requireContext(),
                            model,
                            ::showEnableBiometricLock,
                            ::showDisableBiometricLock,
                            ::showBiometricsNotSetupDialog,
                        )
                    }
            }
            launch {
                secureFlag.flow.collect { value ->
                    binding.SecureFlag.setup(secureFlag, value, requireContext(), layoutInflater) {
                        newValue ->
                        model.savePreference(secureFlag, newValue)
                        activity?.setEnabledSecureFlag(newValue)
                    }
                }
            }
        }
    }

    private fun NotallyXPreferences.setupSettings(binding: FragmentSettingsBinding) {
        binding.apply {
            ImportSettings.setOnClickListener {
                showDialog(
                    R.string.import_settings_message,
                    R.string.import_action,
                    { _, _ ->
                        val intent =
                            Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .apply {
                                    type = MIME_TYPE_JSON
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    putExtra(Intent.EXTRA_TITLE, "NotallyX_Settings.json")
                                }
                                .wrapWithChooser(requireContext())
                        importSettingsActivityResultLauncher.launch(intent)
                    },
                )
            }
            ExportSettings.setOnClickListener {
                showDialog(
                    R.string.export_settings_message,
                    R.string.export,
                    { _, _ ->
                        val intent =
                            Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .apply {
                                    type = MIME_TYPE_JSON
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    putExtra(Intent.EXTRA_TITLE, "NotallyX_Settings.json")
                                }
                                .wrapWithChooser(requireContext())
                        exportSettingsActivityResultLauncher.launch(intent)
                    },
                )
            }
            ResetSettings.setOnClickListener {
                showDialog(
                    R.string.reset_settings_message,
                    R.string.reset_settings,
                    { _, _ ->
                        lifecycleScope.launch {
                            model.resetPreferences { _ ->
                                showToast(R.string.reset_settings_success)
                            }
                        }
                    },
                )
            }
            viewLifecycleOwner.repeatOnLifecycleScope {
                dataInPublicFolder.flow.collect { value ->
                    binding.DataInPublicFolder.setup(
                        dataInPublicFolder,
                        value,
                        requireContext(),
                        layoutInflater,
                        R.string.data_in_public_message,
                    ) { enabled ->
                        if (enabled) {
                            DatabaseTransitionActivity.start(
                                requireActivity(),
                                DatabaseAction.ENABLE_DATA_IN_PUBLIC,
                            )
                        } else {
                            DatabaseTransitionActivity.start(
                                requireActivity(),
                                DatabaseAction.DISABLE_DATA_IN_PUBLIC,
                            )
                        }
                    }
                }
            }
            ClearData.setOnClickListener {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.clear_data_title)
                    .setMessage(R.string.clear_data_message)
                    .setPositiveButton(R.string.delete_all) { _, _ -> model.deleteAll() }
                    .setCancelButton()
                    .show()
            }
        }
    }

    private fun setupAbout(binding: FragmentSettingsBinding) {
        binding.apply {
            HelpAndDiagnostics.setOnClickListener {
                val options =
                    arrayOf(
                        getString(R.string.report_bug),
                        getString(R.string.make_feature_request),
                        getString(R.string.send_feedback),
                        getString(R.string.rate),
                        getString(R.string.view_logs),
                        getString(R.string.view_crash_logs),
                    )
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.help_and_diagnostics)
                    .setItems(options) { _, which ->
                        when (which) {
                            0 -> {
                                val app = requireContext().applicationContext as Application
                                val logs = app.getLastExceptionLog()
                                reportBug(logs)
                            }

                            1 ->
                                requireContext().catchNoBrowserInstalled {
                                    startActivity(
                                        Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse(
                                                    "https://github.com/Crustack/NotallyX/issues/new?labels=enhancement&template=feature_request.md"
                                                ),
                                            )
                                            .wrapWithChooser(requireContext())
                                    )
                                }
                            2 -> {
                                val intent =
                                    Intent(Intent.ACTION_SEND)
                                        .apply {
                                            selector =
                                                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                                            putExtra(
                                                Intent.EXTRA_EMAIL,
                                                arrayOf("notallyx@yahoo.com"),
                                            )
                                            putExtra(Intent.EXTRA_SUBJECT, "NotallyX [Feedback]")
                                            val app =
                                                requireContext().applicationContext as Application
                                            val log = app.getLogFile()
                                            if (log.exists()) {
                                                val uri = app.getUriForFile(log)
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                            }
                                        }
                                        .wrapWithChooser(requireContext())
                                try {
                                    startActivity(intent)
                                } catch (exception: ActivityNotFoundException) {
                                    showToast(R.string.install_an_email)
                                }
                            }
                            3 ->
                                openLink(
                                    "https://play.google.com/store/apps/details?id=com.philkes.notallyx"
                                )
                            4 -> (requireContext() as ContextWrapper).viewLogs()
                            5 -> viewCrashes()
                        }
                    }
                    .setCancelButton()
                    .show()
            }
            Documentation.setOnClickListener { openLink("https://crustack.github.io/NotallyX") }
            SourceCode.setOnClickListener { openLink("https://github.com/Crustack/NotallyX") }
            Donate.setOnClickListener { openLink("https://ko-fi.com/crustack") }
            try {
                val pInfo =
                    requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
                val version = pInfo.versionName
                VersionText.text = getString(R.string.app_version, version)
            } catch (_: PackageManager.NameNotFoundException) {}
        }
    }

    private fun viewCrashes() {
        (requireContext() as ContextWrapper).let { context ->
            val externalCrashesDirectory = context.getExternalCrashesDirectory()
            MaterialAlertDialogBuilder(context)
                .setMessage(
                    "${getString(R.string.view_crash_logs)}: ${externalCrashesDirectory.absolutePath}"
                )
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.copy) { _, _ ->
                    context.copyToClipBoard(externalCrashesDirectory.absolutePath)
                }
                .show()
            context.openExternalMediaFolder(externalCrashesDirectory)
        }
    }

    private fun displayChooseBackupFolderDialog() {
        val hintText =
            try {
                getString(R.string.auto_backups_folder_hint, getString(R.string.documentation))
            } catch (_: Exception) {
                getString(R.string.auto_backups_folder_hint)
            }
        showDialog(
            hintText,
            R.string.choose_folder,
            { _, _ ->
                val intent = Intent(ACTION_OPEN_DOCUMENT_TREE).wrapWithChooser(requireContext())
                chooseBackupFolderActivityResultLauncher.launch(intent)
            },
            R.string.documentation,
            { _, _ -> openDocsLink("features/backups#using-cloud-storagewebdav") },
            fullSize = true,
        )
    }

    // Holds a continuation to run (enable/disable biometric) after user-triggered export completes
    private var pendingBiometricContinuation: (() -> Unit)? = null

    private fun showEnableBiometricLock() {
        showBiometricBackupAdvice { showEncryptDatabaseDialog() }
    }

    private fun showEncryptDatabaseDialog() {
        val padding = 20.dp
        val layout =
            LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padding, padding / 2, padding, 0)
            }
        val messageView =
            MaterialTextView(requireContext()).apply { setText(R.string.encrypt_database_advice) }
        val checkBox =
            MaterialCheckBox(requireContext()).apply {
                setText(R.string.encrypt_database_via_biometric)
                isChecked = false
            }
        layout.addView(messageView)
        layout.addView(checkBox)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.biometric_lock)
            .setView(layout)
            .setPositiveButton(R.string.continue_) { _, _ ->
                val shouldEncrypt = checkBox.isChecked
                if (shouldEncrypt) {
                    AuthenticatorProvider.instance.authenticate(
                        requireActivity(),
                        isForDecrypt = false,
                        onSuccess = { cipher ->
                            requireNotNull(cipher) { "Missing cipher for biometric encryption" }
                            DatabaseTransitionActivity.start(
                                requireActivity(),
                                enableBiometricLock = true,
                                encryptDatabase = true,
                                cipher = cipher,
                            )
                        },
                    ) {
                        showBiometricsNotSetupDialog()
                    }
                } else {
                    model.preferences.biometricLockEncryptsDb.save(false)
                    model.preferences.biometricLock.save(BiometricLock.ENABLED)
                    showToast(R.string.biometrics_setup_success)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDisableBiometricLock() {
        showBiometricBackupAdvice {
            if (model.preferences.biometricLockEncryptsDb.value) {
                AuthenticatorProvider.instance.authenticate(
                    requireActivity(),
                    model.preferences.iv.value,
                    isForDecrypt = true,
                    onSuccess = { cipher ->
                        DatabaseTransitionActivity.start(
                            requireActivity(),
                            enableBiometricLock = false,
                            encryptDatabase = false,
                            cipher = cipher,
                        )
                    },
                ) {}
            } else {
                model.preferences.biometricLock.save(BiometricLock.DISABLED)
                model.preferences.biometricLockEncryptsDb.save(false)
                showToast(R.string.biometrics_disable_success)
            }
        }
    }

    private fun showBiometricBackupAdvice(onContinue: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.biometric_backup_advice)
            .setPositiveButton(R.string.export) { _, _ ->
                // After export finishes, continue with biometric action
                pendingBiometricContinuation = onContinue
                val intent =
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .apply {
                            type = MIME_TYPE_ZIP
                            addCategory(Intent.CATEGORY_OPENABLE)
                            putExtra(Intent.EXTRA_TITLE, buildBackupTitle())
                        }
                        .wrapWithChooser(requireContext())
                exportBackupActivityResultLauncher.launch(intent)
            }
            .setNeutralButton(R.string.continue_) { _, _ -> onContinue() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun buildBackupTitle(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.getDefault())
        val ts = sdf.format(Date())
        return "NotallyX Backup $ts.zip"
    }

    private fun showBiometricsNotSetupDialog() {
        showDialog(
            R.string.biometrics_not_setup,
            R.string.tap_to_set_up,
            { _, _ ->
                val intent =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Intent(Settings.ACTION_FINGERPRINT_ENROLL)
                    } else {
                        Intent(Settings.ACTION_SECURITY_SETTINGS)
                    }
                setupLockActivityResultLauncher.launch(intent)
            },
        )
    }

    private fun openLink(link: String) {
        val uri = link.toUri()
        val intent = Intent(Intent.ACTION_VIEW, uri).wrapWithChooser(requireContext())
        startActivity(intent)
    }

    private fun openDocsLink(docPath: String) {
        openLink("https://crustack.github.io/NotallyX/docs/$docPath")
    }

    private fun askForUriPermissions(uri: Uri) {
        chooseBackupFolderActivityResultLauncher.launch(
            Intent(ACTION_OPEN_DOCUMENT_TREE).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
                }
            }
        )
    }

    companion object {
        private const val TAG = "SettingsFragment"
        const val ARG_CATEGORY = "category"
        const val ARG_TITLE = "title"

        /** Choices of the frequency of the automatic backups, in days. */
        private val BACKUP_PERIOD_PRESETS = listOf(1, 7, 30)
        private val BACKUPS_TO_KEEP_PRESETS = listOf(3, 5, 10)

        /** Choices of "Empty the bin automatically", in days (0: never). */
        private val AUTO_EMPTY_BIN_PRESETS = listOf(0, 7, 30, 90)
        const val EXTRA_SHOW_IMPORT_BACKUPS_FOLDER =
            "notallyx.intent.extra.SHOW_IMPORT_BACKUPS_FOLDER"
    }
}
