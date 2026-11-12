package com.klaver.notes.presentation.activity.main.fragment

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.klaver.commons.dialogs.ConfirmationDialog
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
            val status =
                when (row.status) {
                    DeviceStatus.SEARCHING -> R.string.sync_status_searching
                    DeviceStatus.AVAILABLE -> R.string.sync_status_available
                    DeviceStatus.UNREACHABLE -> R.string.sync_status_unreachable
                    DeviceStatus.INCOMPATIBLE -> R.string.sync_status_incompatible
                }
            group.addRow(row.device.name, statusText(getString(status), row.sync)) {
                confirmForget(row.device)
            }
        }
    }

    /**
     * Whether the device answers, then where its synchronisation stands: up to date, going on (and
     * how far the file on its way is), or the date of the last one. Why it can't be done comes
     * first.
     */
    private fun statusText(status: String, sync: DeviceSyncStatus?): String {
        if (sync == null) return status
        when (sync.problem) {
            SyncProblem.UPDATE_THIS_APP -> return getString(R.string.sync_update_this_device)
            SyncProblem.UPDATE_OTHER_APP -> return getString(R.string.sync_update_other_device)
            SyncProblem.NO_PERMISSION -> return getString(R.string.sync_discovery_failed)
            SyncProblem.INTERRUPTED -> if (!sync.connected) return getString(R.string.sync_failed)
            SyncProblem.UNREACHABLE,
            null -> Unit
        }
        val state =
            when {
                sync.connected && sync.upToDate -> getString(R.string.sync_status_synced)
                sync.connected && sync.filePercent != null -> {
                    // "40 %" as the language of the phone writes it
                    val done = NumberFormat.getPercentInstance().format(sync.filePercent / PERCENT)
                    getString(R.string.sync_status_syncing_file, done)
                }
                sync.connected -> getString(R.string.sync_status_syncing)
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

    private fun LinearLayout.addRow(name: String, status: String?, onClick: (() -> Unit)?) {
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
        private const val PERCENT = 100.0

        /** "123 456": two groups are easier to compare than six digits in a row. */
        fun formatPairingCode(code: String): String =
            code.chunked(PAIRING_CODE_GROUP).joinToString(" ")
    }
}
