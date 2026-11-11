package com.klaver.notes.utils.audio

import android.app.Service
import android.content.Intent
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import com.klaver.notes.utils.audio.Status.PAUSED
import com.klaver.notes.utils.audio.Status.READY
import com.klaver.notes.utils.audio.Status.RECORDING
import com.klaver.notes.utils.audio.Status.STOPPED
import com.klaver.notes.utils.getTempAudioFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val TAG = "AudioRecordService"

class AudioRecordService : Service() {

    val status: StateFlow<Status>
        field = MutableStateFlow(READY)
    private var lastStart = 0L
    private var audioDuration = 0L

    private lateinit var recorder: MediaRecorder

    override fun onCreate() {
        recorder = MediaRecorder(this)

        recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)

            val output = this@AudioRecordService.getTempAudioFile()
            setOutputFile(output.path)
            prepare()
        }
    }

    override fun onDestroy() {
        recorder.release()
    }

    override fun onBind(intent: Intent?) = LocalBinder(this)

    fun start() {
        recorder.start()
        status.value = RECORDING
        lastStart = SystemClock.elapsedRealtime()
    }

    fun resume() {
        recorder.resume()
        status.value = RECORDING
        lastStart = SystemClock.elapsedRealtime()
    }

    fun pause() {
        recorder.pause()
        status.value = PAUSED
        audioDuration += SystemClock.elapsedRealtime() - lastStart
        lastStart = 0L
    }

    /** What the first [stop] gave: whether the file holds a recording. */
    private var recorded = false

    /**
     * Ends the recording, once: the status is then [Status.STOPPED], and a second call (a double
     * tap on "Stop", or "Stop" then "Save" of the dialog of "back") gives what the first one gave,
     * without calling the recorder again. Called again, [MediaRecorder.stop] throws an
     * [IllegalStateException] (it is no more recording), which deleted the recording just made
     * (BUG-10-01).
     *
     * @return whether the file holds a recording: [MediaRecorder.stop] throws when no audio was
     *   received yet (stopped right after the start), which crashed the app (BUG-9-09). The file is
     *   then not a recording, and is deleted. Never started, nothing was recorded either.
     */
    fun stop(): Boolean {
        val before = status.value
        if (before == STOPPED) return recorded
        status.value = STOPPED
        try {
            if (before == READY) {
                // Never started: the file is empty
                getTempAudioFile().delete()
                recorded = false
            } else {
                recorder.stop()
                recorded = true
            }
        } catch (e: RuntimeException) {
            // The first stop of a recorder recording or paused: no audio received
            Log.w(TAG, "Stopping the recording failed: no audio recorded", e)
            getTempAudioFile().delete()
            recorded = false
        } finally {
            stopSelf()
        }
        return recorded
    }

    fun getBase(): Long {
        return if (lastStart != 0L) {
            lastStart - audioDuration
        } else SystemClock.elapsedRealtime() - audioDuration
    }
}
