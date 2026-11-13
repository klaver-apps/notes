package com.klaver.notes.shared.transport

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.PublicKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The transport of the synchronisation: how two devices of the same local network find each other,
 * get paired, and open a channel that nobody else can read nor join.
 * - **Discovery**: the device that listens (the computer) announces the service [SERVICE_TYPE] by
 *   mDNS / DNS-SD ([ServiceAdvert]); the other one (the phone) browses it. An address typed by hand
 *   works too.
 * - **Channel**: TCP, port [PORT], TLS 1.3 where each device shows a certificate signed by its own
 *   key ([DeviceIdentity]). TLS proves that each end holds its key; which key is trusted is decided
 *   by the pairing.
 * - **Pairing**: over such a channel, the two devices draw a short code from both keys and from two
 *   random numbers, one of them committed before the other is known ([PairingCode]). The user
 *   compares the codes on the two screens and confirms on both: an attacker in the middle would
 *   show two different codes, and can't make them equal by trying keys. Each device then keeps the
 *   key of the other ([PairedDevice]).
 * - **Afterwards**: a device opens a channel to a paired one and checks its key; the one that
 *   listens refuses every key it wasn't paired with. The channel carries frames of text and of
 *   bytes ([Frame]), in order.
 *
 * The version of this protocol ([VERSION]) is agreed in the first message of each end ([Hello]); it
 * is independent of the version of the messages of the synchronisation (`SyncFormat.VERSION`).
 */
object SyncTransport {
    /** TCP port of the device that listens. */
    const val PORT = 47231

    /** DNS-SD type of the service, without the domain. */
    const val SERVICE_TYPE = "_notes-sync._tcp"

    /** The version of the protocol this code speaks. */
    const val VERSION = 1

    /** The oldest version this code still speaks. */
    const val OLDEST_VERSION = 1

    /** The longest frame, in bytes: a message of several megabytes fits, a file is cut. */
    const val MAX_FRAME_BYTES = 16 * 1024 * 1024

    /** Advised size of the pieces of a file sent as frames of bytes. */
    const val FILE_CHUNK_BYTES = 256 * 1024

    /**
     * The version two devices speak together: the highest one both know, or `null` when the oldest
     * version of one is newer than the newest of the other (one of the apps must be updated).
     */
    fun agreeOnVersion(
        version: Int,
        oldest: Int,
        ownVersion: Int = VERSION,
        ownOldest: Int = OLDEST_VERSION,
    ): Int? = minOf(version, ownVersion).takeIf { it >= maxOf(oldest, ownOldest) }
}

/**
 * Something sent on the channel. The frames arrive whole and in the order they were sent.
 *
 * On the wire: one byte for the kind, four bytes for the length (big endian, at most
 * [SyncTransport.MAX_FRAME_BYTES]), then the content.
 */
sealed interface Frame {
    /** A message of the synchronisation (`SyncFormat.encode`), UTF-8 on the wire. */
    data class Text(val text: String) : Frame

    /** Raw bytes: the content of an attachment, after the message that announces it. */
    class Binary(val bytes: ByteArray) : Frame {
        override fun toString() = "Binary(${bytes.size} bytes)"
    }
}

/** Kinds of frames on the wire; the first ones are the business of the transport itself. */
internal object FrameKind {
    /** A [ControlMessage] in JSON. */
    const val CONTROL = 0
    const val TEXT = 1
    const val BINARY = 2

    /** Asks for a [PONG] with the same content; also says "still there" when nothing else does. */
    const val PING = 3
    const val PONG = 4

    /** The sender is closing the channel on purpose. */
    const val CLOSE = 5
}

internal class RawFrame(val kind: Int, val content: ByteArray)

/**
 * @param onProgress when given, the content goes to the network by pieces of [FRAME_PIECE_BYTES],
 *   and this is called each time one has left: a long frame on a slow network can then be told from
 *   one that doesn't move any more
 */
internal fun DataOutputStream.writeFrame(
    kind: Int,
    content: ByteArray,
    offset: Int,
    length: Int,
    onProgress: (() -> Unit)? = null,
) {
    require(length <= SyncTransport.MAX_FRAME_BYTES) { "Frame of $length bytes" }
    writeByte(kind)
    writeInt(length)
    if (onProgress == null) {
        write(content, offset, length)
    } else {
        var done = 0
        while (done < length) {
            val count = minOf(FRAME_PIECE_BYTES, length - done)
            write(content, offset + done, count)
            flush()
            done += count
            onProgress()
        }
    }
    flush()
}

/** A frame is written by pieces of this size (one TLS record), see [writeFrame]. */
internal const val FRAME_PIECE_BYTES = 16 * 1024

/**
 * @param maxLength the longest content accepted
 * @return `null` at the end of the stream, when it ends between two frames
 */
internal fun DataInputStream.readFrame(maxLength: Int = SyncTransport.MAX_FRAME_BYTES): RawFrame? {
    val kind = read()
    if (kind < 0) return null
    val length = readInt()
    if (length < 0 || length > maxLength) throw ProtocolException("Frame of $length bytes")
    val content = ByteArray(length)
    readFully(content)
    return RawFrame(kind, content)
}

/** The other end doesn't speak the protocol (or not the version agreed). */
class ProtocolException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** What the two ends tell each other before the channel is handed to the synchronisation. */
@Serializable
internal sealed interface ControlMessage {
    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            explicitNulls = false
            coerceInputValues = true
            classDiscriminator = "type"
        }

        fun encode(message: ControlMessage): ByteArray =
            json.encodeToString(serializer(), message).toByteArray(Charsets.UTF_8)

        fun decode(content: ByteArray): ControlMessage =
            try {
                json.decodeFromString(serializer(), content.toString(Charsets.UTF_8))
            } catch (e: SerializationException) {
                throw ProtocolException("Unreadable message of the transport", e)
            } catch (e: IllegalArgumentException) {
                throw ProtocolException("Unreadable message of the transport", e)
            }
    }
}

/** What the device that opens the channel wants. */
enum class ChannelPurpose {
    /** To be paired with the other device. */
    PAIR,

    /** To talk to a device it is paired with. */
    CONNECT,

    /**
     * To tell a device it is paired with that it forgets it: the device forgets it too, answers and
     * closes. Nothing else passes, and no channel stays open: a channel open to say it could be
     * closed by another channel of the same device before the word is said (sous-étape 23). A
     * device of before doesn't know this purpose and answers [Refusal.OTHER]: it is then told on a
     * channel, as before.
     */
    FORGET,
}

/** Why a device closes the channel right after its [Hello]. */
enum class Refusal {
    /** No version of the protocol in common: one of the apps must be updated. */
    VERSION,

    /** The device that listens wasn't paired with this one (or has forgotten it). */
    UNPAIRED,

    /** The device that listens doesn't take requests for pairing now (its screen is closed). */
    PAIRING_CLOSED,

    /** Another pairing is going on. */
    BUSY,

    /**
     * The device that listens can't tell now whether it is paired with this one, or can't note that
     * it is forgotten: its list of devices can't be read, or written. Nothing is to be forgotten:
     * to try again later (sous-étape 25). A device of before reads it as [OTHER].
     */
    UNAVAILABLE,

    /** A reason added by a newer version. */
    OTHER,
}

/**
 * The first message of each end: the one that opened the channel first, then the answer.
 *
 * @property version the newest version of the protocol the sender speaks
 * @property oldest the oldest one it still speaks
 * @property name the name of the device, for the screens
 * @property purpose what the sender wants, the name of a [ChannelPurpose] (only from the one that
 *   opened the channel)
 * @property refused set in the answer when the channel stops here: the name of a [Refusal]
 */
@Serializable
@SerialName("hello")
internal data class Hello(
    val version: Int,
    val oldest: Int,
    val name: String,
    val kind: DeviceKind = DeviceKind.DESKTOP,
    val purpose: String? = null,
    val refused: String? = null,
) : ControlMessage {
    /** `null` for a purpose added by a newer version. */
    fun purposeOrNull(): ChannelPurpose? = ChannelPurpose.entries.firstOrNull { it.name == purpose }

    fun refusalOrNull(): Refusal? = refused?.let { name ->
        Refusal.entries.firstOrNull { it.name == name } ?: Refusal.OTHER
    }
}

/** Pairing, step 1, from the device that asks: the fingerprint of its random number. */
@Serializable
@SerialName("pair-commit")
internal data class PairCommit(val commitment: String) : ControlMessage

/** Pairing, step 2, from the device that listens: its random number. */
@Serializable
@SerialName("pair-nonce")
internal data class PairNonce(val nonce: String) : ControlMessage

/** Pairing, step 3, from the device that asks: its random number, to check against step 1. */
@Serializable
@SerialName("pair-reveal")
internal data class PairReveal(val nonce: String) : ControlMessage

/** Pairing, last step, from each device: what its user answered to the code. */
@Serializable
@SerialName("pair-confirm")
internal data class PairConfirm(val accepted: Boolean) : ControlMessage

/** On an open channel: the sender has forgotten the receiver, which forgets it too. */
@Serializable @SerialName("unpair") internal data object Unpair : ControlMessage

/**
 * The code two devices show while they are paired, and the fingerprint that makes it safe.
 *
 * The device that asks draws a random number and sends only its fingerprint ([commitment]); the
 * device that listens answers with its own random number; then the first one reveals its number.
 * The code is drawn from both numbers and both keys. Someone in the middle shows a different key to
 * each device; to get the same code on both sides it would have to choose its numbers knowing those
 * of the others, which the order of the messages forbids: it has one chance in a million, and the
 * users see the failure.
 */
internal object PairingCode {
    const val NONCE_BYTES = 32
    const val DIGITS = 6
    private const val MODULUS = 1_000_000L

    fun commitment(nonce: ByteArray, asking: PublicKey, listening: PublicKey): ByteArray =
        digest("notes-sync pairing commitment v1", nonce, asking.encoded, listening.encoded)

    fun code(
        asking: PublicKey,
        listening: PublicKey,
        askingNonce: ByteArray,
        listeningNonce: ByteArray,
    ): String {
        val hash =
            digest(
                "notes-sync pairing code v1",
                asking.encoded,
                listening.encoded,
                askingNonce,
                listeningNonce,
            )
        // The first 8 bytes as a positive number: the bias of the modulo is far below one in 10^12
        var number = 0L
        for (index in 0 until Long.SIZE_BYTES) {
            number = (number shl Byte.SIZE_BITS) or (hash[index].toLong() and BYTE_MASK)
        }
        return ((number ushr 1) % MODULUS).toString().padStart(DIGITS, '0')
    }

    private const val BYTE_MASK = 0xFFL

    /** SHA-256 of the parts, each one preceded by its length so that they can't be confused. */
    private fun digest(label: String, vararg parts: ByteArray): ByteArray {
        val sha = MessageDigest.getInstance("SHA-256")
        for (part in arrayOf(label.toByteArray(Charsets.UTF_8), *parts)) {
            val size = part.size
            sha.update(
                byteArrayOf(
                    (size ushr 24).toByte(),
                    (size ushr 16).toByte(),
                    (size ushr 8).toByte(),
                    size.toByte(),
                )
            )
            sha.update(part)
        }
        return sha.digest()
    }
}
