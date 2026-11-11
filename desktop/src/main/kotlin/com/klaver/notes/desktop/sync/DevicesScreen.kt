package com.klaver.notes.desktop.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.Card
import androidx.compose.material.ContentAlpha
import androidx.compose.material.Divider
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.LocalStrings
import com.klaver.notes.shared.transport.PairingSession

/** Tags of the screen of the devices, for the tests. */
object DevicesTags {
    const val SCREEN = "devices-screen"
    const val PAIRING_CODE = "pairing-code"
    const val PAIRING_ACCEPT = "pairing-accept"
    const val PAIRING_REFUSE = "pairing-refuse"
    const val FORGET_PREFIX = "forget-"
    const val FORGET_CONFIRM = "forget-confirm"
}

/**
 * The devices paired with this computer, and the request for pairing when a phone sends one. The
 * least that pairing needs: the screens of the app come with the design system (sous-étapes 08 and
 * after), this content will move into the settings.
 */
@Composable
fun DevicesScreen(
    state: SyncState,
    onAcceptPairing: () -> Unit,
    onRejectPairing: () -> Unit,
    onForget: (String) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    Column(
        modifier =
            Modifier.fillMaxSize()
                .testTag(DevicesTags.SCREEN)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ ${strings.back}") }
                Spacer(Modifier.width(8.dp))
                Text(strings.devices, style = MaterialTheme.typography.h5)
            }
            state.pairing?.let { PairingCard(it, onAcceptPairing, onRejectPairing) }
            if (state.pairing == null) state.lastPairing?.let { PairingResult(it) }
            ThisComputer(state)
            PairedDevices(state.devices, onForget)
        }
    }
}

@Composable
private fun PairingCard(request: PairingRequest, onAccept: () -> Unit, onReject: () -> Unit) {
    val strings = LocalStrings.current
    Card(elevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                strings.pairingRequest.format(request.deviceName),
                style = MaterialTheme.typography.h6,
            )
            Text(strings.pairingCompare)
            Text(
                formatPairingCode(request.code),
                style = MaterialTheme.typography.h3,
                fontFamily = FontFamily.Monospace,
                modifier =
                    Modifier.align(Alignment.CenterHorizontally).testTag(DevicesTags.PAIRING_CODE),
            )
            if (request.waitingForPeer) {
                Text(strings.waitingForOtherDevice, modifier = Modifier.alpha(ContentAlpha.medium))
            }
            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.testTag(DevicesTags.PAIRING_REFUSE),
                ) {
                    Text(if (request.waitingForPeer) strings.cancel else strings.refuse)
                }
                if (!request.waitingForPeer) {
                    Button(
                        onClick = onAccept,
                        modifier = Modifier.testTag(DevicesTags.PAIRING_ACCEPT),
                    ) {
                        Text(strings.pair)
                    }
                }
            }
        }
    }
}

@Composable
private fun PairingResult(result: PairingSession.Result) {
    val strings = LocalStrings.current
    val text =
        when (result) {
            PairingSession.Result.PAIRED -> strings.pairingDone
            PairingSession.Result.REJECTED_THERE -> strings.pairingRefusedThere
            PairingSession.Result.FAILED -> strings.pairingFailed
            // The user knows what they just did
            PairingSession.Result.REJECTED_HERE -> return
        }
    Card(modifier = Modifier.fillMaxWidth()) { Text(text, Modifier.padding(16.dp)) }
}

@Composable
private fun ThisComputer(state: SyncState) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(strings.thisComputer)
        val status =
            when {
                state.error == SyncError.IDENTITY_UNAVAILABLE -> strings.identityUnavailable
                state.error == SyncError.PORT_UNAVAILABLE || state.port == null ->
                    strings.portUnavailable.format(
                        com.klaver.notes.shared.transport.SyncTransport.PORT
                    )
                state.discoverable -> strings.visibleAs.format(state.deviceName)
                else -> strings.notDiscoverable
            }
        Text(status)
        if (state.error == null && state.port != null) {
            Text(
                strings.howToPair,
                style = MaterialTheme.typography.body2,
                modifier = Modifier.alpha(ContentAlpha.medium),
            )
        }
    }
}

@Composable
private fun PairedDevices(devices: List<DeviceRow>, onForget: (String) -> Unit) {
    val strings = LocalStrings.current
    var asking by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(strings.pairedDevices)
        if (devices.isEmpty()) {
            Text(strings.noPairedDevice, modifier = Modifier.alpha(ContentAlpha.medium))
        }
        devices.forEachIndexed { index, device ->
            if (index > 0) Divider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(device.name, style = MaterialTheme.typography.subtitle1)
                    Text(
                        if (device.connected) strings.connected else strings.notConnected,
                        style = MaterialTheme.typography.body2,
                        modifier = Modifier.alpha(ContentAlpha.medium),
                    )
                }
                TextButton(
                    onClick = { asking = device.id },
                    modifier = Modifier.testTag(DevicesTags.FORGET_PREFIX + device.id),
                ) {
                    Text(strings.forget)
                }
            }
            if (asking == device.id) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(strings.forgetQuestion.format(device.name))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(onClick = { asking = null }) { Text(strings.cancel) }
                            Button(
                                onClick = {
                                    asking = null
                                    onForget(device.id)
                                },
                                modifier = Modifier.testTag(DevicesTags.FORGET_CONFIRM),
                            ) {
                                Text(strings.forget)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.overline, color = MaterialTheme.colors.primary)
}

/** "123 456": two groups are easier to compare than six digits in a row. */
fun formatPairingCode(code: String): String = code.chunked(PAIRING_CODE_GROUP).joinToString(" ")

private const val PAIRING_CODE_GROUP = 3
