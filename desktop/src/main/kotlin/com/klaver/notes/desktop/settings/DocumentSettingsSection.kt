package com.klaver.notes.desktop.settings

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseRowTrailing
import com.klaver.notes.desktop.ardoise.ArdoiseSegmentedControl
import com.klaver.notes.desktop.ardoise.ArdoiseSwitchRow
import com.klaver.notes.desktop.editor.document.qualityLabel
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.default_export_quality
import com.klaver.notes.desktop.resources.desktop_ask_export_quality
import com.klaver.notes.desktop.resources.desktop_ask_export_quality_summary
import com.klaver.notes.desktop.resources.desktop_default_export_quality_summary
import com.klaver.notes.desktop.resources.documents
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.scancore.ScanQuality
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val DOCUMENT_QUALITY_TAG = "settings-document-quality"
const val DOCUMENT_ASK_QUALITY_TAG = "settings-document-ask-quality"

/**
 * "Documents" (sous-étape 18 of `archive/document-scanning`, design P5 C, R3; Android: the section
 * Documents, M8 A): the default quality of "Export as PDF" and "Open with the default app", under
 * the key of Android, and whether the PC asks for it at each export.
 */
object DocumentSettingsSection : SettingsSection {
    override val slot = SettingsSlot.DOCUMENTS

    override val keys: List<SettingKey<*>> = DocumentSettings.exported

    @Composable
    override fun Content(context: SettingsContext) {
        val settings = context.settings
        val quality by
            settings
                .flow(DocumentSettings.ExportQuality)
                .collectAsState(settings[DocumentSettings.ExportQuality])
        val ask by
            settings
                .flow(DocumentSettings.AskQuality)
                .collectAsState(settings[DocumentSettings.AskQuality])
        ArdoiseListGroup(header = stringResource(Res.string.documents)) {
            val label = stringResource(Res.string.default_export_quality)
            // The segments at the right of the title, on its line (`setRow` of P5 C, 21d MP22)
            ArdoiseListRow(
                title = label,
                subtitle = stringResource(Res.string.desktop_default_export_quality_summary),
                trailing =
                    ArdoiseRowTrailing.Content {
                        ArdoiseSegmentedControl(
                            options = ScanQuality.entries.map { qualityLabel(it) },
                            selectedIndex = ScanQuality.entries.indexOf(quality),
                            onSelect = {
                                settings.set(
                                    DocumentSettings.ExportQuality,
                                    ScanQuality.entries[it],
                                )
                            },
                            label = label,
                            modifier =
                                Modifier.width(IntrinsicSize.Max).testTag(DOCUMENT_QUALITY_TAG),
                        )
                    },
            )
            ArdoiseListDivider()
            ArdoiseSwitchRow(
                title = stringResource(Res.string.desktop_ask_export_quality),
                subtitle = stringResource(Res.string.desktop_ask_export_quality_summary),
                checked = ask,
                onCheckedChange = { settings.set(DocumentSettings.AskQuality, it) },
                modifier = Modifier.testTag(DOCUMENT_ASK_QUALITY_TAG),
            )
        }
    }
}
