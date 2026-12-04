package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import com.klaver.commons.compose.components.ardoise.SNACKBAR_WITH_ACTION_MIN_MS
import com.klaver.commons.compose.components.ardoise.recommendedTimeoutMillis
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.R
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrLanguagesViewModel
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * "Recognition languages", opened from the settings (section "Documents", design M8 A): the screen
 * of the languages of the OCR, in Compose (D18), under the top bar of the main screen. Leaving it
 * cancels the downloads under way (they belong to the screen, never to the background).
 */
class OcrLanguagesFragment : Fragment() {

    private val model: OcrLanguagesViewModel by viewModel()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { AppTheme(systemBars = false) { Languages() } }
        }

    @Composable
    private fun Languages() {
        val state by model.state.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        val context = LocalContext.current
        val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
        LaunchedEffect(model) {
            model.failures.collect { failed ->
                val result =
                    snackbar.showDownloadFailed(context, ocrLanguageName(failed.code, locale))
                if (result == SnackbarResult.ActionPerformed) model.download(failed.code)
            }
        }
        OcrLanguagesScreen(
            state = state,
            snackbar = snackbar,
            onDownload = model::download,
            onCancel = model::cancel,
            onDelete = model::delete,
        )
    }
}

/**
 * "German could not be downloaded · Try again" (design M11 3), shown at least 10 s and as long as
 * the accessibility of the system asks; `null` when it went by itself. No cross to close it, as the
 * design (MA20 of 21d): it goes by itself.
 */
internal suspend fun SnackbarHostState.showDownloadFailed(
    context: Context,
    language: String,
): SnackbarResult? {
    val timeout = context.recommendedTimeoutMillis(SNACKBAR_WITH_ACTION_MIN_MS, hasAction = true)
    val result =
        withTimeoutOrNull(timeout) {
            showSnackbar(
                message = context.getString(R.string.ocr_download_failed, language),
                actionLabel = context.getString(R.string.retry),
                withDismissAction = false,
                duration = SnackbarDuration.Indefinite,
            )
        }
    if (result == null) currentSnackbarData?.dismiss()
    return result
}
