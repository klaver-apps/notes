package com.klaver.notes.data.document.ocr

import com.klaver.notes.data.document.ocr.FakeLanguageServer.Answer
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The download of a language (sous-étape 16, D12, rule "Réseau" of `archive/document-scanning`):
 * against a server of the test on the loopback, never the network. The file is kept only when its
 * size and its SHA-256 are those of the table; a cut, a wrong file or a cancellation leave nothing;
 * a download starts again from the beginning; HTTPS only.
 */
class OcrLanguageDownloaderTest {

    @get:Rule val folder = TemporaryFolder()

    private val server = FakeLanguageServer()
    private val body = Random(16).nextBytes(300_000)
    private val german = FakeLanguageServer.language("deu", body)

    private val languages by lazy {
        OcrLanguages(
            File(folder.root, "ocr"),
            { code -> ByteArrayInputStream("model of $code".toByteArray()) },
            { "1:1" },
        )
    }

    private fun downloader(readTimeoutMillis: Int = 30_000) =
        OcrLanguageDownloader(languages, server.baseUrl, 5_000, readTimeoutMillis)

    private val progress = CopyOnWriteArrayList<Pair<Long, Long>>()

    private fun download(downloader: OcrLanguageDownloader = downloader()) = runBlocking {
        downloader.download(german) { received, total -> progress += received to total }
    }

    @After fun tearDown() = server.close()

    private fun leftovers() =
        languages.downloadsDir.listFiles().orEmpty().map { it.name } +
            languages.tessdataDir
                .listFiles { _, name -> !name.endsWith(".traineddata") }
                .orEmpty()
                .map { it.name }
                .filter { it != "embedded-version" }

    @Test
    fun aLanguageIsDownloadedCheckedAndRead() {
        server.answer = { path ->
            if (path == "/tessdata/deu.traineddata") Answer.Ok(body) else Answer.Status(404)
        }

        download()

        assertThat(File(languages.tessdataDir, "deu.traineddata").readBytes()).isEqualTo(body)
        assertThat(runBlocking { languages.downloaded() }).containsExactly("deu")
        assertThat(runBlocking { languages.active(java.util.Locale.FRANCE) })
            .containsExactly("fra", "deu", "eng")
        // The bytes received, out of the size of the table, up to the whole file
        assertThat(progress.first()).isEqualTo(0L to body.size.toLong())
        assertThat(progress.last()).isEqualTo(body.size.toLong() to body.size.toLong())
        assertThat(progress.map { it.first }).isSorted
        assertThat(progress.size).isGreaterThan(2)
        assertThat(leftovers()).isEmpty()
        // One request, the file as it is (no compression), nothing else sent
        assertThat(server.requests).hasSize(1)
        val request = server.requests.single()
        assertThat(request.first()).isEqualTo("GET /tessdata/deu.traineddata HTTP/1.1")
        assertThat(request).contains("Accept-Encoding: identity")
        assertThat(request.map { it.substringBefore(":").lowercase() })
            .doesNotContain("cookie", "authorization", "range")
    }

    @Test
    fun aFileWhoseFingerprintIsWrongIsThrownAway() {
        val other = body.copyOf().also { it[1000] = (it[1000] + 1).toByte() }
        server.answer = { Answer.Ok(other) }

        assertFailure(OcrDownloadFailure.WRONG_FILE) { download() }

        assertThat(File(languages.tessdataDir, "deu.traineddata")).doesNotExist()
        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(leftovers()).isEmpty()
    }

    @Test
    fun aFileLongerThanTheTableIsStoppedAndThrownAway() {
        server.answer = { Answer.Ok(body + ByteArray(50_000)) }

        assertFailure(OcrDownloadFailure.WRONG_FILE) { download() }

        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(leftovers()).isEmpty()
    }

    @Test
    fun aCutDownloadLeavesNothingAndStartsAgainFromTheBeginning() {
        server.answer = { Answer.Cut(body, after = 120_000) }

        assertFailure(OcrDownloadFailure.NETWORK) { download() }
        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(leftovers()).isEmpty()

        // Asked again: the whole file, from its first byte (no resume)
        server.answer = { Answer.Ok(body) }
        progress.clear()
        download()

        assertThat(File(languages.tessdataDir, "deu.traineddata").readBytes()).isEqualTo(body)
        assertThat(server.requests).hasSize(2)
        assertThat(server.requests.last().map { it.substringBefore(":").lowercase() })
            .doesNotContain("range")
        assertThat(progress.first().first).isZero()
    }

    @Test
    fun aServerThatAnswersAnErrorOrIsNotThereIsAFailureOfTheNetwork() {
        server.answer = { Answer.Status(404) }
        assertFailure(OcrDownloadFailure.NETWORK) { download() }

        // A redirection is not followed: the address is fixed
        server.answer = { Answer.Status(302) }
        assertFailure(OcrDownloadFailure.NETWORK) { download() }

        server.close()
        assertFailure(OcrDownloadFailure.NETWORK) { download() }
        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(leftovers()).isEmpty()
    }

    @Test
    fun aNetworkThatStopsAnsweringEndsInAFailure() {
        server.answer = { Answer.Stall(body, after = 100_000) }

        assertFailure(OcrDownloadFailure.NETWORK) { download(downloader(readTimeoutMillis = 300)) }

        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(leftovers()).isEmpty()
    }

    @Test
    fun aCancelledDownloadLeavesNothingEvenWhenTheRestComesAfter() {
        val resume = CountDownLatch(1)
        server.answer = { Answer.Pause(body, after = 100_000, resume) }

        runBlocking {
            val download =
                async(Dispatchers.Default) {
                    downloader().download(german) { received, total ->
                        progress += received to total
                    }
                }
            // Under way, then waiting on the network
            withTimeout(10_000) { while (progress.none { it.first >= 64 * 1024 }) Thread.sleep(10) }
            download.cancel()
            // The rest of the file comes anyway (the HttpURLConnection of the JVM only stops at the
            // next bytes; the one of Android at once, see the trials on the phone): never kept
            resume.countDown()
            withTimeout(10_000) {
                assertThatThrownBy { runBlocking { download.await() } }
                    .isInstanceOf(CancellationException::class.java)
            }
        }

        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(leftovers()).isEmpty()

        // Asked again at once: the whole file
        server.answer = { Answer.Ok(body) }
        download()
        assertThat(runBlocking { languages.downloaded() }).containsExactly("deu")
        assertThat(leftovers()).isEmpty()
    }

    @Test
    fun onlyHttpsIsTakenAndTheAddressIsPinned() {
        // Nothing is opened for an address in plain HTTP (but the loopback of a test)
        assertThatThrownBy {
                OcrLanguageDownloader.checkSecure(URL("http://raw.githubusercontent.com/x"))
            }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy {
                runBlocking {
                    OcrLanguageDownloader(languages, "http://example.org/tessdata").download(
                        german
                    ) { _, _ ->
                    }
                }
            }
            .isInstanceOf(IllegalArgumentException::class.java)
        OcrLanguageDownloader.checkSecure(URL("http://127.0.0.1:8080/x"))
        // The real one: HTTPS, the commit of the embedded languages (02)
        val url = URL("${OcrLanguageCatalog.BASE_URL}/deu.traineddata")
        assertThat(url.protocol).isEqualTo("https")
        assertThat(url.host).isEqualTo("raw.githubusercontent.com")
        assertThat(url.path)
            .isEqualTo(
                "/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd/" +
                    "deu.traineddata"
            )
        OcrLanguageDownloader.checkSecure(url)
    }

    private fun assertFailure(failure: OcrDownloadFailure, block: () -> Unit) {
        assertThatThrownBy(block)
            .isInstanceOf(OcrDownloadException::class.java)
            .extracting { (it as OcrDownloadException).failure }
            .isEqualTo(failure)
    }
}
