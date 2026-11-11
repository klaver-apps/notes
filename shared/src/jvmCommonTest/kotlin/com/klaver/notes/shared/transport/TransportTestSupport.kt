package com.klaver.notes.shared.transport

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Short delays: the tests run on the loopback interface. */
val testTimings =
    TransportTimings(
        connectMillis = 2_000,
        handshakeMillis = 5_000,
        pairingMillis = 5_000,
        pingIntervalMillis = 300,
        idleMillis = 1_500,
        closeMillis = 1_000,
    )

fun newIdentity(): DeviceIdentity {
    val keyPair = SelfSignedCertificate.generateKeyPair()
    return DeviceIdentity(keyPair.private, SelfSignedCertificate.generate(keyPair, "Notes test"))
}

fun newDevice(name: String, kind: DeviceKind) = LocalDevice(newIdentity(), name, kind)

/** Keeps what the server tells, for the tests to wait on. */
class RecordingListener : SyncServer.Listener {
    val pairings = LinkedBlockingQueue<PairingSession>()
    val connected = LinkedBlockingQueue<SyncConnection>()
    val disconnected = LinkedBlockingQueue<Pair<SyncConnection, IOException?>>()
    val refused = LinkedBlockingQueue<Refusal>()
    val failed = LinkedBlockingQueue<IOException>()

    override fun onPairingRequest(session: PairingSession) {
        pairings += session
    }

    override fun onConnected(connection: SyncConnection) {
        connected += connection
    }

    override fun onDisconnected(connection: SyncConnection, error: IOException?) {
        disconnected += connection to error
    }

    override fun onRefused(address: String, name: String?, refusal: Refusal) {
        refused += refusal
    }

    override fun onFailed(address: String, error: IOException) {
        failed += error
    }
}

fun <T> LinkedBlockingQueue<T>.await(): T =
    poll(WAIT_SECONDS, TimeUnit.SECONDS) ?: error("Nothing happened in $WAIT_SECONDS s")

const val WAIT_SECONDS = 10L

/** A computer that listens on the loopback interface and a phone, not paired yet. */
class TwoDevices(timings: TransportTimings = testTimings) : AutoCloseable {
    val computer = newDevice("Computer", DeviceKind.DESKTOP)
    val phone = newDevice("Phone", DeviceKind.PHONE)
    val computerDevices = MemoryPairedDeviceStore()
    val phoneDevices = MemoryPairedDeviceStore()
    val events = RecordingListener()
    val server =
        SyncServer(computer, computerDevices, events, 0, InetAddress.getLoopbackAddress(), timings)
    val client = SyncClient(phone, phoneDevices, timings)

    init {
        server.start()
    }

    val address: InetSocketAddress
        get() = InetSocketAddress(InetAddress.getLoopbackAddress(), server.port)

    /** Pairs the two devices: both users accept. */
    fun pair() {
        server.pairingOpen = true
        val onPhone = client.pair(address)
        val onComputer = events.pairings.await()
        check(onPhone.code == onComputer.code)
        onPhone.accept()
        onComputer.accept()
        check(onPhone.await() == PairingSession.Result.PAIRED)
        check(onComputer.await() == PairingSession.Result.PAIRED)
        server.pairingOpen = false
    }

    val computerOnPhone: PairedDevice
        get() = phoneDevices.get(computer.id) ?: error("Not paired")

    override fun close() = server.stop()
}

/** Runs [test] with two devices, then stops the one that listens. */
fun twoDevices(timings: TransportTimings = testTimings, test: (TwoDevices) -> Unit) =
    TwoDevices(timings).use(test)
