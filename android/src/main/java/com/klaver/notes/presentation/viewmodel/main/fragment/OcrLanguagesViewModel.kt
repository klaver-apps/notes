package com.klaver.notes.presentation.viewmodel.main.fragment

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.document.ocr.OcrDownloadException
import com.klaver.notes.data.document.ocr.OcrDownloadFailure
import com.klaver.notes.data.document.ocr.OcrLanguage
import com.klaver.notes.data.document.ocr.OcrLanguageCatalog
import com.klaver.notes.data.document.ocr.OcrLanguageDownloader
import com.klaver.notes.data.document.ocr.OcrLanguages
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A download of a language shown on its row: under way, or failed (design M7 A, M11). */
sealed interface OcrDownload {
    data class Running(val received: Long, val total: Long) : OcrDownload

    data class Failed(val failure: OcrDownloadFailure) : OcrDownload
}

/**
 * What the screen of the languages shows: the languages downloaded (the embedded ones are always
 * there) and the downloads under way or failed, by code. [loaded]: the folder was read.
 */
data class OcrLanguagesState(
    val loaded: Boolean = false,
    val downloaded: Set<String> = emptySet(),
    val downloads: Map<String, OcrDownload> = emptyMap(),
)

/** A download that failed, for the message at the bottom of the screen. */
data class OcrDownloadFailed(val code: String, val failure: OcrDownloadFailure)

/**
 * The screen "Text recognition languages" (sous-étape 16 of `archive/document-scanning`, design M7
 * A): the languages embedded, downloaded and to download, every one here read by the OCR.
 *
 * A download starts **only by a touch** of the user ([download]); it belongs to the screen: leaving
 * it cancels what is under way (never a download in the background). Several can run at once, each
 * cancelled alone ([cancel]).
 *
 * @param languageOf the language of a code ([OcrLanguageCatalog]; a test gives its own files)
 */
class OcrLanguagesViewModel(
    private val languages: OcrLanguages,
    private val downloader: OcrLanguageDownloader,
    private val languageOf: (code: String) -> OcrLanguage? = OcrLanguageCatalog::of,
) : ViewModel() {

    val state: StateFlow<OcrLanguagesState>
        field = MutableStateFlow(OcrLanguagesState())

    private val failed = MutableSharedFlow<OcrDownloadFailed>(extraBufferCapacity = 8)

    /** Each download that failed, once. */
    val failures: SharedFlow<OcrDownloadFailed> = failed.asSharedFlow()

    private val jobs = ConcurrentHashMap<String, Job>()

    init {
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        val downloaded = languages.downloaded()
        state.update { it.copy(loaded = true, downloaded = downloaded) }
    }

    /** Downloads the language [code] (or again, after a failure). */
    fun download(code: String) {
        val language = languageOf(code) ?: return
        if (state.value.downloads[code] is OcrDownload.Running || code in state.value.downloaded) {
            return
        }
        state.update {
            it.copy(downloads = it.downloads + (code to OcrDownload.Running(0, language.bytes)))
        }
        jobs[code] = viewModelScope.launch {
            try {
                downloader.download(language) { received, total ->
                    state.update {
                        if (it.downloads[code] !is OcrDownload.Running) it
                        else
                            it.copy(
                                downloads =
                                    it.downloads + (code to OcrDownload.Running(received, total))
                            )
                    }
                }
                Log.i(TAG, "Language $code downloaded")
                state.update {
                    it.copy(downloads = it.downloads - code, downloaded = it.downloaded + code)
                }
                refresh()
            } catch (e: IOException) {
                val failure = (e as? OcrDownloadException)?.failure ?: OcrDownloadFailure.STORAGE
                Log.w(TAG, "Language $code not downloaded: $failure", e.cause ?: e)
                state.update {
                    it.copy(downloads = it.downloads + (code to OcrDownload.Failed(failure)))
                }
                failed.tryEmit(OcrDownloadFailed(code, failure))
            } finally {
                jobs.remove(code, coroutineContext[Job])
            }
        }
    }

    /** Cancels the download of [code]: nothing of it is kept. */
    fun cancel(code: String) {
        jobs.remove(code)?.cancel()
        state.update { it.copy(downloads = it.downloads - code) }
    }

    /** Deletes the language [code] downloaded; an embedded language is never deleted. */
    fun delete(code: String) {
        viewModelScope.launch {
            if (languages.delete(code)) Log.i(TAG, "Language $code deleted")
            refresh()
        }
    }

    private companion object {
        const val TAG = "NotesOcr"
    }
}
