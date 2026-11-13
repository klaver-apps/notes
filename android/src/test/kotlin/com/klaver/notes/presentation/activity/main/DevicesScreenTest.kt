package com.klaver.notes.presentation.activity.main

import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.sync.transport.DeviceDiscovery
import com.klaver.notes.data.sync.transport.FakeDeviceDiscovery
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.data.sync.transport.TestComputer
import com.klaver.notes.di.syncModule
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.activity.main.fragment.DevicesFragment
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import org.hamcrest.Matcher
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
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
 * The screen "Devices" as the user goes through it, with its reference images: the phone finds a
 * computer (one that really listens on the loopback interface), is paired with it by comparing the
 * code, then forgets it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class DevicesScreenTest {
    @get:Rule
    val roborazziRule =
        RoborazziRule(
            options =
                RoborazziRule.Options(
                    roborazziOptions =
                        RoborazziOptions(
                            compareOptions =
                                RoborazziOptions.CompareOptions(changeThreshold = 0.05f)
                        )
                )
        )

    private val computer = TestComputer("laptop")
    private val discovery = FakeDeviceDiscovery()
    private lateinit var sync: SyncDevices

    /**
     * The identity and the discovery of the phone, without the Keystore nor the network. With the
     * context of this test: the one Koin holds is the application of the first test that ran, whose
     * files would be shared by all the tests.
     */
    private val testModule = module {
        single<DeviceDiscovery> { discovery }
        single { TestComputer.phoneDevices(context, get()).also { sync = it } }
    }

    @Before
    fun setUp() {
        loadKoinModules(testModule)
    }

    @After
    fun tearDown() {
        computer.close()
        // No pairing of a test stays for the tests that follow: the computer one of them left
        // paired was shown by the settings of the screenshots that ran next (sous-étape 25)
        if (::sync.isInitialized) sync.paired.all().forEach { sync.paired.remove(it.id) }
        unloadKoinModules(testModule)
        // Back to the definitions of the app for the tests that follow
        loadKoinModules(syncModule)
    }

    private fun launch(destination: Int = R.id.Devices): ActivityScenario<MainActivity> {
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, destination)
            }
        return ActivityScenario.launch(intent)
    }

    /** The network works on its own threads: waits in real time, the main thread kept going. */
    private fun await(interaction: () -> ViewInteraction) {
        val end = System.nanoTime() + TIMEOUT_NANOS
        while (true) {
            ShadowLooper.idleMainLooper()
            try {
                interaction()
                return
            } catch (e: Throwable) {
                if (System.nanoTime() > end) throw e
            }
            Thread.sleep(50)
        }
    }

    private fun shown(text: String) = onView(withText(text)).check(matches(isDisplayed()))

    private fun shown(text: Int) = onView(withText(text)).check(matches(isDisplayed()))

    private fun capture(name: String) =
        onView(isRoot()).captureRoboImage("${DevicesScreenTest::class.java.simpleName}/$name.png")

    private fun captureDialog(name: String) =
        onView(isRoot())
            .inRoot(isDialog())
            .captureRoboImage("${DevicesScreenTest::class.java.simpleName}/$name.png")

    /** The code is drawn at random: the images show a fixed one. */
    private fun showFixedCode() =
        onView(withId(R.id.PairingCode)).inRoot(isDialog()).perform(setText("042 917"))

    private fun setText(text: String) =
        object : ViewAction {
            override fun getConstraints(): Matcher<View> = isAssignableFrom(TextView::class.java)

            override fun getDescription() = "set the text $text"

            override fun perform(uiController: UiController, view: View) {
                (view as TextView).text = text
            }
        }

    @Test
    fun pairThenForget() {
        launch().use {
            await { shown(R.string.sync_no_paired_device) }
            await { shown(R.string.sync_searching_devices) }
            assertTrue(discovery.isRunning)
            capture("00_no_device")

            discovery.found(computer.discovered)
            await { shown("laptop") }
            shown(R.string.sync_tap_to_pair)
            capture("01_nearby_device")

            // The computer takes requests while its own screen of the devices is open
            computer.server.pairingOpen = true
            onView(withText("laptop")).perform(click())
            val onComputer = computer.nextPairing()
            val code = DevicesFragment.formatPairingCode(onComputer.code)
            await { onView(withText(code)).inRoot(isDialog()).check(matches(isDisplayed())) }
            onView(withText(context.getString(R.string.sync_pair_with, "laptop")))
                .inRoot(isDialog())
                .check(matches(isDisplayed()))
            showFixedCode()
            captureDialog("02_pairing_code")

            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
            await {
                onView(withId(R.id.PairingWaiting)).inRoot(isDialog()).check(matches(isDisplayed()))
            }
            onView(withId(android.R.id.button1))
                .inRoot(isDialog())
                .check(matches(not(isDisplayed())))
            showFixedCode()
            captureDialog("03_waiting_for_the_computer")

            onComputer.accept()
            assertEquals(PairingSession.Result.PAIRED, onComputer.await())
            await { shown(R.string.sync_status_available) }
            shown("laptop")
            // No device left to pair with
            shown(R.string.sync_searching_devices)
            capture("04_paired")
            assertEquals("laptop", sync.paired.all().single().name)

            onView(withText("laptop")).perform(click())
            await {
                onView(withText(context.getString(R.string.sync_forget_device, "laptop")))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
            }
            captureDialog("05_forget")
            onView(withText(R.string.sync_forget)).inRoot(isDialog()).perform(click())
            await { shown(R.string.sync_no_paired_device) }
            await { shown(R.string.sync_tap_to_pair) }
            capture("06_forgotten")
            assertTrue(sync.paired.all().isEmpty())
            await {
                assertTrue(computer.devices.all().isEmpty())
                shown("laptop")
            }
        }
        // Nothing is looked for once the screen is left
        assertTrue(!discovery.isRunning)
    }

    @Test
    fun pairingRefusedOnTheComputerClosesTheDialog() {
        launch().use {
            discovery.found(computer.discovered)
            await { shown("laptop") }
            computer.server.pairingOpen = true
            onView(withText("laptop")).perform(click())
            val onComputer = computer.nextPairing()
            await {
                onView(withId(R.id.PairingCode)).inRoot(isDialog()).check(matches(isDisplayed()))
            }
            onComputer.reject()
            await { shown(R.string.sync_tap_to_pair) }
            shown(R.string.sync_no_paired_device)
        }
    }

    @Test
    fun cancellingOnThePhoneTellsTheComputer() {
        launch().use {
            discovery.found(computer.discovered)
            await { shown("laptop") }
            computer.server.pairingOpen = true
            onView(withText("laptop")).perform(click())
            val onComputer = computer.nextPairing()
            await {
                onView(withId(R.id.PairingCode)).inRoot(isDialog()).check(matches(isDisplayed()))
            }
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click())
            assertEquals(PairingSession.Result.REJECTED_THERE, onComputer.await())
            await { shown(R.string.sync_tap_to_pair) }
        }
    }

    @Test
    fun aComputerHiddenByTheNetworkIsAddedByItsAddress() {
        launch().use {
            await { shown(R.string.sync_add_by_address) }
            computer.server.pairingOpen = true
            onView(withText(R.string.sync_add_by_address)).perform(click())
            await { onView(withId(R.id.EditText)).inRoot(isDialog()).check(matches(isDisplayed())) }
            captureDialog("07_add_by_address")
            onView(withId(R.id.EditText))
                .inRoot(isDialog())
                .perform(replaceText("127.0.0.1:${computer.server.port}"))
            ShadowLooper.idleMainLooper()
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
            val onComputer = computer.nextPairing()
            val code = DevicesFragment.formatPairingCode(onComputer.code)
            await { onView(withText(code)).inRoot(isDialog()).check(matches(isDisplayed())) }
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
            onComputer.accept()
            await { shown(R.string.sync_status_available) }
            shown("laptop")
        }
    }

    @Test
    fun discoveryRefusedByTheSystemPointsToTheSettingsOfTheApp() {
        discovery.failing = true
        launch().use {
            await { shown(R.string.sync_discovery_failed) }
            shown(R.string.sync_open_app_settings)
            capture("08_discovery_refused")
        }
    }

    @Test
    @Config(qualifiers = "+fr-night")
    fun inFrenchAndDark() {
        launch().use {
            discovery.found(computer.discovered)
            await { shown("laptop") }
            shown("Appareils appairés")
            shown("Toucher pour appairer")
            capture("09_french_dark")
            computer.server.pairingOpen = true
            onView(withText("laptop")).perform(click())
            computer.nextPairing()
            await {
                onView(withText("Appairer avec laptop"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
            }
            await {
                onView(withId(R.id.PairingCode)).inRoot(isDialog()).check(matches(isDisplayed()))
            }
            showFixedCode()
            captureDialog("10_french_dark_pairing")
        }
    }

    @Test
    fun settingsNameThePairedDevicesAndOpenTheScreen() {
        launch(R.id.Settings).use {
            await {
                onView(withId(R.id.DevicesHolder)).perform(scrollTo()).check(matches(isDisplayed()))
            }
            onView(withId(R.id.PairedDevicesSummary))
                .check(matches(withText(R.string.sync_no_paired_device)))
            onView(withId(R.id.DevicesHolder)).perform(click())
            await { shown(R.string.sync_paired_devices) }
            shown(R.string.sync_nearby_devices)
        }
    }

    companion object {
        private const val TIMEOUT_NANOS = 15_000_000_000L

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }
}
