package com.klaver.notes.shared.transport

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.security.PublicKey
import javax.net.ssl.SSLSocket

/**
 * A TLS channel right after its handshake, while the two ends still talk transport
 * ([ControlMessage]): the other end holds [peerKey], nothing more is known about it yet.
 */
internal class ControlChannel(val plain: Socket, tls: SSLSocket, val peerKey: PublicKey) {
    val input = DataInputStream(BufferedInputStream(tls.inputStream, BUFFER_BYTES))
    val output = DataOutputStream(BufferedOutputStream(tls.outputStream, BUFFER_BYTES))

    fun send(message: ControlMessage) {
        val content = ControlMessage.encode(message)
        synchronized(output) { output.writeFrame(FrameKind.CONTROL, content, 0, content.size) }
    }

    /**
     * Waits for the next message of the transport. Before the other end is known to be a paired
     * device, it isn't allowed more than [MAX_CONTROL_BYTES] per message.
     */
    fun receive(): ControlMessage {
        val frame =
            input.readFrame(MAX_CONTROL_BYTES) ?: throw IOException("Channel cut by the other end")
        if (frame.kind != FrameKind.CONTROL) throw ProtocolException("Frame ${frame.kind} too soon")
        return ControlMessage.decode(frame.content)
    }

    inline fun <reified T : ControlMessage> expect(): T =
        receive() as? T ?: throw ProtocolException("Not the message expected")

    /** Closes at once, whatever the other end has read. */
    fun abort() {
        try {
            plain.close()
        } catch (_: IOException) {}
    }

    /**
     * Closes once the other end has read what was sent (it closes its side, or [waitMillis] pass):
     * closing at once could throw away what it has not read yet.
     */
    fun closeAfterDelivery(waitMillis: Int) {
        try {
            plain.soTimeout = waitMillis
            plain.shutdownOutput()
            val deadline = System.nanoTime() + waitMillis * NANOS_PER_MILLI
            while (System.nanoTime() < deadline && input.read() >= 0) Unit
        } catch (_: IOException) {} finally {
            abort()
        }
    }

    companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val MAX_CONTROL_BYTES = 64 * 1024
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
