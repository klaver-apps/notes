package com.klaver.notes.presentation.activity.main.fragment

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.klaver.commons.compose.components.ardoise.ArdoiseBanner
import com.klaver.commons.compose.components.ardoise.ArdoiseBannerTone
import com.klaver.commons.compose.components.ardoise.ArdoiseProgressIndicator
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseSpacing
import com.klaver.commons.dialogs.ConfirmationDialog
import com.klaver.commons.helpers.ArdoiseColor
import com.klaver.commons.helpers.getArdoiseColor
import com.klaver.notes.R
import com.klaver.notes.data.sync.DeviceSyncStatus
import com.klaver.notes.data.sync.SyncProblem
import com.klaver.notes.data.sync.transport.NetworkPermissions
import com.klaver.notes.databinding.DialogInputBinding
import com.klaver.notes.databinding.DialogPairingBinding
import com.klaver.notes.databinding.FragmentDevicesBinding
import com.klaver.notes.databinding.ItemDeviceBinding
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.showAndFocus
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.viewmodel.main.fragment.DeviceStatus
import com.klaver.notes.presentation.viewmodel.main.fragment.DevicesUiState
import com.klaver.notes.presentation.viewmodel.main.fragment.DevicesViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.PairedDeviceUi
import com.klaver.notes.presentation.viewmodel.main.fragment.PairingUi
import com.klaver.notes.shared.sync.engine.SyncAmount
import com.klaver.notes.shared.transport.PairedDevice
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * "Devices", opened from the settings: the devices this phone synchronises with. The paired ones
 * (tap: forget), those found on the local network (tap: pair), and a computer added by its address
 * when the network hides it. The devices are only looked for while this screen is displayed.
 */
class DevicesFragment : Fragment() {

    private val model: DevicesViewModel by viewModel()
    private var binding: FragmentDevicesBinding? = null

    private var pairingDialog: AlertDialog? = null
    private var pairingBinding: DialogPairingBinding? = null

    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>

    /** The permission is asked once each time the screen is opened, then left to the user. */
    private var permissionAsked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionAsked = savedInstanceState?.getBoolean(STATE_PERMISSION_ASKED) == true
        permissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                if (NetworkPermissions.missing(requireContext()).isEmpty() && isStarted()) {
                    model.startDiscovery()
                }
                render(model.uiState.value)
            }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_PERMISSION_ASKED, permissionAsked)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val binding = FragmentDevicesBinding.inflate(inflater)
        this.binding = binding
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        viewLifecycleOwner.repeatOnLifecycleScope {
            launch { model.uiState.collect(::render) }
            launch {
                model.messages.collect { message ->
                    val context = requireContext()
                    context.showToast(
                        if (message.argument != null) {
                            getString(message.text, message.argument)
                        } else {
                            getString(message.text)
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val missing = NetworkPermissions.missing(requireContext())
        if (missing.isEmpty()) {
            model.startDiscovery()
        } else if (!permissionAsked) {
            // Here the user has just asked for the devices of the network: the question is clear
            permissionAsked = true
            permissionLauncher.launch(missing.toTypedArray())
        }
        // Coming back from the settings of the app, the permission may have changed
        render(model.uiState.value)
    }

    override fun onStop() {
        super.onStop()
        model.stopDiscovery()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pairingDialog?.setOnDismissListener(null)
        pairingDialog?.dismiss()
        pairingDialog = null
        pairingBinding = null
        binding = null
    }

    private fun isStarted() =
        lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)

    private fun render(state: DevicesUiState) {
        val binding = binding ?: return
        renderPaired(binding.PairedDevices, state.paired)
        renderNearby(binding.NearbyDevices, state)
        renderPairing(state.pairing)
    }

    private fun renderPaired(group: LinearLayout, paired: List<PairedDeviceUi>?) {
        group.removeAllViews()
        if (paired == null) return
        if (paired.isEmpty()) {
            group.addRow(getString(R.string.sync_no_paired_device), null, onClick = null)
        }
        for (row in paired) {
            val problem = row.sync?.problem?.takeIf { it.isVersion }
            if (problem != null) {
                addUpdateRow(group, row, problem)
                continue
            }
            val status =
                when (row.status) {
                    DeviceStatus.SEARCHING -> R.string.sync_status_searching
                    DeviceStatus.AVAILABLE -> R.string.sync_status_available
                    DeviceStatus.UNREACHABLE -> R.string.sync_status_unreachable
                    DeviceStatus.INCOMPATIBLE -> R.string.sync_status_incompatible
                }
            val line =
                group.addRow(row.device.name, statusText(getString(status), row.sync)) {
                    confirmForget(row.device)
                }
            syncingAmount(row.sync)?.let { showProgress(line, it) }
        }
    }

    /** What a synchronisation going on has to exchange, when there is a progress to show. */
    private fun syncingAmount(sync: DeviceSyncStatus?): SyncAmount? =
        sync?.takeIf { it.connected && !it.upToDate && it.problem?.isVersion != true }?.amount

    /**
     * The linear progress bar of Commons under the state of the device, over all the two devices
     * exchange (C1 of 21f of `archive/document-scanning`).
     */
    private fun showProgress(row: ItemDeviceBinding, amount: SyncAmount) {
        val label = getString(R.string.sync_progress)
        row.DeviceProgress.isVisible = true
        row.DeviceProgress.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
        )
        row.DeviceProgress.setContent {
            AppTheme(systemBars = false) {
                ArdoiseProgressIndicator(label, linear = true, progress = { amount.fraction })
            }
        }
    }

    /** "12 of 48 · 3.2 MB of 40 MB": the notes and files exchanged, then their bytes. */
    private fun amountText(amount: SyncAmount): String {
        val numbers = NumberFormat.getIntegerInstance()
        val count =
            getString(
                R.string.sync_progress_of,
                numbers.format(amount.done),
                numbers.format(amount.total),
            )
        if (amount.bytesTotal <= 0) return count
        val context = requireContext()
        val bytes =
            getString(
                R.string.sync_progress_of,
                Formatter.formatShortFileSize(context, amount.bytesDone),
                Formatter.formatShortFileSize(context, amount.bytesTotal),
            )
        return "$count · $bytes"
    }

    /**
     * A device whose app can't talk with this one (C4 of 21e of `archive/document-scanning`, mockup
     * M11): its row says "Synchronisation stopped" in `warning`, and a banner `warning` under it,
     * in the same place of the group, says which app to update and that nothing is lost.
     */
    private fun addUpdateRow(group: LinearLayout, row: PairedDeviceUi, problem: SyncProblem) {
        val context = requireContext()
        val item = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        group.addView(item)
        val line =
            item.addRow(row.device.name, getString(R.string.sync_stopped)) {
                confirmForget(row.device)
            }
        line.DeviceStatus.setTextColor(context.getArdoiseColor(ArdoiseColor.WARNING))
        val title =
            if (problem == SyncProblem.UPDATE_THIS_APP) {
                getString(R.string.sync_update_notes_on_this_phone)
            } else {
                getString(R.string.sync_update_notes_on, row.device.name)
            }
        val message =
            getString(
                if (problem == SyncProblem.UPDATE_THIS_APP) R.string.sync_update_newer_app
                else R.string.sync_update_older_app,
                row.device.name,
            )
        item.addView(
            ComposeView(context).apply {
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                setContent {
                    AppTheme(systemBars = false) {
                        ArdoiseBanner(
                            message = message,
                            tone = ArdoiseBannerTone.Warning,
                            title = title,
                            modifier = Modifier.padding(bottom = ArdoiseSpacing.s4),
                        )
                    }
                }
            }
        )
    }

    /**
     * Whether the device answers, then where its synchronisation stands: up to date, going on (and
     * how far it is over all the two devices exchange), or the date of the last one. Why it can't
     * be done comes first.
     */
    private fun statusText(status: String, sync: DeviceSyncStatus?): String {
        if (sync == null) return status
        when (sync.problem) {
            // (with its banner: addUpdateRow)
            SyncProblem.UPDATE_THIS_APP,
            SyncProblem.UPDATE_OTHER_APP -> return getString(R.string.sync_stopped)
            SyncProblem.NO_PERMISSION -> return getString(R.string.sync_discovery_failed)
            SyncProblem.INTERRUPTED -> if (!sync.connected) return getString(R.string.sync_failed)
            SyncProblem.UNREACHABLE,
            null -> Unit
        }
        val state =
            when {
                sync.connected && sync.upToDate -> getString(R.string.sync_status_synced)
                sync.connected ->
                    listOfNotNull(
                            getString(R.string.sync_status_syncing),
                            syncingAmount(sync)?.let(::amountText),
                        )
                        .joinToString(" · ")
                sync.lastSync != null -> {
                    val date =
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                            .format(Date(sync.lastSync))
                    getString(R.string.sync_last_sync, date)
                }
                else -> getString(R.string.sync_never_synced)
            }
        return "$status · $state"
    }

    private fun renderNearby(group: LinearLayout, state: DevicesUiState) {
        group.removeAllViews()
        if (NetworkPermissions.missing(requireContext()).isNotEmpty()) {
            group.addRow(
                getString(R.string.sync_local_network_permission),
                getString(R.string.sync_local_network_allow),
            ) {
                askForLocalNetwork()
            }
        } else if (state.discoveryFailed) {
            // Nothing Android lets the app ask for: the settings of the app are the way
            group.addRow(
                getString(R.string.sync_discovery_failed),
                getString(R.string.sync_open_app_settings),
            ) {
                openAppSettings()
            }
        } else {
            for (device in state.nearby) {
                group.addRow(device.advert.name, getString(R.string.sync_tap_to_pair)) {
                    model.pair(device)
                }
            }
            if (state.nearby.isEmpty()) {
                group.addRow(getString(R.string.sync_searching_devices), null, onClick = null)
            }
        }
        group.addRow(getString(R.string.sync_add_by_address), null) { showAddByAddress() }
    }

    private fun LinearLayout.addRow(
        name: String,
        status: String?,
        onClick: (() -> Unit)?,
    ): ItemDeviceBinding {
        val row = ItemDeviceBinding.inflate(layoutInflater, this, true)
        row.DeviceName.text = name
        row.DeviceStatus.text = status
        row.DeviceStatus.isVisible = status != null
        if (onClick != null) {
            row.root.setOnClickListener { onClick() }
        } else {
            // An information, not an action: no ripple, secondary ink
            row.root.background = null
            row.DeviceName.setTextAppearance(
                com.klaver.commons.R.style.TextAppearance_Ardoise_Subtext
            )
            row.DeviceName.setTextColor(row.DeviceStatus.textColors)
        }
        return row
    }

    /** The dialog follows the pairing of the view model: it survives a rotation of the screen. */
    private fun renderPairing(pairing: PairingUi?) {
        if (pairing == null) {
            pairingDialog?.setOnDismissListener(null)
            pairingDialog?.dismiss()
            pairingDialog = null
            pairingBinding = null
            return
        }
        if (pairingDialog == null) {
            val dialogBinding = DialogPairingBinding.inflate(layoutInflater)
            pairingBinding = dialogBinding
            val dialog =
                requireContext()
                    .alertDialogBuilder()
                    .setTitle(getString(R.string.sync_pair_with, pairing.deviceName))
                    .setView(dialogBinding.root)
                    .setCancelButton()
                    // Its listener is set below: accepting must not close the dialog
                    .setPositiveButton(R.string.sync_pair, null)
                    .create()
            dialog.setCanceledOnTouchOutside(false)
            dialog.setOnDismissListener {
                pairingDialog = null
                pairingBinding = null
                model.cancelPairing()
            }
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                model.acceptPairing()
            }
            pairingDialog = dialog
        }
        val dialog = pairingDialog ?: return
        val dialogBinding = pairingBinding ?: return
        dialog.setTitle(getString(R.string.sync_pair_with, pairing.deviceName))
        dialogBinding.PairingMessage.setText(
            if (pairing.code == null) R.string.sync_pairing_connecting
            else R.string.sync_pairing_compare
        )
        dialogBinding.PairingCode.isVisible = pairing.code != null
        dialogBinding.PairingCode.text = pairing.code?.let(::formatPairingCode)
        dialogBinding.PairingWaiting.isVisible = pairing.waitingForPeer
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            isEnabled = pairing.code != null
            // Once accepted here, only the other device is awaited (and "Cancel" stays)
            isVisible = !pairing.waitingForPeer
        }
    }

    private fun confirmForget(device: PairedDevice) {
        ConfirmationDialog(
            requireActivity(),
            message = getString(R.string.sync_forget_device_message),
            positive = R.string.sync_forget,
            dialogTitle = getString(R.string.sync_forget_device, device.name),
            destructive = true,
        ) {
            model.forget(device)
        }
    }

    private fun showAddByAddress() {
        val dialogBinding = DialogInputBinding.inflate(layoutInflater)
        dialogBinding.root.hint = getString(R.string.sync_address_hint)
        requireContext()
            .alertDialogBuilder()
            .setTitle(R.string.sync_add_by_address)
            .setView(dialogBinding.root)
            .setCancelButton()
            .setPositiveButton(R.string.sync_pair) { _, _ ->
                model.pairByAddress(dialogBinding.EditText.text.toString())
            }
            .showAndFocus(dialogBinding.EditText, allowFullSize = true) { positiveButton ->
                dialogBinding.EditText.doAfterTextChanged { text ->
                    positiveButton.isEnabled = !text.isNullOrBlank()
                }
                positiveButton.isEnabled = false
            }
    }

    /** Asks again; once Android no longer shows the question, opens the settings of the app. */
    private fun askForLocalNetwork() {
        val missing = NetworkPermissions.missing(requireContext())
        if (missing.any(::shouldShowRequestPermissionRationale)) {
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            openAppSettings()
        }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", requireContext().packageName, null),
            )
        )
    }

    companion object {
        private const val STATE_PERMISSION_ASKED = "notes.state.LOCAL_NETWORK_ASKED"
        private const val PAIRING_CODE_GROUP = 3

        /** "123 456": two groups are easier to compare than six digits in a row. */
        fun formatPairingCode(code: String): String =
            code.chunked(PAIRING_CODE_GROUP).joinToString(" ")
    }
}
