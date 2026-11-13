package com.klaver.notes.presentation.viewmodel

import com.klaver.notes.R
import com.klaver.notes.data.sync.transport.DiscoveredDevice
import com.klaver.notes.data.sync.transport.FakeDeviceDiscovery
import com.klaver.notes.data.sync.transport.TestComputer
import com.klaver.notes.presentation.viewmodel.main.fragment.DeviceStatus
import com.klaver.notes.presentation.viewmodel.main.fragment.DevicesMessage
import com.klaver.notes.presentation.viewmodel.main.fragment.DevicesUiState
import com.klaver.notes.presentation.viewmodel.main.fragment.DevicesViewModel
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.ServiceAdvert
import com.klaver.notes.test.context
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * The screen "Devices" without its views: the phone under test against a computer that really
 * listens on the loopback interface (the server of the desktop app).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DevicesViewModelTest {
    private val computer = TestComputer()
    private val discovery = FakeDeviceDiscovery()
    private val sync = TestComputer.phoneDevices(context, discovery)
    private lateinit var model: DevicesViewModel
    private val messages = CopyOnWriteArrayList<DevicesMessage>()
    private val collector = CoroutineScope(Dispatchers.Unconfined)

    @Before
    fun setUp() {
        model = DevicesViewModel(sync)
        collector.launch { model.messages.collect { messages += it } }
        await { it.paired != null }
    }

    @After
    fun tearDown() {
        collector.cancel()
        computer.close()
    }

    /** Lets the main thread and the network work until the screen shows what is expected. */
    private fun await(
        what: String = "state",
        condition: (DevicesUiState) -> Boolean,
    ): DevicesUiState {
        val end = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (true) {
            ShadowLooper.idleMainLooper()
            val state = model.uiState.value
            if (condition(state)) return state
            check(System.currentTimeMillis() < end) { "$what not reached: $state, $messages" }
            Thread.sleep(20)
        }
    }

    private fun awaitMessage(text: Int): DevicesMessage {
        await("message") { messages.any { it.text == text } }
        return messages.first { it.text == text }
    }

    private fun pair() {
        computer.server.pairingOpen = true
        model.startDiscovery()
        discovery.found(computer.discovered)
        await { it.nearby.isNotEmpty() }
        model.pair(computer.discovered)
        val onComputer = computer.nextPairing()
        await { it.pairing?.code != null }
        model.acceptPairing()
        onComputer.accept()
        await { it.pairing == null && it.paired?.size == 1 }
        // Paired on the computer too before going on: under load it can keep the phone a moment
        // after the phone (a "Forget" sent before was refused as from an unknown device, and the
        // computer kept the phone)
        val end = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (computer.devices.all().isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(20)
        }
        assertEquals(1, computer.devices.all().size)
        computer.server.pairingOpen = false
    }

    @Test
    fun nothingIsLookedForUntilTheScreenIsShown() {
        val state = model.uiState.value
        assertEquals(emptyList<Any>(), state.paired)
        assertFalse(state.searching)
        assertFalse(discovery.isRunning)

        model.startDiscovery()
        assertTrue(discovery.isRunning)
        assertTrue(model.uiState.value.searching)
        discovery.found(computer.discovered)
        assertEquals(listOf(computer.discovered), await { it.nearby.isNotEmpty() }.nearby)

        model.stopDiscovery()
        assertFalse(discovery.isRunning)
        val stopped = model.uiState.value
        assertFalse(stopped.searching)
        assertTrue(stopped.nearby.isEmpty())
    }

    @Test
    fun devicesFoundAreSortedAndListedOnce() {
        fun device(id: Char, name: String) =
            DiscoveredDevice(ServiceAdvert(id.toString().repeat(32), name), "192.168.1.2", 47231)
        model.startDiscovery()
        discovery.found(device('b', "zoe"), device('a', "Albert"), device('a', "Albert"))
        assertEquals(
            listOf("Albert", "zoe"),
            await { it.nearby.size == 2 }.nearby.map { it.advert.name },
        )
    }

    @Test
    fun discoveryRefusedByTheSystemIsTold() {
        discovery.failing = true
        model.startDiscovery()
        assertTrue(await { it.discoveryFailed }.discoveryFailed)
        // Trying again once the user has given the permission
        discovery.failing = false
        model.stopDiscovery()
        model.startDiscovery()
        assertFalse(model.uiState.value.discoveryFailed)
    }

    @Test
    fun pairingShowsTheCodeOfTheOtherDeviceAndKeepsItOnceBothAccept() {
        computer.server.pairingOpen = true
        model.startDiscovery()
        discovery.found(computer.discovered)
        await { it.nearby.isNotEmpty() }

        model.pair(computer.discovered)
        // The dialog is there at once, the code comes with the answer of the computer
        assertEquals("Computer", model.uiState.value.pairing?.deviceName)
        val onComputer = computer.nextPairing()
        val shown = await { it.pairing?.code != null }.pairing!!
        assertEquals(onComputer.code, shown.code)
        assertEquals("Computer", shown.deviceName)
        assertFalse(shown.waitingForPeer)
        assertTrue(sync.paired.all().isEmpty())

        model.acceptPairing()
        assertTrue(await { it.pairing?.waitingForPeer == true }.paired!!.isEmpty())
        onComputer.accept()

        val state = await {
            it.pairing == null && it.paired?.singleOrNull()?.status == DeviceStatus.AVAILABLE
        }
        assertEquals("Computer", state.paired!!.single().device.name)
        assertEquals(computer.local.id, state.paired!!.single().device.id)
        // Paired: not a nearby device to pair with any more
        assertTrue(state.nearby.isEmpty())
        assertEquals("Computer", awaitMessage(R.string.sync_paired_with).argument)
        assertEquals(sync.local.id, computer.devices.all().single().id)
        assertEquals(DeviceKind.PHONE, computer.devices.all().single().kind)
    }

    @Test
    fun pairingRefusedOnTheComputerKeepsNothing() {
        computer.server.pairingOpen = true
        model.pair(computer.discovered)
        val onComputer = computer.nextPairing()
        await { it.pairing?.code != null }
        model.acceptPairing()
        onComputer.reject()
        await { it.pairing == null }
        awaitMessage(R.string.sync_pairing_refused)
        assertTrue(sync.paired.all().isEmpty())
        assertTrue(model.uiState.value.paired!!.isEmpty())
    }

    @Test
    fun pairingCancelledOnThePhoneTellsTheComputer() {
        computer.server.pairingOpen = true
        model.pair(computer.discovered)
        val onComputer = computer.nextPairing()
        await { it.pairing?.code != null }
        onComputer.accept()
        model.cancelPairing()
        await { it.pairing == null }
        assertEquals(PairingSession.Result.REJECTED_THERE, onComputer.await())
        assertTrue(sync.paired.all().isEmpty())
        assertTrue(computer.devices.all().isEmpty())
        // The user knows: no message
        assertTrue(messages.toString(), messages.isEmpty())
    }

    @Test
    fun pairingWhileTheComputerDoesNotTakeRequestsExplainsWhatToDo() {
        model.pair(computer.discovered)
        awaitMessage(R.string.sync_pairing_closed)
        assertNull(await { it.pairing == null }.pairing)
    }

    @Test
    fun pairingWithNobodyAtTheAddressSaysSo() {
        computer.close()
        model.pair(computer.discovered)
        awaitMessage(R.string.sync_device_unreachable)
        assertNull(await { it.pairing == null }.pairing)
    }

    @Test
    fun pairingByAnAddressTypedByHand() {
        model.pairByAddress("not an address")
        assertEquals(listOf(DevicesMessage(R.string.sync_invalid_address)), messages)
        assertNull(model.uiState.value.pairing)

        computer.server.pairingOpen = true
        model.pairByAddress(" 127.0.0.1:${computer.server.port} ")
        val onComputer = computer.nextPairing()
        val shown = await { it.pairing?.code != null }.pairing!!
        assertEquals(onComputer.code, shown.code)
        // Named by the computer once it answers
        assertEquals("Computer", shown.deviceName)
        model.cancelPairing()
        await { it.pairing == null }
    }

    @Test
    fun addressesTypedByHand() {
        fun parse(text: String) =
            DevicesViewModel.parseAddress(text)?.let { it.hostString to it.port }
        assertEquals("192.168.1.20" to 47231, parse("192.168.1.20"))
        assertEquals("192.168.1.20" to 5000, parse("192.168.1.20:5000"))
        assertEquals("laptop.local" to 47231, parse("  laptop.local "))
        assertEquals("fe80::1" to 47231, parse("fe80::1"))
        assertEquals("fe80::1" to 81, parse("[fe80::1]:81"))
        assertEquals("fe80::1" to 47231, parse("[fe80::1]"))
        for (invalid in
            listOf(
                "",
                "  ",
                "a b",
                "host:",
                ":80",
                "host:0",
                "host:70000",
                "host:port",
                "[fe80::1]:",
                "[x",
            )) {
            assertNull(invalid, parse(invalid))
        }
    }

    @Test
    fun pairedDeviceThatDoesNotAnswerIsShownUnreachable() {
        pair()
        await { it.paired?.single()?.status == DeviceStatus.AVAILABLE }
        computer.close()
        // The screen is left and shown again
        model.stopDiscovery()
        model.startDiscovery()
        await { it.paired?.single()?.status == DeviceStatus.UNREACHABLE }
        assertEquals(1, sync.paired.all().size)
    }

    @Test
    fun pairedDeviceOfAVersionWithNothingInCommonAsksForAnUpdate() {
        pair()
        model.stopDiscovery()
        model.startDiscovery()
        discovery.found(
            computer.discovered.copy(
                advert = computer.discovered.advert.copy(version = 9, oldest = 8)
            )
        )
        await { it.paired?.single()?.status == DeviceStatus.INCOMPATIBLE }
    }

    @Test
    fun forgettingADeviceTellsItSoThatItForgetsThisPhone() {
        pair()
        // No check of the device going on meanwhile (a channel opened at the same time as the one
        // that tells it replaces it on the computer): telling is the subject here
        model.stopDiscovery()
        val device = model.uiState.value.paired!!.single().device
        model.forget(device)
        await { it.paired?.isEmpty() == true }
        assertTrue(sync.paired.all().isEmpty())
        val end = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (computer.devices.all().isNotEmpty() && System.currentTimeMillis() < end) Thread
            .sleep(20)
        assertTrue(computer.devices.all().isEmpty())
        // It is a nearby device again
        model.startDiscovery()
        discovery.found(computer.discovered)
        assertEquals(listOf(computer.discovered), await { it.nearby.isNotEmpty() }.nearby)
    }

    @Test
    fun deviceThatHasForgottenThisPhoneIsRemovedAndTold() {
        pair()
        await { it.paired?.single()?.status == DeviceStatus.AVAILABLE }
        model.stopDiscovery()
        // Forgotten on the computer while the phone was away
        computer.devices.remove(sync.local.id)

        model.startDiscovery()
        await { it.paired?.isEmpty() == true }
        assertEquals("Computer", awaitMessage(R.string.sync_forgotten_by_device).argument)
        assertTrue(sync.paired.all().isEmpty())
    }

    /**
     * Revue 22, anomalie 7 (`app-linux-synchro/22-rapport-revue.md`) : échoue tant que le défaut
     * n'est pas corrigé. The computer forgets the phone while a channel of the phone is open (the
     * usual case: the synchronisation keeps one open while Notes is on screen): the phone is told
     * on that channel and removes the computer without a word, the message "… has forgotten this
     * phone" only follows a channel refused. What made
     * [deviceThatHasForgottenThisPhoneIsRemovedAndTold] fail under load (its check still open on
     * the computer).
     */
    @Ignore("Revue 22, anomalie 7 : échoue tant que le défaut n'est pas corrigé")
    @Test
    fun deviceThatForgetsThisPhoneOnAnOpenChannelIsToldToo() {
        pair()
        await { it.paired?.single()?.status == DeviceStatus.AVAILABLE }
        model.stopDiscovery()
        val device = model.uiState.value.paired!!.single().device
        while (computer.connections.poll() != null) Unit
        val channel = sync.client.connect(device)
        try {
            assertEquals(sync.local.id, computer.connections.poll(10, TimeUnit.SECONDS)?.peer?.id)
            computer.devices.remove(sync.local.id)
            // Told on the open channel: the computer is gone from the list of the phone
            await { it.paired?.isEmpty() == true }
            assertTrue(sync.paired.all().isEmpty())

            model.startDiscovery()
            val end = System.currentTimeMillis() + TOLD_WITHIN_MILLIS
            while (messages.none { it.text == R.string.sync_forgotten_by_device }) {
                ShadowLooper.idleMainLooper()
                assertTrue("never told: $messages", System.currentTimeMillis() < end)
                Thread.sleep(20)
            }
            assertEquals("Computer", awaitMessage(R.string.sync_forgotten_by_device).argument)
        } finally {
            channel.close()
        }
    }

    @Test
    fun pairedDevicesAreStillThereForANewScreen() {
        pair()
        val again = DevicesViewModel(sync)
        val end = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (again.uiState.value.paired == null && System.currentTimeMillis() < end) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        assertEquals("Computer", again.uiState.value.paired!!.single().device.name)
        // Where it was reached, for the next time
        assertEquals(
            InetSocketAddress("127.0.0.1", computer.server.port),
            sync.paired.all().single().let { InetSocketAddress(it.host, it.port) },
        )
    }

    private companion object {
        /**
         * Generous: each wait ends as soon as its condition holds, and under load (a full run of
         * the tests) a channel may take up to the delays of TEST_TIMINGS (20 s for the handshake).
         */
        const val TIMEOUT_MILLIS = 60_000L

        /** Revue 22 : a message that is not told is not waited for a whole minute. */
        const val TOLD_WITHIN_MILLIS = 5_000L
    }
}
