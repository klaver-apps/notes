package com.klaver.notes.shared.transport

import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Defect shown by the third review (sous-étape 24, `archive/app-linux-synchro/24-rapport-revue.md`,
 * anomaly 2), corrected by the sous-étape 25: each test failed on the code reviewed.
 *
 * The list of the paired devices of the computer (`devices.json`) can't be read when the app starts
 * (rights, a failure of the disk). It is never written over (sous-étape 23), but it is empty
 * meanwhile: the computer used to answer "not paired" to its phone, which then removed the computer
 * and told the user it had been forgotten, while the computer still had the phone in its file.
 *
 * (The file is made unreadable by its rights: not to be run as `root`.)
 */
class TransportReview24Test {

    private val folder = Files.createTempDirectory("review24").toFile()
    private val file = File(folder, "devices.json")
    private val computer = newDevice("Computer", DeviceKind.DESKTOP)
    private val phone = newDevice("Phone", DeviceKind.PHONE)
    private val events = RecordingListener()
    private var server: SyncServer? = null

    @AfterTest
    fun cleanUp() {
        server?.stop()
        readable(true)
        folder.deleteRecursively()
    }

    private fun readable(readable: Boolean) {
        if (!file.exists()) return
        val rights = if (readable) "rw-------" else "---------"
        Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString(rights))
    }

    /** The computer has the phone in its list, which can't be read when the app starts. */
    private fun computerWithAListItCanNotRead(): SyncServer {
        FilePairedDeviceStore(file)
            .save(PairedDevice.of(phone.identity.publicKey, "Phone", DeviceKind.PHONE))
        readable(false)
        val unreadable = FilePairedDeviceStore(file)
        assertFalse(unreadable.canBeRead(), "the list can't be read")
        return SyncServer(
                computer,
                unreadable,
                events,
                0,
                InetAddress.getLoopbackAddress(),
                testTimings,
            )
            .also {
                it.start()
                server = it
            }
    }

    private fun phoneDevices(server: SyncServer) =
        MemoryPairedDeviceStore(
            listOf(
                PairedDevice.of(computer.identity.publicKey, "Computer", DeviceKind.DESKTOP)
                    .copy(host = "127.0.0.1", port = server.port)
            )
        )

    @Test
    fun aPhoneIsNotToldItWasForgottenWhileTheListOfTheComputerCanNotBeRead() {
        val server = computerWithAListItCanNotRead()
        val phoneDevices = phoneDevices(server)
        val client = SyncClient(phone, phoneDevices, testTimings)

        val refused =
            assertFailsWith<RefusedException> {
                client.connect(phoneDevices.all().single()).close()
            }
        // Not "you are not paired with me", which makes the phone remove the computer
        // (SyncManager.refused, DevicesViewModel.forgottenBy): the phone tries again later
        assertEquals(Refusal.UNAVAILABLE, refused.refusal)
        assertEquals(Refusal.UNAVAILABLE, events.refused.await())

        // The file can be read again: the phone is known, as before
        readable(true)
        client.connect(phoneDevices.all().single()).use { it.ping() }
        assertEquals(phone.id, events.connected.await().peer.id)
    }

    /**
     * The same answer on the channel made to forget: the phone forgets the computer anyway (as when
     * the computer is off), but the computer doesn't say "forgotten already" of a phone it keeps.
     */
    @Test
    fun aPhoneThatForgetsIsNotToldItWasForgottenAlreadyWhileTheListCanNotBeRead() {
        val server = computerWithAListItCanNotRead()
        val phoneDevices = phoneDevices(server)
        val client = SyncClient(phone, phoneDevices, testTimings)

        client.forget(phoneDevices.all().single())

        assertEquals(Refusal.UNAVAILABLE, events.refused.await())
        assertEquals(emptyList(), phoneDevices.all())
        readable(true)
        assertTrue(
            FilePairedDeviceStore(file).all().any { it.id == phone.id },
            "the computer keeps the phone: nothing was written",
        )
    }

    /**
     * Remark 8 of the report: the phone forgets the computer, which can't write its list (disk
     * full, rights of the folder). The computer says so instead of cutting the channel without a
     * word.
     */
    @Test
    fun aComputerThatCanNotWriteItsListSaysSoToThePhoneThatForgetsIt() {
        val devices =
            object : MemoryPairedDeviceStore() {
                var fails = false

                override fun persist(kept: Kept) {
                    if (fails) throw java.io.IOException("No space left on device")
                }
            }
        devices.save(PairedDevice.of(phone.identity.publicKey, "Phone", DeviceKind.PHONE))
        devices.fails = true
        val server =
            SyncServer(computer, devices, events, 0, InetAddress.getLoopbackAddress(), testTimings)
                .also {
                    it.start()
                    this.server = it
                }
        val phoneDevices = phoneDevices(server)

        SyncClient(phone, phoneDevices, testTimings).forget(phoneDevices.all().single())

        assertEquals(Refusal.UNAVAILABLE, events.refused.await())
        assertTrue(events.failed.isEmpty(), "told as a refusal, not as a channel that failed")
        assertEquals(emptyList(), phoneDevices.all())
    }
}
