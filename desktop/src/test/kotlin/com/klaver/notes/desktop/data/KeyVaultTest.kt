package com.klaver.notes.desktop.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the key of the data is kept, and what happens when it can't be had. */
class KeyVaultTest {
    private val dir: File = Files.createTempDirectory("notes-key-test").toFile()

    @After fun cleanUp() = check(dir.deleteRecursively())

    /** A wallet in memory. */
    private class Wallet {
        val entries = HashMap<String, ByteArray>()
        var reachable = true
        var keepsWhatIsWritten = true

        fun store(entry: String) =
            object : SecretStore {
                override fun read(): ByteArray? {
                    if (!reachable) throw IOException("wallet closed")
                    return entries[entry]
                }

                override fun write(secret: ByteArray) {
                    if (!reachable) throw IOException("wallet closed")
                    if (keepsWhatIsWritten) entries[entry] = secret
                }

                override fun delete() {
                    entries.remove(entry)
                }
            }
    }

    private val wallet = Wallet()

    private fun vault(
        preference: KeyStorePreference = KeyStorePreference.AUTO,
        userDataDir: Boolean = false,
        walletAvailable: Boolean = true,
    ) =
        KeyVault(
            dir,
            preference,
            isUserDataDir = userDataDir,
            walletAvailable = { walletAvailable },
            walletStore = wallet::store,
        )

    private val keyFile = File(dir, "master.key")
    private val descriptor = File(dir, "key.json")

    @Test
    fun aDataFolderOfATrialKeepsItsKeyInAFileOfItsOwner() {
        val opened = vault().open(hasData = false)

        assertTrue(opened.created)
        assertEquals(KeyPlace.FILE, opened.place)
        assertNull(opened.walletFailure)
        // The wallet of the user is not touched by a trial
        assertTrue(wallet.entries.isEmpty())
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(keyFile.toPath()),
        )
        assertEquals("{\"version\":1,\"store\":\"file\"}\n", descriptor.readText())
        // The key is not in the file that says where it is
        assertFalse(keyFile.readText().trim() in descriptor.readText())

        val again = vault().open(hasData = true)
        assertFalse(again.created)
        assertEquals(opened.key, again.key)
        assertEquals(KeyPlace.FILE, again.place)
    }

    @Test
    fun theDataFolderOfTheUserKeepsItsKeyInTheWallet() {
        val opened = vault(userDataDir = true).open(hasData = false)

        assertTrue(opened.created)
        assertEquals(KeyPlace.WALLET, opened.place)
        assertFalse(keyFile.exists())
        val entry = wallet.entries.keys.single()
        assertTrue(entry, entry.matches(Regex("master-key-[0-9a-f]{16}")))
        assertArrayEquals(opened.key.encoded(), wallet.entries[entry])
        assertTrue(entry in descriptor.readText())
        assertTrue("\"store\":\"kwallet\"" in descriptor.readText())

        // Read again where it was put, whatever is asked now
        val again = vault(KeyStorePreference.FILE).open(hasData = true)
        assertEquals(opened.key, again.key)
        assertEquals(KeyPlace.WALLET, again.place)
        assertFalse(keyFile.exists())
    }

    @Test
    fun withoutAWalletTheKeyOfTheUserGoesToAFile() {
        val opened = vault(userDataDir = true, walletAvailable = false).open(hasData = false)
        assertEquals(KeyPlace.FILE, opened.place)
        assertNull(opened.walletFailure)
        assertTrue(keyFile.isFile)
    }

    @Test
    fun aWalletThatDoesNotKeepTheKeyIsGivenUpForAFile() {
        // Nothing is encrypted with a key that the wallet would not give back
        for (broken in
            listOf<(Wallet) -> Unit>({ it.keepsWhatIsWritten = false }, { it.reachable = false })) {
            dir.listFiles()!!.forEach { it.delete() }
            val wallet =
                this.wallet.also {
                    it.reachable = true
                    it.keepsWhatIsWritten = true
                }
            broken(wallet)

            val opened = vault(userDataDir = true).open(hasData = false)

            assertEquals(KeyPlace.FILE, opened.place)
            assertNotNull(opened.walletFailure)
            assertTrue(wallet.entries.isEmpty())
            assertEquals(opened.key, vault(userDataDir = true).open(hasData = true).key)
        }
    }

    @Test
    fun theWalletAskedForIsTheWalletOrNothing() {
        // Asked for explicitly: used even for a data folder of a trial
        val opened = vault(KeyStorePreference.WALLET).open(hasData = false)
        assertEquals(KeyPlace.WALLET, opened.place)

        File(dir, "key.json").delete()
        wallet.reachable = false
        assertThrows(KeyUnavailableException::class.java) {
            vault(KeyStorePreference.WALLET).open(hasData = false)
        }
        assertFalse(keyFile.exists())
        assertFalse(descriptor.exists())
    }

    @Test
    fun aWalletThatIsClosedIsNotAKeyThatIsLost() {
        val opened = vault(userDataDir = true).open(hasData = false)
        wallet.reachable = false

        val failure =
            assertThrows(KeyUnavailableException::class.java) {
                vault(userDataDir = true).open(hasData = true)
            }

        assertFalse(failure is KeyLostException)
        // Never another key in another place while the first one may come back
        assertFalse(keyFile.exists())
        wallet.reachable = true
        assertEquals(opened.key, vault(userDataDir = true).open(hasData = true).key)
    }

    @Test
    fun aKeyThatIsGoneWhileThereIsDataIsToldAndNothingIsMade() {
        val opened = vault().open(hasData = false)
        val saved = keyFile.readBytes()
        keyFile.delete()

        assertThrows(KeyLostException::class.java) { vault().open(hasData = true) }
        assertFalse(keyFile.exists())

        // Without the file that says where the key is, the same
        keyFile.writeBytes(saved)
        val savedDescriptor = descriptor.readBytes()
        descriptor.delete()
        assertThrows(KeyLostException::class.java) { vault().open(hasData = true) }
        assertArrayEquals(saved, keyFile.readBytes())

        descriptor.writeBytes(savedDescriptor)
        assertEquals(opened.key, vault().open(hasData = true).key)
    }

    @Test
    fun aKeyThatIsGoneBeforeAnythingWasEncryptedIsMadeAgain() {
        val first = vault(userDataDir = true).open(hasData = false)
        wallet.entries.clear()

        val second = vault(userDataDir = true).open(hasData = false)

        assertTrue(second.created)
        assertEquals(KeyPlace.WALLET, second.place)
        assertNotEquals(first.key, second.key)
        assertArrayEquals(second.key.encoded(), wallet.entries.values.single())
    }

    @Test
    fun whatCanNotBeUnderstoodIsNeverReplaced() {
        vault().open(hasData = false)
        val key = keyFile.readText()

        keyFile.writeText("not a key")
        assertThrows(KeyUnavailableException::class.java) { vault().open(hasData = true) }
        assertEquals("not a key", keyFile.readText())
        keyFile.writeText("QUJD\n") // Base64, but of three bytes
        assertThrows(KeyUnavailableException::class.java) { vault().open(hasData = false) }

        keyFile.writeText(key)
        for (content in
            listOf(
                "not json",
                "{}",
                "{\"store\":\"vault-of-the-future\"}",
                "{\"store\":\"kwallet\"}",
            )) {
            descriptor.writeText(content)
            assertThrows(content, KeyUnavailableException::class.java) {
                vault().open(hasData = false)
            }
            assertEquals(content, descriptor.readText())
        }
        assertEquals(key, keyFile.readText())
    }

    @Test
    fun theChoiceIsReadFromItsName() {
        assertEquals(KeyStorePreference.AUTO, KeyStorePreference.parse("auto"))
        assertEquals(KeyStorePreference.WALLET, KeyStorePreference.parse(" Wallet "))
        assertEquals(KeyStorePreference.FILE, KeyStorePreference.parse("FILE"))
        assertThrows(IllegalArgumentException::class.java) { KeyStorePreference.parse("keyring") }
    }

    @Test
    fun aSecretInAFileIsWrittenReadAndForgotten() {
        val store = FileSecretStore(File(dir, "deep/er/secret"))
        assertNull(store.read())
        store.write(byteArrayOf(1, 2, 3))
        store.write(byteArrayOf(4, 5))
        assertArrayEquals(byteArrayOf(4, 5), store.read())
        assertEquals(listOf("secret"), File(dir, "deep/er").list()!!.toList())
        store.delete()
        assertNull(store.read())
    }

    /**
     * The wallet didn't answer at the first launch (review of the sous-étape 20, anomaly 7): the
     * key of the data folder of the user went to a file, and stayed there for good. It is moved to
     * the wallet at the first launch where the wallet answers, without losing it.
     */
    @Test
    fun theKeyOfTheUserPutInAFileForWantOfAWalletGoesToTheWalletOnceItAnswers() {
        val first = vault(userDataDir = true, walletAvailable = false).open(hasData = false)
        assertEquals(KeyPlace.FILE, first.place)
        assertTrue(keyFile.isFile)

        // Still no wallet: still the file
        val noWallet = vault(userDataDir = true, walletAvailable = false).open(hasData = true)
        assertEquals(KeyPlace.FILE, noWallet.place)
        assertEquals(first.key, noWallet.key)

        // A wallet that doesn't keep what is written: nothing moves, nothing is lost
        wallet.keepsWhatIsWritten = false
        val broken = vault(userDataDir = true).open(hasData = true)
        assertEquals(KeyPlace.FILE, broken.place)
        assertEquals(first.key, broken.key)
        assertTrue(keyFile.isFile)
        assertTrue("\"store\":\"file\"" in descriptor.readText())
        wallet.keepsWhatIsWritten = true

        assertEquals(KeyStatus(KeyPlace.FILE, movedFromFile = false), KeyVault.status(dir))
        val moved = vault(userDataDir = true).open(hasData = true)
        assertTrue(moved.movedToWallet)
        // Kept with the place of the key: the settings say it, at this launch and the next ones
        assertEquals(KeyStatus(KeyPlace.WALLET, movedFromFile = true), KeyVault.status(dir))
        assertFalse(moved.created)
        assertEquals(KeyPlace.WALLET, moved.place)
        assertEquals(first.key, moved.key)
        assertArrayEquals(first.key.encoded(), wallet.entries.values.single())
        assertFalse(keyFile.exists())
        assertTrue("\"store\":\"kwallet\"" in descriptor.readText())

        val again = vault(userDataDir = true).open(hasData = true)
        assertFalse(again.movedToWallet)
        assertEquals(KeyStatus(KeyPlace.WALLET, movedFromFile = true), KeyVault.status(dir))
        assertEquals(KeyPlace.WALLET, again.place)
        assertEquals(first.key, again.key)
    }

    @Test
    fun aKeyPutInAFileOnPurposeOrForATrialStaysThere() {
        // Asked for (--key-store file): never moved
        val chosen = vault(KeyStorePreference.FILE, userDataDir = true).open(hasData = false)
        assertEquals(KeyPlace.FILE, chosen.place)
        assertEquals(KeyPlace.FILE, vault(userDataDir = true).open(hasData = true).place)
        assertTrue(keyFile.isFile)
        assertTrue(wallet.entries.isEmpty())

        // A trial: the wallet of the user is never filled
        dir.listFiles()!!.forEach { it.delete() }
        vault(walletAvailable = false).open(hasData = false)
        assertEquals(KeyPlace.FILE, vault().open(hasData = true).place)
        assertTrue(wallet.entries.isEmpty())
    }
}
