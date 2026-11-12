package com.klaver.notes.desktop.integration.dbus

import java.io.IOException
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The values of the D-Bus wire format (https://dbus.freedesktop.org/doc/dbus-specification.html),
 * as Kotlin values:
 * - `y` [Byte], `b` [Boolean], `n` [Short], `q` [UShort], `i` [Int], `u` [UInt], `x` [Long], `t`
 *   [ULong], `d` [Double], `s` [String], `o` [ObjectPath], `g` [Signature], `v` [Variant];
 * - `ay` [ByteArray], `a{…}` [Map] (in its order), other arrays [List];
 * - structs `(…)` [DBusStruct].
 *
 * Unix file descriptors (`h`) are not supported: nothing here sends or receives one.
 */
data class ObjectPath(val path: String) {
    init {
        require(path == "/" || path.matches(OBJECT_PATH)) { "Not an object path: $path" }
    }

    override fun toString() = path

    private companion object {
        val OBJECT_PATH = Regex("(/[A-Za-z0-9_]+)+")
    }
}

data class Signature(val text: String) {
    override fun toString() = text
}

/** A value with its type, as D-Bus carries it where any type may come. */
data class Variant(val signature: String, val value: Any) {
    init {
        require(DBusTypes.split(signature).size == 1) { "A variant has one type: $signature" }
    }
}

/** The members of a struct, in order. */
data class DBusStruct(val values: List<Any>) {
    constructor(vararg values: Any) : this(values.toList())
}

/** Shorthands for the variants of the basic types. */
fun variantOf(value: String) = Variant("s", value)

fun variantOf(value: Int) = Variant("i", value)

fun variantOf(value: Boolean) = Variant("b", value)

fun variantOf(value: ObjectPath) = Variant("o", value)

/** The types of a signature. */
object DBusTypes {
    /**
     * The complete types of [signature], one by one (`"sa{sv}(ii)"` → `s`, `a{sv}`, `(ii)`).
     *
     * @throws IllegalArgumentException if it is not a signature
     */
    fun split(signature: String): List<String> {
        val types = mutableListOf<String>()
        var index = 0
        while (index < signature.length) {
            val end = completeTypeEnd(signature, index)
            types += signature.substring(index, end)
            index = end
        }
        return types
    }

    /** The end (exclusive) of the complete type that starts at [start]. */
    private fun completeTypeEnd(signature: String, start: Int): Int {
        require(start < signature.length) { "Signature cut short: $signature" }
        return when (val c = signature[start]) {
            in BASIC,
            'v' -> start + 1
            'a' -> completeTypeEnd(signature, start + 1)
            '(' -> {
                var index = start + 1
                require(index < signature.length && signature[index] != ')') {
                    "Empty struct in $signature"
                }
                while (index < signature.length && signature[index] != ')') {
                    index = completeTypeEnd(signature, index)
                }
                require(index < signature.length) { "Struct not closed in $signature" }
                index + 1
            }
            '{' -> {
                require(start > 0 && signature[start - 1] == 'a') {
                    "Dict entry outside of an array in $signature"
                }
                require(start + 1 < signature.length && signature[start + 1] in BASIC) {
                    "The key of a dict entry is a basic type: $signature"
                }
                val valueEnd = completeTypeEnd(signature, start + 2)
                require(valueEnd < signature.length && signature[valueEnd] == '}') {
                    "Dict entry not closed in $signature"
                }
                valueEnd + 1
            }
            else -> throw IllegalArgumentException("Unknown D-Bus type '$c' in $signature")
        }
    }

    /** How the values of [type] are aligned. */
    fun alignment(type: String): Int =
        when (type[0]) {
            'y',
            'g',
            'v' -> 1
            'n',
            'q' -> 2
            'b',
            'i',
            'u',
            's',
            'o',
            'a' -> 4
            'x',
            't',
            'd',
            '(',
            '{' -> 8
            else -> throw IllegalArgumentException("Unknown D-Bus type: $type")
        }

    private const val BASIC = "ybnqiuxtdsog"
}

/** Writes values in the D-Bus wire format, little-endian, aligned from the start of the output. */
internal class DBusWriter {
    private var bytes = ByteArray(INITIAL_CAPACITY)
    var size = 0
        private set

    fun toByteArray(): ByteArray = bytes.copyOf(size)

    private fun ensure(more: Int) {
        if (size + more > bytes.size) bytes = bytes.copyOf(maxOf(bytes.size * 2, size + more))
    }

    fun byte(value: Int) {
        ensure(1)
        bytes[size++] = value.toByte()
    }

    fun bytes(value: ByteArray) {
        ensure(value.size)
        value.copyInto(bytes, size)
        size += value.size
    }

    fun align(alignment: Int) {
        while (size % alignment != 0) byte(0)
    }

    private fun number(value: Long, width: Int) {
        align(width)
        ensure(width)
        for (i in 0 until width) bytes[size++] = (value ushr (8 * i)).toByte()
    }

    fun uint32(value: Int) = number(value.toLong(), INT_BYTES)

    private fun putUint32At(index: Int, value: Int) {
        for (i in 0 until INT_BYTES) bytes[index + i] = (value ushr (8 * i)).toByte()
    }

    /** Writes [values] of the types of [signature]. */
    fun writeAll(signature: String, values: List<Any>) {
        val types = DBusTypes.split(signature)
        require(types.size == values.size) { "${values.size} values for the signature $signature" }
        types.forEachIndexed { index, type -> write(type, values[index]) }
    }

    /** Writes [value] of the complete type [type]. */
    fun write(type: String, value: Any) {
        try {
            writeChecked(type, value)
        } catch (e: ClassCastException) {
            throw IllegalArgumentException("Not a value of D-Bus type $type: $value", e)
        }
    }

    private fun writeChecked(type: String, value: Any) {
        when (type[0]) {
            'y' -> byte((value as Number).toInt())
            'b' -> uint32(if (value as Boolean) 1 else 0)
            'n' -> number((value as Short).toLong(), SHORT_BYTES)
            'q' -> number((value as UShort).toLong(), SHORT_BYTES)
            'i' -> uint32(value as Int)
            'u' -> uint32((value as UInt).toInt())
            'x' -> number(value as Long, LONG_BYTES)
            't' -> number((value as ULong).toLong(), LONG_BYTES)
            'd' -> number((value as Double).toRawBits(), LONG_BYTES)
            's' -> string(value as String)
            'o' -> string((value as? ObjectPath ?: ObjectPath(value as String)).path)
            'g' -> signature((value as? Signature)?.text ?: value as String)
            'v' -> {
                val variant = value as Variant
                signature(variant.signature)
                write(variant.signature, variant.value)
            }
            'a' -> array(type.substring(1), value)
            '(' -> {
                align(STRUCT_ALIGNMENT)
                val members = DBusTypes.split(type.substring(1, type.length - 1))
                val values = (value as DBusStruct).values
                require(members.size == values.size) { "${values.size} values for struct $type" }
                members.forEachIndexed { index, member -> write(member, values[index]) }
            }
            else -> throw IllegalArgumentException("D-Bus type not written: $type")
        }
    }

    private fun string(text: String) {
        val encoded = text.toByteArray(Charsets.UTF_8)
        require(0.toByte() !in encoded) { "No NUL in a D-Bus string" }
        uint32(encoded.size)
        bytes(encoded)
        byte(0)
    }

    private fun signature(text: String) {
        val encoded = text.toByteArray(Charsets.US_ASCII)
        require(encoded.size <= MAX_SIGNATURE_BYTES) { "Signature too long" }
        byte(encoded.size)
        bytes(encoded)
        byte(0)
    }

    private fun array(element: String, value: Any) {
        align(INT_BYTES)
        val lengthAt = size
        uint32(0)
        // Padded to the alignment of the elements even when there is none
        align(DBusTypes.alignment(element))
        val start = size
        when {
            element == "y" && value is ByteArray -> bytes(value)
            element[0] == '{' -> {
                val (keyType, valueType) = DBusTypes.split(element.substring(1, element.length - 1))
                (value as Map<*, *>).forEach { (key, item) ->
                    align(STRUCT_ALIGNMENT)
                    write(keyType, requireNotNull(key))
                    write(valueType, requireNotNull(item))
                }
            }
            else -> (value as List<*>).forEach { write(element, requireNotNull(it)) }
        }
        putUint32At(lengthAt, size - start)
    }

    companion object {
        private const val INITIAL_CAPACITY = 256
        private const val MAX_SIGNATURE_BYTES = 255
    }
}

/**
 * Reads values of the D-Bus wire format from [buffer] (in the byte order of the message), aligned
 * from [base] (the offset of the start of the message in [buffer]).
 */
internal class DBusReader(private val buffer: ByteBuffer, private val base: Int = 0) {
    val hasRemaining: Boolean
        get() = buffer.hasRemaining()

    fun align(alignment: Int) {
        val position = buffer.position() - base
        val skip = (alignment - position % alignment) % alignment
        if (skip > buffer.remaining()) throw IOException("D-Bus message cut short")
        buffer.position(buffer.position() + skip)
    }

    fun readAll(signature: String): List<Any> = DBusTypes.split(signature).map { read(it) }

    fun read(type: String): Any =
        try {
            readUnchecked(type)
        } catch (e: BufferUnderflowException) {
            throw IOException("D-Bus message cut short", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("D-Bus message unreadable: ${e.message}", e)
        }

    private fun readUnchecked(type: String): Any =
        when (type[0]) {
            'y' -> buffer.get()
            'b' -> {
                align(INT_BYTES)
                buffer.int != 0
            }
            'n' -> {
                align(SHORT_BYTES)
                buffer.short
            }
            'q' -> {
                align(SHORT_BYTES)
                buffer.short.toUShort()
            }
            'i' -> {
                align(INT_BYTES)
                buffer.int
            }
            'u' -> {
                align(INT_BYTES)
                buffer.int.toUInt()
            }
            'x' -> {
                align(LONG_BYTES)
                buffer.long
            }
            't' -> {
                align(LONG_BYTES)
                buffer.long.toULong()
            }
            'd' -> {
                align(LONG_BYTES)
                buffer.double
            }
            's' -> {
                align(INT_BYTES)
                text(buffer.int)
            }
            'o' -> {
                align(INT_BYTES)
                ObjectPath(text(buffer.int))
            }
            'g' -> Signature(text(buffer.get().toInt() and BYTE_MASK))
            'v' -> {
                val signature = text(buffer.get().toInt() and BYTE_MASK)
                Variant(signature, read(signature))
            }
            'a' -> array(type.substring(1))
            '(' -> {
                align(STRUCT_ALIGNMENT)
                DBusStruct(DBusTypes.split(type.substring(1, type.length - 1)).map { read(it) })
            }
            else -> throw IOException("D-Bus type not read: $type")
        }

    private fun array(element: String): Any {
        align(INT_BYTES)
        val length = buffer.int
        align(DBusTypes.alignment(element))
        if (length < 0 || length > buffer.remaining()) throw IOException("D-Bus array too long")
        val end = buffer.position() + length
        return when {
            element == "y" -> ByteArray(length).also { buffer.get(it) }
            element[0] == '{' -> {
                val (keyType, valueType) = DBusTypes.split(element.substring(1, element.length - 1))
                val map = LinkedHashMap<Any, Any>()
                while (buffer.position() < end) {
                    align(STRUCT_ALIGNMENT)
                    map[read(keyType)] = read(valueType)
                }
                map
            }
            else -> {
                val list = mutableListOf<Any>()
                while (buffer.position() < end) list += read(element)
                list
            }
        }
    }

    private fun text(length: Int): String {
        if (length < 0 || length + 1 > buffer.remaining()) {
            throw IOException("D-Bus message cut short")
        }
        val bytes = ByteArray(length)
        buffer.get(bytes)
        buffer.get() // NUL
        return String(bytes, Charsets.UTF_8)
    }
}

/** The kinds of D-Bus messages. */
enum class DBusMessageType(val code: Int) {
    METHOD_CALL(1),
    METHOD_RETURN(2),
    ERROR(3),
    SIGNAL(4),
}

/** A D-Bus message, its header and its body. */
class DBusMessage(
    val type: DBusMessageType,
    val serial: Int,
    val path: String? = null,
    val interfaceName: String? = null,
    val member: String? = null,
    val errorName: String? = null,
    val replySerial: Int? = null,
    val destination: String? = null,
    val sender: String? = null,
    val signature: String = "",
    val body: List<Any> = emptyList(),
    val noReplyExpected: Boolean = false,
) {
    /** The message in the wire format (little-endian). */
    fun encode(): ByteArray {
        val bodyWriter = DBusWriter()
        bodyWriter.writeAll(signature, body)
        val fields = LinkedHashMap<Int, Variant>()
        path?.let { fields[FIELD_PATH] = Variant("o", ObjectPath(it)) }
        interfaceName?.let { fields[FIELD_INTERFACE] = Variant("s", it) }
        member?.let { fields[FIELD_MEMBER] = Variant("s", it) }
        errorName?.let { fields[FIELD_ERROR_NAME] = Variant("s", it) }
        replySerial?.let { fields[FIELD_REPLY_SERIAL] = Variant("u", it.toUInt()) }
        destination?.let { fields[FIELD_DESTINATION] = Variant("s", it) }
        sender?.let { fields[FIELD_SENDER] = Variant("s", it) }
        if (signature.isNotEmpty()) fields[FIELD_SIGNATURE] = Variant("g", Signature(signature))
        val writer = DBusWriter()
        writer.byte('l'.code)
        writer.byte(type.code)
        writer.byte(if (noReplyExpected) FLAG_NO_REPLY_EXPECTED else 0)
        writer.byte(PROTOCOL_VERSION)
        writer.uint32(bodyWriter.size)
        writer.uint32(serial)
        writer.write(
            "a(yv)",
            fields.map { (code, value) -> DBusStruct(code.toByte(), value) },
        )
        writer.align(STRUCT_ALIGNMENT)
        writer.bytes(bodyWriter.toByteArray())
        return writer.toByteArray()
    }

    override fun toString() =
        "DBusMessage($type, serial=$serial, path=$path, interface=$interfaceName, member=$member" +
            ", error=$errorName, replySerial=$replySerial, signature=$signature)"

    companion object {
        /** The bytes before the header fields: 12 fixed, then the length of the fields. */
        const val PREAMBLE_BYTES = 16

        private const val FIELD_PATH = 1
        private const val FIELD_INTERFACE = 2
        private const val FIELD_MEMBER = 3
        private const val FIELD_ERROR_NAME = 4
        private const val FIELD_REPLY_SERIAL = 5
        private const val FIELD_DESTINATION = 6
        private const val FIELD_SENDER = 7
        private const val FIELD_SIGNATURE = 8
        private const val FLAG_NO_REPLY_EXPECTED = 1
        private const val PROTOCOL_VERSION = 1
        const val MAX_MESSAGE_BYTES = 128 * 1024 * 1024

        /**
         * The byte order of a message and the length of the rest of it, from its first
         * [PREAMBLE_BYTES] bytes: header fields (padded to 8) and body.
         */
        fun remainingLength(preamble: ByteBuffer): Int {
            val order = order(preamble.get(0))
            preamble.order(order)
            val bodyLength = preamble.getInt(4)
            val fieldsLength = preamble.getInt(12)
            if (
                bodyLength !in 0..MAX_MESSAGE_BYTES ||
                    fieldsLength !in 0..MAX_MESSAGE_BYTES ||
                    PREAMBLE_BYTES + fieldsLength + bodyLength > MAX_MESSAGE_BYTES
            ) {
                throw IOException("D-Bus message too long")
            }
            return fieldsLength + padding(PREAMBLE_BYTES + fieldsLength) + bodyLength
        }

        private fun order(first: Byte): ByteOrder =
            when (first.toInt().toChar()) {
                'l' -> ByteOrder.LITTLE_ENDIAN
                'B' -> ByteOrder.BIG_ENDIAN
                else -> throw IOException("Not a D-Bus message")
            }

        private fun padding(position: Int) =
            (STRUCT_ALIGNMENT - position % STRUCT_ALIGNMENT) % STRUCT_ALIGNMENT

        /** Reads a whole message (from its first byte). */
        fun decode(bytes: ByteArray): DBusMessage {
            val buffer = ByteBuffer.wrap(bytes)
            if (bytes.size < PREAMBLE_BYTES) throw IOException("D-Bus message cut short")
            buffer.order(order(bytes[0]))
            buffer.position(1)
            val typeCode = buffer.get().toInt()
            val flags = buffer.get().toInt()
            buffer.get() // version
            val bodyLength = buffer.int
            val serial = buffer.int
            val reader = DBusReader(buffer)
            @Suppress("UNCHECKED_CAST") val fields = reader.read("a(yv)") as List<DBusStruct>
            reader.align(STRUCT_ALIGNMENT)
            if (buffer.remaining() != bodyLength) throw IOException("D-Bus body of wrong length")
            val values = fields.associate { (it.values[0] as Byte).toInt() to it.values[1] }
            fun field(code: Int): Any? = (values[code] as? Variant)?.value
            val signature = (field(FIELD_SIGNATURE) as? Signature)?.text.orEmpty()
            val body = DBusReader(buffer.slice().order(buffer.order())).readAll(signature)
            val type =
                DBusMessageType.entries.firstOrNull { it.code == typeCode }
                    ?: throw IOException("Unknown D-Bus message type $typeCode")
            return DBusMessage(
                type = type,
                serial = serial,
                path = (field(FIELD_PATH) as? ObjectPath)?.path,
                interfaceName = field(FIELD_INTERFACE) as? String,
                member = field(FIELD_MEMBER) as? String,
                errorName = field(FIELD_ERROR_NAME) as? String,
                replySerial = (field(FIELD_REPLY_SERIAL) as? UInt)?.toInt(),
                destination = field(FIELD_DESTINATION) as? String,
                sender = field(FIELD_SENDER) as? String,
                signature = signature,
                body = body,
                noReplyExpected = flags and FLAG_NO_REPLY_EXPECTED != 0,
            )
        }
    }
}

private const val SHORT_BYTES = 2
private const val INT_BYTES = 4
private const val LONG_BYTES = 8
private const val STRUCT_ALIGNMENT = 8
private const val BYTE_MASK = 0xFF
