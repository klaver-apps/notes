package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue

/** The `ffmpeg` of the computer; the test is skipped without it. */
internal fun requireFfmpeg(): Ffmpeg {
    val ffmpeg = Ffmpeg.find()
    assumeTrue("ffmpeg is not installed", ffmpeg != null)
    return ffmpeg!!
}

/** What `ffprobe` says of [file]: `key=value` lines of its stream and its container. */
internal fun probe(file: File): Map<String, String> {
    val ffprobe = File(requireFfmpeg().executable.parentFile, "ffprobe")
    assumeTrue("ffprobe is not installed", ffprobe.canExecute())
    val process =
        ProcessBuilder(
                ffprobe.path,
                "-v",
                "error",
                "-show_entries",
                "stream=codec_name,profile,sample_rate,channels:format=format_name,duration:" +
                    "format_tags=major_brand",
                "-of",
                "default=noprint_wrappers=1",
                file.path,
            )
            .redirectErrorStream(true)
            .start()
    val text = process.inputStream.bufferedReader().readText()
    process.waitFor(30, TimeUnit.SECONDS)
    return text
        .lines()
        .filter { '=' in it }
        .associate { it.substringBefore('=').removePrefix("TAG:") to it.substringAfter('=') }
}
