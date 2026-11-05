package com.klaver.notes.utils.audio

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.ServiceConnection
import android.media.MediaRecorder
import android.os.Environment
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.activity.note.RecordAudioActivity
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getTempAudioFile
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLooper

/**
 * BUG-10-01: "Stop" tapped twice (a double tap, or "Stop" then "Save" of the dialog of "back"). The
 * first stop ends the recording: [AudioRecordService.stop] gives `true`, the screen gives
 * `RESULT_OK` and finishes; but the button stays enabled (the status stays RECORDING) until the
 * screen is gone, and a second tap calls [MediaRecorder.stop] again. In that state the recorder
 * throws an [IllegalStateException] (state machine of [MediaRecorder]: stop() is only valid while
 * recording or paused). Since BUG-9-09, any [RuntimeException] of stop() is taken for "nothing
 * recorded", and the recording, complete, is deleted: the editor then finds no recording to add.
 *
 * Robolectric's recorder never throws: the recorder of the service is replaced by one that follows
 * the state machine of [MediaRecorder].
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class AudioRecordStopTwiceTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var serviceController: ServiceController<AudioRecordService>
    private lateinit var service: AudioRecordService
    private var activity: ActivityController<RecordAudioActivity>? = null
    private val handler = Thread.getDefaultUncaughtExceptionHandler()

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        serviceController = Robolectric.buildService(AudioRecordService::class.java).create()
        service = serviceController.get()
        // As MediaRecorder: stop() only while recording or paused
        var state = "prepared"
        val recorder = mockk<MediaRecorder>(relaxed = true)
        every { recorder.start() } answers { state = "recording" }
        every { recorder.pause() } answers { state = "paused" }
        every { recorder.resume() } answers { state = "recording" }
        every { recorder.stop() } answers
            {
                if (state != "recording" && state != "paused") {
                    throw IllegalStateException("stop called in an invalid state: $state")
                }
                state = "initial"
            }
        AudioRecordService::class.java.getDeclaredField("recorder").apply {
            isAccessible = true
            set(service, recorder)
        }
    }

    @After
    fun tearDown() {
        activity?.let { it.pause().stop().destroy() }
        serviceController.destroy()
        unmockkAll()
        service.getTempAudioFile().delete()
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    private fun recorded() =
        service.getTempAudioFile().apply { parentFile!!.mkdirs() }.writeText("a whole recording")

    @Test
    fun `a second stop keeps the recording`() {
        service.start()
        recorded()
        assertTrue("recorded", service.stop())

        assertTrue("the second stop tells it recorded", service.stop())

        assertTrue("recording deleted by the second stop", service.getTempAudioFile().exists())
        assertEquals(Status.STOPPED, service.status.value)
    }

    @Test
    fun `a double tap on Stop gives the recording to the editor`() {
        val controller = Robolectric.buildActivity(RecordAudioActivity::class.java).setup()
        activity = controller
        ShadowLooper.idleMainLooper()
        val screen = controller.get()
        // The service connected, as the system does once bound
        val connection =
            RecordAudioActivity::class.java.getDeclaredField("connection").run {
                isAccessible = true
                get(screen) as ServiceConnection
            }
        connection.onServiceConnected(
            ComponentName(application, AudioRecordService::class.java),
            LocalBinder(service),
        )
        ShadowLooper.idleMainLooper()
        screen.findViewById<View>(R.id.Main).performClick()
        ShadowLooper.idleMainLooper()
        recorded()
        val stop = screen.findViewById<View>(R.id.Stop)
        assertTrue("Stop enabled while recording", stop.isEnabled)

        stop.performClick()
        ShadowLooper.idleMainLooper()
        // Disabled once stopped; the second tap of a double tap may already be dispatched:
        // performClick() calls the listener even on a button disabled
        assertFalse("Stop still enabled after the stop", stop.isEnabled)
        stop.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(Activity.RESULT_OK, shadowOf(screen).resultCode)
        assertTrue(
            "recording given to the editor deleted by the second tap",
            service.getTempAudioFile().exists(),
        )
    }
}
