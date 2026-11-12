package com.klaver.notes.desktop.attachments.audio

import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine

/**
 * Where a recording is played: the speakers ([SpeakerOutput]) or, in the tests, nowhere
 * ([SilentOutput]).
 */
interface AudioOutput : AutoCloseable {
    /**
     * Gets ready for sound of [format].
     *
     * @throws AudioUnavailableException if there is no sound output
     */
    fun open(format: PcmFormat)

    fun start()

    /**
     * Writes sound to play; blocks while the output is full. Returns early when [flush] or [close]
     * is called meanwhile.
     */
    fun write(buffer: ByteArray, offset: Int, length: Int)

    /** Waits for the sound written to be played. */
    fun drain()

    /** Drops the sound written and not played yet; [playedFrames] starts again from 0. */
    fun flush()

    /** The frames played since [open] or the last [flush]. */
    val playedFrames: Long

    override fun close()
}

/** The speakers (or headphones) of the computer, through the sound system of Java. */
class SpeakerOutput : AudioOutput {
    private var line: SourceDataLine? = null
    private var format: PcmFormat? = null
    private var base = 0L

    override fun open(format: PcmFormat) {
        if (line != null && this.format == format) return
        close()
        val audioFormat = format.toJavaSound()
        try {
            val line =
                AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java, audioFormat))
                    as SourceDataLine
            line.open(audioFormat, format.bytesPerFrame * format.sampleRate / BUFFERS_PER_SECOND)
            this.line = line
            this.format = format
            base = 0
        } catch (e: LineUnavailableException) {
            throw AudioUnavailableException("No sound output", e)
        } catch (e: IllegalArgumentException) {
            throw AudioUnavailableException("No sound output", e)
        }
    }

    override fun start() {
        line?.start()
    }

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        line?.write(buffer, offset, length)
    }

    override fun drain() {
        line?.drain()
    }

    override fun flush() {
        val line = line ?: return
        line.stop()
        line.flush()
        base = line.longFramePosition
    }

    override val playedFrames: Long
        get() = line?.let { it.longFramePosition - base } ?: 0

    override fun close() {
        line?.close()
        line = null
        format = null
    }

    private companion object {
        /** A buffer of a fifth of a second: a pause or a jump is heard at once. */
        const val BUFFERS_PER_SECOND = 5
    }
}

/**
 * Plays nothing, at the pace of a real output ([speed] times faster): the tests of the player hear
 * nothing on the speakers of the computer.
 */
class SilentOutput(private val speed: Double = 1.0) : AudioOutput {
    private val lock = Object()
    private var format: PcmFormat? = null
    private var frames = 0L
    private var started = false
    private var generation = 0

    /** All the frames written, flushes included. */
    @Volatile
    var totalFrames = 0L
        private set

    override fun open(format: PcmFormat) = synchronized(lock) { this.format = format }

    override fun start() =
        synchronized(lock) {
            started = true
            lock.notifyAll()
        }

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        val format = synchronized(lock) { format } ?: return
        val count = (length / format.bytesPerFrame).toLong()
        val myGeneration = synchronized(lock) { generation }
        val millis = (format.millisOf(count) / speed).toLong()
        val end = System.nanoTime() + millis * NANOS_PER_MILLI
        synchronized(lock) {
            while (true) {
                if (generation != myGeneration) return
                val left = (end - System.nanoTime()) / NANOS_PER_MILLI
                if (started && left <= 0) break
                lock.wait(if (started) left.coerceAtLeast(1) else WAIT_MILLIS)
            }
            frames += count
            totalFrames += count
        }
    }

    override fun drain() = Unit

    override fun flush() =
        synchronized(lock) {
            started = false
            frames = 0
            generation++
            lock.notifyAll()
        }

    override val playedFrames: Long
        get() = synchronized(lock) { frames }

    override fun close() = flush()

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val WAIT_MILLIS = 50L
    }
}
