package com.klaver.notes.presentation.activity.main

import android.content.ContextWrapper
import android.content.Intent
import android.text.format.Formatter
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
import androidx.test.espresso.matcher.ViewMatchers.withSubstring
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.helpers.ArdoiseColor
import com.klaver.commons.helpers.getArdoiseColor
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.sync.SyncManager
import com.klaver.notes.data.sync.transport.DeviceDiscovery
import com.klaver.notes.data.sync.transport.FakeDeviceDiscovery
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.data.sync.transport.TestComputer
import com.klaver.notes.di.syncModule
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.activity.main.fragment.DevicesFragment
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentData
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncChanges
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncHello
import com.klaver.notes.shared.sync.SyncLabels
import com.klaver.notes.shared.sync.SyncNoteChange
import com.klaver.notes.shared.transport.Frame
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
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
import org.koin.core.context.GlobalContext.get as getKoin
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
     * The synchronisation of the app, started only by the tests that follow it (not the others).
     */
    private lateinit var manager: SyncManager

    /** When set, the app of the computer is of another format: it says this hello and closes. */
    @Volatile private var computerHello: String? = null
    @Volatile private var stopped = false

    /**
     * The identity and the discovery of the phone, without the Keystore nor the network. With the
     * context of this test: the one Koin holds is the application of the first test that ran, whose
     * files would be shared by all the tests.
     */
    private val testModule = module {
        single<DeviceDiscovery> { discovery }
        single { TestComputer.phoneDevices(context, get()).also { sync = it } }
        single {
            SyncManager(
                    context as ContextWrapper,
                    get(),
                    newDiscovery = { discovery },
                    onLocalNetwork = { true },
                    timings =
                        SyncManager.Timings(
                            retryMillis = 100,
                            retryMaxMillis = 300,
                            discoveryMillis = 800,
                        ),
                )
                .also { manager = it }
        }
    }

    @Before
    fun setUp() {
        loadKoinModules(testModule)
    }

    @After
    fun tearDown() {
        stopped = true
        if (::manager.isInitialized) manager.close()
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

    /**
     * C4 of 21e of `archive/document-scanning` (Q9, maquette M11): the two apps are of versions
     * that can't talk. The row of the computer says "Synchronisation stopped" in the colour
     * `warning`, and a banner `warning` under it says which app to update, and that nothing is
     * lost.
     */
    @Test
    fun appsThatCantTalkSayWhichOneToUpdateInABanner() {
        unstickComposeUiDispatchers()
        // The computer: a newer app, then one of before the documents
        thread(isDaemon = true) {
            while (!stopped) {
                val connection = computer.connections.poll(100, TimeUnit.MILLISECONDS) ?: continue
                thread(isDaemon = true) {
                    try {
                        computerHello?.let(connection::sendText)
                        while (connection.receive(2_000) != null) {}
                    } catch (_: IOException) {} finally {
                        connection.close()
                    }
                }
            }
        }
        val newer = SyncFormat.VERSION + 1
        computerHello = helloOfVersion(newer, newer)
        pairWithTheComputer()
        // As the app does at its start: the screen follows the synchronisation
        val manager = getKoin().get<SyncManager>()
        manager.start()
        manager.onForeground()
        launch().use { scenario ->
            await { shown(R.string.sync_stopped) }
            await { shownInCompose(context.getString(R.string.sync_update_notes_on_this_phone)) }
            shownInCompose(context.getString(R.string.sync_update_newer_app, "laptop"))
            scenario.onActivity {
                val views = ArrayList<View>()
                it.findViewById<View>(R.id.PairedDevices)
                    .findViewsWithText(
                        views,
                        context.getString(R.string.sync_stopped),
                        View.FIND_VIEWS_WITH_TEXT,
                    )
                val status = views.single() as TextView
                assertEquals(
                    context.getArdoiseColor(ArdoiseColor.WARNING),
                    status.currentTextColor,
                )
            }
            capture("11_update_this_phone")

            computerHello = helloOfVersion(version = 2, readableSince = 1)
            manager.retryNow()
            await { shownInCompose(context.getString(R.string.sync_update_notes_on, "laptop")) }
            shownInCompose(context.getString(R.string.sync_update_older_app, "laptop"))
            capture("12_update_the_computer")
        }
    }

    /**
     * C1 of 21f of `archive/document-scanning`: "the sync doesn't give enough information, I just
     * have 'Synchronising... File: 0%'". While a synchronisation goes on, the row of the computer
     * says how far it is over all the two devices exchange ("1 of 11 · 1 MB of 4.2 MB"), with the
     * linear bar of Ardoise under it. The computer sends 1 note of 10, then a quarter of its file,
     * and stops there.
     */
    @Test
    fun aSynchronisationGoingOnSaysHowFarItIsWithABar() {
        showsASynchronisationGoingOn("13_syncing")
    }

    @Test
    @Config(qualifiers = "+fr-night")
    fun aSynchronisationGoingOnInFrenchAndDark() {
        showsASynchronisationGoingOn("14_syncing_french_dark")
    }

    private fun showsASynchronisationGoingOn(image: String) {
        unstickComposeUiDispatchers()
        // A database of its own: the notes another test left would be sent too
        NotesDatabase.clearInstance()
        val chunk = 256 * 1024
        val size = 16L * chunk
        val sha256 = "ab".repeat(32)
        thread(isDaemon = true) {
            while (!stopped) {
                val connection = computer.connections.poll(100, TimeUnit.MILLISECONDS) ?: continue
                thread(isDaemon = true) {
                    try {
                        connection.sendText(
                            SyncFormat.encode(SyncHello(computer.local.id, "computer-database"))
                        )
                        connection.sendText(SyncFormat.encode(SyncLabels(emptyList())))
                        val scan =
                            Note(title = "Scan", files = listOf(NoteFile("scan.pdf", "scan.pdf")))
                        val ref = SyncAttachmentRef(AttachmentKind.FILE, "scan.pdf", sha256, size)
                        connection.sendText(
                            SyncFormat.encode(
                                SyncChanges(
                                    notes =
                                        listOf(
                                            SyncNoteChange("a".repeat(32), 1, scan, listOf(ref))
                                        ),
                                    upTo = 1,
                                    more = true,
                                    left = 9,
                                )
                            )
                        )
                        while (true) {
                            val frame = connection.receive(30_000) ?: break
                            if (frame !is Frame.Text || "attachment-request" !in frame.text)
                                continue
                            // A quarter of the file, then nothing more
                            for (piece in 0 until 4) {
                                val offset = piece.toLong() * chunk
                                connection.sendText(
                                    SyncFormat.encode(
                                        SyncAttachmentData(sha256, size, offset, chunk.toLong())
                                    )
                                )
                                connection.sendBytes(ByteArray(chunk))
                            }
                        }
                    } catch (_: IOException) {} finally {
                        connection.close()
                    }
                }
            }
        }
        pairWithTheComputer()
        val manager = getKoin().get<SyncManager>()
        manager.start()
        manager.onForeground()
        val bytes =
            context.getString(
                R.string.sync_progress_of,
                Formatter.formatShortFileSize(context, 4L * chunk),
                Formatter.formatShortFileSize(context, size),
            )
        val expected =
            listOf(
                    context.getString(R.string.sync_status_syncing),
                    context.getString(R.string.sync_progress_of, "1", "11"),
                    bytes,
                )
                .joinToString(" · ")
        launch().use { scenario ->
            await { onView(withSubstring(expected)).check(matches(isDisplayed())) }
            await { shownInCompose(context.getString(R.string.sync_progress), description = true) }
            capture(image)
        }
        manager.close()
        // (the note received stays out of the tests that follow)
        NotesDatabase.clearInstance()
    }

    /** The phone and the computer paired, as by the screen. */
    private fun pairWithTheComputer() {
        computer.server.pairingOpen = true
        val onPhone =
            getKoin()
                .get<SyncDevices>()
                .client
                .pair(
                    java.net.InetSocketAddress(
                        java.net.InetAddress.getLoopbackAddress(),
                        computer.server.port,
                    )
                )
        val onComputer = computer.nextPairing()
        onPhone.accept()
        onComputer.accept()
        assertEquals(PairingSession.Result.PAIRED, onPhone.await())
        computer.server.pairingOpen = false
    }

    private fun helloOfVersion(version: Int, readableSince: Int): String =
        """{"type":"hello","format":$version,"since":$readableSince,"device":"${computer.local.id}",""" +
            """"database":"computer-database","version":$version,"readableSince":$readableSince}"""

    /** A text drawn by Compose (the banner): Espresso sees only the views. */
    private fun shownInCompose(text: String, description: Boolean = false): ViewInteraction {
        val found = ArrayList<View>()
        val root = onView(isRoot())
        root.check { view, _ ->
            fun look(view: View) {
                if (view is androidx.compose.ui.platform.ComposeView) {
                    val semantics =
                        (view.getChildAt(0) as? androidx.compose.ui.node.RootForTest)
                            ?.semanticsOwner
                            ?.unmergedRootSemanticsNode
                    val said = if (description) semantics?.descriptions() else semantics?.texts()
                    if (said != null && said.any { it == text }) found += view
                }
                if (view is android.view.ViewGroup) {
                    for (i in 0 until view.childCount) look(view.getChildAt(i))
                }
            }
            look(view)
        }
        assertTrue("\"$text\" not shown", found.isNotEmpty())
        return root
    }

    private fun androidx.compose.ui.semantics.SemanticsNode.descriptions(): List<String> =
        config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) {
            emptyList()
        } + children.flatMap { it.descriptions() }

    private fun androidx.compose.ui.semantics.SemanticsNode.texts(): List<String> =
        config
            .getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }
            .map { it.text } + children.flatMap { it.texts() }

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
