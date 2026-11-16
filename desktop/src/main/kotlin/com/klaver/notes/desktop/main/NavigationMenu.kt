package com.klaver.notes.desktop.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.klaver.notes.desktop.ardoise.ArdoiseDeviceRow
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMiniButton
import com.klaver.notes.desktop.ardoise.ArdoiseNavRow
import com.klaver.notes.desktop.ardoise.ArdoiseNavSectionHeader
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.archived_chip
import com.klaver.notes.desktop.resources.deleted_chip
import com.klaver.notes.desktop.resources.edit_labels
import com.klaver.notes.desktop.resources.hidden_notes
import com.klaver.notes.desktop.resources.labels
import com.klaver.notes.desktop.resources.lists
import com.klaver.notes.desktop.resources.notes
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.settings
import com.klaver.notes.desktop.resources.sync_devices
import com.klaver.notes.desktop.resources.sync_not_connected
import com.klaver.notes.desktop.resources.sync_status_synced
import com.klaver.notes.desktop.resources.sync_status_syncing
import com.klaver.notes.desktop.sync.DeviceRow
import com.klaver.notes.shared.model.NoteType
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Tags of the menu on the left, for the tests: one a row. */
object NavigationTags {
    const val MENU = "nav-menu"
    const val NOTES = "nav-notes"
    const val LISTS = "nav-lists"
    const val REMINDERS = "nav-reminders"
    const val LABEL_PREFIX = "nav-label-"
    const val EDIT_LABELS = "nav-edit-labels"
    const val ARCHIVED = "nav-archived"
    const val DELETED = "nav-deleted"
    const val HIDDEN_NOTES = "nav-hidden-notes"
    const val SETTINGS = "nav-settings"
    const val DEVICE_PREFIX = "nav-device-"

    /** The row "Devices" while no device is paired. */
    const val DEVICES = "nav-devices"
}

/** The width of the menu folded to its icons, in a narrow window. */
val COMPACT_MENU_WIDTH: Dp = ArdoiseDimens.navIndicatorWidth + ArdoiseDimens.space2 * 2

/**
 * The menu of the window, on its left (nouveau design, maquette `.side`): Notes, Lists and
 * Reminders with their counts; the labels (those hidden from home left out, as on Android) with
 * theirs and the way to their management; then the archived notes, the bin, the hidden notes, the
 * settings and one row a paired device, which opens the screen of the devices. The row of the
 * screen shown is selected.
 *
 * @param devices the paired devices; `null` when the synchronisation is off (`--no-sync`): no row
 * @param compact folded to its icons (a narrow window), their names as tooltips
 */
@Composable
fun NavigationMenu(
    model: MainModel,
    devices: List<DeviceRow>?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val screen by model.screen.collectAsState()
    val type by model.overviewType.collectAsState()
    val summary by model.overview.collectAsState()
    val labels by model.labels.collectAsState()
    val hiddenLabels by model.hiddenLabels.collectAsState()
    val horizontal = if (compact) ArdoiseDimens.space2 else ArdoiseDimens.space3
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .width(if (compact) COMPACT_MENU_WIDTH else ArdoiseDimens.sideWidth)
                .background(ArdoiseTheme.colors.surfaceNav)
                .testTag(NavigationTags.MENU)
                .padding(
                    start = horizontal,
                    end = horizontal,
                    top = ArdoiseDimens.space4,
                    bottom = ArdoiseDimens.space3,
                ),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space5),
    ) {
        NavGroup {
            val overview = screen == Screen.Overview
            ArdoiseNavRow(
                text = stringResource(Res.string.notes),
                icon = NotesIcons.Notebook,
                onClick = { model.showType(NoteType.NOTE) },
                selected = overview && type == NoteType.NOTE,
                count = countText(summary.counts[NoteType.NOTE]),
                compact = compact,
                modifier = Modifier.testTag(NavigationTags.NOTES),
            )
            ArdoiseNavRow(
                text = stringResource(Res.string.lists),
                icon = ArdoiseIcons.Checklist,
                onClick = { model.showType(NoteType.LIST) },
                selected = overview && type == NoteType.LIST,
                count = countText(summary.counts[NoteType.LIST]),
                compact = compact,
                modifier = Modifier.testTag(NavigationTags.LISTS),
            )
            // As Android (MainActivity.rootFilters): the reminders stay discreet for those who
            // don't use them, shown once a note has one (or while their screen is shown)
            if (summary.hasReminders || screen == Screen.Reminders) {
                ArdoiseNavRow(
                    text = stringResource(Res.string.reminders),
                    icon = ArdoiseIcons.Notifications,
                    onClick = { model.navigate(Screen.Reminders) },
                    selected = screen == Screen.Reminders,
                    count = countText(summary.reminderCount),
                    compact = compact,
                    modifier = Modifier.testTag(NavigationTags.REMINDERS),
                )
            }
        }
        // The labels take the room left, and scroll when there are many
        NavGroup(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val editLabels = stringResource(Res.string.edit_labels)
            val edit: @Composable () -> Unit = {
                ArdoiseMiniButton(
                    ArdoiseIcons.Edit,
                    editLabels,
                    { model.navigate(Screen.Labels) },
                    modifier = Modifier.testTag(NavigationTags.EDIT_LABELS),
                )
            }
            if (compact) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(ArdoiseDimens.controlSm),
                    contentAlignment = Alignment.Center,
                ) {
                    edit()
                }
            } else {
                ArdoiseNavSectionHeader(stringResource(Res.string.labels)) { edit() }
            }
            labels
                .map { it.value }
                .filterNot(hiddenLabels::contains)
                .forEach { label ->
                    val shown = Screen.LabelNotes(label)
                    ArdoiseNavRow(
                        text = label,
                        icon = ArdoiseIcons.Label,
                        onClick = { model.navigate(shown) },
                        selected = screen == shown,
                        count = countText(summary.labelCounts[label]),
                        compact = compact,
                        modifier = Modifier.testTag(NavigationTags.LABEL_PREFIX + label),
                    )
                }
        }
        NavGroup {
            ArdoiseNavRow(
                text = stringResource(Res.string.archived_chip),
                icon = ArdoiseIcons.Archive,
                onClick = { model.navigate(Screen.Archived) },
                selected = screen == Screen.Archived,
                compact = compact,
                modifier = Modifier.testTag(NavigationTags.ARCHIVED),
            )
            ArdoiseNavRow(
                text = stringResource(Res.string.deleted_chip),
                icon = ArdoiseIcons.Delete,
                onClick = { model.navigate(Screen.Deleted) },
                selected = screen == Screen.Deleted,
                compact = compact,
                modifier = Modifier.testTag(NavigationTags.DELETED),
            )
            ArdoiseNavRow(
                text = stringResource(Res.string.hidden_notes),
                icon = ArdoiseIcons.VisibilityOff,
                // Always there, whether there are hidden notes or not (as Android); their password
                // first
                onClick = { model.openHiddenNotes() },
                selected = screen is Screen.HiddenNotes,
                compact = compact,
                modifier = Modifier.testTag(NavigationTags.HIDDEN_NOTES),
            )
            ArdoiseNavRow(
                text = stringResource(Res.string.settings),
                icon = ArdoiseIcons.Settings,
                onClick = { model.navigate(Screen.Settings) },
                selected = screen == Screen.Settings || screen is Screen.SettingsPage,
                compact = compact,
                modifier = Modifier.testTag(NavigationTags.SETTINGS),
            )
            if (devices != null) {
                HorizontalDivider(
                    thickness = ArdoiseDimens.lineWidth,
                    color = ArdoiseTheme.colors.line,
                    modifier =
                        Modifier.padding(
                            horizontal = if (compact) ArdoiseDimens.space2 else horizontal,
                            vertical = ArdoiseDimens.space2,
                        ),
                )
                val openDevices = { model.navigate(Screen.Devices) }
                if (devices.isEmpty()) {
                    // No device paired yet: the way to pair one
                    ArdoiseDeviceRow(
                        text = stringResource(Res.string.sync_devices),
                        icon = ArdoiseIcons.Mobile,
                        onClick = openDevices,
                        compact = compact,
                        modifier = Modifier.testTag(NavigationTags.DEVICES),
                    )
                }
                devices.forEach { device ->
                    ArdoiseDeviceRow(
                        text = device.name,
                        icon = ArdoiseIcons.Mobile,
                        onClick = openDevices,
                        state = stringResource(device.shortStatus()),
                        compact = compact,
                        modifier = Modifier.testTag(NavigationTags.DEVICE_PREFIX + device.id),
                    )
                }
            }
        }
    }
}

/** A group of rows of the menu, close to each other. */
@Composable
private fun NavGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        content = content,
    )
}

/** The count of a row, none when there is nothing (as the tabs of Android). */
private fun countText(count: Int?): String? = count?.takeIf { it > 0 }?.toString()

/**
 * Where the synchronisation with [this] device stands, in a word for its row of the menu: up to
 * date, synchronising, or not connected (the screen of the devices tells more).
 */
internal fun DeviceRow.shortStatus(): StringResource =
    when {
        connected && upToDate -> Res.string.sync_status_synced
        connected -> Res.string.sync_status_syncing
        else -> Res.string.sync_not_connected
    }
