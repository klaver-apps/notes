/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.presentation.view.note.document.scan

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5), `app/…/ui/screens/camera/CameraScreen.kt`
// and `AnalysisOverlay` of `CameraPreview.kt`: the preview in 4:3 with the frame of the page found
// (drawn towards the new frame a little each frame, as FairScan, then still), the frozen preview
// and
// the shade of the shutter, the focus on a touch. The screen itself is that of the design of Notes
// (M2, variant C, always dark; M11 "Camera refused"), in Ardoise: the title of the document and the
// torch at the top, "Page detected" above the shutter, the band of the pages taken (the last one
// turning while it is processed), the import and "Finish · N" at the bottom. Each page processed
// is shown big a moment over the preview, then goes into the band (10.2 of 21e).

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonSize
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.theme.ardoise.ArdoiseMotion
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.presentation.view.note.document.WorkIndicator
import com.klaver.notes.presentation.view.note.document.decodePage
import com.klaver.notes.presentation.view.note.document.paper
import com.klaver.notes.shared.model.NotePage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.norm
import org.fairscan.imageprocessing.scaledTo

/** How dark the preview gets when the shutter is pressed, and how fast it darkens and clears. */
private const val SHUTTER_SHADE = 0.5f
private const val SHUTTER_SHADE_IN_MS = 70
private const val SHUTTER_SHADE_OUT_MS = 230

/** The shade of the shutter over the preview, for the tests. */
internal const val SHUTTER_SHADE_TAG = "shutter-shade"

/** How long "The photo could not be taken" stays. */
private const val ERROR_SHOWN_MS = 1500L

/**
 * How long a page processed stays big over the preview, its coming in included, then how long it
 * takes to go into the band (A4 of 21e, 10.2: "a short big thumbnail"; 1.5 s since A2 of 21f).
 */
private const val PROCESSED_PAGE_SHOWN_MS = 1500L
private const val PROCESSED_PAGE_LEAVE_MS = 350

/** How small the page processed is when it starts coming in (A2 of 21f). */
private const val PROCESSED_PAGE_ENTER_SCALE = 0.85f

/** The page processed shown big over the preview, for the tests. */
internal const val PROCESSED_PAGE_TAG = "processed-page"

/** The shade over the preview while a page processed is shown big, for the tests. */
internal const val PROCESSED_PAGE_SCRIM_TAG = "processed-page-scrim"

/** The longest side of the image of the page processed shown big, in pixels. */
private const val PROCESSED_IMAGE_SIDE = 1200

/** What the camera shows instead of its preview while the access is not granted (M11). */
enum class CameraAccessUi {
    GRANTED,
    /** Asked, the answer not there yet: nothing but the button to close. */
    WAITING,
    REFUSED,
    REFUSED_FOR_GOOD,
}

/** A page of the band of the camera: its image, and whether it is being processed. */
data class TakenPage(val page: NotePage, val image: File?, val processing: Boolean)

/**
 * The camera of a document, stateless (design M2 C, M11): [preview] is the camera (or a picture in
 * the tests). Always dark: to show in `AppTheme(dark = true)`. [processedPage], the page just
 * processed, is shown big over the preview a moment, then [onProcessedPageShown]; the shutter stays
 * ready meanwhile.
 */
@Composable
fun CameraScreen(
    title: String,
    access: CameraAccessUi,
    liveAnalysis: LiveAnalysisState,
    captureState: CaptureState,
    cameraError: Boolean,
    torch: Boolean,
    pages: List<TakenPage>,
    preview: @Composable (Modifier) -> Unit,
    onClose: () -> Unit,
    onTorch: () -> Unit,
    onCapture: () -> Unit,
    onFocus: (Offset) -> Unit,
    onImport: () -> Unit,
    onFinish: () -> Unit,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    processedPage: TakenPage? = null,
    onProcessedPageShown: (TakenPage) -> Unit = {},
    bandImage: @Composable (TakenPage) -> ImageBitmap? = { rememberBandBitmap(it) },
    processedImage: @Composable (TakenPage) -> ImageBitmap? = {
        rememberPageBitmap(it, PROCESSED_IMAGE_SIDE)
    },
) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (access) {
            CameraAccessUi.GRANTED ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        PreviewArea(liveAnalysis, captureState, cameraError, preview, onFocus) {
                            // The page just processed, big, under the controls: the shutter takes
                            // the next photo meanwhile
                            processedPage?.let { page ->
                                ProcessedPagePreview(page, processedImage(page)) {
                                    onProcessedPageShown(page)
                                }
                            }
                            // Over the preview, as the design (M2 C): close, the title and the
                            // torch at its top, "Page detected" and the shutter at its bottom
                            TopControls(title, torch, onClose, onTorch)
                            Column(
                                Modifier.align(Alignment.BottomCenter)
                                    .padding(bottom = ArdoiseTheme.spacing.s4),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s4),
                            ) {
                                if (liveAnalysis.stableQuad != null) {
                                    Hint(stringResource(R.string.page_detected), detected = true)
                                }
                                Shutter(enabled = captureState is CaptureState.Idle, onCapture)
                            }
                            if (captureState is CaptureState.Error) {
                                Box(Modifier.align(Alignment.Center)) {
                                    Hint(stringResource(R.string.photo_not_taken), detected = false)
                                }
                            }
                        }
                    }
                    PagesBand(pages, bandImage)
                    BottomBar(pages.size, onImport, onFinish)
                }
            CameraAccessUi.WAITING ->
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    CloseButton(onClose, Modifier.padding(ArdoiseTheme.spacing.s2))
                }
            CameraAccessUi.REFUSED,
            CameraAccessUi.REFUSED_FOR_GOOD ->
                CameraRefused(
                    forGood = access == CameraAccessUi.REFUSED_FOR_GOOD,
                    onClose = onClose,
                    onAllow = onAllow,
                    onOpenSettings = onOpenSettings,
                    onImport = onImport,
                )
        }
    }
}

/**
 * The preview in 4:3, whole (never cropped nor stretched: it shows the photo that will be taken),
 * with the frame of the page, the frozen preview, the shade of the shutter and the focus, then
 * [controls] over it. In portrait it stands on the band of the pages (the design M2 C: the preview,
 * the band and the bar together), the screen left above it when it is taller than the preview.
 */
@Composable
private fun BoxScope.PreviewArea(
    liveAnalysis: LiveAnalysisState,
    captureState: CaptureState,
    cameraError: Boolean,
    preview: @Composable (Modifier) -> Unit,
    onFocus: (Offset) -> Unit,
    controls: @Composable BoxScope.() -> Unit,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1000)
            focusPoint = null
        }
    }
    // The shade of the shutter: a short flash at each photo, whenever the photo comes (it stayed
    // when the photo came before its end, A17 of 21b). Started as the frozen preview shows, in a
    // scope of its own: the frozen preview going (the photo there) never stops it halfway.
    val shade = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    DisposableEffect(captureState.frozenImage) {
        if (captureState.frozenImage != null) {
            scope.launch {
                shade.animateTo(SHUTTER_SHADE, tween(SHUTTER_SHADE_IN_MS))
                shade.animateTo(0f, tween(SHUTTER_SHADE_OUT_MS))
            }
        }
        onDispose {}
    }
    Box(
        (if (isLandscape) Modifier.fillMaxHeight().aspectRatio(4f / 3f)
            else Modifier.fillMaxWidth().aspectRatio(3f / 4f))
            .align(if (isLandscape) Alignment.Center else Alignment.BottomCenter)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    focusPoint = offset
                    onFocus(offset)
                }
            }
    ) {
        if (cameraError) {
            Text(
                stringResource(R.string.camera_unavailable),
                style = ArdoiseTheme.textStyles.body,
                color = ArdoiseTheme.colors.inkSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            preview(Modifier.fillMaxSize())
        }
        AnalysisOverlay(liveAnalysis)
        captureState.frozenImage?.let {
            Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        if (shade.value > 0f) {
            Box(
                Modifier.matchParentSize()
                    .testTag(SHUTTER_SHADE_TAG)
                    .graphicsLayer { alpha = shade.value }
                    .background(Color.Black)
            )
        }
        FocusOverlay(focusPoint)
        controls()
    }
}

/**
 * The frame of the page on the preview (FairScan's `AnalysisOverlay`): it moves towards the frame
 * found a little each frame, and stops once there.
 */
@Composable
private fun AnalysisOverlay(liveAnalysis: LiveAnalysisState) {
    val size = liveAnalysis.size ?: return
    val target = liveAnalysis.stableQuad
    var displayed by remember { mutableStateOf<Quad?>(null) }
    val color = ArdoiseTheme.colors.accent

    LaunchedEffect(target) {
        if (target == null) {
            displayed = null
            return@LaunchedEffect
        }
        while (true) {
            val current = displayed?.let { lerpQuad(it, target, 0.15f) } ?: target
            displayed = current
            if (current.distanceTo(target) < 0.5) {
                displayed = target
                break
            }
            withFrameNanos {}
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val quad = displayed ?: return@Canvas
        val scaled =
            quad.scaledTo(
                size.width,
                size.height,
                this.size.width.toDouble(),
                this.size.height.toDouble(),
            )
        val path =
            Path().apply {
                moveTo(scaled.topLeft.x.toFloat(), scaled.topLeft.y.toFloat())
                lineTo(scaled.topRight.x.toFloat(), scaled.topRight.y.toFloat())
                lineTo(scaled.bottomRight.x.toFloat(), scaled.bottomRight.y.toFloat())
                lineTo(scaled.bottomLeft.x.toFloat(), scaled.bottomLeft.y.toFloat())
                close()
            }
        // The preview shaded around the page, which stands out (design M2 C, MA5 of 21d)
        val around =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, this@Canvas.size))
                addPath(path)
            }
        drawPath(around, Color.Black.copy(alpha = AROUND_PAGE_SHADE))
        drawPath(path, color.copy(alpha = 0.08f))
        drawPath(path, color, style = Stroke(width = 3.dp.toPx()))
    }
}

/** The shade of the preview around a page detected (design M2 C, `#0000002e`). */
private const val AROUND_PAGE_SHADE = 0.18f

private fun Quad.distanceTo(other: Quad): Double =
    maxOf(
        norm(topLeft, other.topLeft),
        norm(topRight, other.topRight),
        norm(bottomRight, other.bottomRight),
        norm(bottomLeft, other.bottomLeft),
    )

@Composable
private fun FocusOverlay(focusPoint: Offset?) {
    if (focusPoint == null) return
    val color = ArdoiseTheme.colors.ink
    Canvas(Modifier.fillMaxSize()) {
        val side = 56.dp.toPx()
        drawRect(
            color = color,
            topLeft = Offset(focusPoint.x - side / 2, focusPoint.y - side / 2),
            size = androidx.compose.ui.geometry.Size(side, side),
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

/** Close, the title of the document, the torch. */
@Composable
private fun BoxScope.TopControls(
    title: String,
    torch: Boolean,
    onClose: () -> Unit,
    onTorch: () -> Unit,
) {
    Row(
        Modifier.align(Alignment.TopStart).fillMaxWidth().padding(ArdoiseTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s1),
    ) {
        CloseButton(onClose)
        Text(
            title,
            // A shadow under the letters: readable on a light page too (design M2 C)
            style =
                ArdoiseTheme.textStyles.label.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 2f), 6f)
                ),
            fontWeight = FontWeight.SemiBold,
            color = ArdoiseTheme.colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = ArdoiseTheme.spacing.s1),
        )
        CircleIconButton(
            icon = R.drawable.flash_on,
            description = stringResource(if (torch) R.string.torch_off else R.string.torch_on),
            on = torch,
            onClick = onTorch,
        )
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) =
    CircleIconButton(
        R.drawable.close,
        stringResource(R.string.close_camera),
        false,
        onClick,
        modifier,
    )

/** A round button over the preview: light on a shade, or dark on light when [on]. */
@Composable
private fun CircleIconButton(
    icon: Int,
    description: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = ArdoiseTheme.sizes.touchMin,
) {
    val colors = ArdoiseTheme.colors
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (on) colors.ink else Color.Black.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (on) colors.bg else colors.ink,
            modifier = Modifier.size(ArdoiseTheme.sizes.icon),
        )
    }
}

/** A short message on a shade, over the preview: "Page detected", an error. */
@Composable
private fun Hint(text: String, detected: Boolean) {
    Row(
        Modifier.clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = ArdoiseTheme.spacing.s3, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (detected) {
            Icon(
                painterResource(R.drawable.checked_circle),
                contentDescription = null,
                tint = ArdoiseTheme.colors.ink,
                modifier = Modifier.size(ArdoiseTheme.sizes.iconSmall),
            )
        }
        Text(
            text,
            style = ArdoiseTheme.textStyles.subtext,
            fontWeight = FontWeight.SemiBold,
            color = ArdoiseTheme.colors.ink,
        )
    }
}

/** The shutter: a ring and a disc. */
@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val ink = ArdoiseTheme.colors.ink
    val description = stringResource(R.string.take_photo)
    Box(
        Modifier.size(80.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(72.dp).border(4.dp, ink, CircleShape))
        Box(
            Modifier.size(56.dp)
                .background(if (enabled) ink else ink.copy(alpha = 0.5f), CircleShape)
        )
    }
}

/**
 * The page just processed (cropped, straightened), big over the preview: it comes in (grows and
 * appears) while the preview darkens under it, to stand out (A2 of 21f), stays 1.5 s, then goes
 * down into the band as the preview clears (A4 of 21e, 10.2). Nothing until its image is read.
 * Under the controls: the shutter, drawn over it, stays ready.
 */
@Composable
private fun BoxScope.ProcessedPagePreview(
    page: TakenPage,
    image: ImageBitmap?,
    onShown: () -> Unit,
) {
    if (image == null) return
    val enter = remember(page.page.id) { Animatable(0f) }
    val leave = remember(page.page.id) { Animatable(0f) }
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(page.page.id) {
        enter.animateTo(
            1f,
            tween(ArdoiseMotion.SCREEN_MS, easing = ArdoiseMotion.Decelerate),
        )
        delay(PROCESSED_PAGE_SHOWN_MS - ArdoiseMotion.SCREEN_MS)
        leave.animateTo(1f, tween(PROCESSED_PAGE_LEAVE_MS))
        shown()
    }
    // The preview darkened under the page (the scrim of Ardoise), the controls drawn over it
    val scrim = ArdoiseTheme.colors.scrim
    Box(
        Modifier.matchParentSize()
            .testTag(PROCESSED_PAGE_SCRIM_TAG)
            .graphicsLayer { alpha = enter.value * (1f - leave.value) }
            .background(scrim)
    )
    Box(
        Modifier.matchParentSize()
            .padding(
                start = ArdoiseTheme.spacing.s8,
                end = ArdoiseTheme.spacing.s8,
                // Under close and the torch, above the shutter
                top = 64.dp,
                bottom = 112.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            image,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier =
                Modifier.aspectRatio(image.width.toFloat() / image.height)
                    .graphicsLayer {
                        // Growing as it comes in, from its middle; smaller and lower as it leaves,
                        // towards the band under the preview
                        val come = enter.value
                        val gone = leave.value
                        transformOrigin =
                            if (gone > 0f) TransformOrigin(0.5f, 1f) else TransformOrigin.Center
                        val scale =
                            (PROCESSED_PAGE_ENTER_SCALE +
                                (1f - PROCESSED_PAGE_ENTER_SCALE) * come) * (1f - 0.85f * gone)
                        scaleX = scale
                        scaleY = scale
                        translationY = gone * size.height * 0.5f
                        alpha = come * (1f - gone)
                    }
                    // Inside the layer: its bounds are those drawn
                    .testTag(PROCESSED_PAGE_TAG)
                    .paper(),
        )
    }
}

/** The ratio of a sheet of paper (A4), the place of a page in the band. */
private const val PAPER_RATIO = 210f / 297f

/** The pages taken since the camera opened, the last one turning while it is processed. */
@Composable
private fun PagesBand(pages: List<TakenPage>, bandImage: @Composable (TakenPage) -> ImageBitmap?) {
    val state = rememberLazyListState()
    LaunchedEffect(pages.size) {
        if (pages.isNotEmpty()) state.animateScrollToItem(pages.lastIndex)
    }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().height(BAND_HEIGHT).background(ArdoiseTheme.colors.bg),
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(
                horizontal = ArdoiseTheme.spacing.s3,
                vertical = ArdoiseTheme.spacing.s2,
            ),
        horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(pages, key = { it.page.id }) { taken -> BandPage(taken, bandImage(taken)) }
    }
}

private val BAND_HEIGHT = 72.dp

/** The shade over a page processed in the band (design M2 C, `.ov`; MA3 of 21d). */
private const val PROCESSING_SHADE = 0.55f

@Composable
private fun BandPage(taken: TakenPage, bitmap: ImageBitmap?) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.fillMaxHeight()
            .aspectRatio(PAPER_RATIO)
            .clip(shape)
            .background(ArdoiseTheme.colors.surfaceHigh)
    ) {
        bitmap?.let {
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (taken.processing) {
            Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = PROCESSING_SHADE)),
                contentAlignment = Alignment.Center,
            ) {
                WorkIndicator(Modifier.size(16.dp), color = ArdoiseTheme.colors.ink)
            }
        }
    }
}

/**
 * The image of a page of the band, small, off the main thread. While it is processed the photo is
 * shown, turned as the page will be.
 */
@Composable
fun rememberBandBitmap(taken: TakenPage): ImageBitmap? = rememberPageBitmap(taken, BAND_IMAGE_SIDE)

/** The image of a page taken, its longest side [side] at most, off the main thread. */
@Composable
private fun rememberPageBitmap(taken: TakenPage, side: Int): ImageBitmap? {
    val file = taken.image
    val rotation = if (taken.page.processed == null) taken.page.settings?.rotation ?: 0 else 0
    val bitmap by
        produceState<ImageBitmap?>(null, file?.path, rotation, side) {
            value = file?.let {
                withContext(Dispatchers.IO) {
                    val image = decodePage(it, side) ?: return@withContext null
                    if (rotation == 0) image
                    else {
                        val source = image.asAndroidBitmap()
                        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                            .asImageBitmap()
                    }
                }
            }
        }
    return bitmap
}

private const val BAND_IMAGE_SIDE = 192

/** Import (the gallery), "Finish · N" ("Finish" greyed without a page: close leaves, A5 of 21e). */
@Composable
private fun BottomBar(count: Int, onImport: () -> Unit, onFinish: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(ArdoiseTheme.colors.bg)
            .padding(horizontal = ArdoiseTheme.spacing.s3, vertical = ArdoiseTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            R.drawable.add_images,
            stringResource(R.string.import_images),
            false,
            onImport,
            // A bit bigger than the buttons over the preview, at the size of a FAB (A34 of 21b)
            size = ArdoiseTheme.sizes.fab,
        )
        Spacer(Modifier.weight(1f))
        ArdoiseButton(
            text =
                if (count > 0) stringResource(R.string.scan_finish_count, count)
                else stringResource(R.string.scan_finish),
            onClick = onFinish,
            variant = ArdoiseButtonVariant.Filled,
            enabled = count > 0,
            // A medium button, bigger than the small one of the design (`.btn.f.s`, MA7 of 21d),
            // asked by the user (A34 of 21b)
            size = ArdoiseButtonSize.Medium,
            icon = painterResource(R.drawable.check),
        )
    }
}

/** The access to the camera is refused (design M11). */
@Composable
private fun CameraRefused(
    forGood: Boolean,
    onClose: () -> Unit,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onImport: () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    Column(
        Modifier.fillMaxSize().background(colors.bg).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        CloseButton(onClose, Modifier.padding(ArdoiseTheme.spacing.s2))
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = ArdoiseTheme.spacing.s8),
            verticalArrangement =
                Arrangement.spacedBy(ArdoiseTheme.spacing.s3, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.photo_camera),
                contentDescription = null,
                tint = colors.ink,
                modifier = Modifier.size(ArdoiseTheme.sizes.iconEmpty),
            )
            Text(
                stringResource(R.string.camera_no_access),
                style = ArdoiseTheme.textStyles.headline,
                color = colors.ink,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.camera_no_access_message),
                style = ArdoiseTheme.textStyles.body,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(ArdoiseTheme.spacing.s1))
            ArdoiseButton(
                text =
                    stringResource(
                        if (forGood) R.string.camera_open_settings else R.string.camera_allow
                    ),
                onClick = if (forGood) onOpenSettings else onAllow,
                variant = ArdoiseButtonVariant.Filled,
            )
            ArdoiseButton(
                text = stringResource(R.string.camera_import_instead),
                onClick = onImport,
                variant = ArdoiseButtonVariant.Plain,
            )
        }
    }
}

/**
 * The camera of a document, connected: [model] (the state, kept while the editor turns), [camera]
 * (the phone's, or a fake), the access asked when it opens, the pages taken among [pages] of the
 * document, [processing] the pages processed now.
 */
@Composable
fun DocumentCamera(
    model: CameraModel,
    camera: ScanCamera,
    noteId: () -> Long,
    title: String,
    pages: List<NotePage>,
    processing: Set<String>,
    imageOf: (NotePage) -> File?,
    onClose: () -> Unit,
    onFinish: (List<String>) -> Unit,
    onImport: () -> Unit,
) {
    val permission = rememberCameraPermissionState()
    val control = remember { camera.newControl() }
    DisposableEffect(control) {
        CameraLog.d { "DocumentCamera entered the composition, control ${CameraLog.ref(control)}" }
        onDispose {
            CameraLog.d("DocumentCamera onDispose: control shutdown")
            control.shutdown()
        }
    }
    val torch by model.isTorchEnabled.collectAsState()
    LaunchedEffect(torch) { control.setTorch(torch) }
    val captureState by model.captureState.collectAsState()
    LaunchedEffect(captureState) {
        if (captureState is CaptureState.Error) {
            delay(ERROR_SHOWN_MS)
            model.afterCaptureError()
        }
    }
    val liveAnalysis by model.liveAnalysisState.collectAsState()
    val takenIds by model.taken.collectAsState()
    var cameraError by remember { mutableStateOf(false) }
    val taken =
        remember(pages, takenIds, processing) {
            val ids = takenIds.toSet()
            pages.filter { it.id in ids }.map { TakenPage(it, imageOf(it), it.id in processing) }
        }
    // Each page processed is shown big a moment (A4 of 21e)
    LaunchedEffect(taken) {
        model.onPagesProcessed(
            taken.filter { it.page.processed != null && !it.processing }.map { it.page.id }
        )
    }
    val shownProcessedId by model.shownProcessed.collectAsState()
    val shownProcessed = taken.firstOrNull { it.page.id == shownProcessedId }
    val access =
        when {
            permission.isGranted -> CameraAccessUi.GRANTED
            !permission.answered -> CameraAccessUi.WAITING
            permission.access == CameraAccess.REFUSED_FOR_GOOD -> CameraAccessUi.REFUSED_FOR_GOOD
            else -> CameraAccessUi.REFUSED
        }
    CameraScreen(
        title = title,
        access = access,
        liveAnalysis = liveAnalysis,
        captureState = captureState,
        cameraError = cameraError,
        torch = torch,
        pages = taken,
        preview = { modifier ->
            camera.Preview(
                control = control,
                onFrame = model::liveAnalysis,
                onError = { cameraError = true },
                modifier = modifier,
            )
        },
        onClose = onClose,
        onTorch = { model.setTorchEnabled(!torch) },
        onCapture = {
            if (model.onCapturePressed(control.frozenPreview())) {
                val id = noteId()
                control.takePicture { photo -> model.onPhotoTaken(id, photo) }
            }
        },
        onFocus = control::focus,
        onImport = onImport,
        onFinish = { onFinish(takenIds) },
        onAllow = permission::request,
        onOpenSettings = permission::openSettings,
        processedPage = shownProcessed,
        onProcessedPageShown = { model.afterProcessedShown(it.page.id) },
    )
}
