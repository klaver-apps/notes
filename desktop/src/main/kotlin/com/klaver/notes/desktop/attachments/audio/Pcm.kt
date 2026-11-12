package com.klaver.notes.desktop.attachments.audio

import java.io.IOException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Raw sound: signed 16-bit samples, little endian, [channels] interleaved, [sampleRate] frames a
 * second. What is captured, encoded, decoded and played.
 */
data class PcmFormat(val sampleRate: Int, val channels: Int) {
    val bytesPerFrame: Int
        get() = BYTES_PER_SAMPLE * channels

    /** The milliseconds of [frames] frames. */
    fun millisOf(frames: Long): Long = frames * MILLIS / sampleRate

    /** The frames of [millis] milliseconds. */
    fun framesOf(millis: Long): Long = millis * sampleRate / MILLIS

    fun toJavaSound() =
        javax.sound.sampled.AudioFormat(
            sampleRate.toFloat(),
            BITS_PER_SAMPLE,
            channels,
            true,
            false,
        )

    companion object {
        const val BYTES_PER_SAMPLE = 2
        const val BITS_PER_SAMPLE = 16
        private const val MILLIS = 1000L

        /** What the app records: mono, at the rate of the sound server of the desktop. */
        val RECORDING = PcmFormat(sampleRate = 48_000, channels = 1)

        /** What the app plays: every recording is decoded to it. */
        val PLAYBACK = PcmFormat(sampleRate = 48_000, channels = 2)
    }
}

/** No microphone (or no sound output) can be used. */
class AudioUnavailableException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * The loudness of [length] bytes of [buffer] (16-bit samples), from 0 (silence) to 1: the level
 * shown while recording.
 */
fun pcmLevel(buffer: ByteArray, length: Int): Float {
    val samples = length / PcmFormat.BYTES_PER_SAMPLE
    if (samples == 0) return 0f
    var sum = 0.0
    for (i in 0 until samples) {
        val sample = sampleAt(buffer, i * PcmFormat.BYTES_PER_SAMPLE)
        sum += sample.toDouble() * sample
    }
    return (sqrt(sum / samples) / Short.MAX_VALUE).toFloat().coerceIn(0f, 1f)
}

/**
 * How strong the tone of [frequency] Hz is in the first channel of [pcm] (Goertzel), relative to
 * the whole sound: near 1 for a pure tone of this frequency, near 0 for another one. The tests and
 * the trials check with it that a recording holds the made-up sound recorded.
 */
fun toneStrength(pcm: ByteArray, format: PcmFormat, frequency: Double): Double {
    val frames = pcm.size / format.bytesPerFrame
    val coefficient = 2 * cos(2 * PI * frequency / format.sampleRate)
    var previous = 0.0
    var beforePrevious = 0.0
    var energy = 0.0
    for (i in 0 until frames) {
        val sample = sampleAt(pcm, i * format.bytesPerFrame).toShort().toDouble()
        energy += sample * sample
        val current = sample + coefficient * previous - beforePrevious
        beforePrevious = previous
        previous = current
    }
    val power =
        previous * previous + beforePrevious * beforePrevious -
            coefficient * previous * beforePrevious
    if (energy == 0.0) return 0.0
    return sqrt(power / (energy * frames / 2))
}

/** All the sound of [decoder], decoded (a short recording: the trials). */
fun AudioDecoder.readAll(): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(READ_BUFFER_BYTES)
    use {
        while (true) {
            val read = read(buffer, 0, buffer.size)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
    }
    return out.toByteArray()
}

private const val READ_BUFFER_BYTES = 8192

/** The sample at [offset] of [buffer] (16-bit, little endian). */
internal fun sampleAt(buffer: ByteArray, offset: Int): Int =
    (buffer[offset].toInt() and BYTE_MASK) or (buffer[offset + 1].toInt() shl BITS_PER_BYTE)

private const val BYTE_MASK = 0xff
private const val BITS_PER_BYTE = 8
