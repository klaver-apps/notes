package com.klaver.notes.data.document.ocr

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * A server of the files of the languages for the tests (sous-étape 16), on the loopback of the
 * machine, in plain HTTP: the tests never reach the network. Each request is answered by [answer]
 * for its path; [requests] keeps what each one asked (its request line and its headers).
 */
class FakeLanguageServer : Closeable {

    /** How a request is answered. */
    sealed interface Answer {
        /** 200 and [body] whole. */
        data class Ok(val body: ByteArray) : Answer

        /** Only this status, no body. */
        data class Status(val code: Int) : Answer

        /** 200 announcing [body] whole, then the connection closed after [after] bytes. */
        data class Cut(val body: ByteArray, val after: Int) : Answer

        /** 200 announcing [body] whole, [after] bytes, then nothing more until the test ends. */
        data class Stall(val body: ByteArray, val after: Int) : Answer

        /** 200 and [body] whole, waiting for [resume] after [after] bytes. */
        data class Pause(val body: ByteArray, val after: Int, val resume: CountDownLatch) : Answer
    }

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val released = CountDownLatch(1)
    private val sockets = CopyOnWriteArrayList<Socket>()

    val requests = CopyOnWriteArrayList<List<String>>()

    @Volatile var answer: (path: String) -> Answer = { Answer.Status(404) }

    val baseUrl: String
        get() = "http://127.0.0.1:${server.localPort}/tessdata"

    init {
        thread(name = "fake-language-server", isDaemon = true) {
            while (!server.isClosed) {
                val socket =
                    try {
                        server.accept()
                    } catch (_: IOException) {
                        break
                    }
                sockets += socket
                thread(isDaemon = true) { serve(socket) }
            }
        }
    }

    private fun serve(socket: Socket) {
        try {
            val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val lines = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
            requests += lines
            val path = lines.firstOrNull()?.split(" ")?.getOrNull(1).orEmpty()
            val output = socket.getOutputStream()
            fun head(code: Int, length: Int) {
                output.write(
                    ("HTTP/1.1 $code X\r\nContent-Length: $length\r\n" +
                            "Content-Type: application/octet-stream\r\nConnection: close\r\n\r\n")
                        .toByteArray(Charsets.ISO_8859_1)
                )
                output.flush()
            }
            when (val answer = answer(path)) {
                is Answer.Ok -> {
                    head(200, answer.body.size)
                    output.write(answer.body)
                }
                is Answer.Status -> head(answer.code, 0)
                is Answer.Cut -> {
                    head(200, answer.body.size)
                    output.write(answer.body, 0, answer.after)
                }
                is Answer.Pause -> {
                    head(200, answer.body.size)
                    output.write(answer.body, 0, answer.after)
                    output.flush()
                    answer.resume.await(60, TimeUnit.SECONDS)
                    output.write(answer.body, answer.after, answer.body.size - answer.after)
                }
                is Answer.Stall -> {
                    head(200, answer.body.size)
                    output.write(answer.body, 0, answer.after)
                    output.flush()
                    released.await(60, TimeUnit.SECONDS)
                }
            }
            output.flush()
        } catch (_: IOException) {
            // The client went away
        } finally {
            socket.close()
        }
    }

    override fun close() {
        released.countDown()
        server.close()
        sockets.forEach { runCatching { it.close() } }
    }

    companion object {
        /** A language of the table made for [body]: its size and its SHA-256. */
        fun language(code: String, body: ByteArray) =
            OcrLanguage(
                code,
                body.size.toLong(),
                MessageDigest.getInstance("SHA-256").digest(body).joinToString("") {
                    "%02x".format(it)
                },
            )
    }
}
