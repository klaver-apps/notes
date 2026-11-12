package com.klaver.notes.desktop.attachments.audio

import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.TargetDataLine
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Where a recording comes from: the microphone ([MicrophoneCapture]) or, in the tests and the
 * trials, a made-up sound ([SyntheticCapture]): the tests never use the microphone of the computer.
 */
interface AudioCapture : AutoCloseable {
    val format: PcmFormat

    /**
     * Gets the source ready.
     *
     * @throws AudioUnavailableException if there is none
     */
    fun open()

    /** Starts (or goes on) capturing. */
    fun start()

    /** Stops capturing for a while (pause): [read] gives nothing until [start]. */
    fun stop()

    /**
     * Reads at most [length] bytes of sound (whole frames) into [buffer] at [offset]; blocks while
     * capturing and nothing is there yet. 0 when stopped, -1 once closed.
     */
    fun read(buffer: ByteArray, offset: Int, length: Int): Int

    override fun close()
}

/** The microphone of the computer, through the sound system of Java (ALSA, PipeWire or Pulse). */
class MicrophoneCapture(override val format: PcmFormat = PcmFormat.RECORDING) : AudioCapture {
    private var line: TargetDataLine? = null
    @Volatile private var closed = false

    override fun open() {
        val audioFormat = format.toJavaSound()
        val info = DataLine.Info(TargetDataLine::class.java, audioFormat)
        if (!AudioSystem.isLineSupported(info)) {
            throw AudioUnavailableException("No microphone")
        }
        try {
            val line = AudioSystem.getLine(info) as TargetDataLine
            line.open(audioFormat, format.bytesPerFrame * format.sampleRate / BUFFERS_PER_SECOND)
            this.line = line
        } catch (e: LineUnavailableException) {
            throw AudioUnavailableException("Microphone unavailable", e)
        } catch (e: IllegalArgumentException) {
            throw AudioUnavailableException("Microphone unavailable", e)
        } catch (e: SecurityException) {
            throw AudioUnavailableException("Microphone not allowed", e)
        }
    }

    override fun start() {
        line?.start()
    }

    override fun stop() {
        line?.let {
            it.stop()
            // What was captured just before the pause is not part of the recording
            it.flush()
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val line = line ?: return -1
        if (closed) return -1
        val frames = length / format.bytesPerFrame * format.bytesPerFrame
        return line.read(buffer, offset, frames)
    }

    override fun close() {
        closed = true
        line?.close()
        line = null
    }

    private companion object {
        /** A buffer of a quarter of a second. */
        const val BUFFERS_PER_SECOND = 4
    }
}

/**
 * A made-up sound in place of the microphone: a tone of [frequency] Hz, at the pace of a real
 * microphone when [realTime] (else as fast as it is read), ending after [limitFrames] frames if
 * given. For the tests and the trials only: the microphone of the computer is never used by them.
 */
class SyntheticCapture(
    override val format: PcmFormat = PcmFormat.RECORDING,
    private val frequency: Double = DEFAULT_FREQUENCY,
    private val amplitude: Double = DEFAULT_AMPLITUDE,
    private val realTime: Boolean = true,
    private val limitFrames: Long? = null,
) : AudioCapture {
    private val lock = Object()
    private var started = false
    private var closed = false
    private var opened = false
    private var frame = 0L

    /** The frames given so far (not counting the pauses). */
    val framesCaptured: Long
        get() = synchronized(lock) { frame }

    override fun open() {
        opened = true
    }

    override fun start() =
        synchronized(lock) {
            check(opened) { "Not opened" }
            started = true
            lock.notifyAll()
        }

    override fun stop() = synchronized(lock) { started = false }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        var frames = length / format.bytesPerFrame
        val first: Long
        synchronized(lock) {
            if (closed) return -1
            if (!started) return 0
            if (limitFrames != null) {
                frames = minOf(frames.toLong(), limitFrames - frame).toInt()
                if (frames <= 0) return -1
            }
            first = frame
            frame += frames
        }
        var position = offset
        for (i in 0 until frames) {
            val time = (first + i).toDouble() / format.sampleRate
            val sample = (sin(2 * PI * frequency * time) * amplitude * Short.MAX_VALUE).roundToInt()
            repeat(format.channels) {
                buffer[position++] = sample.toByte()
                buffer[position++] = (sample shr BITS_PER_BYTE).toByte()
            }
        }
        if (realTime) {
            try {
                Thread.sleep(format.millisOf(frames.toLong()))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        return frames * format.bytesPerFrame
    }

    override fun close() =
        synchronized(lock) {
            closed = true
            lock.notifyAll()
        }

    companion object {
        const val DEFAULT_FREQUENCY = 440.0
        const val DEFAULT_AMPLITUDE = 0.3
        private const val BITS_PER_BYTE = 8
    }
}
