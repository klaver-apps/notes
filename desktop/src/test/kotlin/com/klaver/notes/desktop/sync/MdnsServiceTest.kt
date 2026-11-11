package com.klaver.notes.desktop.sync

import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.ServiceAdvert
import java.net.Inet4Address
import java.net.InetAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MdnsServiceTest {
    private val id = "0123456789abcdef0123456789abcdef"
    private val service = MdnsService(ServiceAdvert(id, "Mon PC", DeviceKind.DESKTOP), 47231)
    private val address = InetAddress.getByName("192.168.1.20") as Inet4Address
    private val instance = "$id._notes-sync._tcp.local"

    private fun query(
        vararg questions: DnsQuestion,
        known: List<DnsRecord> = emptyList(),
        id: Int = 0,
    ) =
        // Through the wire, as a phone would send it
        DnsMessage.parse(
            DnsMessage(id = id, questions = questions.toList(), answers = known).encode()
        )!!

    @Test
    fun messageIsWrittenAsDnsWantsIt() {
        val message =
            DnsMessage(
                id = 0x1234,
                questions =
                    listOf(DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_PTR, true)),
            )
        val expected =
            byteArrayOf(0x12, 0x34, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0) +
                byteArrayOf(11) +
                "_notes-sync".toByteArray() +
                byteArrayOf(4) +
                "_tcp".toByteArray() +
                byteArrayOf(5) +
                "local".toByteArray() +
                // End of the name, type PTR, class IN with the "unicast" bit
                byteArrayOf(0, 0, 12, 0x80.toByte(), 1)
        assertArrayEquals(expected, message.encode())
    }

    @Test
    fun readsAQueryWithCompressedNames() {
        // What "dig -p 5353 @224.0.0.251 _notes-sync._tcp.local PTR" sends, plus a known answer
        // whose name and target point back into the question
        val question =
            byteArrayOf(11) +
                "_notes-sync".toByteArray() +
                byteArrayOf(4) +
                "_tcp".toByteArray() +
                byteArrayOf(5) +
                "LOCAL".toByteArray() +
                byteArrayOf(0, 0, 12, 0, 1)
        val target = byteArrayOf(3) + "abc".toByteArray() + byteArrayOf(0xC0.toByte(), 12)
        val known =
            byteArrayOf(0xC0.toByte(), 12, 0, 12, 0, 1, 0, 0, 0, 100, 0, target.size.toByte()) +
                target
        val bytes = byteArrayOf(0, 7, 1, 0x20, 0, 1, 0, 1, 0, 0, 0, 0) + question + known

        val message = DnsMessage.parse(bytes)!!
        assertEquals(7, message.id)
        assertFalse(message.isResponse)
        assertEquals(
            listOf(DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_PTR)),
            message.questions,
        )
        val record = message.answers.single()
        assertEquals("_notes-sync._tcp.local", record.name)
        assertEquals(100, record.ttl)
        assertArrayEquals(DnsMessage.encodeName("abc._notes-sync._tcp.local"), record.data)
    }

    @Test
    fun whatIsNotDnsIsLeftOut() {
        assertNull(DnsMessage.parse(ByteArray(5)))
        // Says one question, has none
        assertNull(DnsMessage.parse(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0)))
        // A name that points to itself
        assertNull(
            DnsMessage.parse(
                byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0xC0.toByte(), 12, 0, 12, 0, 1)
            )
        )
        // A label longer than the message
        assertNull(DnsMessage.parse(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 40, 1, 2)))
        // Not a standard query (opcode)
        assertNull(DnsMessage.parse(byteArrayOf(0, 0, 0x28, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
        for (seed in 0 until 500) {
            val random = kotlin.random.Random(seed)
            DnsMessage.parse(random.nextBytes(random.nextInt(0, 80)))
        }
    }

    @Test
    fun announcesTheServiceItsPortItsAttributesAndItsAddress() {
        val records = service.announcement(address).answers
        assertEquals(
            listOf(
                DnsMessage.TYPE_PTR,
                DnsMessage.TYPE_SRV,
                DnsMessage.TYPE_TXT,
                DnsMessage.TYPE_A,
            ),
            records.map { it.type },
        )
        val (ptr, srv, txt, a) = records
        assertEquals("_notes-sync._tcp.local", ptr.name)
        assertArrayEquals(DnsMessage.encodeName(instance), ptr.data)
        // Shared by every device of Notes: must not replace the others
        assertFalse(ptr.cacheFlush)
        assertEquals(instance, srv.name)
        assertArrayEquals(
            byteArrayOf(0, 0, 0, 0, (47231 shr 8).toByte(), 47231.toByte()) +
                DnsMessage.encodeName("notes-0123456789ab.local"),
            srv.data,
        )
        assertTrue(srv.cacheFlush)
        assertEquals(instance, txt.name)
        val attributes = txt.data.toString(Charsets.UTF_8)
        for (attribute in listOf("id=$id", "name=Mon PC", "kind=DESKTOP", "v=1", "min=1")) {
            assertTrue(attributes, attribute in attributes)
        }
        assertEquals(("id=$id").length, txt.data[0].toInt())
        assertEquals("notes-0123456789ab.local", a.name)
        assertArrayEquals(byteArrayOf(192.toByte(), 168.toByte(), 1, 20), a.data)
        assertTrue(records.all { it.ttl == MdnsService.TTL_SECONDS })
        // The farewell
        assertTrue(service.announcement(address, ttl = 0).answers.all { it.ttl == 0 })
        // And all of it can be read back
        val read = DnsMessage.parse(service.announcement(address).encode())!!
        assertTrue(read.isResponse)
        assertEquals(4, read.answers.size)
    }

    @Test
    fun answersWhatIsAskedAboutTheServiceWithEverything() {
        val asked =
            listOf(
                DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_PTR),
                DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_ANY, unicastResponse = true),
                DnsQuestion(instance, DnsMessage.TYPE_SRV),
                DnsQuestion(instance, DnsMessage.TYPE_TXT),
                DnsQuestion("notes-0123456789ab.local", DnsMessage.TYPE_A),
            )
        for (question in asked) {
            val answer = service.answer(query(question), address)
            assertNotNull(question.toString(), answer)
            assertTrue(answer!!.isResponse)
            assertEquals(0, answer.id)
            assertTrue(answer.questions.isEmpty())
            assertEquals(4, answer.answers.size)
        }
    }

    @Test
    fun saysNothingAboutWhatIsNotItsService() {
        val others =
            listOf(
                DnsQuestion("_ipp._tcp.local", DnsMessage.TYPE_PTR),
                DnsQuestion("laptop.local", DnsMessage.TYPE_A),
                DnsQuestion(
                    "ffffffffffffffffffffffffffffffff._notes-sync._tcp.local",
                    DnsMessage.TYPE_SRV,
                ),
                DnsQuestion(instance, DnsMessage.TYPE_A),
                DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_SRV),
                // Another class than Internet
                DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_PTR, klass = 3),
            )
        for (question in others) assertNull(
            question.toString(),
            service.answer(query(question), address),
        )
        // An answer of another device is not a question
        assertNull(
            service.answer(DnsMessage.parse(service.announcement(address).encode())!!, address)
        )
    }

    @Test
    fun staysQuietWhenTheAskerAlreadyKnows() {
        val question = DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_PTR)
        fun known(ttl: Int, target: String = instance) =
            listOf(DnsMessage.ptr("_notes-sync._tcp.local", target, ttl))
        assertNull(service.answer(query(question, known = known(100)), address))
        // Known for too short a time, or another device known
        assertNotNull(service.answer(query(question, known = known(30)), address))
        assertNotNull(
            service.answer(
                query(question, known = known(100, "other._notes-sync._tcp.local")),
                address,
            )
        )
    }

    @Test
    fun listsItsTypeAmongTheServices() {
        val answer =
            service.answer(
                query(DnsQuestion("_services._dns-sd._udp.local", DnsMessage.TYPE_PTR)),
                address,
            )!!
        val record = answer.answers.single()
        assertEquals("_services._dns-sd._udp.local", record.name)
        assertArrayEquals(DnsMessage.encodeName("_notes-sync._tcp.local"), record.data)
    }

    @Test
    fun answersASimpleResolverWithItsQuestionAndForAShortTime() {
        val question = DnsQuestion("_notes-sync._tcp.local", DnsMessage.TYPE_PTR)
        val answer = service.answer(query(question, id = 4242), address, legacy = true)!!
        assertEquals(4242, answer.id)
        assertEquals(listOf(question), answer.questions)
        assertTrue(answer.answers.all { it.ttl == MdnsService.LEGACY_TTL_SECONDS })
    }

    @Test
    fun longAttributesAreCutBetweenCharacters() {
        val record = DnsMessage.txt("x.local", mapOf("name" to "é".repeat(200)), 10)
        val size = record.data[0].toInt() and 0xFF
        assertEquals(record.data.size - 1, size)
        assertTrue(size <= 255)
        val text = record.data.copyOfRange(1, record.data.size).toString(Charsets.UTF_8)
        assertTrue(text, text.startsWith("name=é") && text.endsWith("é") && '\uFFFD' !in text)
    }
}
