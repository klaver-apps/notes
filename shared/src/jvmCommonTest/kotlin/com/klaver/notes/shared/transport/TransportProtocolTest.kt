package com.klaver.notes.shared.transport

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransportProtocolTest {
    @Test
    fun framesAreWrittenWithTheirKindAndLength() {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        out.writeFrame(FrameKind.TEXT, "héllo".toByteArray(), 0, 6)
        out.writeFrame(FrameKind.BINARY, byteArrayOf(9, 8, 7, 6), 1, 2)
        out.writeFrame(FrameKind.CLOSE, ByteArray(0), 0, 0)
        assertContentEquals(
            byteArrayOf(1, 0, 0, 0, 6) +
                "héllo".toByteArray() +
                byteArrayOf(2, 0, 0, 0, 2, 8, 7, 5, 0, 0, 0, 0),
            bytes.toByteArray(),
        )

        val input = DataInputStream(ByteArrayInputStream(bytes.toByteArray()))
        val text = input.readFrame()!!
        assertEquals(FrameKind.TEXT, text.kind)
        assertEquals("héllo", text.content.toString(Charsets.UTF_8))
        assertContentEquals(byteArrayOf(8, 7), input.readFrame()!!.content)
        assertEquals(FrameKind.CLOSE, input.readFrame()!!.kind)
        assertNull(input.readFrame())
    }

    @Test
    fun framesTooLongOrCutAreRefused() {
        fun input(vararg bytes: Int) =
            DataInputStream(ByteArrayInputStream(bytes.map { it.toByte() }.toByteArray()))
        // 16 MiB + 1
        assertFailsWith<ProtocolException> { input(1, 1, 0, 0, 1).readFrame() }
        assertFailsWith<ProtocolException> { input(1, 0xFF, 0xFF, 0xFF, 0xFF).readFrame() }
        assertFailsWith<ProtocolException> {
            input(0, 0, 0, 0, 9, 1, 2, 3, 4, 5, 6, 7, 8, 9).readFrame(8)
        }
        assertFailsWith<EOFException> { input(1, 0, 0).readFrame() }
        assertFailsWith<EOFException> { input(1, 0, 0, 0, 4, 1, 2).readFrame() }
        assertFailsWith<IllegalArgumentException> {
            DataOutputStream(ByteArrayOutputStream())
                .writeFrame(1, ByteArray(0), 0, SyncTransport.MAX_FRAME_BYTES + 1)
        }
    }

    @Test
    fun messagesOfTheTransportAreJsonThatToleratesWhatIsAdded() {
        val hello = Hello(2, 1, "Pixel 7", DeviceKind.PHONE, purpose = "PAIR")
        val text = ControlMessage.encode(hello).toString(Charsets.UTF_8)
        assertEquals(
            """{"type":"hello","version":2,"oldest":1,"name":"Pixel 7","kind":"PHONE","purpose":"PAIR"}""",
            text,
        )
        assertEquals(hello, ControlMessage.decode(text.toByteArray()))
        assertEquals(ChannelPurpose.PAIR, hello.purposeOrNull())
        assertNull(hello.refusalOrNull())

        val later =
            ControlMessage.decode(
                """{"type":"hello","version":9,"oldest":1,"name":"x","purpose":"TELEPORT","refused":"NEW_REASON","extra":1}"""
                    .toByteArray()
            )
        assertIs<Hello>(later)
        assertNull(later.purposeOrNull())
        assertEquals(Refusal.OTHER, later.refusalOrNull())

        assertEquals(Unpair, ControlMessage.decode("""{"type":"unpair"}""".toByteArray()))
        assertEquals(
            PairConfirm(true),
            ControlMessage.decode("""{"type":"pair-confirm","accepted":true}""".toByteArray()),
        )
        for (unreadable in
            listOf("", "{", "[]", """{"type":"unknown"}""", """{"type":"hello"}""")) {
            assertFailsWith<ProtocolException>(unreadable) {
                ControlMessage.decode(unreadable.toByteArray())
            }
        }
    }

    @Test
    fun pairingCodeDependsOnBothKeysAndBothNumbers() {
        val asking = newIdentity().publicKey
        val listening = newIdentity().publicKey
        val a = ByteArray(PairingCode.NONCE_BYTES) { 1 }
        val b = ByteArray(PairingCode.NONCE_BYTES) { 2 }
        val code = PairingCode.code(asking, listening, a, b)
        assertTrue(code.matches(Regex("[0-9]{6}")), code)
        assertEquals(code, PairingCode.code(asking, listening, a, b))
        val others =
            listOf(
                PairingCode.code(listening, asking, a, b),
                PairingCode.code(newIdentity().publicKey, listening, a, b),
                PairingCode.code(asking, newIdentity().publicKey, a, b),
                PairingCode.code(asking, listening, b, a),
                PairingCode.code(asking, listening, ByteArray(PairingCode.NONCE_BYTES) { 3 }, b),
                PairingCode.code(asking, listening, a, ByteArray(PairingCode.NONCE_BYTES) { 3 }),
            )
        // One chance in a million each to be equal by luck
        assertTrue(others.count { it == code } <= 1, "$code $others")

        val commitment = PairingCode.commitment(a, asking, listening)
        assertEquals(32, commitment.size)
        assertContentEquals(commitment, PairingCode.commitment(a, asking, listening))
        assertNotEquals(commitment.toList(), PairingCode.commitment(b, asking, listening).toList())
        assertNotEquals(commitment.toList(), PairingCode.commitment(a, listening, asking).toList())
    }

    @Test
    fun pairingCodesAreSpreadOverAllTheDigits() {
        val asking = newIdentity().publicKey
        val listening = newIdentity().publicKey
        val codes =
            (0 until 2000).map {
                PairingCode.code(
                    asking,
                    listening,
                    byteArrayOf(it.toByte(), (it shr 8).toByte()),
                    ByteArray(0),
                )
            }
        assertTrue(codes.toSet().size > 1990, "${codes.toSet().size} different codes")
        for (position in 0 until PairingCode.DIGITS) {
            assertEquals(10, codes.map { it[position] }.toSet().size, "digit $position")
        }
    }

    @Test
    fun namesComingFromTheNetworkAreMadeSafeToShow() {
        assertEquals("Pixel 7", cleanDeviceName("  Pixel 7 "))
        assertEquals("Mon téléphone ✓", cleanDeviceName("Mon téléphone ✓"))
        // One line, whatever is sent
        assertEquals(
            "laptop  INFO forged line",
            cleanDeviceName("laptop\r\nINFO forged line\u0000"),
        )
        assertEquals(80, cleanDeviceName("x".repeat(500)).length)
        assertEquals("?", cleanDeviceName(" \n\t "))
    }

    @Test
    fun advertIsWrittenAndReadAsAttributes() {
        val advert =
            ServiceAdvert("0123456789abcdef0123456789abcdef", "Mon PC é", DeviceKind.DESKTOP, 3, 2)
        val attributes = advert.toAttributes()
        assertEquals(listOf("id", "name", "kind", "v", "min"), attributes.keys.toList())
        assertEquals(
            advert,
            ServiceAdvert.fromAttributes(attributes.mapValues { it.value.toByteArray() }),
        )
        assertTrue(!advert.isCompatible)
        assertTrue(advert.copy(oldest = 1).isCompatible)

        fun read(vararg pairs: Pair<String, String?>) =
            ServiceAdvert.fromAttributes(pairs.toMap().mapValues { it.value?.toByteArray() })
        // The least a device says, and what a newer one could add
        assertEquals(
            ServiceAdvert(
                "0123456789abcdef0123456789abcdef",
                "0123456789abcdef0123456789abcdef",
                DeviceKind.DESKTOP,
                1,
                1,
            ),
            read(
                "id" to "0123456789abcdef0123456789abcdef",
                "v" to "1",
                "kind" to "WATCH",
                "new" to "x",
            ),
        )
        assertNull(read("id" to "not an identity", "v" to "1"))
        assertNull(read("id" to "0123456789abcdef0123456789abcdef"))
        assertNull(read("id" to null, "v" to "1"))
        assertNull(read("name" to "Printer"))
    }
}
