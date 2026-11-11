package com.klaver.notes.utils.audio

import android.media.MediaRecorder
import android.os.Environment
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.utils.getTempAudioFile
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * BUG-9-09: [MediaRecorder.stop] throws a [RuntimeException] when no audio was received yet, as its
 * documentation says: "Stop" tapped right after "Start". [AudioRecordService.stop] let it out of
 * the click on "Stop" (or "Save" when leaving the screen), which crashed the app.
 *
 * Robolectric's recorder never throws: the recorder of the service is replaced by one that does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class AudioRecordServiceStopTest {

    private lateinit var controller: ServiceController<AudioRecordService>
    private lateinit var service: AudioRecordService

    @Before
    fun setUp() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        controller = Robolectric.buildService(AudioRecordService::class.java).create()
        service = controller.get()
    }

    @After
    fun tearDown() {
        controller.destroy()
        unmockkAll()
        service.getTempAudioFile().delete()
    }

    private fun recorder(stop: () -> Unit): MediaRecorder {
        val recorder = mockk<MediaRecorder>(relaxed = true)
        every { recorder.stop() } answers { stop() }
        AudioRecordService::class.java.getDeclaredField("recorder").apply {
            isAccessible = true
            set(service, recorder)
        }
        return recorder
    }

    @Test
    fun `stopped right after the start, the recording is dropped without crash`() {
        val recorder = recorder { throw RuntimeException("stop failed.") }
        service.getTempAudioFile().apply { parentFile!!.mkdirs() }.writeText("no audio")
        service.start()

        val recorded = service.stop()

        assertFalse("told as recorded", recorded)
        assertFalse("not a recording, kept", service.getTempAudioFile().exists())
        verify { recorder.stop() }
    }

    @Test
    fun `a recording stopped normally is kept`() {
        recorder {}
        service.getTempAudioFile().apply { parentFile!!.mkdirs() }.writeText("audio")
        service.start()

        assertTrue(service.stop())
        assertTrue(service.getTempAudioFile().exists())
    }
}
