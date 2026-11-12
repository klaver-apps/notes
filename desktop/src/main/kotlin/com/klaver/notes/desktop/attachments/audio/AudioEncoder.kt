package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Turns the sound of a recording into a file the Android app plays: [AacEncoder] (its own format,
 * AAC in an MPEG-4 file) when `ffmpeg` is there, [WavEncoder] otherwise.
 */
interface AudioEncoder {
    /** The extension of the file made (`m4a`, `wav`), for the name of the attachment. */
    val extension: String

    /** Starts the file [target] for sound of [format]. */
    fun start(format: PcmFormat)

    fun write(bytes: ByteArray, offset: Int, length: Int)

    /**
     * Ends the file and returns it, complete.
     *
     * @throws IOException if it can't be made
     */
    fun finish(): File

    /** Drops the file. */
    fun cancel()

    companion object {
        /** The encoder of the app: AAC with [ffmpeg], WAV without, writing [target]. */
        fun preferred(ffmpeg: Ffmpeg?, target: (extension: String) -> File): AudioEncoder =
            if (ffmpeg != null) AacEncoder(ffmpeg, target(AacEncoder.EXTENSION))
            else WavEncoder(target(WavEncoder.EXTENSION))
    }
}

/**
 * AAC (LC) in an MPEG-4 file, `.m4a`: what `MediaRecorder` of the Android app makes
 * (`OutputFormat.MPEG_4`, `AudioEncoder.AAC`). Encoded by `ffmpeg` while the sound comes; the index
 * of the file is at its start (`faststart`).
 */
class AacEncoder(
    private val ffmpeg: Ffmpeg,
    private val target: File,
    private val bitRate: Int = BIT_RATE,
) : AudioEncoder {
    override val extension = EXTENSION
    private var run: Ffmpeg.Run? = null
    private var input: OutputStream? = null

    override fun start(format: PcmFormat) {
        val run =
            ffmpeg.start(
                "-f",
                "s16le",
                "-ar",
                format.sampleRate.toString(),
                "-ac",
                format.channels.toString(),
                "-i",
                "pipe:0",
                "-vn",
                "-c:a",
                "aac",
                "-b:a",
                bitRate.toString(),
                "-movflags",
                "+faststart",
                "-f",
                "mp4",
                "-y",
                target.path,
            )
        this.run = run
        input = run.input.buffered(BUFFER_BYTES)
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        val input = checkNotNull(input) { "Not started" }
        try {
            input.write(bytes, offset, length)
        } catch (e: IOException) {
            throw IOException("ffmpeg stopped: ${run?.errorText}", e)
        }
    }

    override fun finish(): File {
        val run = checkNotNull(run) { "Not started" }
        try {
            input?.close()
        } catch (e: IOException) {
            throw IOException("ffmpeg stopped: ${run.errorText}", e)
        }
        run.await()
        if (!target.isFile || target.length() == 0L) throw IOException("ffmpeg made no file")
        return target
    }

    override fun cancel() {
        run?.kill()
        run?.process?.waitFor()
        target.delete()
    }

    companion object {
        const val EXTENSION = "m4a"
        const val MIME_TYPE = "audio/mp4"
        /** 64 kb/s: clear speech, 0.5 MB a minute. */
        const val BIT_RATE = 64_000
        private const val BUFFER_BYTES = 64 * 1024
    }
}

/** WAV (PCM 16 bits): bigger files, but made without `ffmpeg`; Android plays them too. */
class WavEncoder(private val target: File) : AudioEncoder {
    override val extension = EXTENSION
    private var file: RandomAccessFile? = null
    private var format: PcmFormat? = null
    private var dataBytes = 0L

    override fun start(format: PcmFormat) {
        this.format = format
        val file = RandomAccessFile(target, "rw")
        file.setLength(0)
        file.write(header(format, 0))
        this.file = file
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        checkNotNull(file) { "Not started" }.write(bytes, offset, length)
        dataBytes += length
    }

    override fun finish(): File {
        val file = checkNotNull(file) { "Not started" }
        file.use {
            it.seek(0)
            it.write(header(checkNotNull(format), dataBytes))
        }
        this.file = null
        return target
    }

    override fun cancel() {
        try {
            file?.close()
        } finally {
            file = null
            target.delete()
        }
    }

    companion object {
        const val EXTENSION = "wav"
        private const val HEADER_BYTES = 44
        private const val FMT_CHUNK_BYTES = 16
        private const val PCM: Short = 1
        private const val RIFF_OVERHEAD = 36

        /** The header of a WAV file of [dataBytes] bytes of sound. */
        fun header(format: PcmFormat, dataBytes: Long): ByteArray {
            val data = dataBytes.coerceAtMost(Int.MAX_VALUE.toLong() - RIFF_OVERHEAD).toInt()
            return ByteBuffer.allocate(HEADER_BYTES)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray())
                .putInt(RIFF_OVERHEAD + data)
                .put("WAVE".toByteArray())
                .put("fmt ".toByteArray())
                .putInt(FMT_CHUNK_BYTES)
                .putShort(PCM)
                .putShort(format.channels.toShort())
                .putInt(format.sampleRate)
                .putInt(format.sampleRate * format.bytesPerFrame)
                .putShort(format.bytesPerFrame.toShort())
                .putShort(PcmFormat.BITS_PER_SAMPLE.toShort())
                .put("data".toByteArray())
                .putInt(data)
                .array()
        }
    }
}
