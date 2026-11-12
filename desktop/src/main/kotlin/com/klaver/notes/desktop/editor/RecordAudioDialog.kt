package com.klaver.notes.desktop.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.attachments.audio.AudioUnavailableException
import com.klaver.notes.desktop.attachments.audio.RecorderStatus
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_no_microphone
import com.klaver.notes.desktop.resources.discard
import com.klaver.notes.desktop.resources.pause
import com.klaver.notes.desktop.resources.record_audio
import com.klaver.notes.desktop.resources.recording
import com.klaver.notes.desktop.resources.resume
import com.klaver.notes.desktop.resources.save
import com.klaver.notes.desktop.resources.save_recording
import com.klaver.notes.desktop.resources.something_went_wrong
import com.klaver.notes.desktop.resources.start
import com.klaver.notes.desktop.resources.stop
import java.io.IOException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

const val RECORD_DIALOG_TAG = "record-dialog"
const val RECORD_TIMER_TAG = "record-timer"

/**
 * Records a message, as `RecordAudioActivity` of Android: the time recorded, "Start", "Pause",
 * "Resume", "Stop" (the recording joins the note). Closed while recording (Escape, "Cancel"), it
 * asks whether to save the recording ("Save" or "Discard"). The level of the sound shows that the
 * microphone hears.
 */
@Composable
internal fun RecordAudioDialog(controller: AttachmentsController, onClose: () -> Unit) {
    val recorder = remember { controller.newRecorder() }
    val status by recorder.status.collectAsState()
    val level by recorder.level.collectAsState()
    var elapsed by remember { mutableLongStateOf(0L) }
    var problem by remember { mutableStateOf<String?>(null) }
    var askSave by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(false) }
    val noMicrophone = stringResource(Res.string.desktop_no_microphone)
    val failed = stringResource(Res.string.something_went_wrong)

    LaunchedEffect(status) {
        while (status == RecorderStatus.RECORDING) {
            elapsed = recorder.elapsedMillis
            delay(TICK_MILLIS)
        }
        elapsed = recorder.elapsedMillis
    }
    // The window closed meanwhile: nothing is kept
    DisposableEffect(recorder) { onDispose { if (!closed) recorder.cancel() } }

    fun stop() {
        closed = true
        onClose()
        controller.endRecording(recorder)
    }

    fun discard() {
        closed = true
        recorder.cancel()
        onClose()
    }

    fun dismiss() {
        when (status) {
            RecorderStatus.RECORDING,
            RecorderStatus.PAUSED -> askSave = true
            else -> discard()
        }
    }

    if (askSave) {
        ArdoiseConfirmationDialog(
            title = stringResource(Res.string.save_recording),
            confirmLabel = stringResource(Res.string.save),
            onConfirm = ::stop,
            onCancel = ::discard,
            cancelLabel = stringResource(Res.string.discard),
        )
        return
    }

    ArdoiseDialog(
        title = stringResource(Res.string.record_audio),
        onDismissRequest = ::dismiss,
        modifier = Modifier.testTag(RECORD_DIALOG_TAG),
    ) {
        Text(
            text = formatElapsed(elapsed),
            style = ArdoiseTheme.textStyles.largeTitle.copy(fontSize = TIMER_SIZE),
            color = ArdoiseTheme.colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag(RECORD_TIMER_TAG),
        )
        Text(
            text =
                problem
                    ?: when (status) {
                        RecorderStatus.RECORDING -> stringResource(Res.string.recording)
                        RecorderStatus.PAUSED -> stringResource(Res.string.pause)
                        else -> ""
                    },
            style = ArdoiseTheme.textStyles.subtext,
            color =
                if (problem != null) ArdoiseTheme.colors.danger
                else ArdoiseTheme.colors.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space1),
        )
        LinearProgressIndicator(
            progress = { if (status == RecorderStatus.RECORDING) level.coerceIn(0f, 1f) else 0f },
            color = ArdoiseTheme.colors.accent,
            trackColor = ArdoiseTheme.colors.surfaceHigh,
            // A level, not a progress: no end mark
            drawStopIndicator = {},
            gapSize = 0.dp,
            modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space4),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space6),
            horizontalArrangement =
                Arrangement.spacedBy(ArdoiseDimens.space2, Alignment.CenterHorizontally),
        ) {
            ArdoiseButton(
                text =
                    stringResource(
                        when (status) {
                            RecorderStatus.RECORDING -> Res.string.pause
                            RecorderStatus.PAUSED -> Res.string.resume
                            else -> Res.string.start
                        }
                    ),
                icon =
                    if (status == RecorderStatus.RECORDING) ArdoiseIcons.PauseFill
                    else ArdoiseIcons.Mic,
                enabled = status != RecorderStatus.STOPPED,
                onClick = {
                    when (status) {
                        RecorderStatus.READY ->
                            try {
                                recorder.start()
                                problem = null
                            } catch (e: AudioUnavailableException) {
                                AppLog.warning("Pas de micro : ${e.message}")
                                problem = noMicrophone
                            } catch (e: IOException) {
                                AppLog.warning("Enregistrement impossible", e)
                                problem = failed
                            }
                        RecorderStatus.RECORDING -> recorder.pause()
                        RecorderStatus.PAUSED -> recorder.resume()
                        RecorderStatus.STOPPED -> Unit
                    }
                },
            )
            ArdoiseButton(
                text = stringResource(Res.string.stop),
                icon = ArdoiseIcons.StopFill,
                variant = ArdoiseButtonVariant.Tonal,
                enabled = status == RecorderStatus.RECORDING || status == RecorderStatus.PAUSED,
                onClick = ::stop,
            )
        }
    }
}

private const val TICK_MILLIS = 100L
private val TIMER_SIZE = 48.sp
