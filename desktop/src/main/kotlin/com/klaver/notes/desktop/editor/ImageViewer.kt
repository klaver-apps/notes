package com.klaver.notes.desktop.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.back
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.next
import com.klaver.notes.desktop.resources.previous
import com.klaver.notes.desktop.resources.save_as
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import org.jetbrains.compose.resources.stringResource

const val IMAGE_VIEWER_TAG = "image-viewer"

/**
 * An image of the note in the whole window, as `ViewImageActivity` of Android: "2 / 3" in the bar,
 * "Save as…" (the icon of Android's) and "Delete" (after a question), the previous and the next
 * image (buttons, ← and →, the wheel and the touchpad: one image per gesture, no loop, G4 of 21g);
 * Escape or "Back" closes it.
 */
@Composable
internal fun ImageViewer(
    images: List<NoteFile>,
    index: Int,
    controller: AttachmentsController,
    availability: Availability,
    editable: Boolean,
    onIndex: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val image = images.getOrNull(index) ?: return
    // Read by the wheel when its events come (G4 of 21g)
    val shown by rememberUpdatedState(index)
    val count by rememberUpdatedState(images.size)
    val move by rememberUpdatedState(onIndex)
    val wheel = remember { ImageWheel() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }
    val state = availability.of(AttachmentKind.IMAGE, image.localName)
    // Behind an image shown alone: the dark background of the design whatever the theme, as the
    // viewers of photos, with its ink
    val viewer = remember {
        ardoiseColors(isDark = true, isHighContrast = false, DefaultArdoiseAccent)
    }
    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(viewer.bg)
                .testTag(IMAGE_VIEWER_TAG)
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> onClose()
                        Key.DirectionLeft -> if (index > 0) onIndex(index - 1)
                        Key.DirectionRight -> if (index < images.size - 1) onIndex(index + 1)
                        Key.Delete ->
                            if (editable) controller.deletion = AttachmentDeletion.Image(image)
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .focusable()
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(ArdoiseDimens.topBar)
                    .padding(horizontal = ArdoiseDimens.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArdoiseIconButton(
                ArdoiseIcons.ArrowBack,
                stringResource(Res.string.back),
                onClose,
                tint = viewer.ink,
            )
            Text(
                text = "${index + 1} / ${images.size}",
                style = ArdoiseTheme.textStyles.headline,
                color = viewer.ink,
                modifier = Modifier.weight(1f).padding(horizontal = ArdoiseDimens.space2),
            )
            ArdoiseIconButton(
                // The icon of the same button of Android (`ViewImageActivity`: `save`, G4 of 21g)
                NotesIcons.Save,
                stringResource(Res.string.save_as),
                {
                    controller.saveAs(
                        AttachmentKind.IMAGE,
                        image.localName,
                        image.originalName.ifEmpty { image.localName },
                        state,
                    )
                },
                tint = viewer.ink,
            )
            if (editable) {
                ArdoiseIconButton(
                    NotesIcons.Delete,
                    stringResource(Res.string.delete),
                    { controller.deletion = AttachmentDeletion.Image(image) },
                    tint = viewer.ink,
                )
            }
        }
        Box(
            modifier =
                Modifier.weight(1f).fillMaxWidth().imageWheel(
                    wheel,
                    Unit,
                    canMove = { direction -> shown + direction in 0 until count },
                ) { step ->
                    move(shown + step)
                },
            contentAlignment = Alignment.Center,
        ) {
            AttachmentImage(image, controller.bigImages, state, viewer.ink, ContentScale.Fit)
            if (index > 0) {
                RoundButton(
                    ArdoiseIcons.ChevronLeft,
                    stringResource(Res.string.previous),
                    Modifier.align(Alignment.CenterStart).padding(ArdoiseDimens.space4),
                ) {
                    onIndex(index - 1)
                }
            }
            if (index < images.size - 1) {
                RoundButton(
                    ArdoiseIcons.ChevronRight,
                    stringResource(Res.string.next),
                    Modifier.align(Alignment.CenterEnd).padding(ArdoiseDimens.space4),
                ) {
                    onIndex(index + 1)
                }
            }
        }
    }
}
