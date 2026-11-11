package com.klaver.notes.desktop.sync

import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.LocalStrings
import com.klaver.notes.desktop.Strings
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.PairingSession
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The screen of the devices, rendered off screen (no window) and compared with the reference images
 * of desktop/src/screenshots.
 */
@OptIn(ExperimentalTestApi::class)
class DevicesScreenTest {
    private val base =
        SyncState(
            deviceName = "laptop",
            deviceId = "0".repeat(32),
            port = 47231,
            discoverable = true,
            pairingOpen = true,
        )
    private val pixel = DeviceRow("a".repeat(32), "Pixel 7", DeviceKind.PHONE, connected = true)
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
            strings = Strings.French,
        )

    @Test
    fun pairedDevicesInFrench() =
        capture(
            "Devices_paired_fr_light",
            base.copy(devices = listOf(pixel, tablet), lastPairing = PairingSession.Result.PAIRED),
            darkTheme = false,
            strings = Strings.French,
        )

    @Test
    fun portTakenDark() =
        capture(
            "Devices_port_taken_dark",
            base.copy(port = null, error = SyncError.PORT_UNAVAILABLE, discoverable = false),
            darkTheme = true,
        )

    @Test
    fun buttonsAnswerThePairingAndForgetADevice() =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            val calls = ArrayList<String>()
            setContent {
                MaterialTheme {
                    Surface {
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
            }
            onNodeWithText("042 917").assertIsDisplayed()
            onNodeWithText("“Pixel 7” asks to be paired").assertIsDisplayed()
            onNodeWithTag(DevicesTags.PAIRING_ACCEPT).performClick()
            onNodeWithTag(DevicesTags.PAIRING_REFUSE).performClick()
            // Forgetting asks first
            onNodeWithTag(DevicesTags.FORGET_PREFIX + pixel.id).performScrollTo().performClick()
            assertEquals(listOf("accept", "reject"), calls)
            onNodeWithTag(DevicesTags.FORGET_CONFIRM).performScrollTo().performClick()
            onNodeWithText("‹ Back").performScrollTo().performClick()
            assertEquals(listOf("accept", "reject", "forget ${pixel.id}", "back"), calls)
        }

    private fun capture(
        name: String,
        state: SyncState,
        darkTheme: Boolean,
        strings: Strings = Strings.English,
    ) =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            setContent {
                MaterialTheme(colors = if (darkTheme) darkColors() else lightColors()) {
                    CompositionLocalProvider(LocalStrings provides strings) {
                        Surface { DevicesScreen(state, {}, {}, {}, {}) }
                    }
                }
            }
            onNodeWithTag(DevicesTags.SCREEN).captureRoboImage("$name.png")
        }

    private companion object {
        const val WIDTH = 720
        const val HEIGHT = 560
    }
}
