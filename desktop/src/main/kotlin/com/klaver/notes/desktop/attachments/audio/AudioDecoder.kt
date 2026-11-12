package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.UnsupportedAudioFileException

/** The sound of a recording file, decoded, from a given place. */
interface AudioDecoder : AutoCloseable {
    /** What [read] gives. */
    val format: PcmFormat

    /** Reads at most [length] bytes of sound; -1 at the end. */
    fun read(buffer: ByteArray, offset: Int, length: Int): Int

    override fun close()

    companion object {
        /**
         * Decodes [file] from [startMillis]: with `ffmpeg` any recording (the AAC of Android,
         * WAV…), without it only what Java reads (WAV).
         *
         * @throws IOException if the file can't be decoded
         */
        fun open(file: File, startMillis: Long, ffmpeg: Ffmpeg?): AudioDecoder =
            if (ffmpeg != null) FfmpegDecoder(ffmpeg, file, startMillis)
            else JavaSoundDecoder(file, startMillis)
    }
}

/** Any recording, decoded by `ffmpeg` to [PcmFormat.PLAYBACK]. */
class FfmpegDecoder(ffmpeg: Ffmpeg, file: File, startMillis: Long) : AudioDecoder {
    override val format = PcmFormat.PLAYBACK
    private val run =
        ffmpeg.start(
            "-nostdin",
            "-ss",
            "%.3f".format(java.util.Locale.ROOT, startMillis / MILLIS),
            "-i",
            file.path,
            "-vn",
            "-f",
            "s16le",
            "-ac",
            format.channels.toString(),
            "-ar",
            format.sampleRate.toString(),
            "pipe:1",
        )
    private val output: InputStream = run.output
    @Volatile private var closed = false

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) return -1
        val read =
            try {
                output.read(buffer, offset, length)
            } catch (e: IOException) {
                if (closed) return -1
                throw e
            }
        if (read < 0 && !closed) {
            // The end: did ffmpeg read the file?
            run.await()
        }
        return read
    }

    override fun close() {
        closed = true
        run.kill()
    }

    private companion object {
        const val MILLIS = 1000.0
    }
}

/** A WAV file (or what else Java reads), without `ffmpeg`. */
class JavaSoundDecoder(file: File, startMillis: Long) : AudioDecoder {
    private val stream: AudioInputStream
    override val format: PcmFormat

    init {
        val source =
            try {
                AudioSystem.getAudioInputStream(file)
            } catch (e: UnsupportedAudioFileException) {
                throw IOException("Not a sound Java can read without ffmpeg", e)
            }
        val original = source.format
        val target =
            AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                original.sampleRate,
                PcmFormat.BITS_PER_SAMPLE,
                original.channels,
                original.channels * PcmFormat.BYTES_PER_SAMPLE,
                original.sampleRate,
                false,
            )
        stream =
            if (original.matches(target)) source
            else
                try {
                    AudioSystem.getAudioInputStream(target, source)
                } catch (e: IllegalArgumentException) {
                    source.close()
                    throw IOException("Sound format not supported", e)
                }
        format = PcmFormat(original.sampleRate.toInt(), original.channels)
        val skip = format.framesOf(startMillis) * format.bytesPerFrame
        var skipped = 0L
        while (skipped < skip) {
            val step = stream.skip(skip - skipped)
            if (step <= 0) break
            skipped += step
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val frames = length / format.bytesPerFrame * format.bytesPerFrame
        return stream.read(buffer, offset, frames)
    }

    override fun close() = stream.close()
}
