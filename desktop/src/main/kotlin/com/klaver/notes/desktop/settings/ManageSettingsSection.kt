package com.klaver.notes.desktop.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.export
import com.klaver.notes.desktop.resources.export_settings_action
import com.klaver.notes.desktop.resources.export_settings_message
import com.klaver.notes.desktop.resources.import_action
import com.klaver.notes.desktop.resources.import_settings_action
import com.klaver.notes.desktop.resources.import_settings_message
import com.klaver.notes.desktop.resources.reset_settings
import com.klaver.notes.desktop.resources.reset_settings_action
import com.klaver.notes.desktop.resources.reset_settings_message
import com.klaver.notes.desktop.resources.settings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EXPORT_SETTINGS_TAG = "settings-export"
const val IMPORT_SETTINGS_TAG = "settings-import"
const val RESET_SETTINGS_TAG = "settings-reset"

/**
 * "Settings", as Android: export the settings to a JSON file, import such a file (exported by this
 * app or by Notes Android: the keys are the same), reset them to their defaults. Each one asks
 * first, with the words of Android.
 */
object ManageSettingsSection : SettingsSection {
    override val slot = SettingsSlot.SETTINGS

    /** The name Android proposes for the exported file. */
    const val FILE_NAME = "Notes_Settings.json"

    private enum class Ask {
        EXPORT,
        IMPORT,
        RESET,
    }

    @Composable
    override fun Content(context: SettingsContext) {
        var asking by remember { mutableStateOf<Ask?>(null) }
        val picker = LocalFilePicker.current
        val exportTitle = actionTitle(stringResource(Res.string.export_settings_action))
        val importTitle = actionTitle(stringResource(Res.string.import_settings_action))
        ArdoiseListGroup(header = stringResource(Res.string.settings)) {
            ArdoiseListRow(
                title = stringResource(Res.string.export_settings_action),
                leadingIcon = ArdoiseIcons.Upload,
                onClick = { asking = Ask.EXPORT },
                modifier = Modifier.testTag(EXPORT_SETTINGS_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseListRow(
                title = stringResource(Res.string.import_settings_action),
                leadingIcon = ArdoiseIcons.DataObject,
                onClick = { asking = Ask.IMPORT },
                modifier = Modifier.testTag(IMPORT_SETTINGS_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseListRow(
                title = stringResource(Res.string.reset_settings_action),
                leadingIcon = ArdoiseIcons.RestartAlt,
                onClick = { asking = Ask.RESET },
                modifier = Modifier.testTag(RESET_SETTINGS_TAG),
            )
        }
        when (asking) {
            Ask.EXPORT ->
                ArdoiseConfirmationDialog(
                    title = exportTitle,
                    message = stringResource(Res.string.export_settings_message),
                    confirmLabel = stringResource(Res.string.export),
                    onConfirm = {
                        asking = null
                        context.model.launch { exportSettings(context, picker, exportTitle) }
                    },
                    onCancel = { asking = null },
                )
            Ask.IMPORT ->
                ArdoiseConfirmationDialog(
                    title = importTitle,
                    message = stringResource(Res.string.import_settings_message),
                    confirmLabel = stringResource(Res.string.import_action),
                    onConfirm = {
                        asking = null
                        context.model.launch { importSettings(context, picker, importTitle) }
                    },
                    onCancel = { asking = null },
                )
            Ask.RESET ->
                ArdoiseConfirmationDialog(
                    title = stringResource(Res.string.reset_settings),
                    message = stringResource(Res.string.reset_settings_message),
                    confirmLabel = stringResource(Res.string.reset_settings),
                    destructive = true,
                    onConfirm = {
                        asking = null
                        context.settings.reset(context.keys)
                        context.model.showMessage(FeedbackKind.SETTINGS_RESET)
                    },
                    onCancel = { asking = null },
                )
            null -> Unit
        }
    }

    /** Writes the settings to the file chosen; nothing if the dialog is cancelled. */
    suspend fun exportSettings(context: SettingsContext, picker: FilePicker, title: String) {
        val file = picker.saveFile(title, FILE_NAME) ?: return
        val text = context.settings.export(context.keys)
        val written =
            withContext(Dispatchers.IO) {
                try {
                    file.writeText(text)
                    true
                } catch (e: IOException) {
                    AppLog.error("Réglages non exportés : ${file.path}", e)
                    false
                }
            }
        context.model.showMessage(
            if (written) FeedbackKind.SETTINGS_EXPORTED else FeedbackKind.SETTINGS_EXPORT_FAILED
        )
    }

    /** Reads the settings of the file chosen; nothing if the dialog is cancelled. */
    suspend fun importSettings(context: SettingsContext, picker: FilePicker, title: String) {
        val file = picker.openFiles(title, PickKind.FILES).firstOrNull() ?: return
        val text = withContext(Dispatchers.IO) { readSmallText(file) }
        val imported = text != null && context.settings.import(text, context.keys)
        context.model.showMessage(
            if (imported) FeedbackKind.SETTINGS_IMPORTED else FeedbackKind.SETTINGS_IMPORT_FAILED
        )
    }

    /** The text of [file], `null` if it can't be read or is too large to be settings. */
    private fun readSmallText(file: File): String? =
        try {
            if (file.length() > MAX_FILE_BYTES) null else file.readText()
        } catch (e: IOException) {
            AppLog.warning("Réglages illisibles : ${file.path}", e)
            null
        }

    /** A file of settings is a few kilobytes: anything much larger is not one. */
    private const val MAX_FILE_BYTES = 1L shl 20

    /** "Export settings…" without its ellipsis, as the title of the question it opens. */
    private fun actionTitle(action: String) = action.trimEnd('…', '.', ' ')
}
