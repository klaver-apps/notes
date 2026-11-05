package com.klaver.notes.utils.audio

import android.app.Service
import android.content.Intent
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import com.klaver.notes.utils.audio.Status.PAUSED
import com.klaver.notes.utils.audio.Status.RECORDING
import com.klaver.notes.utils.getTempAudioFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val TAG = "AudioRecordService"

class AudioRecordService : Service() {

    val status: StateFlow<Status>
        field = MutableStateFlow(Status.READY)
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

    /**
     * Ends the recording.
     *
     * @return whether the file holds a recording: [MediaRecorder.stop] throws when no audio was
     *   received yet (stopped right after the start), which crashed the app (BUG-9-09). The file is
     *   then not a recording, and is deleted.
     */
    fun stop(): Boolean {
        return try {
            recorder.stop()
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Stopping the recording failed: no audio recorded", e)
            getTempAudioFile().delete()
            false
        } finally {
            stopSelf()
        }
    }

    fun getBase(): Long {
        return if (lastStart != 0L) {
            lastStart - audioDuration
        } else SystemClock.elapsedRealtime() - audioDuration
    }
}
