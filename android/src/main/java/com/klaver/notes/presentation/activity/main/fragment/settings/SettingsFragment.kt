package com.klaver.notes.presentation.activity.main.fragment.settings

import android.Manifest
import android.content.Intent
import android.content.Intent.ACTION_OPEN_DOCUMENT_TREE
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.format.DateUtils
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity.RESULT_OK
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.TextInputLayout.END_ICON_PASSWORD_TOGGLE
import com.google.android.material.textview.MaterialTextView
import com.klaver.commons.R as CommonsR
import com.klaver.commons.activities.BaseSimpleActivity
import com.klaver.commons.dialogs.RadioGroupDialog
import com.klaver.commons.extensions.getProperBackgroundColor
import com.klaver.commons.extensions.getProperPrimaryColor
import com.klaver.commons.extensions.getProperTextColor
import com.klaver.commons.helpers.MEDIUM_ALPHA
import com.klaver.commons.models.RadioItem
import com.klaver.notes.R
import com.klaver.notes.data.document.ocr.OcrLanguages
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.databinding.DialogImportBinding
import com.klaver.notes.databinding.DialogTextInputBinding
import com.klaver.notes.databinding.FragmentSettingsBinding
import com.klaver.notes.presentation.activity.DatabaseAction
import com.klaver.notes.presentation.activity.DatabaseTransitionActivity
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.format
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setEnabledSecureFlag
import com.klaver.notes.presentation.setupImportProgressDialog
import com.klaver.notes.presentation.showAndFocus
import com.klaver.notes.presentation.showDialog
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.MenuDialog
import com.klaver.notes.presentation.viewmodel.main.fragment.SettingsViewModel
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.EMPTY_PATH
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup.Companion.BACKUP_MAX_MIN
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup.Companion.BACKUP_PERIOD_DAYS_MIN
import com.klaver.notes.utils.MIME_TYPE_JSON
import com.klaver.notes.utils.MIME_TYPE_ZIP
import com.klaver.notes.utils.backup.exportPreferences
import com.klaver.notes.utils.getDocumentFolder
import com.klaver.notes.utils.getExtraBooleanFromBundleOrIntent
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.toReadablePath
import com.klaver.notes.utils.wrapWithChooser
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class SettingsFragment : Fragment() {

    private val model: SettingsViewModel by viewModel()
    private val syncDevices: SyncDevices by inject()
    private val ocrLanguages: OcrLanguages by inject()

    private lateinit var importBackupActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var exportBackupActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var chooseBackupFolderActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var setupLockActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var disableLockActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var exportSettingsActivityResultLauncher: ActivityResultLauncher<Intent>
    private lateinit var importSettingsActivityResultLauncher: ActivityResultLauncher<Intent>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val binding = FragmentSettingsBinding.inflate(inflater)
        setupAppearance(binding)
        setupSwitchColors(binding)
        model.preferences.apply {
            setupBackup(binding)
            setupAutoBackups(binding)
            setupBackupPassword(binding)
            setupSecurity(binding)
            setupSettings(binding)
        }
        setupDevices(binding)
        setupDocuments(binding)
        return binding.root
    }

    /**
     * "Documents" (design M8 A): the quality of the export by default (D31), a dialog with one
     * choice, each with its use and its weight a page.
     */
    private fun setupDocuments(binding: FragmentSettingsBinding) {
        val quality = model.preferences.documentExportQuality
        viewLifecycleOwnerLiveData.observe(this) { owner ->
            owner?.repeatOnLifecycleScope {
                quality.flow.collect { value ->
                    binding.DocumentExportQuality.setText(value.textResId)
                }
            }
        }
        binding.DocumentExportQualityHolder.setOnClickListener {
            showDocumentExportQualityDialog(requireContext(), quality.value) { chosen ->
                model.savePreference(quality, chosen)
            }
        }
        // The languages of the text recognition (sous-étape 16): every language here is read
        binding.OcrLanguagesHolder.setOnClickListener {
            (activity as? MainActivity)?.navigateWithAnimation(R.id.OcrLanguages)
        }
        val locale = resources.configuration.locales[0] ?: Locale.getDefault()
        // The embedded ones at once (always there), then those downloaded, read from the files
        binding.OcrLanguagesValue.text = ocrLanguagesSummary(OcrLanguages.EMBEDDED, locale)
        viewLifecycleOwnerLiveData.observe(this) { owner ->
            owner?.repeatOnLifecycleScope {
                val installed = ocrLanguages.installed()
                binding.OcrLanguagesValue.text = ocrLanguagesSummary(installed, locale)
            }
        }
    }

    /** "Devices": the paired devices, named in the row; the screen pairs and forgets them. */
    private fun setupDevices(binding: FragmentSettingsBinding) {
        binding.DevicesHolder.setOnClickListener {
            (activity as? MainActivity)?.navigateWithAnimation(R.id.Devices)
        }
        viewLifecycleOwnerLiveData.observe(this) { owner ->
            owner?.repeatOnLifecycleScope {
                val names =
                    withContext(Dispatchers.IO) {
                        try {
                            syncDevices.paired.all().map { it.name }
                        } catch (e: IOException) {
                            emptyList()
                        }
                    }
                binding.PairedDevicesSummary.text =
                    if (names.isEmpty()) getString(R.string.sync_no_paired_device)
                    else names.joinToString(", ")
            }
        }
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
        // Handled once, then the page scrolls to the backups
        arguments?.remove(EXTRA_SHOW_IMPORT_BACKUPS_FOLDER)
        activity?.intent?.removeExtra(EXTRA_SHOW_IMPORT_BACKUPS_FOLDER)
        if (showImportBackupsFolder) {
            val scrollView = view.findViewById<View>(R.id.NestedScrollView)
            val backups = view.findViewById<View>(R.id.SectionBackups)
            scrollView.post { scrollView.scrollTo(0, backups.top) }
            model.refreshBackupsFolder(
                requireContext(),
                askForUriPermissions = ::askForUriPermissions,
            )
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
                        activity?.let {
                            val permission = Manifest.permission.POST_NOTIFICATIONS
                            if (
                                it.checkSelfPermission(permission) !=
                                    PackageManager.PERMISSION_GRANTED
                            ) {
                                it.alertDialogBuilder()
                                    .setMessage(R.string.please_grant_app_notification_auto_backup)
                                    .setNegativeButton(CommonsR.string.skip, null)
                                    .setPositiveButton(R.string.continue_) { _, _ ->
                                        it.requestPermissions(arrayOf(permission), 0)
                                    }
                                    .show()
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
                requireContext()
                    .alertDialogBuilder()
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

    private fun NotesPreferences.setupBackup(binding: FragmentSettingsBinding) {
        binding.apply {
            ImportBackupHolder.setOnClickListener {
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
            ExportBackupHolder.setOnClickListener {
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

    private fun NotesPreferences.setupAutoBackups(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch { backupsFolder.flow.collect { value -> setupBackupsFolder(binding, value) } }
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

    /** Folder of the backups: its readable path, or "Tap to set up" when there is none. */
    private fun setupBackupsFolder(binding: FragmentSettingsBinding, value: String) {
        val context = requireContext()
        binding.BackupsFolder.text =
            if (value == EMPTY_PATH) {
                getString(R.string.tap_to_set_up)
            } else {
                val uri = value.toUri()
                val folder = context.getDocumentFolder(uri)
                if (folder != null && folder.exists()) context.toReadablePath(uri)
                else getString(R.string.cant_find_folder)
            }
        binding.BackupsFolderHolder.setOnClickListener {
            if (value == EMPTY_PATH) {
                displayChooseBackupFolderDialog()
            } else {
                MenuDialog(context)
                    .add(CommonsR.string.clear) { model.disableBackups() }
                    .add(R.string.choose_another_folder) { displayChooseBackupFolderDialog() }
                    .show()
            }
        }
    }

    /**
     * "Automatic backups": a switch whose options (frequency, amount kept, when leaving a note) are
     * only displayed while it is enabled. It needs a backups folder.
     */
    private fun NotesPreferences.setupAutomaticBackups(
        binding: FragmentSettingsBinding,
        periodic: PeriodicBackup,
        onSave: Boolean,
        folder: String,
    ) {
        val folderSet = folder != EMPTY_PATH
        val periodicEnabled = folderSet && periodic.periodInDays > 0
        val enabled = folderSet && (periodicEnabled || onSave)
        binding.PeriodicBackups.isChecked = enabled
        binding.PeriodicBackupsHint.isVisible = !folderSet
        binding.PeriodicBackupsHolder.setRowEnabled(folderSet)
        binding.PeriodicBackupsHolder.setOnClickListener {
            if (!enabled) {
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
        val currentPeriod = if (periodicEnabled) periodic.periodInDays else 0
        binding.BackupFrequency.text = backupPeriodLabel(currentPeriod)
        binding.BackupFrequencyHolder.setOnClickListener {
            showRadioGroupDialog(
                R.string.backup_frequency,
                periods.map { days -> backupPeriodLabel(days) to days },
                currentPeriod,
            ) { days ->
                model.savePreference(
                    periodicBackups,
                    periodic.copy(
                        periodInDays = days,
                        maxBackups = periodic.maxBackups.coerceAtLeast(BACKUP_MAX_MIN),
                    ),
                )
            }
        }

        val amounts = (BACKUPS_TO_KEEP_PRESETS + periodic.maxBackups).distinct().sorted()
        binding.BackupsToKeep.text =
            requireContext().getQuantityString(R.plurals.n_backups, periodic.maxBackups)
        binding.BackupsToKeepHolder.setRowEnabled(periodicEnabled)
        binding.BackupsToKeepHolder.setOnClickListener {
            showRadioGroupDialog(
                R.string.backups_to_keep,
                amounts.map { amount ->
                    requireContext().getQuantityString(R.plurals.n_backups, amount) to amount
                },
                periodic.maxBackups,
            ) { amount ->
                model.savePreference(periodicBackups, periodic.copy(maxBackups = amount))
            }
        }

        binding.BackupOnSave.isChecked = onSave
        binding.BackupOnSaveHolder.setOnClickListener {
            model.savePreference(backupOnSave, !onSave)
        }
    }

    private fun backupPeriodLabel(days: Int): String =
        when (days) {
            0 -> getString(CommonsR.string.never)
            1 -> getString(CommonsR.string.every_day)
            7 -> getString(R.string.every_week)
            30 -> getString(R.string.every_month)
            else -> getString(R.string.every_n_days, days)
        }

    /** Choice of a value in the [RadioGroupDialog] of Commons, as in the other Klaver apps. */
    private fun <T : Any> showRadioGroupDialog(
        titleResId: Int,
        choices: List<Pair<String, T>>,
        current: T,
        onSelect: (T) -> Unit,
    ) {
        val items =
            choices.mapIndexedTo(ArrayList()) { index, (title, value) ->
                RadioItem(index, title, value)
            }
        RadioGroupDialog(
            requireActivity(),
            items,
            choices.indexOfFirst { it.second == current },
            titleResId,
        ) { value ->
            @Suppress("UNCHECKED_CAST") val selected = value as T
            if (selected != current) {
                onSelect(selected)
            }
        }
    }

    /** A disabled row is dimmed and ignores touches. */
    private fun View.setRowEnabled(enabled: Boolean) {
        isEnabled = enabled
        alpha = if (enabled) 1f else MEDIUM_ALPHA
    }

    private fun NotesPreferences.setupBackupPassword(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            backupPassword.flow.collect { password ->
                binding.BackupPassword.apply {
                    transformationMethod =
                        if (password != PASSWORD_EMPTY) PasswordTransformationMethod.getInstance()
                        else null
                    text =
                        if (password != PASSWORD_EMPTY) password
                        else getString(R.string.tap_to_set_up)
                }
                binding.BackupPasswordHolder.setOnClickListener {
                    showBackupPasswordDialog(password) { newValue ->
                        model.savePreference(backupPassword, newValue)
                    }
                }
            }
        }
    }

    private fun showBackupPasswordDialog(password: String, onSave: (String) -> Unit) {
        val layout = DialogTextInputBinding.inflate(layoutInflater, null, false)
        layout.InputText.apply {
            if (password != PASSWORD_EMPTY) {
                setText(password)
            }
            transformationMethod = PasswordTransformationMethod.getInstance()
        }
        layout.InputTextLayout.endIconMode = END_ICON_PASSWORD_TOGGLE
        layout.Message.apply {
            setText(R.string.backup_password_hint)
            visibility = View.VISIBLE
        }
        requireContext()
            .alertDialogBuilder()
            .setTitle(R.string.backup_password)
            .setView(layout.root)
            .setPositiveButton(CommonsR.string.save) { dialog, _ ->
                dialog.cancel()
                onSave(layout.InputText.text.toString())
            }
            .setCancelButton()
            .setNeutralButton(CommonsR.string.clear) { dialog, _ ->
                dialog.cancel()
                onSave(PASSWORD_EMPTY)
            }
            .showAndFocus(allowFullSize = true)
    }

    private fun NotesPreferences.setupSecurity(binding: FragmentSettingsBinding) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch {
                combine(biometricLock.flow, biometricLockEncryptsDb.flow) { lock, encrypts ->
                        lock to encrypts
                    }
                    .collect { (lock, encrypts) ->
                        val enabled = lock == BiometricLock.ENABLED
                        binding.BiometricLock.isChecked = enabled
                        binding.BiometricLockEncryption.isVisible = enabled && encrypts
                        binding.BiometricLockHolder.setOnClickListener {
                            toggleBiometricLock(enable = !enabled)
                        }
                    }
            }
            launch {
                secureFlag.flow.collect { value ->
                    binding.SecureFlag.isChecked = value
                    binding.SecureFlagHolder.setOnClickListener {
                        model.savePreference(secureFlag, !value)
                        activity?.setEnabledSecureFlag(!value)
                    }
                }
            }
        }
    }

    /** Enables or disables the biometric lock, once the device can authenticate. */
    private fun toggleBiometricLock(enable: Boolean) {
        val context = requireContext()
        val disable = {
            model.savePreference(model.preferences.biometricLock, BiometricLock.DISABLED)
        }
        when (AuthenticatorProvider.instance.canAuthenticateWithBiometrics(context)) {
            BiometricManager.BIOMETRIC_SUCCESS ->
                if (enable) showEnableBiometricLock() else showDisableBiometricLock()
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                showToast(R.string.biometrics_no_support)
                if (!enable) disable()
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                showBiometricsNotSetupDialog()
                if (!enable) disable()
            }
        }
    }

    private fun NotesPreferences.setupSettings(binding: FragmentSettingsBinding) {
        binding.apply {
            ImportSettingsHolder.setOnClickListener {
                showDialog(
                    R.string.import_settings_message,
                    R.string.import_action,
                    { _, _ ->
                        val intent =
                            Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .apply {
                                    type = MIME_TYPE_JSON
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    putExtra(Intent.EXTRA_TITLE, "Notes_Settings.json")
                                }
                                .wrapWithChooser(requireContext())
                        importSettingsActivityResultLauncher.launch(intent)
                    },
                )
            }
            ExportSettingsHolder.setOnClickListener {
                showDialog(
                    R.string.export_settings_message,
                    R.string.export,
                    { _, _ ->
                        val intent =
                            Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .apply {
                                    type = MIME_TYPE_JSON
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    putExtra(Intent.EXTRA_TITLE, "Notes_Settings.json")
                                }
                                .wrapWithChooser(requireContext())
                        exportSettingsActivityResultLauncher.launch(intent)
                    },
                )
            }
            ResetSettingsHolder.setOnClickListener {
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
                    DataInPublicFolder.isChecked = value
                    DataInPublicFolderHolder.setOnClickListener {
                        DatabaseTransitionActivity.start(
                            requireActivity(),
                            if (value) DatabaseAction.DISABLE_DATA_IN_PUBLIC
                            else DatabaseAction.ENABLE_DATA_IN_PUBLIC,
                        )
                    }
                }
            }
        }
    }

    /**
     * Couleurs : Réglages › Apparence de Commons, comme dans les autres apps Klaver ; et « Crédits
     * et licences », un écran de Commons aussi.
     */
    private fun setupAppearance(binding: FragmentSettingsBinding) {
        binding.AppearanceHolder.setOnClickListener {
            (activity as? BaseSimpleActivity)?.startCustomizationActivity()
        }
        // Crédits et licences : l'écran de Commons, rempli par NotesApplication (notesCredits)
        binding.CreditsHolder.setOnClickListener {
            (activity as? BaseSimpleActivity)?.startCreditsActivity()
        }
    }

    /** Colors of the switches of Commons (track and thumb on the accent), as in File-Manager. */
    private fun setupSwitchColors(binding: FragmentSettingsBinding) {
        val context = requireContext()
        listOf(
                binding.PeriodicBackups,
                binding.BackupOnSave,
                binding.BiometricLock,
                binding.SecureFlag,
                binding.DataInPublicFolder,
            )
            .forEach {
                it.setColors(
                    context.getProperTextColor(),
                    context.getProperPrimaryColor(),
                    context.getProperBackgroundColor(),
                )
            }
    }

    private fun displayChooseBackupFolderDialog() {
        showDialog(
            R.string.auto_backups_folder_hint,
            R.string.choose_folder,
            { _, _ ->
                val intent = Intent(ACTION_OPEN_DOCUMENT_TREE).wrapWithChooser(requireContext())
                chooseBackupFolderActivityResultLauncher.launch(intent)
            },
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

        requireContext()
            .alertDialogBuilder()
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
            .setNegativeButton(CommonsR.string.cancel, null)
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
        requireContext()
            .alertDialogBuilder()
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
            .setNegativeButton(CommonsR.string.cancel, null)
            .show()
    }

    private fun buildBackupTitle(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.getDefault())
        val ts = sdf.format(Date())
        return "Notes Backup $ts.zip"
    }

    private fun showBiometricsNotSetupDialog() {
        showDialog(
            R.string.biometrics_not_setup,
            R.string.tap_to_set_up,
            { _, _ ->
                val intent = Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                setupLockActivityResultLauncher.launch(intent)
            },
        )
    }

    private fun askForUriPermissions(uri: Uri) {
        chooseBackupFolderActivityResultLauncher.launch(
            Intent(ACTION_OPEN_DOCUMENT_TREE).apply {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
            }
        )
    }

    companion object {
        private const val TAG = "SettingsFragment"

        /** Choices of the frequency of the automatic backups, in days. */
        private val BACKUP_PERIOD_PRESETS = listOf(1, 7, 30)
        private val BACKUPS_TO_KEEP_PRESETS = listOf(3, 5, 10)
        const val EXTRA_SHOW_IMPORT_BACKUPS_FOLDER =
            "notallyx.intent.extra.SHOW_IMPORT_BACKUPS_FOLDER"
    }
}
