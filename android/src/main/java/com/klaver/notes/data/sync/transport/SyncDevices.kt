package com.klaver.notes.data.sync.transport

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.FilePairedDeviceStore
import com.klaver.notes.shared.transport.IdentityStore
import com.klaver.notes.shared.transport.LocalDevice
import com.klaver.notes.shared.transport.PairedDeviceStore
import com.klaver.notes.shared.transport.SyncClient
import com.klaver.notes.shared.transport.TransportTimings
import java.io.File
import java.io.IOException

/**
 * What this phone needs to talk to the devices it is paired with: its identity, the devices it
 * knows, the discovery of those that listen on the local network, and the client that opens the
 * channels. One for the app (Koin); the screen of the devices uses it, the synchronisation will.
 *
 * Everything here reads files or the Keystore the first time: off the main thread.
 */
class SyncDevices(
    private val context: Context,
    private val identityStore: IdentityStore,
    val discovery: DeviceDiscovery,
    private val timings: TransportTimings = TransportTimings(),
) {
    /**
     * The devices paired with this phone, kept in the private files of the app (public keys and
     * names). Left out of the backups of Android: on another phone the identity is another one.
     */
    val paired: PairedDeviceStore by lazy {
        FilePairedDeviceStore(File(File(context.filesDir, SYNC_DIR), DEVICES_FILE))
    }

    /**
     * This phone as the other devices see it.
     *
     * @throws IOException if its identity can be neither read nor created
     */
    val local: LocalDevice by lazy {
        LocalDevice(identityStore.loadOrCreate(), deviceName(), DeviceKind.PHONE)
    }

    /** @throws IOException see [local] */
    val client: SyncClient by lazy { SyncClient(local, paired, timings) }

    /** The name the user gave to the phone, else its model. */
    private fun deviceName(): String {
        val given =
            try {
                Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            } catch (_: SecurityException) {
                null
            }
        return given?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: DEFAULT_NAME
    }

    companion object {
        /** Folder of the synchronisation in the private files of the app. */
        const val SYNC_DIR = "sync"
        const val DEVICES_FILE = "devices.json"
        private const val DEFAULT_NAME = "Android"
    }
}
