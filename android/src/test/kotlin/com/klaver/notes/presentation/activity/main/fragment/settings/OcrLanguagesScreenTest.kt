package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.navigation.findNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.ocr.OcrDownloadFailure
import com.klaver.notes.data.document.ocr.OcrLanguageCatalog
import com.klaver.notes.data.document.ocr.OcrLanguageDownloader
import com.klaver.notes.data.document.ocr.OcrLanguages
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrDownload
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrLanguagesState
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules
import org.koin.dsl.module
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The screen "Recognition languages" (sous-étape 16, design M7 A, M11) and its row in the settings
 * (M8 A): images of the screen composed alone in the states of the design, light and dark (and one
 * in French, the language of the design), then the row of the settings that names the languages and
 * opens the screen under the top bar of the main screen.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class OcrLanguagesScreenTest {

    companion object {
        private const val FOLDER = "OcrLanguagesScreenTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    /** The languages of this test, in its own folder, the embedded ones made up. */
    private val languages by lazy {
        OcrLanguages(
            File(context.cacheDir, "ocr-test-${System.nanoTime()}"),
            { code -> ByteArrayInputStream("model of $code".toByteArray()) },
            { "1:1" },
        )
    }

    private val testModule = module {
        single { languages }
        // Never the network: nothing here downloads, an address that answers nothing
        single { OcrLanguageDownloader(get(), "http://127.0.0.1:9/tessdata") }
    }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        loadKoinModules(testModule)
    }

    @After
    fun tearDown() {
        unloadKoinModules(testModule)
        // Back to the definitions of the app for the tests that follow
        loadKoinModules(scanModule)
    }

    private fun capture(name: String, state: OcrLanguagesState, failed: String? = null) {
        captureRoboImage("$FOLDER/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(systemBars = false) {
                    val snackbar = remember { SnackbarHostState() }
                    if (failed != null) {
                        LaunchedEffect(Unit) {
                            snackbar.showDownloadFailed(
                                context,
                                ocrLanguageName(failed, Locale.getDefault()),
                            )
                        }
                    }
                    OcrLanguagesScreen(state, snackbar, {}, {}, {})
                }
            }
        }
    }

    /** German downloaded, Amharic on its way (45 %), the others to download. */
    private val downloading =
        OcrLanguagesState(
            loaded = true,
            downloaded = setOf("deu"),
            downloads =
                mapOf(
                    "amh" to
                        OcrDownload.Running(
                            received = OcrLanguageCatalog.of("amh")!!.bytes * 45 / 100,
                            total = OcrLanguageCatalog.of("amh")!!.bytes,
                        )
                ),
        )

    /** Afrikaans not downloaded: the network failed (design M11). */
    private val failed =
        OcrLanguagesState(
            loaded = true,
            downloads = mapOf("afr" to OcrDownload.Failed(OcrDownloadFailure.NETWORK)),
        )

    @Test fun languagesLight() = capture("00_languages_light", downloading)

    @Test
    @Config(qualifiers = "+night")
    fun languagesDark() = capture("01_languages_dark", downloading)

    @Test fun failedLight() = capture("02_failed_light", failed, failed = "afr")

    @Test
    @Config(qualifiers = "+night")
    fun failedDark() = capture("03_failed_dark", failed, failed = "afr")

    @Test
    @Config(qualifiers = "+fr")
    fun languagesInFrench() = capture("04_languages_fr", downloading)

    @Test
    fun theRowOfTheSettingsNamesTheLanguagesAndOpensTheScreen() {
        runBlocking { languages.installed() }
        File(languages.tessdataDir, "deu.traineddata").writeText("model of deu")
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
            }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            // The embedded ones first, then the others by their names (read on another thread)
            val end = System.nanoTime() + 10_000_000_000
            while (true) {
                ShadowLooper.idleMainLooper()
                try {
                    onView(withId(R.id.OcrLanguagesValue))
                        .perform(scrollTo())
                        .check(matches(withText("French, English, German")))
                    break
                } catch (e: Throwable) {
                    if (System.nanoTime() > end) throw e
                }
                Thread.sleep(50)
            }

            onView(withId(R.id.OcrLanguagesHolder)).perform(click())
            ShadowLooper.idleMainLooper()
            scenario.onActivity {
                assertThat(it.findNavController(R.id.NavHostFragment).currentDestination?.id)
                    .isEqualTo(R.id.OcrLanguages)
            }
            Thread.sleep(200)
            ShadowLooper.idleMainLooper()
            onView(isRoot()).captureRoboImage("$FOLDER/05_screen_in_the_app.png")
        }
    }

    /**
     * MA20 of 21d (design M11 3, `.snack`): a language that could not be downloaded says it with
     * "Try again" only, without the cross to close the message.
     */
    @Test
    fun aLanguageNotDownloadedSaysItWithoutACross() {
        val snackbar = SnackbarHostState()
        val shown =
            CoroutineScope(Dispatchers.Unconfined).launch {
                snackbar.showDownloadFailed(context, "Afrikaans")
            }
        try {
            val visuals = snackbar.currentSnackbarData!!.visuals
            assertThat(visuals.message).isEqualTo("Afrikaans could not be downloaded")
            assertThat(visuals.actionLabel).isEqualTo(context.getString(R.string.retry))
            assertThat(visuals.withDismissAction).describedAs("a cross to close it").isFalse()
        } finally {
            shown.cancel()
        }
    }
}
