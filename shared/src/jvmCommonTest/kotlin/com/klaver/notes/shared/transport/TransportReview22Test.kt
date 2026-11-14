package com.klaver.notes.shared.transport

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Races of the transport shown by the second review (sous-étape 22,
 * `archive/app-linux-synchro/22-rapport-revue.md`, anomalies 4 to 6), corrected by the sous-étape
 * 23: what made `TransportTest` fail now and then under load. The tests of the races repeat the
 * same steps while every processor is kept busy, with long delays (no delay of the transport ends
 * here), and failed on the code reviewed within a few hundred rounds.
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
     * Anomaly 6: the phone forgets the computer and tells it. It used to open a channel for that
     * (`SyncClient.forget`): when another channel of the same phone reached the computer at the
     * same time (the check of the screen "Devices", the synchronisation), the computer closed the
     * first one (one channel a device) and the phone then told nothing, without a word: the
     * computer kept the phone. What made
     * `DevicesViewModelTest.forgettingADeviceTellsItSoThatItForgetsThisPhone` fail now and then. It
     * is now told on a channel made for that, which no other channel closes.
     */
    @Test
    fun aPhoneThatForgetsTheComputerTellsItWhileOtherChannelsOfThePhoneComeAndGo() = underLoad {
        val kept = ArrayList<String>()
        repeat(FORGET_ROUNDS) { round ->
            TwoDevices(patient).use { devices ->
                val paired = devices.pairedWithoutPairing()
                // Other channels of the phone come and go meanwhile: each one closes the one
                // before on the computer
                val done = AtomicBoolean(false)
                val others =
                    thread(isDaemon = true) {
                        while (!done.get()) {
                            try {
                                devices.client.connect(paired).close()
                            } catch (_: IOException) {
                                // Forgotten by now
                            }
                        }
                    }
                try {
                    devices.client.forget(paired)
                } finally {
                    done.set(true)
                    others.join()
                }
                assertEquals(emptyList(), devices.phoneDevices.all())
                val end = System.nanoTime() + 3_000_000_000L
                while (devices.computerDevices.all().isNotEmpty() && System.nanoTime() < end) {
                    Thread.sleep(20)
                }
                if (devices.computerDevices.all().isNotEmpty()) kept += "round $round"
            }
        }
        assertEquals(emptyList(), kept, "the computer was not told and kept the phone")
    }

    /**
     * A computer of before the sous-étape 23 is still told on a channel. One closed by the computer
     * before the word is said tells nothing: the caller now knows it, and opens another one.
     */
    @Test
    fun aChannelClosedBeforeItToldTheComputerTellsNothingAndSaysSo() =
        twoDevices(patient) { devices ->
            val paired = devices.pairedWithoutPairing()
            val telling = devices.client.connect(paired)
            devices.events.connected.await()
            // Another channel of the phone arrives: it takes the place
            val check = devices.client.connect(paired)
            devices.events.connected.await()
            assertNull(telling.receive(), "closed by the computer")
            assertFalse(telling.unpairAndClose(), "nothing was said, and the caller knows it")
            assertTrue(check.unpairAndClose(), "said on a channel still open")
            val end = System.nanoTime() + 3_000_000_000L
            while (devices.computerDevices.all().isNotEmpty() && System.nanoTime() < end) {
                Thread.sleep(20)
            }
            assertEquals(emptyList(), devices.computerDevices.all(), "the computer was told")
        }

    /** The two devices paired, without the pairing itself (its own race is the anomaly 4). */
    private fun TwoDevices.pairedWithoutPairing(): PairedDevice {
        computerDevices.save(PairedDevice.of(phone.identity.publicKey, "Phone", DeviceKind.PHONE))
        val paired =
            PairedDevice.of(computer.identity.publicKey, "Computer", DeviceKind.DESKTOP)
                .copy(host = address.address.hostAddress, port = server.port)
        phoneDevices.save(paired)
        return paired
    }

    private companion object {
        const val ROUNDS = 300
        const val FORGET_ROUNDS = 100
    }
}
