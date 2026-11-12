package com.klaver.notes.shared.transport

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.Date
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceIdentityTest {
    private val folder: File = Files.createTempDirectory("notes-identity-test").toFile()

    @AfterTest fun cleanUp() = check(folder.deleteRecursively())

    @Test
    fun certificateIsReadByThePlatformAndSignedByItsOwnKey() {
        val keyPair = SelfSignedCertificate.generateKeyPair()
        val certificate: X509Certificate =
            SelfSignedCertificate.generate(
                keyPair,
                "Notes é",
                Instant.parse("2026-11-11T10:00:00Z"),
            )

        certificate.verify(keyPair.public)
        assertEquals(3, certificate.version)
        assertEquals("CN=Notes é", certificate.subjectX500Principal.name)
        assertEquals(certificate.subjectX500Principal, certificate.issuerX500Principal)
        assertEquals("SHA256withECDSA", certificate.sigAlgName)
        assertContentEquals(keyPair.public.encoded, certificate.publicKey.encoded)
        assertEquals(Date.from(Instant.parse("2026-11-10T10:00:00Z")), certificate.notBefore)
        assertEquals(Date.from(Instant.parse("9999-12-31T23:59:59Z")), certificate.notAfter)
        assertTrue(certificate.serialNumber.signum() > 0)
        // Written the same when read and written again
        assertContentEquals(
            certificate.encoded,
            SelfSignedCertificate.parse(certificate.encoded).encoded,
        )
        // A key that isn't the one of the certificate
        assertFailsWith<java.security.SignatureException> {
            certificate.verify(SelfSignedCertificate.generateKeyPair().public)
        }
        // After 2049 the dates are written with four digits for the year
        val later =
            SelfSignedCertificate.generate(keyPair, "Notes", Instant.parse("2051-03-04T05:06:07Z"))
        assertEquals(Date.from(Instant.parse("2051-03-03T05:06:07Z")), later.notBefore)
    }

    @Test
    fun identityComesFromTheKey() {
        val one = newIdentity()
        val other = newIdentity()
        assertTrue(one.id.matches(Regex("[0-9a-f]{32}")), one.id)
        assertNotEquals(one.id, other.id)
        assertEquals(one.id, deviceIdOf(one.publicKey))
        // The certificate can be made again, the identity stays
        val again =
            SelfSignedCertificate.generate(
                java.security.KeyPair(one.publicKey, one.privateKey),
                "Another name",
            )
        assertEquals(one.id, DeviceIdentity(one.privateKey, again).id)
    }

    @Test
    fun identityIsCreatedOnceAndKeptInAFileOfItsOwner() {
        val file = File(folder, "sync/identity.p12")
        val created = Pkcs12IdentityStore(file).loadOrCreate()
        assertTrue(file.isFile)
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file.toPath()),
        )
        val loaded = Pkcs12IdentityStore(file).loadOrCreate()
        assertEquals(created.id, loaded.id)
        assertContentEquals(created.certificate.encoded, loaded.certificate.encoded)
        assertContentEquals(created.privateKey.encoded, loaded.privateKey.encoded)
        assertEquals("CN=Notes ${created.id}", created.certificate.subjectX500Principal.name)

        file.writeText("not a key store")
        assertFailsWith<java.io.IOException> { Pkcs12IdentityStore(file).loadOrCreate() }
    }

    @Test
    fun identityFileCanBeClosedByAPassword() {
        val file = File(folder, "sync/identity.p12")
        val password = "a password derived from another key".toCharArray()
        // Written first without a password of its own: the rights of the file only
        val created = Pkcs12IdentityStore(file).loadOrCreate()

        // Read with a password: the same identity, and the file is now closed by it
        val closed = Pkcs12IdentityStore(file, password).loadOrCreate()
        assertEquals(created.id, closed.id)
        assertContentEquals(created.privateKey.encoded, closed.privateKey.encoded)
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file.toPath()),
        )
        assertFailsWith<java.io.IOException> { Pkcs12IdentityStore(file).loadOrCreate() }
        assertFailsWith<java.io.IOException> {
            Pkcs12IdentityStore(file, "another password".toCharArray()).loadOrCreate()
        }
        // A failed reading neither changes the file nor makes another identity
        assertEquals(created.id, Pkcs12IdentityStore(file, password).loadOrCreate().id)

        // Created with a password from the start
        val other = File(folder, "other.p12")
        val made = Pkcs12IdentityStore(other, password).loadOrCreate()
        assertNotEquals(created.id, made.id)
        assertEquals(made.id, Pkcs12IdentityStore(other, password).loadOrCreate().id)
        assertFailsWith<java.io.IOException> { Pkcs12IdentityStore(other).loadOrCreate() }
    }

    @Test
    fun pairedDevicesAreKeptInAFile() {
        val file = File(folder, "sync/devices.json")
        val store = FilePairedDeviceStore(file)
        assertTrue(store.all().isEmpty())
        val changes = ArrayList<List<String>>()
        store.addListener { devices -> changes += devices.map { it.name } }

        val phone = PairedDevice.of(newIdentity().publicKey, "Phone", DeviceKind.PHONE, 1000)
        val tablet = PairedDevice.of(newIdentity().publicKey, "Tablet", DeviceKind.PHONE, 2000)
        store.save(phone)
        store.save(tablet)
        store.save(phone.copy(name = "Renamed", host = "192.168.1.2", port = 47231))
        // Saving what is already there is not a change
        store.save(tablet)
        assertEquals(
            listOf(listOf("Phone"), listOf("Phone", "Tablet"), listOf("Renamed", "Tablet")),
            changes,
        )
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file.toPath()),
        )

        val reopened = FilePairedDeviceStore(file)
        assertEquals(store.all(), reopened.all())
        assertEquals("192.168.1.2", reopened.get(phone.id)?.host)
        assertTrue(reopened.remove(tablet.id))
        assertTrue(!reopened.remove(tablet.id))
        assertNull(FilePairedDeviceStore(file).get(tablet.id))
        assertEquals(listOf(phone.id), FilePairedDeviceStore(file).all().map { it.id })
    }

    @Test
    fun pairedDevicesOfANewerVersionAreStillRead() {
        val file = File(folder, "devices.json")
        val key = PairedDevice.of(newIdentity().publicKey, "x", DeviceKind.PHONE).publicKey
        file.writeText(
            """{"version":2,"later":true,"devices":[{"id":"abc","name":"Watch","kind":"WATCH",""" +
                """"publicKey":"$key","more":[1,2]}]}"""
        )
        val device = FilePairedDeviceStore(file).all().single()
        assertEquals("Watch", device.name)
        assertEquals(DeviceKind.DESKTOP, device.kind)
    }

    @Test
    fun unreadableListOfPairedDevicesStartsEmptyAndIsKeptBeside() {
        val file = File(folder, "devices.json")
        file.writeText("{ not json")
        val store = FilePairedDeviceStore(file)
        assertTrue(store.all().isEmpty())
        assertEquals("{ not json", File(folder, "devices.json.unreadable").readText())
        store.save(PairedDevice.of(newIdentity().publicKey, "Phone", DeviceKind.PHONE))
        assertEquals(1, FilePairedDeviceStore(file).all().size)
    }

    @Test
    fun aPairedDeviceIsKnownByItsWholeKey() {
        val identity = newIdentity()
        val device = PairedDevice.of(identity.publicKey, "Phone", DeviceKind.PHONE)
        assertEquals(identity.id, device.id)
        assertTrue(device.hasKey(identity.publicKey))
        assertTrue(!device.hasKey(newIdentity().publicKey))
        assertContentEquals(identity.publicKey.encoded, device.key().encoded)
        assertTrue(!device.copy(publicKey = "not base64 !").hasKey(identity.publicKey))
        assertFailsWith<java.io.IOException> { device.copy(publicKey = "AAAA").key() }
    }
}
