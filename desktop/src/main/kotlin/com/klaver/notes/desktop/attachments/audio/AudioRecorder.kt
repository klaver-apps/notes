package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a recording stands, as `Status` of the recorder of Android. */
enum class RecorderStatus {
    READY,
    RECORDING,
    PAUSED,
    STOPPED,
}

/** A recording made: its file (to add to the attachments) and its length. */
data class Recording(val file: File, val durationMillis: Long, val extension: String)

/**
 * Records the sound of [capture] into [encoder], as `AudioRecordService` of Android: start, pause,
 * resume, stop (once: a second stop gives what the first one gave). The sound is read on a thread
 * of its own; the time recorded is the sound kept (the pauses don't count).
 */
class AudioRecorder(private val capture: AudioCapture, private val encoder: AudioEncoder) {
    private val _status = MutableStateFlow(RecorderStatus.READY)
    val status: StateFlow<RecorderStatus> = _status.asStateFlow()

    private val _level = MutableStateFlow(0f)

    /** The loudness of the last sound captured, 0 to 1 (0 while paused). */
    val level: StateFlow<Float> = _level.asStateFlow()

    private val frames = AtomicLong()
    private val lock = Object()
    private var thread: Thread? = null
    @Volatile private var failure: IOException? = null
    private var result: Recording? = null
    private var ended = false

    /** The time of sound recorded so far. */
    val elapsedMillis: Long
        get() = capture.format.millisOf(frames.get())

    /**
     * Starts recording.
     *
     * @throws AudioUnavailableException if there is no microphone
     * @throws IOException if the file can't be started
     */
    fun start() {
        synchronized(lock) {
            check(_status.value == RecorderStatus.READY) { "Already started" }
            capture.open()
            try {
                encoder.start(capture.format)
            } catch (e: IOException) {
                capture.close()
                throw e
            }
            capture.start()
            _status.value = RecorderStatus.RECORDING
            thread =
                Thread(::captureLoop, "notes-recorder").apply {
                    isDaemon = true
                    start()
                }
        }
    }

    fun pause() {
        synchronized(lock) {
            if (_status.value != RecorderStatus.RECORDING) return
            _status.value = RecorderStatus.PAUSED
            capture.stop()
            _level.value = 0f
        }
    }

    fun resume() {
        synchronized(lock) {
            if (_status.value != RecorderStatus.PAUSED) return
            capture.start()
            _status.value = RecorderStatus.RECORDING
            lock.notifyAll()
        }
    }

    /**
     * Ends the recording, once. Returns the recording, or `null` if nothing was recorded (never
     * started, or stopped before any sound came): the file is then dropped.
     *
     * @throws IOException if the file could not be made (a second call gives `null`)
     */
    fun stop(): Recording? {
        val thread: Thread?
        synchronized(lock) {
            if (ended) return result
            ended = true
            val before = _status.value
            _status.value = RecorderStatus.STOPPED
            lock.notifyAll()
            if (before == RecorderStatus.READY) return null
            thread = this.thread
        }
        capture.close()
        thread?.join(JOIN_MILLIS)
        _level.value = 0f
        failure?.let {
            encoder.cancel()
            throw it
        }
        if (frames.get() == 0L) {
            encoder.cancel()
            return null
        }
        val file =
            try {
                encoder.finish()
            } catch (e: IOException) {
                encoder.cancel()
                throw e
            }
        return Recording(file, elapsedMillis, encoder.extension).also { result = it }
    }

    /** Ends the recording and drops it ("Discard"). */
    fun cancel() {
        val thread: Thread?
        synchronized(lock) {
            if (ended) {
                result?.file?.delete()
                result = null
                return
            }
            ended = true
            _status.value = RecorderStatus.STOPPED
            lock.notifyAll()
            thread = this.thread
        }
        capture.close()
        thread?.join(JOIN_MILLIS)
        encoder.cancel()
    }

    private fun captureLoop() {
        val buffer = ByteArray(capture.format.bytesPerFrame * capture.format.sampleRate / CHUNKS)
        try {
            while (true) {
                synchronized(lock) { while (_status.value == RecorderStatus.PAUSED) lock.wait() }
                if (_status.value != RecorderStatus.RECORDING) break
                val read = capture.read(buffer, 0, buffer.size)
                if (read < 0) break
                if (read == 0) {
                    Thread.sleep(IDLE_MILLIS)
                    continue
                }
                synchronized(lock) {
                    // Paused or stopped while reading: this sound is not kept
                    if (_status.value != RecorderStatus.RECORDING) return@synchronized
                    encoder.write(buffer, 0, read)
                    frames.addAndGet((read / capture.format.bytesPerFrame).toLong())
                    _level.value = pcmLevel(buffer, read)
                }
            }
        } catch (e: IOException) {
            failure = e
            synchronized(lock) { _status.value = RecorderStatus.STOPPED }
        } catch (_: InterruptedException) {
            // Stopped
        }
    }

    private companion object {
        /** Sound is read by twentieths of a second. */
        const val CHUNKS = 20
        const val IDLE_MILLIS = 10L
        const val JOIN_MILLIS = 5_000L
    }
}
