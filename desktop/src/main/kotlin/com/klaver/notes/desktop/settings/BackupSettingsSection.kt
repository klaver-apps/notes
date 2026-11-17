package com.klaver.notes.desktop.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseCheckbox
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseRadioRow
import com.klaver.notes.desktop.ardoise.ArdoiseRowTrailing
import com.klaver.notes.desktop.ardoise.ArdoiseSwitchRow
import com.klaver.notes.desktop.ardoise.ArdoiseTextField
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseValueRow
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.backup.BackupSettings
import com.klaver.notes.desktop.backup.ImportSource
import com.klaver.notes.desktop.backup.InvalidBackupException
import com.klaver.notes.desktop.backup.InvalidImportException
import com.klaver.notes.desktop.backup.NotesImportResult
import com.klaver.notes.desktop.backup.WrongBackupPasswordException
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.auto_backup
import com.klaver.notes.desktop.resources.auto_backup_failed
import com.klaver.notes.desktop.resources.auto_backups_folder
import com.klaver.notes.desktop.resources.auto_backups_folder_set
import com.klaver.notes.desktop.resources.backup_frequency
import com.klaver.notes.desktop.resources.backup_now
import com.klaver.notes.desktop.resources.backup_on_leaving_note
import com.klaver.notes.desktop.resources.backup_password
import com.klaver.notes.desktop.resources.backup_password_hint
import com.klaver.notes.desktop.resources.backups
import com.klaver.notes.desktop.resources.backups_to_keep
import com.klaver.notes.desktop.resources.cant_find_folder
import com.klaver.notes.desktop.resources.check_duplicates
import com.klaver.notes.desktop.resources.choose_another_folder
import com.klaver.notes.desktop.resources.clear
import com.klaver.notes.desktop.resources.desktop_backup_failed
import com.klaver.notes.desktop.resources.desktop_backup_footer
import com.klaver.notes.desktop.resources.desktop_backup_saved
import com.klaver.notes.desktop.resources.desktop_backups_folder_not_set
import com.klaver.notes.desktop.resources.desktop_import_failed
import com.klaver.notes.desktop.resources.desktop_import_folder
import com.klaver.notes.desktop.resources.desktop_restore_message
import com.klaver.notes.desktop.resources.duplicates
import com.klaver.notes.desktop.resources.evernote
import com.klaver.notes.desktop.resources.evernote_help
import com.klaver.notes.desktop.resources.every_day
import com.klaver.notes.desktop.resources.every_month
import com.klaver.notes.desktop.resources.every_n_days
import com.klaver.notes.desktop.resources.every_week
import com.klaver.notes.desktop.resources.google_keep
import com.klaver.notes.desktop.resources.google_keep_help
import com.klaver.notes.desktop.resources.import_action
import com.klaver.notes.desktop.resources.import_backup
import com.klaver.notes.desktop.resources.import_backup_password_hint
import com.klaver.notes.desktop.resources.import_other
import com.klaver.notes.desktop.resources.imported_notes
import com.klaver.notes.desktop.resources.invalid_backup
import com.klaver.notes.desktop.resources.invalid_evernote
import com.klaver.notes.desktop.resources.invalid_google_keep
import com.klaver.notes.desktop.resources.invalid_quillpad
import com.klaver.notes.desktop.resources.json_files
import com.klaver.notes.desktop.resources.json_files_help
import com.klaver.notes.desktop.resources.last_backup
import com.klaver.notes.desktop.resources.n_backups
import com.klaver.notes.desktop.resources.never
import com.klaver.notes.desktop.resources.plain_text_files
import com.klaver.notes.desktop.resources.plain_text_files_help
import com.klaver.notes.desktop.resources.quillpad
import com.klaver.notes.desktop.resources.quillpad_help
import com.klaver.notes.desktop.resources.restore
import com.klaver.notes.desktop.resources.restore_backup
import com.klaver.notes.desktop.resources.save
import com.klaver.notes.desktop.resources.skipped_corrupted_notes
import com.klaver.notes.desktop.resources.wrong_password
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The backups of the running app (sous-étape 15), given by `Main.kt` around the window; `null`
 * without the app around it (tests of other screens): the section is then not shown.
 */
val LocalBackups = staticCompositionLocalOf<BackupService?> { null }

/** Tags for the tests. */
const val BACKUP_NOW_TAG = "settings-backup-now"
const val BACKUPS_FOLDER_TAG = "settings-backups-folder"
const val AUTO_BACKUP_TAG = "settings-auto-backup"
const val BACKUP_FREQUENCY_TAG = "settings-backup-frequency"
const val BACKUPS_TO_KEEP_TAG = "settings-backups-to-keep"
const val BACKUP_ON_SAVE_TAG = "settings-backup-on-save"
const val BACKUP_PASSWORD_TAG = "settings-backup-password"
const val BACKUP_PASSWORD_FIELD_TAG = "settings-backup-password-field"
const val RESTORE_BACKUP_TAG = "settings-restore-backup"
const val RESTORE_PASSWORD_FIELD_TAG = "settings-restore-password-field"
const val CHECK_DUPLICATES_TAG = "settings-check-duplicates"
const val IMPORT_OTHER_TAG = "settings-import-other"
const val IMPORT_SOURCE_TAG = "settings-import-source-"
const val BACKUP_OPTION_TAG = "settings-backup-option-"

/**
 * "Backups" and "Restore", as the screen of the settings of Notes Android: back up now, the folder
 * of the automatic backups, the automatic backups (frequency, how many are kept, when leaving a
 * note), the password of the backups; restore a backup, import notes from another app. The backups
 * have the format of Android in both directions ([com.klaver.notes.desktop.backup.BackupArchive]).
 */
object BackupSettingsSection : SettingsSection {
    override val slot = SettingsSlot.BACKUPS

    override val keys: List<SettingKey<*>> = BackupSettings.exported

    const val IMPORT_PAGE = "import-other"

    override val pages: Map<String, SettingsPage> = mapOf(IMPORT_PAGE to ImportPage)

    private sealed interface Ask {
        data object Folder : Ask

        data object Frequency : Ask

        data object Keep : Ask

        data object Password : Ask

        data class Restore(val file: File, val encrypted: Boolean) : Ask
    }

    @Composable
    override fun Content(context: SettingsContext) {
        val backups = LocalBackups.current ?: return
        val picker = LocalFilePicker.current
        val settings = context.settings
        val activity by backups.activity.collectAsState()
        val folder by
            settings.flow(BackupSettings.Folder).collectAsState(settings[BackupSettings.Folder])
        val period by
            settings
                .flow(BackupSettings.PeriodDays)
                .collectAsState(settings[BackupSettings.PeriodDays])
        val keep by
            settings
                .flow(BackupSettings.MaxBackups)
                .collectAsState(settings[BackupSettings.MaxBackups])
        val onSave by
            settings.flow(BackupSettings.OnSave).collectAsState(settings[BackupSettings.OnSave])
        val last by
            settings
                .flow(BackupSettings.LastExecution)
                .collectAsState(settings[BackupSettings.LastExecution])
        var asking by remember { mutableStateOf<Ask?>(null) }
        var hasPassword by remember { mutableStateOf(backups.password.get().isNotEmpty()) }
        val folderSet = folder.isNotEmpty()
        val automatic = folderSet && (period > 0 || onSave)
        val idle = !activity.running
        val backupTitle = actionTitle(stringResource(Res.string.backup_now))
        val restoreTitle = actionTitle(stringResource(Res.string.restore_backup))
        val folderTitle = stringResource(Res.string.auto_backups_folder)

        ArdoiseListGroup(
            header = stringResource(Res.string.backups),
            footer =
                activity.automaticFailure?.let {
                    "${stringResource(Res.string.auto_backup_failed)} : $it"
                } ?: stringResource(Res.string.desktop_backup_footer),
        ) {
            ArdoiseListRow(
                title = stringResource(Res.string.backup_now),
                subtitle =
                    last
                        .takeIf { it > 0 }
                        ?.let { stringResource(Res.string.last_backup, formatDateTime(it)) },
                leadingIcon = ArdoiseIcons.Backup,
                enabled = idle,
                onClick = {
                    context.model.launch { backupNow(context, backups, picker, backupTitle) }
                },
                modifier = Modifier.testTag(BACKUP_NOW_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseValueRow(
                title = folderTitle,
                value =
                    when {
                        !folderSet -> stringResource(Res.string.desktop_backups_folder_not_set)
                        File(folder).isDirectory -> folder
                        else -> stringResource(Res.string.cant_find_folder)
                    },
                leadingIcon = ArdoiseIcons.Folder,
                onClick = {
                    if (folderSet) asking = Ask.Folder
                    else context.model.launch { chooseFolder(settings, picker, folderTitle) }
                },
                modifier = Modifier.testTag(BACKUPS_FOLDER_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseSwitchRow(
                title = stringResource(Res.string.auto_backup),
                subtitle =
                    if (folderSet) null else stringResource(Res.string.auto_backups_folder_set),
                checked = automatic,
                onCheckedChange = { enabled ->
                    settings.edit {
                        if (enabled) put(BackupSettings.PeriodDays, period.coerceAtLeast(1))
                        else {
                            put(BackupSettings.PeriodDays, 0)
                            put(BackupSettings.OnSave, false)
                        }
                    }
                },
                leadingIcon = ArdoiseIcons.Schedule,
                enabled = folderSet,
                modifier = Modifier.testTag(AUTO_BACKUP_TAG),
            )
            if (automatic) {
                ArdoiseListDivider(hasLeadingIcon = true)
                ArdoiseValueRow(
                    title = stringResource(Res.string.backup_frequency),
                    value = periodLabel(period),
                    leadingIcon = ArdoiseIcons.Repeat,
                    onClick = { asking = Ask.Frequency },
                    modifier = Modifier.testTag(BACKUP_FREQUENCY_TAG),
                )
                ArdoiseListDivider(hasLeadingIcon = true)
                ArdoiseValueRow(
                    title = stringResource(Res.string.backups_to_keep),
                    value = pluralStringResource(Res.plurals.n_backups, keep, keep),
                    leadingIcon = ArdoiseIcons.History,
                    enabled = period > 0,
                    onClick = { asking = Ask.Keep },
                    modifier = Modifier.testTag(BACKUPS_TO_KEEP_TAG),
                )
                ArdoiseListDivider(hasLeadingIcon = true)
                ArdoiseSwitchRow(
                    title = stringResource(Res.string.backup_on_leaving_note),
                    checked = onSave,
                    onCheckedChange = { settings.set(BackupSettings.OnSave, it) },
                    leadingIcon = ArdoiseIcons.Save,
                    modifier = Modifier.testTag(BACKUP_ON_SAVE_TAG),
                )
            }
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseValueRow(
                title = stringResource(Res.string.backup_password),
                value =
                    if (hasPassword) PASSWORD_MASK
                    else stringResource(Res.string.desktop_backups_folder_not_set),
                leadingIcon = ArdoiseIcons.Lock,
                onClick = { asking = Ask.Password },
                modifier = Modifier.testTag(BACKUP_PASSWORD_TAG),
            )
        }
        ArdoiseListGroup(header = stringResource(Res.string.restore)) {
            ArdoiseListRow(
                title = stringResource(Res.string.restore_backup),
                leadingIcon = ArdoiseIcons.Unarchive,
                enabled = idle,
                onClick = {
                    context.model.launch {
                        val file =
                            picker.openFiles(restoreTitle, PickKind.FILES).firstOrNull()
                                ?: return@launch
                        try {
                            asking = Ask.Restore(file, backups.asksPassword(file))
                        } catch (e: IOException) {
                            failed(context, e)
                        }
                    }
                },
                modifier = Modifier.testTag(RESTORE_BACKUP_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseListRow(
                title = stringResource(Res.string.import_other),
                leadingIcon = ArdoiseIcons.DriveFileMove,
                trailing = ArdoiseRowTrailing.Chevron,
                onClick = { context.openPage(IMPORT_PAGE) },
                modifier = Modifier.testTag(IMPORT_OTHER_TAG),
            )
        }

        when (val ask = asking) {
            Ask.Folder ->
                ArdoiseDialog(title = folderTitle, onDismissRequest = { asking = null }) {
                    ArdoiseListRow(
                        title = stringResource(Res.string.choose_another_folder),
                        onClick = {
                            asking = null
                            context.model.launch { chooseFolder(settings, picker, folderTitle) }
                        },
                        modifier = Modifier.testTag(BACKUP_OPTION_TAG + "choose"),
                    )
                    ArdoiseListRow(
                        title = stringResource(Res.string.clear),
                        onClick = {
                            asking = null
                            // As Android: without a folder, no automatic backup
                            settings.edit {
                                put(BackupSettings.Folder, "")
                                put(BackupSettings.PeriodDays, 0)
                                put(BackupSettings.OnSave, false)
                            }
                        },
                        modifier = Modifier.testTag(BACKUP_OPTION_TAG + "clear"),
                    )
                }
            Ask.Frequency ->
                ChoiceDialog(
                    title = stringResource(Res.string.backup_frequency),
                    choices =
                        (BackupSettings.PERIOD_PRESETS + listOfNotNull(period.takeIf { it > 0 }))
                            .distinct()
                            .sorted() + 0,
                    current = period,
                    label = { periodLabel(it) },
                    onChoose = { settings.set(BackupSettings.PeriodDays, it) },
                    onDismiss = { asking = null },
                )
            Ask.Keep ->
                ChoiceDialog(
                    title = stringResource(Res.string.backups_to_keep),
                    choices = (BackupSettings.MAX_BACKUPS_PRESETS + keep).distinct().sorted(),
                    current = keep,
                    label = { pluralStringResource(Res.plurals.n_backups, it, it) },
                    onChoose = { settings.set(BackupSettings.MaxBackups, it) },
                    onDismiss = { asking = null },
                )
            Ask.Password -> {
                var password by remember { mutableStateOf(backups.password.get()) }
                fun save(value: String) {
                    asking = null
                    context.model.launch {
                        try {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                backups.password.set(value)
                            }
                            hasPassword = value.isNotEmpty()
                        } catch (e: IOException) {
                            failed(context, e)
                        }
                    }
                }
                ArdoiseDialog(
                    title = stringResource(Res.string.backup_password),
                    onDismissRequest = { asking = null },
                    confirmLabel = stringResource(Res.string.save),
                    onConfirm = { save(password) },
                    neutralLabel = if (hasPassword) stringResource(Res.string.clear) else null,
                    onNeutral = { save("") },
                ) {
                    ArdoiseTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(Res.string.backup_password),
                        helper = stringResource(Res.string.backup_password_hint),
                        password = true,
                        onImeAction = { save(password) },
                        fieldModifier = Modifier.testTag(BACKUP_PASSWORD_FIELD_TAG),
                    )
                }
            }
            is Ask.Restore -> {
                var password by remember(ask) { mutableStateOf(backups.password.get()) }
                var checkDuplicates by remember(ask) { mutableStateOf(true) }
                fun run() {
                    asking = null
                    context.model.launch {
                        restore(context, backups, ask.file, password, checkDuplicates)
                    }
                }
                ArdoiseDialog(
                    title = restoreTitle,
                    onDismissRequest = { asking = null },
                    confirmLabel = stringResource(Res.string.import_backup),
                    onConfirm = ::run,
                ) {
                    Text(
                        text = stringResource(Res.string.desktop_restore_message),
                        style = ArdoiseTheme.textStyles.body,
                        color = ArdoiseTheme.colors.inkSecondary,
                    )
                    if (ask.encrypted) {
                        ArdoiseTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(Res.string.backup_password),
                            helper = stringResource(Res.string.import_backup_password_hint),
                            password = true,
                            onImeAction = ::run,
                            modifier = Modifier.padding(top = ArdoiseDimens.space4),
                            fieldModifier = Modifier.testTag(RESTORE_PASSWORD_FIELD_TAG),
                        )
                    }
                    Row(
                        modifier =
                            Modifier.padding(top = ArdoiseDimens.space2)
                                .toggleable(
                                    value = checkDuplicates,
                                    role = Role.Checkbox,
                                    onValueChange = { checkDuplicates = it },
                                )
                                .testTag(CHECK_DUPLICATES_TAG),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArdoiseCheckbox(checked = checkDuplicates, onCheckedChange = null)
                        Text(
                            text = stringResource(Res.string.check_duplicates),
                            style = ArdoiseTheme.textStyles.body,
                            modifier = Modifier.padding(start = ArdoiseDimens.space3),
                        )
                    }
                }
            }
            null -> Unit
        }
    }

    /** A choice among a few values, applied at once (Android: the radio dialog of Commons). */
    @Composable
    private fun ChoiceDialog(
        title: String,
        choices: List<Int>,
        current: Int,
        label: @Composable (Int) -> String,
        onChoose: (Int) -> Unit,
        onDismiss: () -> Unit,
    ) {
        ArdoiseDialog(title = title, onDismissRequest = onDismiss) {
            Column(modifier = Modifier.selectableGroup()) {
                choices.forEach { choice ->
                    ArdoiseRadioRow(
                        text = label(choice),
                        selected = choice == current,
                        onClick = {
                            onDismiss()
                            if (choice != current) onChoose(choice)
                        },
                        modifier = Modifier.testTag(BACKUP_OPTION_TAG + choice),
                    )
                }
            }
        }
    }

    @Composable
    private fun periodLabel(days: Int): String =
        when (days) {
            0 -> stringResource(Res.string.never)
            1 -> stringResource(Res.string.every_day)
            WEEK -> stringResource(Res.string.every_week)
            MONTH -> stringResource(Res.string.every_month)
            else -> stringResource(Res.string.every_n_days, days)
        }

    private fun formatDateTime(millis: Long): String =
        SystemFormats.dateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

    // --- Actions ---

    /** "Back up now": asks where, then writes the backup; nothing if the dialog is cancelled. */
    suspend fun backupNow(
        context: SettingsContext,
        backups: BackupService,
        picker: FilePicker,
        title: String,
    ) {
        val chosen = picker.saveFile(title, BackupService.manualBackupName()) ?: return
        val file = if (chosen.extension.isEmpty()) File(chosen.path + ".zip") else chosen
        try {
            backups.backupNow(file)
            context.model.showMessage(
                FeedbackKind.TEXT,
                getString(Res.string.desktop_backup_saved, file.name),
            )
        } catch (e: IOException) {
            AppLog.error("Sauvegarde impossible : ${file.path}", e)
            context.model.showMessage(
                FeedbackKind.TEXT,
                getString(Res.string.desktop_backup_failed),
            )
        }
    }

    private suspend fun chooseFolder(settings: SettingsStore, picker: FilePicker, title: String) {
        val folder = picker.chooseFolder(title) ?: return
        settings.set(BackupSettings.Folder, folder.absolutePath)
    }

    /** "Restore a backup" once the file, its password and the check for duplicates are given. */
    suspend fun restore(
        context: SettingsContext,
        backups: BackupService,
        file: File,
        password: String,
        checkDuplicates: Boolean,
    ) {
        try {
            val result = backups.restore(file, password, checkDuplicates)
            context.model.showMessage(FeedbackKind.TEXT, resultMessage(result))
        } catch (e: IOException) {
            failed(context, e)
        }
    }

    /** "Import": the files (or the folder) of an export of [source], chosen then imported. */
    suspend fun import(
        context: SettingsContext,
        backups: BackupService,
        picker: FilePicker,
        source: ImportSource,
        title: String,
        folder: Boolean,
    ) {
        val files =
            if (folder) listOfNotNull(picker.chooseFolder(title))
            else picker.openFiles(title, PickKind.FILES)
        if (files.isEmpty()) return
        try {
            val result = backups.import(source, files)
            context.model.showMessage(FeedbackKind.TEXT, resultMessage(result))
        } catch (e: IOException) {
            failed(context, e)
        }
    }

    /** What a restore or an import did, in the words of Android (`toMessage`). */
    suspend fun resultMessage(result: NotesImportResult): String =
        listOfNotNull(
                getPluralString(Res.plurals.imported_notes, result.inserted, result.inserted),
                result.duplicates
                    .takeIf { it > 0 }
                    ?.let { getPluralString(Res.plurals.duplicates, it, it) },
                result.corrupted
                    .takeIf { it > 0 }
                    ?.let { getPluralString(Res.plurals.skipped_corrupted_notes, it, it) },
            )
            .joinToString(" · ")

    private suspend fun failed(context: SettingsContext, e: IOException) {
        AppLog.warning("Sauvegarde, restauration ou import impossible : ${e.message}")
        val message =
            when (e) {
                is WrongBackupPasswordException -> Res.string.wrong_password
                is InvalidBackupException -> Res.string.invalid_backup
                is InvalidImportException ->
                    when (e.source) {
                        ImportSource.GOOGLE_KEEP -> Res.string.invalid_google_keep
                        ImportSource.EVERNOTE -> Res.string.invalid_evernote
                        ImportSource.QUILLPAD -> Res.string.invalid_quillpad
                        else -> Res.string.desktop_import_failed
                    }
                else -> Res.string.desktop_import_failed
            }
        context.model.showMessage(FeedbackKind.TEXT, getString(message))
    }

    /** "Back up now…" without its ellipsis, as the title of the dialog it opens. */
    private fun actionTitle(action: String) = action.trimEnd('…', '.', ' ')

    private const val WEEK = 7
    private const val MONTH = 30
    private const val PASSWORD_MASK = "••••••••"

    /**
     * "Import notes from another app" (Notes Android: `ImportSource`): the apps and the files the
     * notes can come from, each with what to export there, then the choice of the file.
     */
    private object ImportPage : SettingsPage {
        @Composable override fun title() = stringResource(Res.string.import_other)

        @Composable
        override fun Content(context: SettingsContext) {
            val backups = LocalBackups.current ?: return
            val picker = LocalFilePicker.current
            val activity by backups.activity.collectAsState()
            var asking by remember { mutableStateOf<ImportSource?>(null) }
            ArdoiseListGroup {
                ImportSource.entries.forEachIndexed { index, source ->
                    if (index > 0) ArdoiseListDivider(hasLeadingIcon = true)
                    ArdoiseListRow(
                        title = sourceName(source),
                        leadingIcon =
                            when (source) {
                                ImportSource.PLAIN_TEXT -> NotesIcons.TextFile
                                ImportSource.JSON -> NotesIcons.FileJson
                                else -> ArdoiseIcons.NoteStack
                            },
                        enabled = !activity.running,
                        onClick = { asking = source },
                        modifier = Modifier.testTag(IMPORT_SOURCE_TAG + source.name),
                    )
                }
            }
            val source = asking ?: return
            val title = sourceName(source)
            fun run(folder: Boolean) {
                asking = null
                context.model.launch { import(context, backups, picker, source, title, folder) }
            }
            ArdoiseDialog(
                title = title,
                onDismissRequest = { asking = null },
                confirmLabel = stringResource(Res.string.import_action),
                onConfirm = { run(folder = false) },
                neutralLabel =
                    if (source.takesFolders) stringResource(Res.string.desktop_import_folder)
                    else null,
                onNeutral = { run(folder = true) },
            ) {
                Text(
                    text =
                        stringResource(
                            when (source) {
                                ImportSource.GOOGLE_KEEP -> Res.string.google_keep_help
                                ImportSource.EVERNOTE -> Res.string.evernote_help
                                ImportSource.QUILLPAD -> Res.string.quillpad_help
                                ImportSource.PLAIN_TEXT -> Res.string.plain_text_files_help
                                ImportSource.JSON -> Res.string.json_files_help
                            }
                        ),
                    style = ArdoiseTheme.textStyles.body,
                    color = ArdoiseTheme.colors.inkSecondary,
                )
            }
        }

        @Composable
        private fun sourceName(source: ImportSource): String =
            stringResource(
                when (source) {
                    ImportSource.GOOGLE_KEEP -> Res.string.google_keep
                    ImportSource.EVERNOTE -> Res.string.evernote
                    ImportSource.QUILLPAD -> Res.string.quillpad
                    ImportSource.PLAIN_TEXT -> Res.string.plain_text_files
                    ImportSource.JSON -> Res.string.json_files
                }
            )
    }
}
