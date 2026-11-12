package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the player stands, as the states of `AudioPlayService` of Android. */
enum class PlayerStatus {
    READY,
    PLAYING,
    PAUSED,
    COMPLETED,
    ERROR,
}

/**
 * @property durationMillis the length of the recording: the one the note gives, or the one found by
 *   playing it to its end; `null` while unknown
 */
data class PlayerState(
    val status: PlayerStatus = PlayerStatus.READY,
    val durationMillis: Long? = null,
)

/**
 * Plays a recording file ([file], decrypted) into [output], as `AudioPlayService` and
 * `PlayAudioActivity` of Android: play, pause, jump to a place, the place played ([positionMillis])
 * and the length.
 *
 * Each "play" starts a decoder at the place to play from ([AudioDecoder.open]): a pause or a jump
 * stops it, the next "play" starts another one there. The sound goes on a thread of its own; the
 * functions are called from any thread.
 */
class AudioPlayer(
    private val file: File,
    durationMillis: Long?,
    private val output: AudioOutput,
    private val decoders: (file: File, startMillis: Long) -> AudioDecoder,
) : AutoCloseable {
    private val _state = MutableStateFlow(PlayerState(durationMillis = durationMillis))
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val lock = Object()
    private var worker: Worker? = null

    /** The place played when nothing plays. */
    private var position = 0L
    private var closed = false

    /** The last error, for the log (never the content). */
    @Volatile
    var error: IOException? = null
        private set

    /** The place played, in milliseconds. */
    val positionMillis: Long
        get() = synchronized(lock) { worker?.position() ?: position }

    fun play() {
        synchronized(lock) {
            if (closed || worker != null) return
            val duration = _state.value.durationMillis
            if (
                _state.value.status == PlayerStatus.COMPLETED ||
                    (duration != null && position >= duration)
            ) {
                position = 0
            }
            val worker = Worker(position, previous)
            this.worker = worker
            setStatus(PlayerStatus.PLAYING)
            worker.start()
        }
    }

    fun pause() {
        synchronized(lock) {
            val worker = worker ?: return
            position = worker.position()
            stopWorker(worker)
            setStatus(PlayerStatus.PAUSED)
        }
    }

    /** Plays, or pauses what plays (the button of the player). */
    fun toggle() {
        if (_state.value.status == PlayerStatus.PLAYING) pause() else play()
    }

    /** Goes to [millis]; goes on playing from there if it was playing. */
    fun seek(millis: Long) {
        synchronized(lock) {
            if (closed) return
            val duration = _state.value.durationMillis
            val target =
                millis.coerceAtLeast(0).let { if (duration != null) minOf(it, duration) else it }
            val playing = worker
            if (playing != null) stopWorker(playing)
            position = target
            if (_state.value.status == PlayerStatus.COMPLETED) setStatus(PlayerStatus.PAUSED)
            if (playing != null) {
                val worker = Worker(target, previous)
                this.worker = worker
                worker.start()
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            worker?.let(::stopWorker)
        }
        previous?.join(JOIN_MILLIS)
        output.close()
    }

    /** The last worker stopped: the next one waits for its end before it plays. */
    private var previous: Worker? = null

    /**
     * Stops [worker] without waiting for it (it may hold [lock] a moment to end); the next worker
     * waits for it.
     */
    private fun stopWorker(worker: Worker) {
        worker.stopping = true
        this.worker = null
        previous = worker
        output.flush()
        worker.decoder?.close()
    }

    private fun setStatus(status: PlayerStatus) {
        _state.value = _state.value.copy(status = status)
    }

    /** Plays from [start] until the end, or until it is stopped. */
    private inner class Worker(private val start: Long, private val after: Worker?) :
        Thread("notes-player") {
        @Volatile var stopping = false
        @Volatile var decoder: AudioDecoder? = null
        @Volatile private var format: PcmFormat? = null

        init {
            isDaemon = true
        }

        fun position(): Long {
            val format = format ?: return start
            return start + format.millisOf(output.playedFrames)
        }

        override fun run() {
            // The sound of the last worker must be out of the output before this one plays
            after?.join(JOIN_MILLIS)
            try {
                if (stopping) return
                val decoder = decoders(file, start)
                this.decoder = decoder
                decoder.use {
                    if (stopping) return
                    output.open(decoder.format)
                    output.flush()
                    format = decoder.format
                    output.start()
                    val buffer =
                        ByteArray(decoder.format.bytesPerFrame * decoder.format.sampleRate / CHUNKS)
                    while (!stopping) {
                        val read = decoder.read(buffer, 0, buffer.size)
                        if (read < 0) break
                        if (read > 0) output.write(buffer, 0, read)
                    }
                    if (!stopping) output.drain()
                }
                if (!stopping) completed()
            } catch (e: IOException) {
                if (!stopping) failed(e)
            }
        }

        private fun completed() {
            synchronized(lock) {
                if (worker !== this) return
                val end = position()
                worker = null
                position = end
                val duration = _state.value.durationMillis
                _state.value =
                    PlayerState(
                        PlayerStatus.COMPLETED,
                        // The end tells the length when the note doesn't
                        durationMillis = duration ?: end,
                    )
                position = _state.value.durationMillis ?: end
            }
        }

        private fun failed(e: IOException) {
            synchronized(lock) {
                if (worker !== this) return
                worker = null
                error = e
                setStatus(PlayerStatus.ERROR)
            }
        }
    }

    private companion object {
        const val CHUNKS = 20
        const val JOIN_MILLIS = 3_000L
    }
}
