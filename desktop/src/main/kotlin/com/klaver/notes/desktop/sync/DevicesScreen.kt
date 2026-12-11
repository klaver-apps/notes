package com.klaver.notes.desktop.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.klaver.notes.desktop.ardoise.ArdoiseBanner
import com.klaver.notes.desktop.ardoise.ArdoiseBannerTone
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseCard
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTopAppBar
import com.klaver.notes.desktop.ardoise.ArdoiseTopBarNavigation
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.cancel
import com.klaver.notes.desktop.resources.desktop_size_kb
import com.klaver.notes.desktop.resources.desktop_size_mb
import com.klaver.notes.desktop.resources.desktop_sync_update_notes_on_this_computer
import com.klaver.notes.desktop.resources.sync_computer_footer
import com.klaver.notes.desktop.resources.sync_connected
import com.klaver.notes.desktop.resources.sync_devices
import com.klaver.notes.desktop.resources.sync_devices_unreadable
import com.klaver.notes.desktop.resources.sync_failed
import com.klaver.notes.desktop.resources.sync_forget
import com.klaver.notes.desktop.resources.sync_forget_device
import com.klaver.notes.desktop.resources.sync_forget_device_message
import com.klaver.notes.desktop.resources.sync_identity_unavailable
import com.klaver.notes.desktop.resources.sync_last_sync
import com.klaver.notes.desktop.resources.sync_never_synced
import com.klaver.notes.desktop.resources.sync_no_paired_device
import com.klaver.notes.desktop.resources.sync_not_connected
import com.klaver.notes.desktop.resources.sync_not_discoverable
import com.klaver.notes.desktop.resources.sync_pair
import com.klaver.notes.desktop.resources.sync_paired_devices
import com.klaver.notes.desktop.resources.sync_pairing_compare
import com.klaver.notes.desktop.resources.sync_pairing_done
import com.klaver.notes.desktop.resources.sync_pairing_failed
import com.klaver.notes.desktop.resources.sync_pairing_refused
import com.klaver.notes.desktop.resources.sync_pairing_request
import com.klaver.notes.desktop.resources.sync_pairing_waiting
import com.klaver.notes.desktop.resources.sync_port_unavailable
import com.klaver.notes.desktop.resources.sync_progress
import com.klaver.notes.desktop.resources.sync_progress_of
import com.klaver.notes.desktop.resources.sync_refuse
import com.klaver.notes.desktop.resources.sync_status_synced
import com.klaver.notes.desktop.resources.sync_status_syncing
import com.klaver.notes.desktop.resources.sync_stopped
import com.klaver.notes.desktop.resources.sync_this_computer
import com.klaver.notes.desktop.resources.sync_update_newer_app
import com.klaver.notes.desktop.resources.sync_update_notes_on
import com.klaver.notes.desktop.resources.sync_update_older_app
import com.klaver.notes.desktop.resources.sync_update_other_device
import com.klaver.notes.desktop.resources.sync_update_this_device
import com.klaver.notes.desktop.resources.sync_visible_as
import com.klaver.notes.shared.sync.engine.SyncAmount
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.SyncTransport
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Tags of the screen of the devices, for the tests. */
object DevicesTags {
    const val SCREEN = "devices-screen"
    const val PAIRING_CODE = "pairing-code"
    const val PAIRING_ACCEPT = "pairing-accept"
    const val PAIRING_REFUSE = "pairing-refuse"
    const val FORGET_PREFIX = "forget-"
    const val PROGRESS_PREFIX = "sync-progress-"
}

/**
 * The devices paired with this computer, and the request for pairing when a phone sends one, in the
 * Ardoise design system: the same page as the screen "Devices" of the phone (groups with a header,
 * footer under the group). Opened from the settings (section "Synchronisation", sous-étape 14), as
 * on the phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    state: SyncState,
    onAcceptPairing: () -> Unit,
    onRejectPairing: () -> Unit,
    onForget: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().testTag(DevicesTags.SCREEN)) {
        // The colour `bar` and a line under it once the content goes under it
        ArdoiseTopAppBar(
            title = stringResource(Res.string.sync_devices),
            navigation = ArdoiseTopBarNavigation.Back,
            onNavigate = onBack,
            scrolled = scroll.canScrollBackward,
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier =
                    Modifier.widthIn(max = ArdoiseDimens.readingMaxWidth)
                        .fillMaxWidth()
                        .padding(top = ArdoiseDimens.space2)
            ) {
                state.pairing?.let { PairingCard(it, onAcceptPairing, onRejectPairing) }
                if (state.pairing == null) state.lastPairing?.let { PairingResult(it) }
                ThisComputer(state)
                PairedDevices(state.devices, state.devicesUnreadable, onForget)
            }
        }
    }
}

/** Cards have the margins of the groups: aligned with them, space-6 under. */
private val CardModifier
    @Composable
    get() =
        Modifier.fillMaxWidth()
            .padding(horizontal = ArdoiseDimens.space4)
            .padding(bottom = ArdoiseDimens.space6)

@Composable
private fun PairingCard(request: PairingRequest, onAccept: () -> Unit, onReject: () -> Unit) {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    ArdoiseCard(modifier = CardModifier) {
        Column(verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3)) {
            Text(
                stringResource(Res.string.sync_pairing_request, request.deviceName),
                style = styles.title,
                color = colors.ink,
            )
            Text(
                stringResource(Res.string.sync_pairing_compare),
                style = styles.body,
                color = colors.ink,
            )
            // Same text as the code on the phone (dialog_pairing.xml): large title, tabular figures
            Text(
                formatPairingCode(request.code),
                style = styles.largeTitle.copy(fontFeatureSettings = "tnum"),
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(vertical = ArdoiseDimens.space2)
                        .testTag(DevicesTags.PAIRING_CODE),
            )
            if (request.waitingForPeer) {
                Text(
                    stringResource(Res.string.sync_pairing_waiting),
                    style = styles.subtext,
                    color = colors.inkSecondary,
                )
            }
            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            ) {
                ArdoiseButton(
                    text =
                        stringResource(
                            if (request.waitingForPeer) Res.string.cancel
                            else Res.string.sync_refuse
                        ),
                    onClick = onReject,
                    modifier = Modifier.testTag(DevicesTags.PAIRING_REFUSE),
                    variant = ArdoiseButtonVariant.Plain,
                )
                if (!request.waitingForPeer) {
                    ArdoiseButton(
                        text = stringResource(Res.string.sync_pair),
                        onClick = onAccept,
                        modifier = Modifier.testTag(DevicesTags.PAIRING_ACCEPT),
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingResult(result: PairingSession.Result) {
    val text =
        when (result) {
            PairingSession.Result.PAIRED -> Res.string.sync_pairing_done
            PairingSession.Result.REJECTED_THERE -> Res.string.sync_pairing_refused
            PairingSession.Result.FAILED -> Res.string.sync_pairing_failed
            // The user knows what they just did
            PairingSession.Result.REJECTED_HERE -> return
        }
    ArdoiseCard(modifier = CardModifier) {
        Text(stringResource(text), style = ArdoiseTheme.textStyles.body)
    }
}

@Composable
private fun ThisComputer(state: SyncState) {
    val status =
        when {
            state.error == SyncError.IDENTITY_UNAVAILABLE ->
                stringResource(Res.string.sync_identity_unavailable)
            state.error == SyncError.PORT_UNAVAILABLE || state.port == null ->
                stringResource(Res.string.sync_port_unavailable, SyncTransport.PORT.toString())
            state.discoverable -> stringResource(Res.string.sync_visible_as, state.deviceName)
            else -> stringResource(Res.string.sync_not_discoverable)
        }
    val canPair = state.error == null && state.port != null
    ArdoiseListGroup(
        header = stringResource(Res.string.sync_this_computer),
        footer = if (canPair) stringResource(Res.string.sync_computer_footer) else null,
    ) {
        ArdoiseListRow(title = status, destructive = !canPair)
    }
}

@Composable
private fun PairedDevices(
    devices: List<DeviceRow>,
    unreadable: Boolean,
    onForget: (String) -> Unit,
) {
    var asking by remember { mutableStateOf<DeviceRow?>(null) }
    ArdoiseListGroup(header = stringResource(Res.string.sync_paired_devices)) {
        if (unreadable) {
            // Not "No paired device": they are in a file that can't be read now
            ArdoiseListRow(
                title = stringResource(Res.string.sync_devices_unreadable),
                destructive = true,
            )
        } else if (devices.isEmpty()) {
            ArdoiseListRow(
                title = stringResource(Res.string.sync_no_paired_device),
                enabled = false,
            )
        }
        devices.forEachIndexed { index, device ->
            if (index > 0) ArdoiseListDivider()
            // Apps of versions that can't talk: "Synchronisation stopped" in warning, and a banner
            // that says which app to update (C4 of 21e of archive/document-scanning, mockup P7)
            val version = device.problem?.isVersion == true
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArdoiseListRow(
                    title = device.name,
                    subtitle =
                        if (version) stringResource(Res.string.sync_stopped)
                        else deviceStatus(device),
                    modifier = Modifier.weight(1f),
                    destructive = !version && device.problem != null && !device.connected,
                    warning = version,
                )
                ArdoiseButton(
                    text = stringResource(Res.string.sync_forget),
                    onClick = { asking = device },
                    modifier =
                        Modifier.padding(end = ArdoiseDimens.space2)
                            .testTag(DevicesTags.FORGET_PREFIX + device.id),
                    variant = ArdoiseButtonVariant.DangerPlain,
                )
            }
            syncingAmount(device)?.let { amount ->
                // Over all the two devices exchange (C1 of 21f of archive/document-scanning)
                ArdoiseProgressIndicator(
                    label = stringResource(Res.string.sync_progress),
                    linear = true,
                    progress = { amount.fraction },
                    modifier =
                        Modifier.padding(
                                start = ArdoiseDimens.space4,
                                end = ArdoiseDimens.space4,
                                bottom = ArdoiseDimens.space3,
                            )
                            .testTag(DevicesTags.PROGRESS_PREFIX + device.id),
                )
            }
            if (version) UpdateBanner(device)
        }
    }
    asking?.let { device ->
        ArdoiseConfirmationDialog(
            title = stringResource(Res.string.sync_forget_device, device.name),
            message = stringResource(Res.string.sync_forget_device_message),
            confirmLabel = stringResource(Res.string.sync_forget),
            onConfirm = {
                asking = null
                onForget(device.id)
            },
            onCancel = { asking = null },
            destructive = true,
        )
    }
}

/**
 * Which app to update for [device], whose app can't talk with this one, and that nothing is lost
 * (C4 of 21e, mockup P7): "Update Notes on Pixel 7" or "… on this computer".
 */
@Composable
private fun UpdateBanner(device: DeviceRow) {
    val thisApp = device.problem == SyncProblem.UPDATE_THIS_APP
    ArdoiseBanner(
        title =
            if (thisApp) stringResource(Res.string.desktop_sync_update_notes_on_this_computer)
            else stringResource(Res.string.sync_update_notes_on, device.name),
        message =
            stringResource(
                if (thisApp) Res.string.sync_update_newer_app else Res.string.sync_update_older_app,
                device.name,
            ),
        tone = ArdoiseBannerTone.Warning,
        modifier = Modifier.padding(bottom = ArdoiseDimens.space4),
    )
}

/**
 * Where the synchronisation with a device stands: connected or not, then up to date, synchronising
 * (and how far it is over all the two devices exchange) or the date of the last synchronisation; or
 * why it can't be done.
 */
@Composable
private fun deviceStatus(device: DeviceRow): String =
    deviceStatusParts(device).map { it.text() }.joinToString(" · ")

/**
 * A text of [deviceStatusParts], with what it says: values, or other parts (a size, "3.2 MB", in
 * "3.2 MB of 40 MB").
 */
class StatusPart(val text: StringResource, vararg val arguments: Any)

/** [StatusPart] as it is shown. */
@Composable
fun StatusPart.text(): String =
    stringResource(text, *arguments.map { if (it is StatusPart) it.text() else it }.toTypedArray())

/** [StatusPart] as it is shown, outside of a composition (the system tray). */
suspend fun StatusPart.load(): String =
    getString(text, *arguments.map { if (it is StatusPart) it.load() else it }.toTypedArray())

/**
 * What a synchronisation going on with [device] has to exchange, when there is a progress to show
 * (the row of the screen, the menu, the system tray).
 */
fun syncingAmount(device: DeviceRow): SyncAmount? =
    device.amount?.takeIf {
        device.connected && !device.upToDate && device.problem?.isVersion != true
    }

/**
 * "12 of 48 · 3.2 MB of 40 MB": the notes and files exchanged, then their bytes, the numbers as the
 * session writes them.
 */
fun amountParts(amount: SyncAmount): List<StatusPart> {
    val count =
        StatusPart(
            Res.string.sync_progress_of,
            SystemFormats.decimal(amount.done.toDouble(), 0),
            SystemFormats.decimal(amount.total.toDouble(), 0),
        )
    if (amount.bytesTotal <= 0) return listOf(count)
    return listOf(
        count,
        StatusPart(
            Res.string.sync_progress_of,
            sizePart(amount.bytesDone),
            sizePart(amount.bytesTotal),
        ),
    )
}

/**
 * [bytes] as a short size, as Android writes it (`formatShortFileSize`, units of 1000): "600 kB",
 * "2.4 MB", the number as the session writes numbers ([SystemFormats.decimal]).
 */
fun sizePart(bytes: Long): StatusPart =
    if (bytes < MEGA) {
        StatusPart(Res.string.desktop_size_kb, SystemFormats.decimal(bytes / KILO, 0))
    } else {
        StatusPart(
            Res.string.desktop_size_mb,
            SystemFormats.decimal(bytes / MEGA, if (bytes < TEN_MEGA) 1 else 0),
        )
    }

private const val KILO = 1_000.0
private const val MEGA = 1_000_000.0
private const val TEN_MEGA = 10_000_000.0

/**
 * The texts of the state of [device] ([deviceStatus]), in order: for the screens and for the system
 * tray (sous-étape 16), which reads them outside of a composition.
 */
fun deviceStatusParts(device: DeviceRow): List<StatusPart> {
    // (apps of versions that can't talk stay said while the phone opens a channel to try again)
    if (!device.connected || device.problem?.isVersion == true) {
        when (device.problem) {
            SyncProblem.UPDATE_THIS_APP ->
                return listOf(StatusPart(Res.string.sync_update_this_device))
            SyncProblem.UPDATE_OTHER_APP ->
                return listOf(StatusPart(Res.string.sync_update_other_device))
            SyncProblem.INTERRUPTED -> return listOf(StatusPart(Res.string.sync_failed))
            null -> Unit
        }
    }
    val link =
        StatusPart(
            if (device.connected) Res.string.sync_connected else Res.string.sync_not_connected
        )
    val state =
        when {
            device.connected && device.upToDate -> StatusPart(Res.string.sync_status_synced)
            device.connected -> StatusPart(Res.string.sync_status_syncing)
            device.lastSync != null ->
                StatusPart(Res.string.sync_last_sync, formatSyncTime(device.lastSync))
            else -> StatusPart(Res.string.sync_never_synced)
        }
    return listOf(link, state) + syncingAmount(device)?.let(::amountParts).orEmpty()
}

/** The date and the time of a synchronisation, as the session of the user writes them. */
fun formatSyncTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    SystemFormats.dateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT)
        .apply { timeZone = TimeZone.getTimeZone(zone) }
        .format(Date(millis))

/**
 * When the last synchronisation was, in a word for the row of a device in the menu: the time alone
 * when it was [today] (in [zone]), else the date without its year, as the session writes them.
 */
fun formatLastSyncShort(
    millis: Long,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val format =
        if (Instant.ofEpochMilli(millis).atZone(zone).toLocalDate() == today)
            SystemFormats.timeFormat()
        else SystemFormats.shortDateFormat()
    return format.apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date(millis))
}

/** "40 %" as the numbers of the session write it. */
fun formatPercent(percent: Int): String = SystemFormats.percent(percent)

/** "123 456": two groups are easier to compare than six digits in a row. */
fun formatPairingCode(code: String): String = code.chunked(PAIRING_CODE_GROUP).joinToString(" ")

private const val PAIRING_CODE_GROUP = 3
