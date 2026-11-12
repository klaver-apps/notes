package com.klaver.notes.debug

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Debug builds only: a recording made by the encoder of the phone (AAC in an MPEG-4 file, the
 * format of `MediaRecorder` with `OutputFormat.MPEG_4` and `AudioEncoder.AAC`) from a made-up tone,
 * without the microphone: the trials of the synchronisation check that the computer plays it (sous-
 * étape 12).
 */
object SyntheticAudio {
    private const val SAMPLE_RATE = 44_100
    private const val BIT_RATE = 96_000
    private const val TIMEOUT_MICROS = 10_000L
    private const val AMPLITUDE = 0.3
    private const val FRAMES_PER_BUFFER = 1_024

    /** Writes [seconds] of a tone of [frequency] Hz into [target] (`.m4a`). */
    fun write(target: File, seconds: Double, frequency: Double) {
        val format =
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(
                    MediaFormat.KEY_AAC_PROFILE,
                    MediaCodecInfo.CodecProfileLevel.AACObjectLC,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        val total = (seconds * SAMPLE_RATE).toLong()
        var frame = 0L
        var inputDone = false
        val info = MediaCodec.BufferInfo()
        try {
            while (true) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(TIMEOUT_MICROS)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!
                        buffer.clear()
                        val count =
                            minOf(
                                (total - frame).toInt(),
                                FRAMES_PER_BUFFER,
                                buffer.capacity() / 2,
                            )
                        val time = frame * 1_000_000L / SAMPLE_RATE
                        if (count <= 0) {
                            codec.queueInputBuffer(
                                index,
                                0,
                                0,
                                time,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            val samples =
                                ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) {
                                val t = (frame + i).toDouble() / SAMPLE_RATE
                                val value =
                                    sin(2 * PI * frequency * t) * AMPLITUDE * Short.MAX_VALUE
                                samples.putShort(value.roundToInt().toShort())
                            }
                            buffer.put(samples.array())
                            codec.queueInputBuffer(index, 0, count * 2, time, 0)
                            frame += count
                        }
                    }
                }
                val out = codec.dequeueOutputBuffer(info, TIMEOUT_MICROS)
                when {
                    out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }
                    out >= 0 -> {
                        val data = codec.getOutputBuffer(out)!!
                        val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (!config && info.size > 0 && track >= 0) {
                            muxer.writeSampleData(track, data, info)
                        }
                        codec.releaseOutputBuffer(out, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
        } finally {
            codec.stop()
            codec.release()
            if (track >= 0) muxer.stop()
            muxer.release()
        }
    }
}
