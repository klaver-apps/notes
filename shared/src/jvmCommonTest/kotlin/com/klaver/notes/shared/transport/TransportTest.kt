package com.klaver.notes.shared.transport

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two devices on the loopback interface: pairing, channel, refusals, loss. */
class TransportTest {
    @Test
    fun pairingShowsTheSameCodeAndKeepsEachOther() = twoDevices { devices ->
        devices.server.pairingOpen = true
        val onPhone = devices.client.pair(devices.address)
        val onComputer = devices.events.pairings.await()

        assertEquals(onComputer.code, onPhone.code)
        assertTrue(onPhone.code.matches(Regex("[0-9]{6}")), onPhone.code)
        assertEquals("Computer", onPhone.peer.name)
        assertEquals(DeviceKind.DESKTOP, onPhone.peer.kind)
        assertEquals("Phone", onComputer.peer.name)
        assertEquals(devices.phone.id, onComputer.peer.id)
        assertEquals(devices.computer.id, onPhone.peer.id)
        // Nothing is kept before both users have answered
        assertTrue(devices.phoneDevices.all().isEmpty())
        onPhone.accept()
        assertTrue(onPhone.isWaitingForPeer)
        assertNull(onPhone.await(200))
        assertTrue(devices.computerDevices.all().isEmpty())
        onComputer.accept()

        assertEquals(PairingSession.Result.PAIRED, onPhone.await())
        assertEquals(PairingSession.Result.PAIRED, onComputer.await())
        val computer = devices.phoneDevices.all().single()
        assertEquals(devices.computer.id, computer.id)
        assertEquals("Computer", computer.name)
        assertTrue(computer.hasKey(devices.computer.identity.publicKey))
        assertEquals(devices.server.port, computer.port)
        val phone = devices.computerDevices.all().single()
        assertEquals(devices.phone.id, phone.id)
        assertEquals(DeviceKind.PHONE, phone.kind)
        assertTrue(phone.hasKey(devices.phone.identity.publicKey))
        assertNull(devices.server.pairingSession)
    }

    @Test
    fun pairingRefusedOnOneDeviceKeepsNothing() {
        for (refusedOnPhone in listOf(true, false)) {
            twoDevices { devices ->
                devices.server.pairingOpen = true
                val onPhone = devices.client.pair(devices.address)
                val onComputer = devices.events.pairings.await()
                if (refusedOnPhone) {
                    onComputer.accept()
                    onPhone.reject()
                    assertEquals(PairingSession.Result.REJECTED_HERE, onPhone.await())
                    assertEquals(PairingSession.Result.REJECTED_THERE, onComputer.await())
                } else {
                    onPhone.accept()
                    onComputer.reject()
                    assertEquals(PairingSession.Result.REJECTED_THERE, onPhone.await())
                    assertEquals(PairingSession.Result.REJECTED_HERE, onComputer.await())
                }
                assertTrue(devices.phoneDevices.all().isEmpty())
                assertTrue(devices.computerDevices.all().isEmpty())
                assertFailsWith<IOException> {
                    devices.client.connect(
                        PairedDevice.of(
                            devices.computer.identity.publicKey,
                            "Computer",
                            DeviceKind.DESKTOP,
                        ),
                        devices.address,
                    )
                }
            }
        }
    }

    @Test
    fun pairingIsRefusedWhileItIsClosed() = twoDevices { devices ->
        val refused = assertFailsWith<RefusedException> { devices.client.pair(devices.address) }
        assertEquals(Refusal.PAIRING_CLOSED, refused.refusal)
        assertEquals(Refusal.PAIRING_CLOSED, devices.events.refused.await())
        assertTrue(devices.events.pairings.isEmpty())
    }

    @Test
    fun onePairingAtATime() = twoDevices { devices ->
        devices.server.pairingOpen = true
        val first = devices.client.pair(devices.address)
        devices.events.pairings.await()
        val other =
            SyncClient(newDevice("Other", DeviceKind.PHONE), MemoryPairedDeviceStore(), testTimings)
        assertEquals(
            Refusal.BUSY,
            assertFailsWith<RefusedException> { other.pair(devices.address) }.refusal,
        )
        first.reject()
    }

    @Test
    fun pairingLeftUnansweredFails() =
        twoDevices(testTimings.copy(pairingMillis = 400)) { devices ->
            devices.server.pairingOpen = true
            val onPhone = devices.client.pair(devices.address)
            val onComputer = devices.events.pairings.await()
            onPhone.accept()
            assertEquals(PairingSession.Result.FAILED, onPhone.await())
            assertEquals(PairingSession.Result.FAILED, onComputer.await())
            assertTrue(devices.phoneDevices.all().isEmpty())
            assertNull(devices.server.pairingSession)
        }

    @Test
    fun pairedDevicesExchangeTextAndBytesBothWays() = twoDevices { devices ->
        devices.pair()
        val onPhone = devices.client.connect(devices.computerOnPhone)
        val onComputer = devices.events.connected.await()
        assertEquals(devices.phone.id, onComputer.peer.id)
        assertEquals("Phone", onComputer.peer.name)
        assertEquals(devices.computer.id, onPhone.peer.id)
        assertEquals(SyncTransport.VERSION, onPhone.version)
        assertEquals(SyncTransport.VERSION, onComputer.version)

        onPhone.sendText("{\"type\":\"hello\",\"text\":\"héllo ✓\"}")
        assertEquals(
            Frame.Text("{\"type\":\"hello\",\"text\":\"héllo ✓\"}"),
            onComputer.receive(),
        )
        onComputer.sendText("answer")
        assertEquals(Frame.Text("answer"), onPhone.receive())

        // A message of several megabytes, then a file in pieces, in order
        val large = "x".repeat(5_000_000) + "é"
        onComputer.sendText(large)
        assertEquals(large, assertIs<Frame.Text>(onPhone.receive()).text)
        val file = Random(1).nextBytes(3 * SyncTransport.FILE_CHUNK_BYTES + 17)
        for (offset in file.indices step SyncTransport.FILE_CHUNK_BYTES) {
            onPhone.sendBytes(
                file,
                offset,
                minOf(SyncTransport.FILE_CHUNK_BYTES, file.size - offset),
            )
        }
        onPhone.sendText("done")
        val got = ArrayList<Byte>()
        while (true) {
            when (val frame = onComputer.receive()) {
                is Frame.Binary -> got += frame.bytes.asList()
                else -> {
                    assertEquals(Frame.Text("done"), frame)
                    break
                }
            }
        }
        assertContentEquals(file, got.toByteArray())
        assertTrue(onPhone.ping() >= 0)
        assertTrue(onComputer.ping() >= 0)
        assertFailsWith<SocketTimeoutException> { onPhone.receive(100) }

        onPhone.close()
        assertNull(onComputer.receive())
        assertNull(onPhone.receive())
        val (closed, error) = devices.events.disconnected.await()
        assertEquals(onComputer, closed)
        assertNull(error)
        assertFalse(onComputer.isOpen)
        assertFailsWith<IOException> { onComputer.sendText("too late") }
        assertTrue(devices.server.connections.isEmpty())
    }

    @Test
    fun framesSentBeforeClosingArrive() = twoDevices { devices ->
        devices.pair()
        val onPhone = devices.client.connect(devices.computerOnPhone)
        val onComputer = devices.events.connected.await()
        repeat(50) { onComputer.sendText("message $it") }
        onComputer.close()
        repeat(50) { assertEquals(Frame.Text("message $it"), onPhone.receive()) }
        assertNull(onPhone.receive())
    }

    @Test
    fun closingDoesNotWaitForAnEndThatKeepsTalking() = twoDevices { devices ->
        devices.pair()
        // A phone that never reads what it is told, never closes, and keeps sending
        val socket = Socket()
        socket.connect(devices.address, 2_000)
        socket.soTimeout = 5_000
        val (tls, key) = TlsChannel.handshake(socket, devices.phone.identity, null, server = false)
        val channel = ControlChannel(socket, tls, key)
        channel.send(
            Hello(SyncTransport.VERSION, SyncTransport.OLDEST_VERSION, "Phone", purpose = "CONNECT")
        )
        channel.expect<Hello>()
        val onComputer = devices.events.connected.await()
        val stopped = LinkedBlockingQueue<String>()
        daemon("test-talker") {
            val text = "still talking".toByteArray()
            try {
                while (true) {
                    synchronized(channel.output) {
                        channel.output.writeFrame(FrameKind.TEXT, text, 0, text.size)
                    }
                    Thread.sleep(10)
                }
            } catch (e: IOException) {
                stopped += "socket closed"
            }
        }
        assertEquals(Frame.Text("still talking"), onComputer.receive())

        val start = System.nanoTime()
        onComputer.close()
        // Over at once for the caller
        assertFalse(onComputer.isOpen)
        // And the socket is closed after the delay left to the other end, though it never stops
        assertEquals("socket closed", stopped.await())
        val waited = (System.nanoTime() - start) / 1_000_000
        assertTrue(waited < testTimings.closeMillis + 3_000, "closed after $waited ms")
        assertNull(devices.events.disconnected.await().second)
        socket.close()
    }

    @Test
    fun unknownDeviceIsRefused() = twoDevices { devices ->
        devices.pair()
        // A device that knows the key of the computer, but that the computer never paired with
        val stranger =
            SyncClient(
                newDevice("Stranger", DeviceKind.PHONE),
                MemoryPairedDeviceStore(),
                testTimings,
            )
        val refused =
            assertFailsWith<RefusedException> {
                stranger.connect(devices.computerOnPhone, devices.address)
            }
        assertEquals(Refusal.UNPAIRED, refused.refusal)
        assertEquals(Refusal.UNPAIRED, devices.events.refused.await())
        assertTrue(devices.events.connected.isEmpty())
    }

    @Test
    fun deviceThatBorrowsAnIdentityButNotItsKeyIsRefused() = twoDevices { devices ->
        devices.pair()
        // Same name as the paired phone, another key: the identity comes from the key
        val impostor =
            SyncClient(
                LocalDevice(newIdentity(), "Phone", DeviceKind.PHONE),
                MemoryPairedDeviceStore(),
                testTimings,
            )
        assertEquals(
            Refusal.UNPAIRED,
            assertFailsWith<RefusedException> {
                    impostor.connect(devices.computerOnPhone, devices.address)
                }
                .refusal,
        )
    }

    @Test
    fun deviceForgottenByTheComputerLosesItsChannelAndCannotComeBack() = twoDevices { devices ->
        devices.pair()
        val onPhone = devices.client.connect(devices.computerOnPhone)
        devices.events.connected.await()

        assertTrue(devices.computerDevices.remove(devices.phone.id))

        // The channel is closed, and the phone learns that it was forgotten
        assertNull(onPhone.receive())
        devices.events.disconnected.await()
        assertNull(devices.phoneDevices.get(devices.computer.id))
        val computer =
            PairedDevice.of(devices.computer.identity.publicKey, "Computer", DeviceKind.DESKTOP)
        val refused =
            assertFailsWith<RefusedException> { devices.client.connect(computer, devices.address) }
        assertEquals(Refusal.UNPAIRED, refused.refusal)
    }

    @Test
    fun deviceForgottenByThePhoneIsForgottenByTheComputerToo() = twoDevices { devices ->
        devices.pair()
        val computer = devices.computerOnPhone
        devices.client.forget(computer)
        assertTrue(devices.phoneDevices.all().isEmpty())
        // Told, and its answer read, before forget returns; on no channel for the app
        assertTrue(devices.computerDevices.all().isEmpty())
        assertNull(devices.events.connected.poll())
        assertFailsWith<RefusedException> { devices.client.connect(computer, devices.address) }
    }

    @Test
    fun aPhoneToldOnItsOpenChannelThatItWasForgottenSaysSo() = twoDevices { devices ->
        devices.pair()
        val told = LinkedBlockingQueue<PairedDevice>()
        devices.client.addForgottenListener { told += it }
        val onPhone = devices.client.connect(devices.computerOnPhone)
        devices.events.connected.await()

        assertTrue(devices.computerDevices.remove(devices.phone.id))

        assertEquals(devices.computer.id, told.await().id)
        assertNull(onPhone.receive())
        assertNull(devices.phoneDevices.get(devices.computer.id))
    }

    @Test
    fun aPhoneThatForgetsTheComputerIsNotToldThatItWasForgotten() = twoDevices { devices ->
        devices.pair()
        val told = LinkedBlockingQueue<PairedDevice>()
        devices.client.addForgottenListener { told += it }
        // The channel of the synchronisation, open while the user forgets the computer
        val onPhone = devices.client.connect(devices.computerOnPhone)
        devices.events.connected.await()

        devices.client.forget(devices.computerOnPhone)

        assertTrue(devices.computerDevices.all().isEmpty())
        // The computer closes the channel of a phone it has just forgotten, and says so there
        assertNull(onPhone.receive())
        assertNull(told.poll(300, TimeUnit.MILLISECONDS), "the user knows what they just did")
    }

    @Test
    fun whatIsKeptOfADeviceForgottenMeanwhileDoesNotBringItBack() {
        val devices = MemoryPairedDeviceStore()
        val computer = PairedDevice.of(newIdentity().publicKey, "Computer", DeviceKind.DESKTOP)
        devices.save(computer)
        assertTrue(devices.update(computer.id) { it.copy(name = "Laptop") })
        assertEquals("Laptop", devices.get(computer.id)?.name)

        assertTrue(devices.remove(computer.id))
        // The name it says, kept by a channel that was being opened: it stays forgotten
        assertFalse(devices.update(computer.id) { it.copy(name = "Laptop again") })
        assertEquals(emptyList(), devices.all())
    }

    @Test
    fun anotherDeviceAtTheAddressOfAPairedOneIsNotTrusted() = twoDevices { devices ->
        devices.pair()
        val impostorEvents = RecordingListener()
        val impostor =
            SyncServer(
                newDevice("Computer", DeviceKind.DESKTOP),
                MemoryPairedDeviceStore(
                    listOf(
                        PairedDevice.of(devices.phone.identity.publicKey, "Phone", DeviceKind.PHONE)
                    )
                ),
                impostorEvents,
                0,
                InetAddress.getLoopbackAddress(),
                testTimings,
            )
        impostor.start()
        try {
            assertFailsWith<WrongDeviceException> {
                devices.client.connect(
                    devices.computerOnPhone,
                    InetSocketAddress(InetAddress.getLoopbackAddress(), impostor.port),
                )
            }
            assertTrue(impostorEvents.connected.isEmpty())
            // The address of the real one is kept
            assertEquals(devices.server.port, devices.computerOnPhone.port)
        } finally {
            impostor.stop()
        }
    }

    @Test
    fun noCommonVersionIsRefused() {
        assertEquals(1, SyncTransport.agreeOnVersion(1, 1, 1, 1))
        assertEquals(2, SyncTransport.agreeOnVersion(3, 1, 2, 1))
        assertEquals(2, SyncTransport.agreeOnVersion(2, 2, 4, 1))
        assertNull(SyncTransport.agreeOnVersion(5, 3, 2, 1))
        assertNull(SyncTransport.agreeOnVersion(1, 1, 3, 2))

        // A device of a version to come, which doesn't speak this one any more
        twoDevices { devices ->
            devices.pair()
            Socket().use { socket ->
                socket.connect(devices.address, 2_000)
                socket.soTimeout = 5_000
                val (tls, key) =
                    TlsChannel.handshake(socket, devices.phone.identity, null, server = false)
                val channel = ControlChannel(socket, tls, key)
                channel.send(
                    Hello(
                        version = SyncTransport.VERSION + 2,
                        oldest = SyncTransport.VERSION + 1,
                        name = "Phone",
                        purpose = ChannelPurpose.CONNECT.name,
                    )
                )
                assertEquals(Refusal.VERSION, channel.expect<Hello>().refusalOrNull())
            }
            assertEquals(Refusal.VERSION, devices.events.refused.await())
        }
    }

    @Test
    fun aNewerDeviceThatStillSpeaksThisVersionIsAccepted() = twoDevices { devices ->
        devices.pair()
        Socket().use { socket ->
            socket.connect(devices.address, 2_000)
            socket.soTimeout = 5_000
            val (tls, key) =
                TlsChannel.handshake(socket, devices.phone.identity, null, server = false)
            val channel = ControlChannel(socket, tls, key)
            // A message with a property this version doesn't know
            val hello =
                """{"type":"hello","version":7,"oldest":1,"name":"Phone","kind":"WATCH",""" +
                    """"purpose":"CONNECT","later":{"a":1}}"""
            val bytes = hello.toByteArray()
            channel.output.writeFrame(FrameKind.CONTROL, bytes, 0, bytes.size)
            val answer = channel.expect<Hello>()
            assertNull(answer.refusalOrNull())
            assertEquals(SyncTransport.VERSION, answer.version)
            val onComputer = devices.events.connected.await()
            assertEquals(SyncTransport.VERSION, onComputer.version)
            // On the open channel, a message of the transport and a kind of frame that this
            // version doesn't know are left out, what follows is still read
            val later = """{"type":"something-new","value":1}""".toByteArray()
            channel.output.writeFrame(FrameKind.CONTROL, later, 0, later.size)
            channel.output.writeFrame(99, byteArrayOf(1, 2, 3), 0, 3)
            val text = "after".toByteArray()
            channel.output.writeFrame(FrameKind.TEXT, text, 0, text.size)
            assertEquals(Frame.Text("after"), onComputer.receive())
        }
    }

    @Test
    fun whatIsNotADeviceOfNotesIsDropped() = twoDevices { devices ->
        Socket().use { socket ->
            socket.connect(devices.address, 2_000)
            socket.getOutputStream().write("GET / HTTP/1.1\r\n\r\n".toByteArray())
            socket.getOutputStream().flush()
            socket.soTimeout = 5_000
            // Closed without a word that isn't TLS
            val answer =
                try {
                    socket.getInputStream().readBytes()
                } catch (_: IOException) {
                    ByteArray(0)
                }
            assertFalse(answer.toString(Charsets.ISO_8859_1).contains("hello"))
        }
        assertNotNull(devices.events.failed.await())
        assertTrue(devices.events.connected.isEmpty())
    }

    @Test
    fun aSilentDeviceIsLost() = twoDevices { devices ->
        devices.pair()
        // A phone whose network stops: it neither sends nor answers
        val socket = Socket()
        socket.connect(devices.address, 2_000)
        socket.soTimeout = 5_000
        val (tls, key) = TlsChannel.handshake(socket, devices.phone.identity, null, server = false)
        val channel = ControlChannel(socket, tls, key)
        channel.send(
            Hello(SyncTransport.VERSION, SyncTransport.OLDEST_VERSION, "Phone", purpose = "CONNECT")
        )
        channel.expect<Hello>()
        val onComputer = devices.events.connected.await()
        val start = System.nanoTime()
        assertFailsWith<IOException> { onComputer.receive() }
        val waited = (System.nanoTime() - start) / 1_000_000
        assertTrue(waited >= testTimings.idleMillis - 300, "lost after $waited ms")
        assertNotNull(devices.events.disconnected.await().second)
        socket.close()
    }

    /**
     * A phone made by hand, to behave as no [SyncConnection] would: its channel is open on the
     * computer ([RecordingListener.connected]). [receiveBuffer] small: what it doesn't read stays
     * with the sender.
     */
    private fun handMadePhone(devices: TwoDevices, receiveBuffer: Int? = null): ControlChannel {
        val socket = Socket()
        if (receiveBuffer != null) socket.receiveBufferSize = receiveBuffer
        socket.connect(devices.address, 2_000)
        socket.soTimeout = 10_000
        val (tls, key) = TlsChannel.handshake(socket, devices.phone.identity, null, server = false)
        val channel = ControlChannel(socket, tls, key)
        channel.send(
            Hello(SyncTransport.VERSION, SyncTransport.OLDEST_VERSION, "Phone", purpose = "CONNECT")
        )
        channel.expect<Hello>()
        return channel
    }

    /** Says "still there" on [channel] until it is closed, as a device that only receives does. */
    private fun keepSayingStillThere(channel: ControlChannel) =
        daemon("test-ping") {
            try {
                while (true) {
                    synchronized(channel.output) {
                        channel.output.writeFrame(FrameKind.PING, ByteArray(0), 0, 0)
                    }
                    Thread.sleep(testTimings.pingIntervalMillis)
                }
            } catch (_: IOException) {} catch (_: InterruptedException) {}
        }

    @Test
    fun aSlowDeviceIsNotLost() = twoDevices { devices ->
        devices.pair()
        // A phone on a slow network: a piece of a file takes longer to reach it than the delay
        // after which a silent device is lost, but it keeps coming
        val channel = handMadePhone(devices, receiveBuffer = 16 * 1024)
        val onComputer = devices.events.connected.await()
        keepSayingStillThere(channel)
        val content = Random(7).nextBytes(8 * 1024 * 1024)
        val sent = LinkedBlockingQueue<String>()
        daemon("test-send") {
            sent +=
                try {
                    onComputer.sendBytes(content)
                    "sent"
                } catch (e: IOException) {
                    "lost: ${e.message}"
                }
        }
        val start = System.nanoTime()
        val received = ByteArray(content.size)
        while (true) {
            val kind = channel.input.read()
            val length = channel.input.readInt()
            if (kind != FrameKind.BINARY) {
                // (a "still there" of the computer, sent before the file)
                channel.input.readFully(ByteArray(length))
                continue
            }
            assertEquals(content.size, length)
            var done = 0
            while (done < length) {
                val count = minOf(SLOW_PIECE_BYTES, length - done)
                channel.input.readFully(received, done, count)
                done += count
                Thread.sleep(SLOW_PAUSE_MILLIS)
            }
            break
        }
        val took = (System.nanoTime() - start) / 1_000_000
        assertEquals("sent", sent.await())
        assertContentEquals(content, received)
        assertTrue(onComputer.isOpen)
        // Else the test shows nothing
        assertTrue(took > testTimings.idleMillis * 2, "the frame took only $took ms")
        channel.abort()
    }

    @Test
    fun aDeviceThatStopsReadingIsLost() = twoDevices { devices ->
        devices.pair()
        // A phone that still says it is there, but doesn't read any more: who writes to it is
        // set free
        val channel = handMadePhone(devices, receiveBuffer = 16 * 1024)
        val onComputer = devices.events.connected.await()
        keepSayingStillThere(channel)
        val content = ByteArray(8 * 1024 * 1024)
        val start = System.nanoTime()
        val error = assertFailsWith<IOException> { repeat(8) { onComputer.sendBytes(content) } }
        val waited = (System.nanoTime() - start) / 1_000_000
        assertTrue(waited >= testTimings.idleMillis - 300, "lost after $waited ms")
        assertFalse(onComputer.isOpen)
        assertNotNull(devices.events.disconnected.await().second, error.message)
        channel.abort()
    }

    @Test
    fun anIdleChannelStaysOpen() = twoDevices { devices ->
        devices.pair()
        val onPhone = devices.client.connect(devices.computerOnPhone)
        val onComputer = devices.events.connected.await()
        // Longer than the delay after which a silent device is lost
        Thread.sleep(testTimings.idleMillis * 2L)
        assertTrue(onPhone.isOpen)
        assertTrue(onComputer.isOpen)
        onPhone.sendText("still there")
        assertEquals(Frame.Text("still there"), onComputer.receive())
        onPhone.close()
    }

    /**
     * Under load (a full run of the tests, the app running beside), a thread of the test could
     * stand still longer than the short delays of [testTimings]: the channel was then lost for
     * silence (1.5 s) or closed without its last frame (1 s), and the end that stops on purpose was
     * told an error. What is checked here is the order of the closing, not these delays: long ones.
     */
    @Test
    fun aChannelCutIsToldToBothEnds() =
        twoDevices(testTimings.copy(idleMillis = 30_000, closeMillis = 10_000)) { devices ->
            devices.pair()
            val onPhone = devices.client.connect(devices.computerOnPhone)
            devices.events.connected.await()
            val told = LinkedBlockingQueue<String>()
            onPhone.onClose { told += it?.message ?: "closed" }
            devices.server.stop()
            // stop() closes on purpose: no error
            assertNull(onPhone.receive())
            assertEquals("closed", told.await())
            // Told at once to a listener that comes late
            onPhone.onClose { told += "late" }
            assertEquals("late", told.await())
            assertFailsWith<IOException> { devices.client.connect(devices.computerOnPhone) }
        }

    @Test
    fun aNewChannelOfTheSameDeviceReplacesTheOldOne() = twoDevices { devices ->
        devices.pair()
        val first = devices.client.connect(devices.computerOnPhone)
        val firstOnComputer = devices.events.connected.await()
        val second = devices.client.connect(devices.computerOnPhone)
        val secondOnComputer = devices.events.connected.await()
        assertNull(first.receive())
        assertFalse(firstOnComputer.isOpen)
        assertEquals(listOf(secondOnComputer), devices.server.connections)
        second.sendText("new")
        assertEquals(Frame.Text("new"), secondOnComputer.receive())
        second.close()
    }

    @Test
    fun theNameOfADeviceFollowsWhatItSays() = twoDevices { devices ->
        devices.pair()
        val renamed =
            SyncClient(
                LocalDevice(devices.phone.identity, "New name", DeviceKind.PHONE),
                devices.phoneDevices,
                testTimings,
            )
        renamed.connect(devices.computerOnPhone).close()
        devices.events.connected.await()
        assertEquals("New name", devices.computerDevices.all().single().name)
    }

    @Test
    fun nobodyListening() {
        val port = ServerSocket(0).use { it.localPort }
        val client =
            SyncClient(newDevice("Phone", DeviceKind.PHONE), MemoryPairedDeviceStore(), testTimings)
        assertFailsWith<IOException> {
            client.pair(InetSocketAddress(InetAddress.getLoopbackAddress(), port))
        }
        assertFailsWith<IOException> { client.pair(InetSocketAddress("no-such-host.invalid", 1)) }
    }

    private companion object {
        /** The slow phone reads this much, then waits: 1.6 Mo a second at most. */
        const val SLOW_PIECE_BYTES = 64 * 1024
        const val SLOW_PAUSE_MILLIS = 40L
    }
}
