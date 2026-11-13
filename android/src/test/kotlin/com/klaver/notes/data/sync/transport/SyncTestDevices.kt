package com.klaver.notes.data.sync.transport

import android.content.Context
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.LocalDevice
import com.klaver.notes.shared.transport.MemoryPairedDeviceStore
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.Pkcs12IdentityStore
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.shared.transport.ServiceAdvert
import com.klaver.notes.shared.transport.SyncConnection
import com.klaver.notes.shared.transport.SyncServer
import com.klaver.notes.shared.transport.TransportTimings
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** A discovery that finds what the test tells it. */
class FakeDeviceDiscovery : DeviceDiscovery {
    private var onChange: ((List<DiscoveredDevice>) -> Unit)? = null
    private var devices: List<DiscoveredDevice> = emptyList()

    /** Makes the discovery fail when it starts, as without the permission to reach the network. */
    var failing = false

    val isRunning: Boolean
        get() = onChange != null

    override fun start(onChange: (List<DiscoveredDevice>) -> Unit, onFailed: () -> Unit) {
        if (failing) return onFailed()
        this.onChange = onChange
        if (devices.isNotEmpty()) onChange(devices)
    }

    override fun stop() {
        onChange = null
    }

    fun found(vararg devices: DiscoveredDevice) {
        this.devices = devices.toList()
        onChange?.invoke(this.devices)
    }
}

/**
 * The paired devices of the computer of the tests. [readable] turned off stands for a file that
 * can't be read now (`FilePairedDeviceStore`): nobody is known meanwhile.
 */
class TestPairedDevices : MemoryPairedDeviceStore() {
    @Volatile var readable = true

    override fun all() = if (readable) super.all() else emptyList()

    override fun canBeRead() = readable
}

/**
 * A computer that really listens on the loopback interface (the server of the desktop app), for the
 * phone under test to find, pair with and reach.
 */
class TestComputer(name: String = "Computer") : AutoCloseable {
    private val folder: File = Files.createTempDirectory("notes-test-computer").toFile()
    val local =
        LocalDevice(
            Pkcs12IdentityStore(File(folder, "identity.p12")).loadOrCreate(),
            name,
            DeviceKind.DESKTOP,
        )
    val devices = TestPairedDevices()
    val pairings = LinkedBlockingQueue<PairingSession>()
    val connections = LinkedBlockingQueue<SyncConnection>()
    val refusals = LinkedBlockingQueue<Refusal>()
    val server =
        SyncServer(
            local,
            devices,
            object : SyncServer.Listener {
                override fun onPairingRequest(session: PairingSession) {
                    pairings += session
                }

                override fun onConnected(connection: SyncConnection) {
                    connections += connection
                }

                override fun onRefused(address: String, name: String?, refusal: Refusal) {
                    refusals += refusal
                }
            },
            0,
            InetAddress.getLoopbackAddress(),
            TEST_TIMINGS,
        )

    init {
        server.start()
    }

    /** The computer as the discovery of the phone reports it. */
    val discovered: DiscoveredDevice
        get() =
            DiscoveredDevice(
                ServiceAdvert(local.id, local.name, DeviceKind.DESKTOP),
                "127.0.0.1",
                server.port,
            )

    fun nextPairing(): PairingSession =
        pairings.poll(WAIT_SECONDS, TimeUnit.SECONDS) ?: throw IOException("No pairing request")

    override fun close() {
        server.stop()
        folder.deleteRecursively()
    }

    companion object {
        const val WAIT_SECONDS = 10L
        /**
         * Long enough under load (a full run of the tests, sous-étape 21): with 2 s to connect, 5 s
         * for the handshake and 1 s for the last frame, a phone that "forgets" a computer could not
         * tell it, and the tests that wait for it failed. No test here waits for these delays.
         */
        val TEST_TIMINGS =
            TransportTimings(
                connectMillis = 10_000,
                handshakeMillis = 20_000,
                pairingMillis = 20_000,
                closeMillis = 5_000,
            )

        /** The phone under test: its identity in a file, as the Keystore is not there in tests. */
        fun phoneDevices(context: Context, discovery: DeviceDiscovery): SyncDevices =
            SyncDevices(
                context,
                Pkcs12IdentityStore(File(context.filesDir, "test-identity.p12")),
                discovery,
                TEST_TIMINGS,
            )
    }
}
