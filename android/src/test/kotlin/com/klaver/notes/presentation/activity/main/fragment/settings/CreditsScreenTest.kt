package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.activities.CreditsActivity
import com.klaver.commons.compose.screens.CreditsScreen
import com.klaver.commons.compose.screens.CreditsText
import com.klaver.commons.compose.screens.CreditsTextScreen
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.credits.CreditsProvider
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.shared.credits.CreditApp
import com.klaver.notes.shared.credits.Credits
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * "Credits and licenses" (sous-étape 20b of `archive/document-scanning`): the screen of Commons
 * filled with the credits of `:shared` ([notesCredits]), its texts in the assets, its images light
 * and dark, and the row of the settings that opens it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class CreditsScreenTest {

    companion object {
        private const val FOLDER = "CreditsScreenTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val info by lazy { notesCredits(context) }

    @Before
    fun setUp() {
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    private fun asset(path: String) =
        context.assets.open(path).bufferedReader().use { it.readText() }

    @Test
    fun theScreenShowsTheComponentsOfTheAndroidAppFromTheCreditsOfShared() {
        assertThat((context as CreditsProvider).credits(context)).isEqualTo(info)
        assertThat(info.components.map { it.id })
            .containsExactlyElementsOf(Credits.of(CreditApp.ANDROID).map { it.id })
        assertThat(info.components.map { it.id }).doesNotContain("apache-pdfbox", "jbr")
        assertThat(info.license.name).isEqualTo("GNU General Public License v3.0")
        // The screen shows the "Source code" row (Commons: only for a non-blank address)
        assertThat(info.sourceUrl).isEqualTo("https://github.com/klaver-apps/notes")
        assertThat(info.sourceUrl).isEqualTo(Credits.SOURCE_URL)
    }

    @Test
    fun everyTextOfTheScreenIsInTheAssetsAsInTheRepository() {
        val root = File(System.getProperty("user.dir")!!).absoluteFile.parentFile
        assertThat(asset(info.license.textAsset!!)).isEqualTo(File(root, "LICENSE.md").readText())
        val paths =
            info.components.flatMap { c ->
                listOfNotNull(c.noticeAsset) + c.licenses.mapNotNull { it.textAsset }
            }
        assertThat(paths).isNotEmpty
        paths.distinct().forEach { path ->
            val inRepository =
                if (path.endsWith("/GPL-3.0.txt")) File(root, "LICENSE.md")
                else File(root, "shared/" + path)
            assertThat(asset(path)).describedAs(path).isEqualTo(inRepository.readText())
        }
    }

    private fun capture(name: String, content: @Composable () -> Unit) {
        captureRoboImage("$FOLDER/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(systemBars = false) { content() }
            }
        }
    }

    @Composable private fun Credits() = CreditsScreen(info, {}, {}, {}, {})

    /** PdfBox-Android: its NOTICE, then the Apache License. */
    @Composable
    private fun Component() {
        val component = info.components.first { it.id == "pdfbox-android" }
        CreditsTextScreen(
            title = component.name,
            goBack = {},
            details =
                listOf(
                    context.getString(com.klaver.commons.R.string.credits_author) to
                        component.author,
                    context.getString(com.klaver.commons.R.string.website) to component.url,
                    context.getString(com.klaver.commons.R.string.credits_license) to
                        component.licenses.joinToString(", ") { it.name },
                ),
            texts =
                listOf(
                    CreditsText(
                        context.getString(com.klaver.commons.R.string.credits_notice),
                        asset(component.noticeAsset!!),
                    )
                ) + component.licenses.map { CreditsText(it.name, asset(it.textAsset!!)) },
        )
    }

    @Test fun creditsLight() = capture("00_credits_light") { Credits() }

    @Test
    @Config(qualifiers = "+night")
    fun creditsDark() = capture("01_credits_dark") { Credits() }

    @Test @Config(qualifiers = "+fr") fun creditsInFrench() = capture("02_credits_fr") { Credits() }

    @Test fun componentLight() = capture("03_component_light") { Component() }

    @Test
    @Config(qualifiers = "+night")
    fun componentDark() = capture("04_component_dark") { Component() }

    @Test
    fun theLicenseOfTheApp() =
        capture("05_app_license_light") {
            CreditsTextScreen(
                title = info.license.name,
                goBack = {},
                texts = listOf(CreditsText(info.license.name, asset(info.license.textAsset!!))),
            )
        }

    @Test
    fun theRowOfTheSettingsOpensTheScreen() {
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
            }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            ShadowLooper.idleMainLooper()
            onView(withId(R.id.CreditsHolder)).perform(scrollTo(), click())
            ShadowLooper.idleMainLooper()
            scenario.onActivity {
                val started = shadowOf(it).nextStartedActivity
                assertThat(started.component?.className).isEqualTo(CreditsActivity::class.java.name)
            }
        }
    }

    @Test
    fun theActivityOfCommonsShowsTheCreditsOfNotes() {
        ActivityScenario.launch(CreditsActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { assertThat(it.isFinishing).isFalse() }
            onView(isRoot()).captureRoboImage("$FOLDER/06_activity_light.png")
        }
    }
}
