package com.klaver.notes.desktop.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.editor.FakeLinkOpener
import com.klaver.notes.desktop.editor.LocalLinkOpener
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NavigationTags
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.shared.credits.CreditApp
import com.klaver.notes.shared.credits.Credits
import io.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * "Credits and licenses" of the PC (sous-étape 20b of `archive/document-scanning`): the row of the
 * settings opens the page, which lists the components of the Linux app from the credits of
 * `:shared` and opens the full text of each license and notice (the same files as Android); the row
 * of the sources only once their address exists. Images light and dark
 * (`desktop/src/screenshots/Credits_*`).
 */
@OptIn(ExperimentalTestApi::class)
class CreditsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
    }

    @After
    fun tearDown() {
        AppLanguage.apply("")
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private fun ComposeUiTest.openCredits(model: MainModel) {
        onNodeWithTag(NavigationTags.SETTINGS).performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
        onNodeWithTag(CREDITS_ROW_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = TIMEOUT) {
            model.screen.value == Screen.SettingsPage(CreditsSettingsSection.CREDITS_PAGE)
        }
    }

    @Test
    fun theRowOfTheSettingsOpensTheCreditsOfTheLinuxApp() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            openCredits(model)
            awaitText("Crédits et licences")
            Credits.of(CreditApp.DESKTOP).forEach { component ->
                onNodeWithTag(CREDITS_COMPONENT_ROW_TAG + component.id).performScrollTo()
            }
            // Only the components of the Linux app
            Credits.of(CreditApp.ANDROID)
                .filter { CreditApp.DESKTOP !in it.apps }
                .forEach { component ->
                    assertTrue(
                        component.id,
                        onAllNodesWithTag(CREDITS_COMPONENT_ROW_TAG + component.id)
                            .fetchSemanticsNodes()
                            .isEmpty(),
                    )
                }
            // The row of the source code shows the public address of the sources
            assertEquals("https://github.com/klaver-apps/notes", Credits.SOURCE_URL)
            onNodeWithTag(CREDITS_SOURCE_ROW_TAG).performScrollTo().assertIsDisplayed()
            onNodeWithTag(CREDITS_SOURCE_ROW_TAG).assertTextContains(Credits.SOURCE_URL)
        }

    @Test
    fun theLicenseOfTheAppIsReadInFullAndBackLeadsToTheCredits() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            openCredits(model)
            onNodeWithTag(CREDITS_LICENSE_ROW_TAG).performClick()
            val path = "credits/licenses/GPL-3.0.txt"
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(CREDITS_TEXT_TAG + path).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(rootFile("LICENSE.md").readText(), creditText(path))
            runOnIdle { model.back() }
            waitUntil(timeoutMillis = TIMEOUT) {
                model.screen.value == Screen.SettingsPage(CreditsSettingsSection.CREDITS_PAGE)
            }
        }

    @Test
    fun aComponentShowsItsNoticeAndTheTextOfItsLicense() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            openCredits(model)
            onNodeWithTag(CREDITS_COMPONENT_ROW_TAG + "apache-pdfbox")
                .performScrollTo()
                .performClick()
            for (path in
                listOf("credits/notices/apache-pdfbox.txt", "credits/licenses/Apache-2.0.txt")) {
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithTag(CREDITS_TEXT_TAG + path).fetchSemanticsNodes().isNotEmpty()
                }
            }
        }

    @Test
    fun everyTextOfTheLinuxAppIsInItsResourcesAsInTheRepository() {
        val paths =
            Credits.of(CreditApp.DESKTOP).flatMap { c ->
                listOfNotNull(Credits.noticePath(c)) + c.licenses.mapNotNull(Credits::licensePath)
            } + Credits.licensePath(Credits.license)!!
        paths.distinct().forEach { path ->
            val file =
                if (path.endsWith("/GPL-3.0.txt")) rootFile("LICENSE.md")
                else rootFile("shared/$path")
            assertEquals(path, file.readText(), creditText(path))
        }
    }

    @Test
    fun theRowOfTheSourcesOpensTheirAddressOnceItExists() = runDesktopComposeUiTest {
        val links = FakeLinkOpener()
        setContent {
            val scope = rememberCoroutineScope()
            val model = remember {
                MainModel(
                    data.database,
                    scope,
                    clock = { data.now },
                    settings = SettingsStore.inMemory(),
                )
            }
            ArdoiseTheme(darkTheme = false) {
                CompositionLocalProvider(LocalLinkOpener provides links) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        CreditsPage(sourceUrl = "https://example.org/notes")
                            .Content(SettingsContext(model.settings, model))
                    }
                }
            }
        }
        onNodeWithTag(CREDITS_SOURCE_ROW_TAG).performScrollTo().assertIsDisplayed().performClick()
        waitUntil(timeoutMillis = TIMEOUT) { links.opened == listOf("https://example.org/notes") }
    }

    @Test fun creditsLight() = capture("Credits_light", dark = false)

    @Test fun creditsDark() = capture("Credits_dark", dark = true)

    @Test
    fun componentDark() =
        capture("Credits_component_dark", dark = true) { model ->
            runOnIdle {
                model.open(
                    Screen.SettingsPage(
                        CreditsSettingsSection.componentPage(
                            Credits.components.first { it.id == "apache-pdfbox" }
                        )
                    )
                )
            }
            awaitText("Apache License 2.0", substring = true)
        }

    @Test
    fun appLicenseLight() =
        capture("Credits_license_light", dark = false) { model ->
            runOnIdle { model.open(Screen.SettingsPage(CreditsSettingsSection.APP_LICENSE_PAGE)) }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(CREDITS_TEXT_TAG + "credits/licenses/GPL-3.0.txt")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
        }

    private fun capture(
        name: String,
        dark: Boolean,
        then: ComposeUiTest.(MainModel) -> Unit = {},
    ) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data, darkTheme = dark)
            runOnIdle {
                model.open(Screen.Settings)
                model.open(Screen.SettingsPage(CreditsSettingsSection.CREDITS_PAGE))
            }
            then(model)
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun rootFile(path: String): File =
        generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .first { File(it, "LICENSE.md").isFile }
            .resolve(path)

    companion object {
        const val WINDOW_HEIGHT = 680
    }
}
