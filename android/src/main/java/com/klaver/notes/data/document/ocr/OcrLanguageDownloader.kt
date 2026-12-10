/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */

// Taken from FairScan v2.4.0 (commit 1f0fce5), app/…/data/OcrLanguageRepository.kt
// (downloadLanguage), for Notes (archive/document-scanning, sous-étape 16): a pinned commit instead
// of
// `main`, HTTPS only and no redirection, the size and the SHA-256 of the file checked against
// OcrLanguageCatalog before it is put in place (instead of "at least 300 kB"), a cancellation that
// also stops a read that waits on the network, and failures told apart for the screen.

package com.klaver.notes.data.document.ocr

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Why a language was not downloaded. */
enum class OcrDownloadFailure {
    /** No network, the server not reached or not answering, the transfer cut. */
    NETWORK,

    /** A file came, but not the one of the table (size or SHA-256): thrown away, never read. */
    WRONG_FILE,

    /** The file could not be written on the phone (storage full). */
    STORAGE,
}

class OcrDownloadException(val failure: OcrDownloadFailure, cause: Throwable? = null) :
    IOException("The download of a language failed: $failure", cause)

/**
 * Downloads a language of [OcrLanguageCatalog] into [OcrLanguages], **only when the user asks for
 * it** (the screen of the languages, design M7 A): never by itself, in the background nor at the
 * start of the app. This is the only place where the app reaches beyond the local network.
 *
 * One request (`GET <baseUrl>/<code>.traineddata`), in HTTPS, without following a redirection,
 * nothing sent but the request itself (no cookie, no identifier). The file is written in
 * [OcrLanguages.downloadsDir], its size and SHA-256 compared with the table, then put in place in
 * one renaming; whatever fails, the part written is deleted. A download cut or cancelled starts
 * again from the beginning (the files are of a few megabytes: no resume).
 *
 * @param baseUrl [OcrLanguageCatalog.BASE_URL]; a test gives the address of its own server, on the
 *   loopback of the machine (the only place where plain HTTP is taken)
 */
class OcrLanguageDownloader(
    private val languages: OcrLanguages,
    private val baseUrl: String = OcrLanguageCatalog.BASE_URL,
    private val connectTimeoutMillis: Int = CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = READ_TIMEOUT_MILLIS,
) {
    /**
     * Downloads [language] and puts it among the languages read, telling [onProgress] the bytes
     * received out of [OcrLanguage.bytes]. Throws [OcrDownloadException] when it fails; cancelled,
     * it stops at once (a read waiting on the network included) and leaves nothing.
     */
    suspend fun download(language: OcrLanguage, onProgress: (received: Long, total: Long) -> Unit) {
        require(language.code.matches(CODE)) { "Not a language: ${language.code}" }
        val url = URL("$baseUrl/${language.code}$EXTENSION")
        checkSecure(url)
        withContext(Dispatchers.IO) {
            val directory = languages.downloadsDir.apply { mkdirs() }
            // A name of its own: a download cancelled may still be ending when it is asked again
            val part = File.createTempFile("${language.code}-", PART, directory)
            try {
                fetch(url, language, part, onProgress)
                ensureActive()
                languages.install(language.code, part)
            } finally {
                part.delete()
            }
        }
    }

    private suspend fun fetch(
        url: URL,
        language: OcrLanguage,
        part: File,
        onProgress: (Long, Long) -> Unit,
    ) = coroutineScope {
        val connection = url.openConnection() as HttpURLConnection
        // Cancelled, the connection is closed: a read that waits on the network stops at once on
        // the phone (the HttpURLConnection of Android cancels its call; the one of the JVM waits
        // for the next bytes or the timeout). Whatever comes after is never kept (ensureActive).
        val closer =
            launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    connection.disconnect()
                }
            }
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMillis
            connection.readTimeout = readTimeoutMillis
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            // The bytes of the file, as the table measured them
            connection.setRequestProperty("Accept-Encoding", "identity")
            val status = network { connection.responseCode }
            if (status != HttpURLConnection.HTTP_OK) {
                throw OcrDownloadException(OcrDownloadFailure.NETWORK)
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var told = 0L
            onProgress(0, language.bytes)
            network { connection.inputStream }
                .use { input ->
                    storage { part.outputStream() }
                        .use { output ->
                            val buffer = ByteArray(BUFFER)
                            while (true) {
                                ensureActive()
                                val read = network { input.read(buffer) }
                                if (read < 0) break
                                received += read
                                if (received > language.bytes) {
                                    throw OcrDownloadException(OcrDownloadFailure.WRONG_FILE)
                                }
                                digest.update(buffer, 0, read)
                                storage { output.write(buffer, 0, read) }
                                if (
                                    received - told >= PROGRESS_STEP || received == language.bytes
                                ) {
                                    told = received
                                    onProgress(received, language.bytes)
                                }
                            }
                            storage { output.flush() }
                        }
                }
            ensureActive()
            // Less than the file: the transfer was cut (some servers end it without an error)
            if (received < language.bytes) throw OcrDownloadException(OcrDownloadFailure.NETWORK)
            if (hex(digest.digest()) != language.sha256) {
                throw OcrDownloadException(OcrDownloadFailure.WRONG_FILE)
            }
        } finally {
            closer.cancel()
            connection.disconnect()
        }
    }

    /**
     * What reads the network: an [IOException] is a failure of the network, or the cancellation.
     */
    private inline fun <T> kotlinx.coroutines.CoroutineScope.network(block: () -> T): T =
        try {
            block()
        } catch (e: IOException) {
            ensureActive()
            if (e is OcrDownloadException) throw e
            throw OcrDownloadException(OcrDownloadFailure.NETWORK, e)
        }

    private inline fun <T> storage(block: () -> T): T =
        try {
            block()
        } catch (e: IOException) {
            throw OcrDownloadException(OcrDownloadFailure.STORAGE, e)
        }

    companion object {
        private val CODE = Regex("[a-z]+(_[a-z]+)*")
        private const val EXTENSION = ".traineddata"
        private const val PART = ".part"
        private const val BUFFER = 16 * 1024
        private const val PROGRESS_STEP = 64 * 1024L
        const val CONNECT_TIMEOUT_MILLIS = 15_000
        const val READ_TIMEOUT_MILLIS = 30_000

        /**
         * HTTPS only; plain HTTP only to the loopback of the machine, for the server of a test.
         * Checked before anything is opened.
         */
        internal fun checkSecure(url: URL) {
            val loopback = url.protocol == "http" && url.host in LOOPBACK
            require(url.protocol == "https" || loopback) {
                "A language is only downloaded in HTTPS: $url"
            }
        }

        /** The loopback of the machine, written as an address (never looked up). */
        private val LOOPBACK = setOf("127.0.0.1", "[::1]")

        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}
