package com.klaver.notes.desktop.main

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.lock.APP_LOCK_SWITCH_TAG
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LOCK_SCREEN_TAG
import com.klaver.notes.desktop.lock.LockDelay
import com.klaver.notes.desktop.lock.LockSettings
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.shared.model.NoteType
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the hidden notes and of the lock of the app (sous-étape 13), on the sample notes, in
 * French, light and dark (desktop/src/screenshots/Hidden_*, Lock_*): `./gradlew
 * :desktop:recordRoborazziJvm` records them, `./gradlew :desktop:verifyRoborazziJvm` compares.
 */
@OptIn(ExperimentalTestApi::class)
class HiddenNotesScreenshotTest {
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
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private val codes = MainTestData.id("Codes de la maison")

    @Test fun hiddenNotesLight() = captureHidden("Hidden_notes_light", dark = false)

    @Test fun hiddenNotesDark() = captureHidden("Hidden_notes_dark", dark = true)

    /** Their lists, the chips of their archived notes and of their bin. */
    @Test
    fun hiddenListsLight() =
        captureHidden("Hidden_lists_light", dark = false) { it.selectType(NoteType.LIST) }

    @Test fun lockScreenLight() = captureLocked("Lock_screen_light", dark = false)

    @Test fun lockScreenDark() = captureLocked("Lock_screen_dark", dark = true)

    /** The settings, at the section "Security": the lock on. */
    @Test fun settingsLight() = captureSettings("Lock_settings_light", dark = false)

    @Test fun settingsDark() = captureSettings("Lock_settings_dark", dark = true)

    private fun captureHidden(name: String, dark: Boolean, then: (MainModel) -> Unit = {}) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = NotesLock(FakeAuthenticator())
            val model = showMainWindow(data, darkTheme = dark, lock = lock)
            runOnIdle { model.openHiddenNotes() }
            awaitCard(codes)
            runOnIdle { then(model) }
            if (model.hiddenType.value == NoteType.LIST) {
                awaitCard(MainTestData.id("Idées de cadeaux"))
            } else {
                // The image of a hidden note is read each time, off the thread of the interface
                // (never kept): the capture waits for it (seen without it once, sous-étape 23)
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithTag(CARD_IMAGE_TAG, useUnmergedTree = true)
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
            }
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun captureLocked(name: String, dark: Boolean) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock =
                NotesLock(
                    FakeAuthenticator(),
                    LockSettingsStore.inMemory(LockSettings(appLock = true)),
                )
            showMainWindow(data, darkTheme = dark, lock = lock)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(LOCK_SCREEN_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun captureSettings(name: String, dark: Boolean) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock =
                NotesLock(
                    FakeAuthenticator(),
                    LockSettingsStore.inMemory(
                        LockSettings(appLock = true, delay = LockDelay.MINUTES_15)
                    ),
                )
            val model = showMainWindow(data, darkTheme = dark, lock = lock)
            runOnIdle {
                // Opened with the password, as at start
                kotlinx.coroutines.runBlocking { lock.unlockApp() }
                model.open(Screen.Settings)
            }
            onNodeWithTag(APP_LOCK_SWITCH_TAG).performScrollTo()
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }
}
