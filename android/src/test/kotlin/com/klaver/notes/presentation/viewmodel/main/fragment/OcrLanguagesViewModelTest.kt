package com.klaver.notes.presentation.viewmodel.main.fragment

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.document.ocr.FakeLanguageServer
import com.klaver.notes.data.document.ocr.FakeLanguageServer.Answer
import com.klaver.notes.data.document.ocr.OcrDownloadFailure
import com.klaver.notes.data.document.ocr.OcrLanguageCatalog
import com.klaver.notes.data.document.ocr.OcrLanguageDownloader
import com.klaver.notes.data.document.ocr.OcrLanguages
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The screen of the languages (sous-étape 16, design M7 A, M11) without its views: a download only
 * when asked, its progress, its failure told once on its row and at the bottom, "Try again", the
 * cancellation, leaving the screen, the deletion; against a server of the test, never the network.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], manifest = Config.NONE)
@OptIn(ExperimentalCoroutinesApi::class)
class OcrLanguagesViewModelTest {

    @get:Rule val folder = TemporaryFolder()

    private val server = FakeLanguageServer()

    /** The real German of the table is too big for a test: its bytes made up, its size kept. */
    private val body by lazy { Random(16).nextBytes(OcrLanguageCatalog.of("deu")!!.bytes.toInt()) }

    private val languages by lazy {
        OcrLanguages(
            File(folder.root, "ocr"),
            { code -> ByteArrayInputStream("model of $code".toByteArray()) },
            { "1:1" },
        )
    }

    private val store = ViewModelStore()
    private val failures = CopyOnWriteArrayList<OcrDownloadFailed>()
    private val collecting = CoroutineScope(Dispatchers.Unconfined)

    private fun model(): OcrLanguagesViewModel {
        // The German of the server: same code and size, the fingerprint of its bytes
        val made = FakeLanguageServer.language("deu", body)
        val downloader = OcrLanguageDownloader(languages, server.baseUrl, 5_000, 30_000)
        val model =
            ViewModelProvider.create(
                    store,
                    viewModelFactory {
                        initializer {
                            OcrLanguagesViewModel(languages, downloader) { code ->
                                if (code == "deu") made else OcrLanguageCatalog.of(code)
                            }
                        }
                    },
                )[OcrLanguagesViewModel::class]
        collecting.launch { model.failures.collect { failures += it } }
        return model
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        collecting.cancel()
        store.clear()
        server.close()
        Dispatchers.resetMain()
    }

    private fun waitFor(condition: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            check(System.nanoTime() < end) { "Not reached in 10 s" }
            Thread.sleep(10)
        }
    }

    private fun installed() = runBlocking { languages.downloaded() }

    @Test
    fun nothingIsDownloadedUntilTheUserAsks() {
        server.answer = { Answer.Ok(body) }

        val model = model()
        waitFor { model.state.value.loaded }

        assertThat(model.state.value.downloaded).isEmpty()
        assertThat(model.state.value.downloads).isEmpty()
        assertThat(server.requests).isEmpty()
    }

    @Test
    fun aLanguageAskedForIsDownloadedWithItsProgress() {
        val resume = CountDownLatch(1)
        server.answer = { Answer.Pause(body, after = 400_000, resume) }
        val model = model()
        waitFor { model.state.value.loaded }

        model.download("deu")
        waitFor {
            (model.state.value.downloads["deu"] as? OcrDownload.Running)?.received?.let {
                it >= 256 * 1024
            } == true
        }
        val running = model.state.value.downloads["deu"] as OcrDownload.Running
        assertThat(running.total).isEqualTo(body.size.toLong())
        // Asked twice while it comes: one download
        model.download("deu")
        resume.countDown()
        waitFor { "deu" in model.state.value.downloaded }

        assertThat(model.state.value.downloads).isEmpty()
        assertThat(installed()).containsExactly("deu")
        assertThat(server.requests).hasSize(1)
        assertThat(failures).isEmpty()
    }

    @Test
    fun aFailureIsShownOnItsRowAndOnceAtTheBottomThenTriedAgain() {
        server.answer = { Answer.Cut(body, after = 100_000) }
        val model = model()
        waitFor { model.state.value.loaded }

        model.download("deu")
        waitFor { model.state.value.downloads["deu"] is OcrDownload.Failed }

        assertThat(model.state.value.downloads["deu"])
            .isEqualTo(OcrDownload.Failed(OcrDownloadFailure.NETWORK))
        assertThat(failures).containsExactly(OcrDownloadFailed("deu", OcrDownloadFailure.NETWORK))
        assertThat(installed()).isEmpty()

        // A file that is not the right one: thrown away, said as such
        server.answer = { Answer.Ok(body.copyOf().also { it[7] = (it[7] + 1).toByte() }) }
        model.download("deu")
        waitFor { failures.size == 2 }
        assertThat(model.state.value.downloads["deu"])
            .isEqualTo(OcrDownload.Failed(OcrDownloadFailure.WRONG_FILE))
        assertThat(installed()).isEmpty()

        // "Try again"
        server.answer = { Answer.Ok(body) }
        model.download("deu")
        waitFor { "deu" in model.state.value.downloaded }
        assertThat(model.state.value.downloads).isEmpty()
        assertThat(failures).hasSize(2)
    }

    @Test
    fun aCancelledDownloadLeavesNothing() {
        val resume = CountDownLatch(1)
        server.answer = { Answer.Pause(body, after = 200_000, resume) }
        val model = model()
        waitFor { model.state.value.loaded }

        model.download("deu")
        waitFor {
            ((model.state.value.downloads["deu"] as? OcrDownload.Running)?.received ?: 0) > 0
        }
        model.cancel("deu")
        assertThat(model.state.value.downloads).isEmpty()
        resume.countDown()
        Thread.sleep(300)

        assertThat(model.state.value.downloads).isEmpty()
        assertThat(model.state.value.downloaded).isEmpty()
        assertThat(installed()).isEmpty()
        assertThat(failures).isEmpty()
        assertThat(languages.downloadsDir.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun leavingTheScreenCancelsItsDownloads() {
        val resume = CountDownLatch(1)
        server.answer = { Answer.Pause(body, after = 200_000, resume) }
        val model = model()
        waitFor { model.state.value.loaded }
        model.download("deu")
        waitFor {
            ((model.state.value.downloads["deu"] as? OcrDownload.Running)?.received ?: 0) > 0
        }

        // Never in the background: the download belongs to the screen
        store.clear()
        resume.countDown()
        Thread.sleep(300)

        assertThat(installed()).isEmpty()
        assertThat(languages.downloadsDir.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun aLanguageDownloadedIsDeletedButNeverAnEmbeddedOne() {
        server.answer = { Answer.Ok(body) }
        val model = model()
        waitFor { model.state.value.loaded }
        model.download("deu")
        waitFor { "deu" in model.state.value.downloaded }

        model.delete("fra")
        model.delete("deu")
        waitFor { model.state.value.downloaded.isEmpty() }

        assertThat(runBlocking { languages.installed() }).containsExactlyInAnyOrder("fra", "eng")
    }
}
