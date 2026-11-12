package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The recording and the playing of the app, with a made-up sound (never the microphone of the
 * computer) and a silent output (nothing on its speakers): the files made are those Android plays
 * (AAC in MPEG-4 with `ffmpeg`, WAV without), they hold the sound recorded, the pauses are not
 * recorded, and the player follows play, pause, jumps and the end.
 */
class AudioPipelineTest {
    private val dir: File = Files.createTempDirectory("notes-audio-test").toFile()

    @After fun tearDown() = check(dir.deleteRecursively())

    private fun record(
        encoder: AudioEncoder,
        seconds: Double,
        frequency: Double = 440.0,
    ): Recording {
        val frames = (seconds * PcmFormat.RECORDING.sampleRate).toLong()
        val capture =
            SyntheticCapture(frequency = frequency, realTime = false, limitFrames = frames)
        val recorder = AudioRecorder(capture, encoder)
        recorder.start()
        // The made-up sound ends after these frames
        while (recorder.elapsedMillis < PcmFormat.RECORDING.millisOf(frames)) Thread.sleep(1)
        return checkNotNull(recorder.stop())
    }

    @Test
    fun aacFileIsTheFormatOfAndroid() {
        val ffmpeg = requireFfmpeg()
        val recording = record(AacEncoder(ffmpeg, File(dir, "a.m4a")), seconds = 2.0)
        assertEquals("m4a", recording.extension)
        val probe = probe(recording.file)
        // MediaRecorder of Android: OutputFormat.MPEG_4 + AudioEncoder.AAC (AAC LC)
        assertEquals("aac", probe["codec_name"])
        assertEquals("LC", probe["profile"])
        assertEquals("1", probe["channels"])
        assertTrue(probe["format_name"].orEmpty(), "mp4" in probe["format_name"].orEmpty())
        val duration = (probe.getValue("duration").toDouble() * 1000).toLong()
        assertTrue("$duration", duration in 1_900..2_200)
        assertTrue("${recording.durationMillis}", recording.durationMillis in 1_950..2_150)
        // About 64 kb/s: 16 KB for 2 s
        assertTrue("${recording.file.length()}", recording.file.length() in 8_000..40_000)
    }

    @Test
    fun aacFileHoldsTheSoundRecorded() {
        val ffmpeg = requireFfmpeg()
        val recording =
            record(AacEncoder(ffmpeg, File(dir, "a.m4a")), seconds = 1.0, frequency = 440.0)
        val pcm = FfmpegDecoder(ffmpeg, recording.file, 0).readAll()
        val format = PcmFormat.PLAYBACK
        val millis = format.millisOf((pcm.size / format.bytesPerFrame).toLong())
        assertTrue("$millis", millis in 950..1_150)
        assertTrue(toneStrength(pcm, format, 440.0) > 0.8)
        assertTrue(toneStrength(pcm, format, 1_000.0) < 0.1)
    }

    @Test
    fun decoderStartsWhereAsked() {
        val ffmpeg = requireFfmpeg()
        val recording = record(AacEncoder(ffmpeg, File(dir, "a.m4a")), seconds = 2.0)
        val pcm = FfmpegDecoder(ffmpeg, recording.file, 1_500).readAll()
        val format = PcmFormat.PLAYBACK
        val millis = format.millisOf((pcm.size / format.bytesPerFrame).toLong())
        assertTrue("$millis", millis in 400..650)
    }

    @Test
    fun wavFileWithoutFfmpeg() {
        val recording = record(WavEncoder(File(dir, "a.wav")), seconds = 1.0, frequency = 660.0)
        assertEquals("wav", recording.extension)
        assertEquals(44L + 48_000 * 2, recording.file.length())
        val decoder = JavaSoundDecoder(recording.file, 0)
        assertEquals(PcmFormat.RECORDING, decoder.format)
        val pcm = decoder.readAll()
        assertEquals(48_000 * 2, pcm.size)
        assertTrue(toneStrength(pcm, PcmFormat.RECORDING, 660.0) > 0.9)
        // From the middle
        assertEquals(24_000 * 2, JavaSoundDecoder(recording.file, 500).readAll().size)
    }

    @Test
    fun pausesAreNotRecorded() {
        val recorder =
            AudioRecorder(SyntheticCapture(realTime = true), WavEncoder(File(dir, "p.wav")))
        recorder.start()
        assertEquals(RecorderStatus.RECORDING, recorder.status.value)
        Thread.sleep(400)
        recorder.pause()
        assertEquals(RecorderStatus.PAUSED, recorder.status.value)
        val atPause = recorder.elapsedMillis
        Thread.sleep(500)
        assertEquals(atPause, recorder.elapsedMillis)
        recorder.resume()
        Thread.sleep(400)
        val recording = checkNotNull(recorder.stop())
        assertEquals(RecorderStatus.STOPPED, recorder.status.value)
        assertTrue("${recording.durationMillis}", recording.durationMillis in 600..1_100)
        // A second stop gives the same recording
        assertEquals(recording, recorder.stop())
    }

    @Test
    fun nothingRecordedGivesNoFile() {
        val file = File(dir, "n.wav")
        val recorder = AudioRecorder(SyntheticCapture(), WavEncoder(file))
        assertNull(recorder.stop())
        assertTrue(!file.exists())
    }

    @Test
    fun cancelDropsTheFile() {
        val file = File(dir, "c.wav")
        val recorder = AudioRecorder(SyntheticCapture(), WavEncoder(file))
        recorder.start()
        Thread.sleep(200)
        recorder.cancel()
        assertTrue(!file.exists())
    }

    @Test
    fun noMicrophoneIsTold() {
        val capture =
            object : AudioCapture by SyntheticCapture() {
                override fun open() = throw AudioUnavailableException("none")
            }
        val recorder = AudioRecorder(capture, WavEncoder(File(dir, "m.wav")))
        try {
            recorder.start()
            throw AssertionError("started")
        } catch (_: AudioUnavailableException) {
            assertEquals(RecorderStatus.READY, recorder.status.value)
        }
    }

    @Test
    fun playerPlaysPausesJumpsAndEnds() {
        val recording = record(WavEncoder(File(dir, "s.wav")), seconds = 2.0)
        val output = SilentOutput(speed = 2.0)
        val player =
            AudioPlayer(recording.file, 2_000, output) { file, start ->
                JavaSoundDecoder(file, start)
            }
        player.use {
            assertEquals(PlayerStatus.READY, player.state.value.status)
            player.play()
            assertEquals(PlayerStatus.PLAYING, player.state.value.status)
            awaitPosition(player, 400)
            player.pause()
            assertEquals(PlayerStatus.PAUSED, player.state.value.status)
            val paused = player.positionMillis
            Thread.sleep(300)
            assertEquals(paused, player.positionMillis)

            player.seek(1_500)
            assertEquals(1_500, player.positionMillis)
            assertEquals(PlayerStatus.PAUSED, player.state.value.status)
            player.play()
            awaitStatus(player, PlayerStatus.COMPLETED)
            assertEquals(2_000, player.positionMillis)
            // From 1.5 s: half a second played since the jump
            assertTrue("${output.totalFrames}", output.totalFrames >= 24_000)

            // Played again from the start
            player.play()
            assertEquals(PlayerStatus.PLAYING, player.state.value.status)
            assertTrue(player.positionMillis < 1_000)
        }
    }

    @Test
    fun playerFindsTheLengthItDidNotKnow() {
        val recording = record(WavEncoder(File(dir, "u.wav")), seconds = 0.5)
        val player =
            AudioPlayer(recording.file, null, SilentOutput(speed = 4.0)) { file, start ->
                JavaSoundDecoder(file, start)
            }
        player.use {
            player.play()
            awaitStatus(player, PlayerStatus.COMPLETED)
            assertEquals(500L, player.state.value.durationMillis)
        }
    }

    @Test
    fun unreadableFileIsAnError() {
        val file = File(dir, "x.m4a").apply { writeText("not a sound") }
        val player =
            AudioPlayer(file, 1_000, SilentOutput()) { f, start -> JavaSoundDecoder(f, start) }
        player.use {
            player.play()
            awaitStatus(player, PlayerStatus.ERROR)
        }
    }

    private fun awaitPosition(player: AudioPlayer, millis: Long) {
        val end = System.currentTimeMillis() + TIMEOUT
        while (player.positionMillis < millis) {
            check(System.currentTimeMillis() < end) { "Still at ${player.positionMillis}" }
            Thread.sleep(10)
        }
    }

    private fun awaitStatus(player: AudioPlayer, status: PlayerStatus) {
        val end = System.currentTimeMillis() + TIMEOUT
        while (player.state.value.status != status) {
            check(System.currentTimeMillis() < end) { "Still ${player.state.value}" }
            Thread.sleep(10)
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
