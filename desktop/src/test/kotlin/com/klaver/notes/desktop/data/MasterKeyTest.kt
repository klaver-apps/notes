package com.klaver.notes.desktop.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterKeyTest {
    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun hkdfGivesTheValuesOfItsSpecification() {
        // RFC 5869, appendix A, test cases 1 and 3
        assertArrayEquals(
            hex(
                "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf" +
                    "34007208d5b887185865"
            ),
            hkdfSha256(
                key = hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
                salt = hex("000102030405060708090a0b0c"),
                info = hex("f0f1f2f3f4f5f6f7f8f9"),
                length = 42,
            ),
        )
        assertArrayEquals(
            hex(
                "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d" +
                    "9d201395faa4b61a96c8"
            ),
            hkdfSha256(
                key = hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
                salt = ByteArray(0),
                info = ByteArray(0),
                length = 42,
            ),
        )
    }

    @Test
    fun eachUseHasItsOwnKeyAlwaysTheSame() {
        val key = MasterKey(TEST_KEY)
        val derived =
            listOf(
                key.databaseKey(),
                key.attachmentsKey(),
                String(key.identityPassword()).toByteArray(),
            )
        assertEquals(32, key.databaseKey().size)
        assertEquals(32, key.attachmentsKey().size)
        assertEquals(43, key.identityPassword().size)
        for (one in derived) {
            assertFalse(one.contentEquals(TEST_KEY))
            assertEquals(1, derived.count { it.contentEquals(one) })
        }
        assertArrayEquals(key.databaseKey(), MasterKey(TEST_KEY).databaseKey())
        assertArrayEquals(
            String(key.identityPassword()).toByteArray(),
            String(MasterKey(TEST_KEY).identityPassword()).toByteArray(),
        )
        assertFalse(key.databaseKey().contentEquals(MasterKey.generate().databaseKey()))
    }

    @Test
    fun aKeyIs32BytesAndNeverShowsInAText() {
        assertThrows(IllegalArgumentException::class.java) { MasterKey(ByteArray(16)) }
        val one = MasterKey.generate()
        val other = MasterKey.generate()
        assertNotEquals(one, other)
        assertEquals(one, MasterKey(one.encoded()))
        assertEquals("MasterKey", one.toString())
        assertTrue(one.encoded().size == MasterKey.SIZE)
    }
}
