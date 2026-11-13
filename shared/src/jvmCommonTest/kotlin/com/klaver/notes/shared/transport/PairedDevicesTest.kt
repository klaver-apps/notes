package com.klaver.notes.shared.transport

import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The paired devices kept in a file ([FilePairedDeviceStore]). */
class PairedDevicesTest {
    private val dir: File = Files.createTempDirectory("notes-devices-test").toFile()
    private val file = File(dir, "devices.json")

    @AfterTest
    fun cleanUp() {
        file.setReadable(true)
        dir.deleteRecursively()
    }

    private fun device(name: String) =
        PairedDevice.of(newIdentity().publicKey, name, DeviceKind.DESKTOP, pairedAt = 1)

    @Test
    fun thePairedDevicesAreThereForANewStore() {
        val laptop = device("Laptop")
        val tower = device("Tower")
        FilePairedDeviceStore(file).apply {
            save(laptop)
            save(tower)
        }
        assertEquals(listOf(laptop, tower), FilePairedDeviceStore(file).all())
    }

    /**
     * Sous-étape 23 (revue 22, remarque 12): a file that could not be read gave an empty list, and
     * the next pairing wrote that list over the file: every other pairing was lost without a word.
     */
    @Test
    fun aFileThatCanNotBeReadNowIsNeverWrittenOver() {
        val laptop = device("Laptop")
        val tower = device("Tower")
        FilePairedDeviceStore(file).apply {
            save(laptop)
            save(tower)
        }
        val content = file.readText()
        assertTrue(file.setReadable(false))
        // (a user that reads any file, as root in a container, can't play this)
        if (file.canRead()) return

        val devices = FilePairedDeviceStore(file)
        assertEquals(emptyList(), devices.all())
        assertFailsWith<IOException> { devices.save(device("Phone")) }

        assertTrue(file.setReadable(true))
        assertEquals(content, file.readText(), "the file is as it was")
        // Read again as soon as it can be
        assertEquals(listOf(laptop, tower), devices.all())
        val phone = device("Phone")
        devices.save(phone)
        assertEquals(listOf(laptop, tower, phone), FilePairedDeviceStore(file).all())
    }

    /** Sous-étape 23 (revue 22, remarque 8): when a device was forgotten is kept, for a time. */
    @Test
    fun aDeviceForgottenIsRememberedAsSuchUntilItIsPairedAgain() {
        var now = 1_000L
        val devices = FilePairedDeviceStore(file) { now }
        val laptop = device("Laptop")
        devices.save(laptop)
        assertEquals(emptyMap(), devices.forgotten())

        now = 5_000
        assertTrue(devices.remove(laptop.id))
        assertEquals(mapOf(laptop.id to 5_000L), devices.forgotten())
        // Kept with the file
        assertEquals(mapOf(laptop.id to 5_000L), FilePairedDeviceStore(file).forgotten())
        // Never noted twice, never for a device that is paired
        devices.markForgotten(laptop.id, 9_000)
        assertEquals(mapOf(laptop.id to 5_000L), devices.forgotten())

        devices.save(laptop)
        assertEquals(emptyMap(), devices.forgotten())
        devices.markForgotten(laptop.id, 9_000)
        assertEquals(emptyMap(), FilePairedDeviceStore(file).forgotten())
    }

    @Test
    fun whatIsKeptForAForgottenDeviceExpiresAfterThreeMonths() {
        var now = 1_000L
        val devices = MemoryPairedDeviceStore { now }
        val laptop = device("Laptop")
        val tower = device("Tower")
        devices.save(laptop)
        devices.save(tower)
        devices.remove(tower.id)
        val day = 24 * 60 * 60 * 1000L
        // Something is kept for both, and for a device of before that the list never knew
        val kept = listOf(laptop.id, tower.id, "old")

        now += 89 * day
        assertEquals(emptyList(), devices.expiredForgotten(kept, now))
        // The one the list didn't know is forgotten from now on
        assertEquals(setOf(tower.id, "old"), devices.forgotten().keys)

        now += 2 * day
        assertEquals(listOf(tower.id), devices.expiredForgotten(kept, now))
        now += 89 * day
        assertEquals(listOf(tower.id, "old"), devices.expiredForgotten(kept, now))
        // Nothing kept any more for them: they are not remembered at all; never a paired device
        assertEquals(emptyList(), devices.expiredForgotten(listOf(laptop.id), now))
        assertEquals(emptyMap(), devices.forgotten())
        assertEquals(listOf(laptop), devices.all())
    }

    @Test
    fun aFileThatIsNotAListOfDevicesIsKeptBeside() {
        file.writeText("not a list of devices")
        val devices = FilePairedDeviceStore(file)
        assertEquals(emptyList(), devices.all())
        assertEquals("not a list of devices", File(dir, "devices.json.unreadable").readText())
        // Pairing again is safe, and possible
        val laptop = device("Laptop")
        devices.save(laptop)
        assertEquals(listOf(laptop), FilePairedDeviceStore(file).all())
    }
}
