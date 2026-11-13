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
