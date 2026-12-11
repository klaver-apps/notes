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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.klaver.notes.desktop.ardoise.ArdoiseDeviceRow
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseMiniButton
import com.klaver.notes.desktop.ardoise.ArdoiseNavRow
import com.klaver.notes.desktop.ardoise.ArdoiseNavSectionHeader
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.archived_chip
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.deleted_chip
import com.klaver.notes.desktop.resources.desktop_fold_labels
import com.klaver.notes.desktop.resources.desktop_open_tabs
import com.klaver.notes.desktop.resources.desktop_sync_status_check
import com.klaver.notes.desktop.resources.desktop_sync_status_unavailable
import com.klaver.notes.desktop.resources.desktop_sync_status_update
import com.klaver.notes.desktop.resources.desktop_unfold_labels
import com.klaver.notes.desktop.resources.documents
import com.klaver.notes.desktop.resources.edit_labels
import com.klaver.notes.desktop.resources.hidden_notes
import com.klaver.notes.desktop.resources.hide_in_navigation
import com.klaver.notes.desktop.resources.labels
import com.klaver.notes.desktop.resources.lists
import com.klaver.notes.desktop.resources.new_label
import com.klaver.notes.desktop.resources.notes
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.rename
import com.klaver.notes.desktop.resources.settings
import com.klaver.notes.desktop.resources.sync_devices
import com.klaver.notes.desktop.resources.sync_last_sync
import com.klaver.notes.desktop.resources.sync_not_connected
import com.klaver.notes.desktop.resources.sync_progress
import com.klaver.notes.desktop.resources.sync_status_synced
import com.klaver.notes.desktop.resources.sync_status_syncing
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.sync.DeviceRow
import com.klaver.notes.desktop.sync.formatLastSyncShort
import com.klaver.notes.desktop.sync.formatPercent
import com.klaver.notes.desktop.sync.syncingAmount
import com.klaver.notes.shared.model.NoteType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags of the menu on the left, for the tests: one a row. */
object NavigationTags {
    const val MENU = "nav-menu"

    /** The open tabs, in a narrow window (the folded menu). */
    const val TABS = "nav-tabs"
    const val NOTES = "nav-notes"
    const val LISTS = "nav-lists"
    const val DOCUMENTS = "nav-documents"
    const val REMINDERS = "nav-reminders"
    const val LABEL_PREFIX = "nav-label-"
    const val EDIT_LABELS = "nav-edit-labels"
    const val NEW_LABEL = "nav-new-label"
    const val FOLD_LABELS = "nav-fold-labels"

    /** The menu of a label (right click), and its entries. */
    const val LABEL_MENU = "nav-label-menu"
    const val ARCHIVED = "nav-archived"
    const val DELETED = "nav-deleted"
    const val HIDDEN_NOTES = "nav-hidden-notes"
    const val SETTINGS = "nav-settings"
    const val DEVICE_PREFIX = "nav-device-"
    const val DEVICE_PROGRESS_PREFIX = "nav-device-progress-"

    /** The row "Devices" while no device is paired. */
    const val DEVICES = "nav-devices"
}

/** The width of the menu folded to its icons, in a narrow window. */
val COMPACT_MENU_WIDTH: Dp = ArdoiseDimens.navIndicatorWidth + ArdoiseDimens.space2 * 2

/**
 * The menu of the window, on its left (new design, mockup `.side`): Notes, Lists, Documents and
 * Reminders with their counts; the labels (those hidden from home left out, as on Android) with
 * theirs and the way to their management; then the archived notes, the bin, the hidden notes, the
 * settings and one row a paired device, which opens the screen of the devices. The row of the
 * screen shown is selected.
 *
 * @param devices the paired devices; `null` when the synchronisation is off (`--no-sync`): no row
 * @param devicesUnreadable the list of the paired devices can't be read now (it is empty then,
 *   which does not mean that none is paired)
 * @param compact folded to its icons (a narrow window), their names as tooltips
 * @param tabsRow the list and the editor take turns (a narrow window): while tabs are open, a row
 *   above Notes gives the editor back, with their number
 * @param editorInFront the editor is in place of the list: the row of the tabs is the one selected,
 *   not the one of the screen behind it
 */
@Composable
fun NavigationMenu(
    model: MainModel,
    devices: List<DeviceRow>?,
    compact: Boolean,
    modifier: Modifier = Modifier,
    tabsRow: Boolean = false,
    editorInFront: Boolean = false,
    devicesUnreadable: Boolean = false,
) {
    val screen by model.screen.collectAsState()
    val tabs by model.editors.tabs.collectAsState()
    // The row selected is the one of what is on screen: the editor, or the screen
    val selectedScreen = screen.takeUnless { tabsRow && editorInFront && tabs.isNotEmpty() }
    val type by model.overviewType.collectAsState()
    val summary by model.overview.collectAsState()
    val labels by model.labels.collectAsState()
    val hiddenLabels by model.hiddenLabels.collectAsState()
    val settings = model.settings
    val folded by
        settings.flow(AppSettings.LabelsFolded).collectAsState(settings[AppSettings.LabelsFolded])
    val dialogs = remember { LabelDialogs() }
    val horizontal = if (compact) ArdoiseDimens.space2 else ArdoiseDimens.space3
    Box {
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
            if (tabsRow && tabs.isNotEmpty()) {
                NavGroup {
                    ArdoiseNavRow(
                        text =
                            pluralStringResource(
                                Res.plurals.desktop_open_tabs,
                                tabs.size,
                                tabs.size,
                            ),
                        icon = ArdoiseIcons.NoteStack,
                        onClick = model::showEditor,
                        selected = selectedScreen == null,
                        compact = compact,
                        badge = tabs.size.toString(),
                        modifier = Modifier.testTag(NavigationTags.TABS),
                    )
                }
            }
            NavGroup {
                val overview = selectedScreen == Screen.Overview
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
                // After Lists (D6 of archive/document-scanning)
                ArdoiseNavRow(
                    text = stringResource(Res.string.documents),
                    icon = NotesIcons.Document,
                    onClick = { model.showType(NoteType.DOCUMENT) },
                    selected = overview && type == NoteType.DOCUMENT,
                    count = countText(summary.counts[NoteType.DOCUMENT]),
                    compact = compact,
                    modifier = Modifier.testTag(NavigationTags.DOCUMENTS),
                )
                // As Android (MainActivity.rootFilters): the reminders stay discreet for those who
                // don't use them, shown once a note has one (or while their screen is shown)
                if (summary.hasReminders || screen == Screen.Reminders) {
                    ArdoiseNavRow(
                        text = stringResource(Res.string.reminders),
                        icon = ArdoiseIcons.Notifications,
                        onClick = { model.navigate(Screen.Reminders) },
                        selected = selectedScreen == Screen.Reminders,
                        count = countText(summary.reminderCount),
                        compact = compact,
                        modifier = Modifier.testTag(NavigationTags.REMINDERS),
                    )
                }
            }
            // The labels take the room left, and scroll when there are many
            NavGroup(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                val editLabels = stringResource(Res.string.edit_labels)
                val newLabel = stringResource(Res.string.new_label)
                val foldLabel =
                    stringResource(
                        if (folded) Res.string.desktop_unfold_labels
                        else Res.string.desktop_fold_labels
                    )
                if (compact) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(ArdoiseDimens.controlSm),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArdoiseMiniButton(
                            ArdoiseIcons.Edit,
                            editLabels,
                            { model.navigate(Screen.Labels) },
                            modifier = Modifier.testTag(NavigationTags.EDIT_LABELS),
                        )
                    }
                } else {
                    ArdoiseNavSectionHeader(stringResource(Res.string.labels)) {
                        ArdoiseMiniButton(
                            ArdoiseIcons.Add,
                            newLabel,
                            dialogs::create,
                            modifier = Modifier.testTag(NavigationTags.NEW_LABEL),
                        )
                        ArdoiseMiniButton(
                            ArdoiseIcons.Edit,
                            editLabels,
                            { model.navigate(Screen.Labels) },
                            modifier = Modifier.testTag(NavigationTags.EDIT_LABELS),
                        )
                        ArdoiseMiniButton(
                            if (folded) ArdoiseIcons.ChevronRight
                            else ArdoiseIcons.KeyboardArrowDown,
                            foldLabel,
                            { settings.set(AppSettings.LabelsFolded, !folded) },
                            modifier = Modifier.testTag(NavigationTags.FOLD_LABELS),
                        )
                    }
                }
                labels
                    .map { it.value }
                    .filterNot(hiddenLabels::contains)
                    // Folded: the label of the screen shown stays, to show where the window is
                    .filter { !folded || compact || screen == Screen.LabelNotes(it) }
                    .forEach { label ->
                        val shown = Screen.LabelNotes(label)
                        LabelRow(
                            label = label,
                            selected = selectedScreen == shown,
                            count = countText(summary.labelCounts[label]),
                            compact = compact,
                            model = model,
                            dialogs = dialogs,
                        )
                    }
            }
            NavGroup {
                ArdoiseNavRow(
                    text = stringResource(Res.string.archived_chip),
                    icon = ArdoiseIcons.Archive,
                    onClick = { model.navigate(Screen.Archived) },
                    selected = selectedScreen == Screen.Archived,
                    compact = compact,
                    modifier = Modifier.testTag(NavigationTags.ARCHIVED),
                )
                ArdoiseNavRow(
                    text = stringResource(Res.string.deleted_chip),
                    icon = ArdoiseIcons.Delete,
                    onClick = { model.navigate(Screen.Deleted) },
                    selected = selectedScreen == Screen.Deleted,
                    compact = compact,
                    modifier = Modifier.testTag(NavigationTags.DELETED),
                )
                ArdoiseNavRow(
                    text = stringResource(Res.string.hidden_notes),
                    icon = ArdoiseIcons.VisibilityOff,
                    // Always there, whether there are hidden notes or not (as Android); their
                    // password
                    // first
                    onClick = { model.openHiddenNotes() },
                    selected = selectedScreen is Screen.HiddenNotes,
                    compact = compact,
                    modifier = Modifier.testTag(NavigationTags.HIDDEN_NOTES),
                )
                ArdoiseNavRow(
                    text = stringResource(Res.string.settings),
                    icon = ArdoiseIcons.Settings,
                    onClick = { model.navigate(Screen.Settings) },
                    selected =
                        selectedScreen == Screen.Settings || selectedScreen is Screen.SettingsPage,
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
                            state =
                                if (devicesUnreadable)
                                    stringResource(Res.string.desktop_sync_status_unavailable)
                                else null,
                            compact = compact,
                            modifier = Modifier.testTag(NavigationTags.DEVICES),
                        )
                    }
                    // The day of the times the rows say, kept up to date while one of them says one
                    val today =
                        rememberToday(model.clock, active = devices.any { it.showsLastSync() })
                    devices.forEach { device ->
                        val status = deviceShortStatus(device, today)
                        ArdoiseDeviceRow(
                            text = device.name,
                            icon = ArdoiseIcons.Mobile,
                            onClick = openDevices,
                            state = status.text,
                            stateDescription = status.description,
                            warning = device.problem?.isVersion == true,
                            compact = compact,
                            modifier = Modifier.testTag(NavigationTags.DEVICE_PREFIX + device.id),
                        )
                        syncingAmount(device)?.let { amount ->
                            // Over all the two devices exchange (C1 of 21f of
                            // archive/document-scanning), under the row of the device
                            ArdoiseProgressIndicator(
                                label = stringResource(Res.string.sync_progress),
                                linear = true,
                                progress = { amount.fraction },
                                modifier =
                                    Modifier.padding(
                                            horizontal =
                                                if (compact) ArdoiseDimens.space1
                                                else ArdoiseDimens.space3
                                        )
                                        .testTag(NavigationTags.DEVICE_PROGRESS_PREFIX + device.id),
                            )
                        }
                    }
                }
            }
        }
    }
    LabelDialogsHost(model, dialogs)
}

/**
 * The row of a label: a click shows its notes; a right click (or the menu key, Shift+F10) opens its
 * menu: rename, hide from home, delete (confirmed) and the management of the labels.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LabelRow(
    label: String,
    selected: Boolean,
    count: String?,
    compact: Boolean,
    model: MainModel,
    dialogs: LabelDialogs,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ArdoiseNavRow(
            text = label,
            icon = ArdoiseIcons.Label,
            onClick = { model.navigate(Screen.LabelNotes(label)) },
            selected = selected,
            count = count,
            compact = compact,
            modifier =
                Modifier.testTag(NavigationTags.LABEL_PREFIX + label)
                    .onPointerEvent(PointerEventType.Press) { event ->
                        if (event.buttons.isSecondaryPressed) menu = true
                    }
                    .onKeyEvent { event ->
                        val key = event.key
                        val asked =
                            event.type == KeyEventType.KeyDown &&
                                (key == Key.Menu || key == Key.F10 && event.isShiftPressed)
                        if (asked) menu = true
                        asked
                    },
        )
        ArdoiseDropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            groups =
                listOf(
                    listOf(
                        ArdoiseMenuItem(
                            stringResource(Res.string.rename),
                            { dialogs.rename(label) },
                            ArdoiseIcons.DriveFileRename,
                        ),
                        ArdoiseMenuItem(
                            stringResource(Res.string.hide_in_navigation),
                            { model.setLabelHidden(label, true) },
                            NotesIcons.VisibilityOff,
                        ),
                        ArdoiseMenuItem(
                            stringResource(Res.string.edit_labels),
                            { model.navigate(Screen.Labels) },
                            ArdoiseIcons.Edit,
                        ),
                    ),
                    listOf(
                        ArdoiseMenuItem(
                            stringResource(Res.string.delete),
                            { dialogs.delete(label) },
                            NotesIcons.Delete,
                            destructive = true,
                        )
                    ),
                ),
            modifier = Modifier.testTag(NavigationTags.LABEL_MENU),
        )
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
 * What the row of a device in the menu says of its state: [text] on the row, and [description] in
 * full for a screen reader when [text] alone would not be understood (a time).
 */
internal class DeviceStatus(val text: String, val description: String? = null)

/** Whether the row of [this] device says when it last synchronised (see [deviceShortStatus]). */
internal fun DeviceRow.showsLastSync(): Boolean = problem == null && !connected && lastSync != null

/**
 * Where the synchronisation with [device] stands, in a word for its row of the menu, from the same
 * state as the screen of the devices and the system tray: up to date, synchronising (how far it is
 * over all the two devices exchange, a bar under the row with it: C1 of 21f), when it last
 * synchronised while it is not connected (the time alone if it was [today], else the date without
 * its year; "Not connected" if it never did), an app to update (in `warning`, C4 of 21e: said while
 * the phone tries again), or a problem to look at on the screen of the devices (a synchronisation
 * cut short). It follows the state as it changes.
 */
@Composable
internal fun deviceShortStatus(device: DeviceRow, today: LocalDate): DeviceStatus {
    val text =
        when {
            device.problem?.isVersion == true ->
                stringResource(Res.string.desktop_sync_status_update)
            device.connected && device.upToDate -> stringResource(Res.string.sync_status_synced)
            syncingAmount(device) != null ->
                formatPercent((checkNotNull(syncingAmount(device)).fraction * PERCENT).toInt())
            device.connected -> stringResource(Res.string.sync_status_syncing)
            device.problem != null -> stringResource(Res.string.desktop_sync_status_check)
            device.showsLastSync() -> formatLastSyncShort(checkNotNull(device.lastSync), today)
            else -> stringResource(Res.string.sync_not_connected)
        }
    val description =
        if (device.showsLastSync()) stringResource(Res.string.sync_last_sync, text) else null
    return DeviceStatus(text, description)
}

/**
 * The day of today, read again every minute while [active] (a row of the menu says a time that
 * becomes a date after midnight), so that it never stays behind while the app stays open. Only the
 * day is kept: the menu is composed again when it changes, not every minute.
 */
@Composable
internal fun rememberToday(
    clock: () -> Long,
    active: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): LocalDate {
    fun today() = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
    var today by remember(active) { mutableStateOf(today()) }
    LaunchedEffect(active) {
        while (active) {
            today = today()
            delay(DAY_CHECK_MILLIS)
        }
    }
    return today
}

private const val DAY_CHECK_MILLIS = 60_000L

private const val PERCENT = 100
