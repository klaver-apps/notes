package com.klaver.notes.desktop.sync

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.PairingSession
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The screen of the devices, rendered off screen (no window) in the Ardoise theme and compared with
 * the reference images of desktop/src/screenshots. The texts follow the default locale: English
 * unless a test asks for French.
 */
@OptIn(ExperimentalTestApi::class)
class DevicesScreenTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.UK)
    }

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    private val base =
        SyncState(
            deviceName = "laptop",
            deviceId = "0".repeat(32),
            port = 47231,
            discoverable = true,
            pairingOpen = true,
        )
    private val pixel =
        DeviceRow("a".repeat(32), "Pixel 7", DeviceKind.PHONE, connected = true, upToDate = true)
    private val tablet = DeviceRow("b".repeat(32), "Tablette", DeviceKind.PHONE, connected = false)

    @Test fun noDeviceLight() = capture("Devices_empty_light", base, darkTheme = false)

    @Test fun noDeviceDark() = capture("Devices_empty_dark", base, darkTheme = true)

    @Test
    fun pairingRequestLight() =
        capture(
            "Devices_pairing_light",
            base.copy(
                pairing = PairingRequest("Pixel 7", "042917", false),
                devices = listOf(tablet),
            ),
            darkTheme = false,
        )

    @Test
    fun pairingRequestDarkInFrench() =
        capture(
            "Devices_pairing_fr_dark",
            base.copy(pairing = PairingRequest("Pixel 7", "042917", true)),
            darkTheme = true,
            french = true,
        )

    @Test
    fun pairedDevicesInFrench() =
        capture(
            "Devices_paired_fr_light",
            base.copy(devices = listOf(pixel, tablet), lastPairing = PairingSession.Result.PAIRED),
            darkTheme = false,
            french = true,
        )

    @Test
    fun portTakenDark() =
        capture(
            "Devices_port_taken_dark",
            base.copy(port = null, error = SyncError.PORT_UNAVAILABLE, discoverable = false),
            darkTheme = true,
        )

    /** `sync/devices.json` can't be read: said, instead of "No paired device" (sous-étape 25). */
    @Test
    fun devicesUnreadableLight() =
        capture("Devices_unreadable_light", base.copy(devicesUnreadable = true), darkTheme = false)

    @Test
    fun aListOfDevicesThatCanNotBeReadIsNotShownAsEmpty() =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            setContent {
                Themed(darkTheme = false) {
                    DevicesScreen(base.copy(devicesUnreadable = true), {}, {}, {}, {})
                }
            }
            onNodeWithText("No paired device").assertDoesNotExist()
            onNodeWithText("The paired devices can’t be read", substring = true).assertIsDisplayed()
        }

    @Test
    fun aLongFileOnItsWayShowsHowFarItIs() =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            val state = MutableStateFlow(base.copy(devices = listOf(pixel.copy(upToDate = false))))
            setContent {
                Themed(darkTheme = false) {
                    DevicesScreen(state.collectAsState().value, {}, {}, {}, {})
                }
            }
            onNodeWithText("Connected · Synchronising…").assertIsDisplayed()
            state.value =
                base.copy(devices = listOf(pixel.copy(upToDate = false, filePercent = 40)))
            onNodeWithText("Connected · Synchronising… file: 40%").assertIsDisplayed()
            state.value = base.copy(devices = listOf(pixel))
            onNodeWithText("Connected · Up to date").assertIsDisplayed()
            // The numbers of the session (French) in an English app
            SystemFormats.numberLocale = Locale.FRANCE
            try {
                assertEquals("40\u00a0%", formatPercent(40).replace('\u202f', '\u00a0'))
            } finally {
                SystemFormats.reset()
            }
        }

    /**
     * C4 of 21e of `feat/document-scanning` (Q9, maquette P7): apps of versions that can't talk.
     * The row says "Synchronisation stopped" (in `warning`), a banner `warning` under it says which
     * app to update and that nothing is lost; still said while the phone tries again (connected).
     */
    @Test
    fun appsThatCantTalkSayWhichOneToUpdateInABanner() =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            val older = pixel.copy(connected = false, problem = SyncProblem.UPDATE_OTHER_APP)
            val state = MutableStateFlow(base.copy(devices = listOf(older, tablet)))
            setContent {
                Themed(darkTheme = false) {
                    DevicesScreen(state.collectAsState().value, {}, {}, {}, {})
                }
            }
            onNodeWithText("Synchronisation stopped").assertIsDisplayed()
            onNodeWithText("Update Notes on Pixel 7").assertIsDisplayed()
            onNodeWithText(
                    "Pixel 7 uses an older version of Notes. Nothing is lost: the " +
                        "synchronisation will resume after the update."
                )
                .assertIsDisplayed()
            onNodeWithContentDescription("Warning").assertIsDisplayed()
            state.value =
                base.copy(
                    devices =
                        listOf(pixel.copy(upToDate = false, problem = SyncProblem.UPDATE_THIS_APP))
                )
            onNodeWithText("Update Notes on this computer").assertIsDisplayed()
            onNodeWithText("Pixel 7 uses a newer version of Notes", substring = true)
                .assertIsDisplayed()
            onNodeWithText("Synchronisation stopped").assertIsDisplayed()
            // Once both are up to date, no banner
            state.value = base.copy(devices = listOf(pixel))
            onNodeWithText("Connected · Up to date").assertIsDisplayed()
            onNodeWithContentDescription("Warning").assertDoesNotExist()
        }

    @Test
    fun updateTheOtherAppLight() =
        capture(
            "Devices_update_other_light",
            base.copy(
                devices =
                    listOf(pixel.copy(connected = false, problem = SyncProblem.UPDATE_OTHER_APP))
            ),
            darkTheme = false,
        )

    @Test
    fun updateThisAppDarkInFrench() =
        capture(
            "Devices_update_this_fr_dark",
            base.copy(
                devices =
                    listOf(pixel.copy(connected = false, problem = SyncProblem.UPDATE_THIS_APP))
            ),
            darkTheme = true,
            french = true,
        )

    @Test
    fun buttonsAnswerThePairingAndForgetADevice() =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            val calls = ArrayList<String>()
            setContent {
                Themed(darkTheme = false) {
                    DevicesScreen(
                        state =
                            base.copy(
                                pairing = PairingRequest("Pixel 7", "042917", false),
                                devices = listOf(pixel),
                            ),
                        onAcceptPairing = { calls += "accept" },
                        onRejectPairing = { calls += "reject" },
                        onForget = { calls += "forget $it" },
                        onBack = { calls += "back" },
                    )
                }
            }
            onNodeWithText("042 917").assertIsDisplayed()
            onNodeWithText("“Pixel 7” asks to be paired").assertIsDisplayed()
            onNodeWithTag(DevicesTags.PAIRING_ACCEPT).performClick()
            onNodeWithTag(DevicesTags.PAIRING_REFUSE).performClick()
            // Forgetting asks first, in a dialog that can be cancelled
            onNodeWithTag(DevicesTags.FORGET_PREFIX + pixel.id).performScrollTo().performClick()
            onNodeWithText("Forget Pixel 7?").assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            assertEquals(listOf("accept", "reject"), calls)
            onNodeWithTag(DevicesTags.FORGET_PREFIX + pixel.id).performClick()
            onNode(hasText("Forget") and !hasTestTag(DevicesTags.FORGET_PREFIX + pixel.id))
                .performClick()
            onNodeWithContentDescription("Back").performClick()
            assertEquals(listOf("accept", "reject", "forget ${pixel.id}", "back"), calls)
        }

    private fun capture(
        name: String,
        state: SyncState,
        darkTheme: Boolean,
        french: Boolean = false,
    ) {
        if (french) Locale.setDefault(Locale.FRANCE)
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            setContent { Themed(darkTheme) { DevicesScreen(state, {}, {}, {}, {}) } }
            onNodeWithTag(DevicesTags.SCREEN).captureRoboImage("$name.png")
        }
    }

    /** As in the window: Ardoise theme, background of the page. */
    @Composable
    private fun Themed(darkTheme: Boolean, content: @Composable () -> Unit) =
        ArdoiseTheme(darkTheme = darkTheme) {
            Surface(color = ArdoiseTheme.colors.bg, contentColor = ArdoiseTheme.colors.ink) {
                content()
            }
        }

    private companion object {
        const val WIDTH = 720
        const val HEIGHT = 560
    }
}
