package com.klaver.notes.shared.transport

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Two races of the transport shown by the second review (sous-étape 22,
 * `app-linux-synchro/22-rapport-revue.md`, anomalies 4 and 5): what made `TransportTest` fail now
 * and then under load. Each test repeats the same steps while every processor is kept busy, with
 * long delays (no delay of the transport ends here), and fails on the code reviewed within a few
 * hundred rounds; ignored until the races are corrected. To see one fail, remove its `@Ignore`.
 */
class TransportReview22Test {

    /** No delay of the transport ends in these tests: what fails is not a delay too short. */
    private val patient =
        TransportTimings(
            connectMillis = 30_000,
            handshakeMillis = 60_000,
            pairingMillis = 120_000,
            pingIntervalMillis = 15_000,
            idleMillis = 120_000,
            closeMillis = 30_000,
        )

    /** Runs [block] while threads that never rest take every processor, three times over. */
    private fun <T> underLoad(block: () -> T): T {
        val done = AtomicBoolean(false)
        val busy =
            List(Runtime.getRuntime().availableProcessors() * 3) {
                thread(isDaemon = true, name = "busy-$it") {
                    var count = 0L
                    while (!done.get()) count++
                }
            }
        try {
            return block()
        } finally {
            done.set(true)
            busy.forEach { it.join() }
        }
    }

    /**
     * Anomaly 4: both users accept, and one device still ends [PairingSession.Result.FAILED] while
     * the other one is paired. The device that answers last sends its answer, then concludes; in
     * between, the other device concludes and closes, and the thread that reads here takes the end
     * of the channel for a failure (`PairingSession.readLoop`, `finish`).
     */
    @Ignore // Revue 22, anomalie 4 : échoue tant que la course n'est pas corrigée
    @Test
    fun aPairingAcceptedOnBothDevicesIsPairedOnBoth() = underLoad {
        val results = ArrayList<String>()
        repeat(ROUNDS) {
            TwoDevices(patient).use { devices ->
                devices.server.pairingOpen = true
                val onPhone = devices.client.pair(devices.address)
                val onComputer = devices.events.pairings.await()
                onPhone.accept()
                onComputer.accept()
                val outcome = "${onPhone.await()} / ${onComputer.await()}"
                if (outcome != "PAIRED / PAIRED") results += "round $it: $outcome"
            }
        }
        assertEquals(emptyList(), results, "phone / computer")
    }

    /**
     * Anomaly 5: a channel is opened by a server already stopped ([SyncServer.stop] has returned),
     * and nothing closes it any more. The thread that waits for the devices can still be handed a
     * connection by the system once the listening socket is closed (it is only closed for good when
     * that thread comes back), and `acceptLoop` serves it.
     */
    @Ignore // Revue 22, anomalie 5 : échoue tant que la course n'est pas corrigée
    @Test
    fun noChannelIsOpenedOnceTheServerIsStopped() = underLoad {
        val opened = ArrayList<String>()
        repeat(ROUNDS) {
            TwoDevices(patient).use { devices ->
                // Paired without the pairing itself (its own race is the anomaly 4)
                val phoneKey = devices.phone.identity.publicKey
                devices.computerDevices.save(PairedDevice.of(phoneKey, "Phone", DeviceKind.PHONE))
                val paired =
                    PairedDevice.of(
                            devices.computer.identity.publicKey,
                            "Computer",
                            DeviceKind.DESKTOP,
                        )
                        .copy(
                            host = devices.address.address.hostAddress,
                            port = devices.server.port,
                        )
                devices.phoneDevices.save(paired)
                // A first channel shows that the devices are paired and the server listens
                devices.client.connect(paired).close()
                devices.server.stop()
                try {
                    devices.client.connect(paired).close()
                    opened += "round $it"
                } catch (_: IOException) {
                    // Refused, or cut: the server is stopped
                }
            }
        }
        assertEquals(emptyList(), opened, "channels opened after stop()")
    }

    /**
     * Anomaly 6: the phone forgets the computer and tells it on a channel opened for that
     * (`SyncClient.forget`). When another channel of the same phone reaches the computer at the
     * same time (the check of the screen "Devices"), the computer closes the first one (one channel
     * a device): the phone then tells nothing, without a word (`SyncConnection.close`, "already
     * over"), and the computer keeps the phone. What made
     * `DevicesViewModelTest.forgettingADeviceTellsItSoThatItForgetsThisPhone` fail now and then.
     */
    @Ignore // Revue 22, anomalie 6 : échoue tant que le défaut n'est pas corrigé
    @Test
    fun aPhoneThatForgetsTheComputerTellsItEvenWhenAnotherChannelTookThePlace() =
        twoDevices(patient) { devices ->
            val phoneKey = devices.phone.identity.publicKey
            devices.computerDevices.save(PairedDevice.of(phoneKey, "Phone", DeviceKind.PHONE))
            val paired =
                PairedDevice.of(devices.computer.identity.publicKey, "Computer", DeviceKind.DESKTOP)
                    .copy(host = devices.address.address.hostAddress, port = devices.server.port)
            devices.phoneDevices.save(paired)

            // The channel "Forget" opens to tell the computer
            val telling = devices.client.connect(paired)
            devices.events.connected.await()
            // Another channel of the phone arrives (a check of the screen): it takes the place
            val check = devices.client.connect(paired)
            devices.events.connected.await()
            assertNull(telling.receive(), "closed by the computer")
            // What `forget` does next with its channel, then with the list of the phone
            telling.unpairAndClose()
            devices.phoneDevices.remove(paired.id)
            check.close()

            val end = System.nanoTime() + 3_000_000_000L
            while (devices.computerDevices.all().isNotEmpty() && System.nanoTime() < end) {
                Thread.sleep(20)
            }
            assertEquals(emptyList(), devices.computerDevices.all(), "the computer was told")
        }

    private companion object {
        const val ROUNDS = 300
    }
}
