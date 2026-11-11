package com.klaver.notes.desktop.sync

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/**
 * The little of DNS that announcing a service by mDNS takes (RFC 1035, 6762, 6763): reading the
 * questions of a query and the records it already knows, writing an answer. Names are written in
 * full (no compression), read in both forms.
 */
internal class DnsMessage(
    val id: Int = 0,
    val isResponse: Boolean = false,
    val questions: List<DnsQuestion> = emptyList(),
    val answers: List<DnsRecord> = emptyList(),
    val additionals: List<DnsRecord> = emptyList(),
) {
    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        out.writeShort(id)
        // A response of mDNS is authoritative
        out.writeShort(if (isResponse) FLAGS_RESPONSE else 0)
        out.writeShort(questions.size)
        out.writeShort(answers.size)
        out.writeShort(0)
        out.writeShort(additionals.size)
        for (question in questions) {
            out.writeName(question.name)
            out.writeShort(question.type)
            out.writeShort(question.klass or if (question.unicastResponse) TOP_BIT else 0)
        }
        for (record in answers + additionals) {
            out.writeName(record.name)
            out.writeShort(record.type)
            out.writeShort(CLASS_IN or if (record.cacheFlush) TOP_BIT else 0)
            out.writeInt(record.ttl)
            out.writeShort(record.data.size)
            out.write(record.data)
        }
        return bytes.toByteArray()
    }

    companion object {
        const val TYPE_A = 1
        const val TYPE_PTR = 12
        const val TYPE_TXT = 16
        const val TYPE_SRV = 33
        const val TYPE_ANY = 255
        const val CLASS_IN = 1
        const val CLASS_ANY = 255

        /**
         * Top bit of the class: "answer by unicast" in a question, "replaces the others" in a
         * record.
         */
        private const val TOP_BIT = 0x8000
        private const val FLAGS_RESPONSE = 0x8400
        private const val FLAG_IS_RESPONSE = 0x8000
        private const val OPCODE_MASK = 0x7800
        private const val HEADER_BYTES = 12
        private const val POINTER_MASK = 0xC0
        private const val MAX_LABEL = 63
        private const val MAX_POINTERS = 32

        /** `null` for what is not a plain DNS message. */
        fun parse(bytes: ByteArray, length: Int = bytes.size): DnsMessage? =
            try {
                Reader(bytes, length).message()
            } catch (_: IndexOutOfBoundsException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        fun ptr(name: String, target: String, ttl: Int) =
            DnsRecord(name, TYPE_PTR, ttl, encodeName(target), cacheFlush = false)

        fun srv(name: String, port: Int, target: String, ttl: Int): DnsRecord {
            val data = ByteArrayOutputStream()
            DataOutputStream(data).apply {
                // Priority and weight: a single target
                writeShort(0)
                writeShort(0)
                writeShort(port)
                writeName(target)
            }
            return DnsRecord(name, TYPE_SRV, ttl, data.toByteArray(), cacheFlush = true)
        }

        /** Each attribute is a string "key=value" of at most 255 bytes; longer ones are cut. */
        fun txt(name: String, attributes: Map<String, String>, ttl: Int): DnsRecord {
            val data = ByteArrayOutputStream()
            for ((key, value) in attributes) {
                val entry = "$key=$value".toByteArray(Charsets.UTF_8).cutUtf8(MAX_TXT_ENTRY)
                data.write(entry.size)
                data.write(entry)
            }
            if (attributes.isEmpty()) data.write(0)
            return DnsRecord(name, TYPE_TXT, ttl, data.toByteArray(), cacheFlush = true)
        }

        fun a(name: String, address: ByteArray, ttl: Int): DnsRecord {
            require(address.size == IPV4_BYTES) { "Not an IPv4 address" }
            return DnsRecord(name, TYPE_A, ttl, address, cacheFlush = true)
        }

        private const val MAX_TXT_ENTRY = 255
        private const val IPV4_BYTES = 4

        fun encodeName(name: String): ByteArray {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).writeName(name)
            return bytes.toByteArray()
        }

        private fun DataOutputStream.writeName(name: String) {
            for (label in name.trimEnd('.').split('.')) {
                val bytes = label.toByteArray(Charsets.UTF_8)
                require(bytes.isNotEmpty() && bytes.size <= MAX_LABEL) { "Label: $label" }
                writeByte(bytes.size)
                write(bytes)
            }
            writeByte(0)
        }

        /** Cuts at [max] bytes without cutting a character in two. */
        private fun ByteArray.cutUtf8(max: Int): ByteArray {
            if (size <= max) return this
            var end = max
            while (end > 0 && (this[end].toInt() and UTF8_KIND_MASK) == UTF8_CONTINUATION) end--
            return copyOf(end)
        }

        private const val UTF8_KIND_MASK = 0xC0
        private const val UTF8_CONTINUATION = 0x80
    }

    private class Reader(private val bytes: ByteArray, private val length: Int) {
        private var position = 0

        fun message(): DnsMessage? {
            if (length < HEADER_BYTES) return null
            val id = short()
            val flags = short()
            // Only plain queries and responses
            if (flags and OPCODE_MASK != 0) return null
            val questionCount = short()
            val answerCount = short()
            val authorityCount = short()
            val additionalCount = short()
            val questions =
                List(questionCount) {
                    val name = name()
                    val type = short()
                    val klass = short()
                    DnsQuestion(name, type, klass and TOP_BIT != 0, klass and TOP_BIT.inv())
                }
            val answers = List(answerCount) { record() }
            repeat(authorityCount) { record() }
            val additionals = List(additionalCount) { record() }
            return DnsMessage(id, flags and FLAG_IS_RESPONSE != 0, questions, answers, additionals)
        }

        private fun record(): DnsRecord {
            val name = name()
            val type = short()
            val klass = short()
            val ttl = (short() shl Short.SIZE_BITS) or short()
            val size = short()
            val start = position
            if (start + size > length) throw IndexOutOfBoundsException()
            // The target of a PTR may be compressed: kept in full
            val data =
                if (type == TYPE_PTR) encodeName(name()) else bytes.copyOfRange(start, start + size)
            position = start + size
            return DnsRecord(name, type, ttl, data, klass and TOP_BIT != 0)
        }

        private fun byte(): Int {
            if (position >= length) throw IndexOutOfBoundsException()
            return bytes[position++].toInt() and BYTE_MASK
        }

        private fun short(): Int = (byte() shl Byte.SIZE_BITS) or byte()

        /** A name, following the pointers of the compression; in lower case, without final dot. */
        private fun name(): String {
            val labels = ArrayList<String>()
            var cursor = position
            var after = -1
            var pointers = 0
            while (true) {
                if (cursor >= length) throw IndexOutOfBoundsException()
                val size = bytes[cursor].toInt() and BYTE_MASK
                when {
                    size == 0 -> {
                        cursor++
                        break
                    }
                    size and POINTER_MASK == POINTER_MASK -> {
                        if (cursor + 1 >= length) throw IndexOutOfBoundsException()
                        if (after < 0) after = cursor + 2
                        require(++pointers <= MAX_POINTERS) { "Loop in a name" }
                        cursor =
                            ((size and POINTER_MASK.inv()) shl Byte.SIZE_BITS) or
                                (bytes[cursor + 1].toInt() and BYTE_MASK)
                    }
                    size > MAX_LABEL -> throw IllegalArgumentException("Label of $size bytes")
                    else -> {
                        if (cursor + 1 + size > length) throw IndexOutOfBoundsException()
                        labels += String(bytes, cursor + 1, size, Charsets.UTF_8)
                        cursor += 1 + size
                    }
                }
            }
            position = if (after >= 0) after else cursor
            return labels.joinToString(".").lowercase()
        }

        private companion object {
            const val BYTE_MASK = 0xFF
        }
    }
}

/**
 * @property name in lower case, without the final dot
 * @property unicastResponse the sender would like the answer for itself only
 */
internal data class DnsQuestion(
    val name: String,
    val type: Int,
    val unicastResponse: Boolean = false,
    val klass: Int = DnsMessage.CLASS_IN,
)

/**
 * @property data the content as written on the wire (the target of a PTR always in full)
 * @property cacheFlush whether this record replaces those the receivers kept under this name
 */
internal class DnsRecord(
    val name: String,
    val type: Int,
    val ttl: Int,
    val data: ByteArray,
    val cacheFlush: Boolean,
) {
    fun withTtl(ttl: Int) = DnsRecord(name, type, ttl, data, cacheFlush)
}
