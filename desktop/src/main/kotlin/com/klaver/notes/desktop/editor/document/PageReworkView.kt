package com.klaver.notes.desktop.editor.document

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonSize
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseSectionCaption
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseToolButton
import com.klaver.notes.desktop.ardoise.ArdoiseToolbar
import com.klaver.notes.desktop.ardoise.LocalArdoiseAccent
import com.klaver.notes.desktop.ardoise.LocalArdoiseColors
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.ardoise.ardoiseFocusRing
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.apply
import com.klaver.notes.desktop.resources.cancel
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.color_mode_auto
import com.klaver.notes.desktop.resources.color_mode_black_and_white
import com.klaver.notes.desktop.resources.color_mode_color
import com.klaver.notes.desktop.resources.color_mode_gray
import com.klaver.notes.desktop.resources.crop_detect
import com.klaver.notes.desktop.resources.crop_whole_image
import com.klaver.notes.desktop.resources.desktop_page_original_missing
import com.klaver.notes.desktop.resources.desktop_rework_frame
import com.klaver.notes.desktop.resources.desktop_rework_help
import com.klaver.notes.desktop.resources.desktop_rework_original
import com.klaver.notes.desktop.resources.desktop_rework_result
import com.klaver.notes.desktop.resources.desktop_rework_rotation
import com.klaver.notes.desktop.resources.desktop_rework_title
import com.klaver.notes.desktop.resources.loading_progress
import com.klaver.notes.desktop.resources.page_color
import com.klaver.notes.desktop.resources.rotate_left
import com.klaver.notes.desktop.resources.rotate_left_description
import com.klaver.notes.desktop.resources.rotate_right
import com.klaver.notes.desktop.resources.rotate_right_description
import com.klaver.notes.documentcrop.QuadCoordinateUtils
import com.klaver.notes.documentcrop.QuadEditingHandler
import com.klaver.notes.shared.model.PageColorMode
import kotlin.math.roundToInt
import org.fairscan.imageprocessing.Quad
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val REWORK_TAG = "document-rework"
const val REWORK_STAGE_TAG = "document-rework-stage"
const val REWORK_APPLY_TAG = "document-rework-apply"
const val REWORK_CANCEL_TAG = "document-rework-cancel"
const val REWORK_DETECT_TAG = "document-rework-detect"
const val REWORK_WHOLE_TAG = "document-rework-whole"
const val REWORK_LEFT_TAG = "document-rework-left"
const val REWORK_RIGHT_TAG = "document-rework-right"
const val REWORK_COLOR_TAG = "document-rework-color-"
const val REWORK_RESULT_TAG = "document-rework-result"

/**
 * "Rework the page" in the tab of a document (sous-étape 19 of `archive/document-scanning`, design
 * P3 A), in place of the strip and the page of the edition mode: a bar (close, "Rework page 2 ·
 * original photo", "Cancel", "Apply"), the photo of the page on a dark stage with its frame
 * (handles at the corners and in the middle of the edges, as on the phone; the loupe near the
 * pointer while a handle is held), and a panel of 260 dp: "Detect" and "Whole image", the rotation,
 * the colour mode with a preview of each, the result.
 *
 * Keyboard: the arrows move the handle chosen by a pixel of the photo (ten with Shift), Escape
 * cancels, Enter applies.
 */
@Composable
fun PageReworkView(
    rework: PageReworkState,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(rework) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val step = if (event.isShiftPressed) SHIFT_STEP else 1
                    when (event.key) {
                        Key.DirectionLeft -> rework.nudge(-step, 0)
                        Key.DirectionRight -> rework.nudge(step, 0)
                        Key.DirectionUp -> rework.nudge(0, -step)
                        Key.DirectionDown -> rework.nudge(0, step)
                        Key.Escape -> onCancel()
                        Key.Enter,
                        Key.NumPadEnter -> onApply()
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .focusRequester(focus)
                .focusable()
                .testTag(REWORK_TAG)
    ) {
        ReworkBar(rework, onCancel, onApply)
        Box(
            Modifier.fillMaxWidth()
                .height(ArdoiseDimens.lineWidth)
                .background(ArdoiseTheme.colors.line)
        )
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ReworkStage(rework, Modifier.weight(1f).fillMaxHeight())
            Box(
                Modifier.width(ArdoiseDimens.lineWidth)
                    .fillMaxHeight()
                    .background(ArdoiseTheme.colors.line)
            )
            ReworkPanel(rework, Modifier.width(PANEL_WIDTH).fillMaxHeight())
        }
    }
}

/**
 * The bar of the rework (`reworkBar` of the maquette): "Cancel" and "Apply" are small buttons
 * (`.dbtn.s`, 32), as "Done" of the bar of the edition mode (21d MP23).
 */
@Composable
private fun ReworkBar(rework: PageReworkState, onCancel: () -> Unit, onApply: () -> Unit) {
    val colors = ArdoiseTheme.colors
    ArdoiseToolbar {
        ArdoiseToolButton(ArdoiseIcons.Close, stringResource(Res.string.close), onCancel)
        Text(
            text = stringResource(Res.string.desktop_rework_title, rework.frame.number),
            style = ArdoiseTheme.textStyles.label,
            color = colors.ink,
            maxLines = 1,
            modifier = Modifier.padding(start = ArdoiseDimens.space2),
        )
        Text(
            text = stringResource(Res.string.desktop_rework_original),
            style = ArdoiseTheme.textStyles.subtext,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = ArdoiseDimens.space1).weight(1f),
        )
        InkText {
            ArdoiseButton(
                text = stringResource(Res.string.cancel),
                onClick = onCancel,
                variant = ArdoiseButtonVariant.Plain,
                size = ArdoiseButtonSize.Small,
                modifier = Modifier.testTag(REWORK_CANCEL_TAG),
            )
        }
        ArdoiseButton(
            text = stringResource(Res.string.apply),
            onClick = onApply,
            icon = ArdoiseIcons.Check,
            size = ArdoiseButtonSize.Small,
            enabled = rework.photo != null,
            modifier =
                Modifier.padding(horizontal = ArdoiseDimens.space1).testTag(REWORK_APPLY_TAG),
        )
    }
}

/**
 * The photo of the page with its frame, always on dark colours (as the crop of the phone), the
 * frame in the accent of the app.
 */
@Composable
private fun ReworkStage(rework: PageReworkState, modifier: Modifier) {
    val window = ArdoiseTheme.colors
    val accent = LocalArdoiseAccent.current
    val dark =
        remember(accent, window.isHighContrast) {
            ardoiseColors(true, window.isHighContrast, accent)
        }
    CompositionLocalProvider(LocalArdoiseColors provides dark) {
        BoxWithConstraints(
            modifier =
                // The dark stage of the maquette (`#1d1d21`): the surface of the dark theme
                modifier.background(dark.surface).padding(STAGE_PADDING).testTag(REWORK_STAGE_TAG),
            contentAlignment = Alignment.Center,
        ) {
            val photo = rework.photo
            val shown = rework.shownSize
            when {
                photo != null && shown != null ->
                    FrameEditor(
                        rework = rework,
                        image = photo.shown,
                        shown = shown,
                        container = IntSize(constraints.maxWidth, constraints.maxHeight),
                    )
                rework.photoMissing ->
                    Text(
                        text = stringResource(Res.string.desktop_page_original_missing),
                        style = ArdoiseTheme.textStyles.subtext,
                        color = dark.inkSecondary,
                        modifier = Modifier.width(MESSAGE_WIDTH),
                    )
                else -> ArdoiseProgressIndicator(stringResource(Res.string.loading_progress))
            }
        }
    }
}

/**
 * The photo turned as the page, the frame over it, its handles, and the loupe while one is held.
 */
@Composable
private fun FrameEditor(
    rework: PageReworkState,
    image: ImageBitmap,
    shown: IntSize,
    container: IntSize,
) {
    val colors = ArdoiseTheme.colors
    val density = LocalDensity.current
    val state = rework.frame.state
    val handler = remember { QuadEditingHandler() }
    val display = QuadCoordinateUtils.calculateDisplaySize(shown.width, shown.height, container)
    val description = stringResource(Res.string.desktop_rework_title, rework.frame.number)
    val radius = with(density) { HANDLE_RADIUS.toPx() }
    val edgeHandle = with(density) { EDGE_HANDLE.toPx() }
    val line = with(density) { FRAME_LINE.toPx() }
    val loupeRadius = with(density) { LOUPE_RADIUS.toPx() }
    val loupeGap = with(density) { LOUPE_GAP.toPx() }
    val border = with(density) { LOUPE_BORDER.toPx() }
    val reticle = with(density) { RETICLE_ARM.toPx() }
    val quarters = rework.frame.rotation.quarters
    Canvas(
        modifier =
            Modifier.fillMaxSize()
                .semantics { contentDescription = description }
                .pointerInput(container, display) {
                    detectTapGestures(
                        onPress = { position ->
                            // The handle under the pointer when it is pressed, before the drag
                            // starts (past its slop, the pointer may have left the handle)
                            val quad = state.editableQuad ?: return@detectTapGestures
                            val handle =
                                handler.findTouchedHandle(position, quad, container, display)
                            state.onTouchDown(position, handle)
                            if (handle >= 0) rework.select(handle)
                            tryAwaitRelease()
                            state.onTouchUp()
                        }
                    )
                }
                .pointerInput(container, display) {
                    detectDragGestures(
                        onDragStart = { position ->
                            val quad = state.editableQuad ?: return@detectDragGestures
                            val handle =
                                state.touchDownCornerIndex.takeIf { it >= 0 }
                                    ?: handler.findTouchedHandle(position, quad, container, display)
                            if (handle >= 0) {
                                state.startCornerDrag(handle)
                                state.dragPosition = position
                                rework.select(handle)
                            }
                        },
                        onDrag = { change, amount ->
                            val quad = state.editableQuad
                            if (state.isDragging() && quad != null) {
                                change.consume()
                                state.updateQuad(
                                    handler.updateQuadHandle(
                                        quad,
                                        state.draggedCornerIndex,
                                        amount,
                                        display,
                                    )
                                )
                                state.dragPosition = change.position
                            }
                        },
                        onDragEnd = {
                            if (state.isDragging()) rework.frameChanged()
                            state.endDrag()
                        },
                        onDragCancel = { state.endDrag() },
                    )
                }
    ) {
        val offset = QuadCoordinateUtils.getImageOffset(container, display)
        val photoRect =
            Rect(
                offset.width.toFloat(),
                offset.height.toFloat(),
                (offset.width + display.width).toFloat(),
                (offset.height + display.height).toFloat(),
            )
        drawPhoto(image, photoRect, quarters)
        val quad = state.editableQuad ?: return@Canvas
        val points = corners(quad, container, display)
        drawFrame(points, colors.accent, line, fill = true)
        val held = state.draggedCornerIndex
        val chosen = rework.selectedHandle
        for (index in 0 until 8) {
            val point =
                QuadCoordinateUtils.normalizedToScreen(
                    QuadEditingHandler.handlePoint(quad, index)!!,
                    container,
                    display,
                )
            val big = index == held || index == chosen
            if (index < QuadEditingHandler.FIRST_EDGE) {
                val r = if (big) radius * HELD_SCALE else radius
                drawCircle(Color.White, r, point)
                drawCircle(colors.accent, r, point, style = Stroke(line * 1.5f))
            } else {
                val side = if (big) edgeHandle * HELD_SCALE else edgeHandle
                val topLeft = point - Offset(side / 2, side / 2)
                drawRoundRect(
                    Color.White,
                    topLeft,
                    Size(side, side),
                    androidx.compose.ui.geometry.CornerRadius(side / 4),
                )
                drawRoundRect(
                    colors.accent,
                    topLeft,
                    Size(side, side),
                    androidx.compose.ui.geometry.CornerRadius(side / 4),
                    style = Stroke(line),
                )
            }
        }
        // The loupe, near the pointer, while a handle is held
        val pointer = state.dragPosition
        if (held >= 0 && pointer != null) {
            val focus =
                QuadCoordinateUtils.normalizedToScreen(
                    QuadEditingHandler.handlePoint(quad, held)!!,
                    container,
                    display,
                )
            val center =
                loupeCenterNearPointer(
                    pointer,
                    loupeRadius,
                    loupeGap,
                    Size(container.width.toFloat(), container.height.toFloat()),
                )
            val circle = Path().apply { addOval(Rect(center, loupeRadius)) }
            clipPath(circle) {
                drawRect(
                    colors.bg,
                    center - Offset(loupeRadius, loupeRadius),
                    Size(loupeRadius * 2, loupeRadius * 2),
                )
                withTransform({
                    translate(center.x - focus.x, center.y - focus.y)
                    scale(LOUPE_ZOOM, LOUPE_ZOOM, pivot = focus)
                }) {
                    drawPhoto(image, photoRect, quarters)
                    drawFrame(points, colors.accent, line / LOUPE_ZOOM, fill = false)
                }
            }
            drawLine(Color.White, center - Offset(reticle, 0f), center + Offset(reticle, 0f), 1.5f)
            drawLine(Color.White, center - Offset(0f, reticle), center + Offset(0f, reticle), 1.5f)
            drawCircle(Color.White, loupeRadius - border / 2, center, style = Stroke(border))
        }
    }
}

/**
 * The photo (its pixels as stored) turned by [quarters] quarters into [rect] (its turned place).
 */
private fun DrawScope.drawPhoto(image: ImageBitmap, rect: Rect, quarters: Int) {
    val center = rect.center
    val (width, height) =
        if (quarters % 2 == 0) rect.width to rect.height else rect.height to rect.width
    rotate(quarters * QUARTER, pivot = center) {
        drawImage(
            image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset =
                IntOffset(
                    (center.x - width / 2).roundToInt(),
                    (center.y - height / 2).roundToInt(),
                ),
            dstSize = IntSize(width.roundToInt(), height.roundToInt()),
        )
    }
}

private fun DrawScope.drawFrame(points: List<Offset>, accent: Color, width: Float, fill: Boolean) {
    val path =
        Path().apply {
            moveTo(points[0].x, points[0].y)
            for (point in points.drop(1)) lineTo(point.x, point.y)
            close()
        }
    if (fill) drawPath(path, accent.copy(alpha = FRAME_FILL_ALPHA))
    drawPath(path, accent, style = Stroke(width))
}

private fun corners(quad: Quad, container: IntSize, display: IntSize): List<Offset> =
    QuadEditingHandler.corners(quad).map {
        QuadCoordinateUtils.normalizedToScreen(it, container, display)
    }

/**
 * Where the loupe of the computer goes while a handle is held (design P3 A, "the loupe near the
 * pointer"): above and to the right of the pointer, at [gap] from it, on the other side when it
 * would leave the stage ([stage]), so that the pointer never hides it nor the point it shows.
 */
internal fun loupeCenterNearPointer(
    pointer: Offset,
    radius: Float,
    gap: Float,
    stage: Size,
): Offset {
    val reach = radius + gap
    val x = if (pointer.x + reach + radius <= stage.width) pointer.x + reach else pointer.x - reach
    val y = if (pointer.y - reach - radius >= 0) pointer.y - reach else pointer.y + reach
    return Offset(
        x.coerceIn(radius, maxOf(radius, stage.width - radius)),
        y.coerceIn(radius, maxOf(radius, stage.height - radius)),
    )
}

/** The panel of the rework (`rpanel`, 260 dp): frame, rotation, colour, result. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReworkPanel(rework: PageReworkState, modifier: Modifier) {
    val colors = ArdoiseTheme.colors
    val ready = rework.photo != null
    Column(
        modifier =
            modifier
                .background(colors.surface)
                .verticalScroll(rememberScrollState())
                .padding(ArdoiseDimens.space4),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        Caption(Res.string.desktop_rework_frame)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            ArdoiseButton(
                text = stringResource(Res.string.crop_detect),
                onClick = rework::detect,
                variant = ArdoiseButtonVariant.Secondary,
                size = ArdoiseButtonSize.Small,
                icon = NotesIcons.DocumentScanner,
                enabled = ready,
                loading = rework.frame.detecting,
                modifier = Modifier.testTag(REWORK_DETECT_TAG),
            )
            ArdoiseButton(
                text = stringResource(Res.string.crop_whole_image),
                onClick = rework::wholeImage,
                variant = ArdoiseButtonVariant.Secondary,
                size = ArdoiseButtonSize.Small,
                enabled = ready,
                modifier = Modifier.testTag(REWORK_WHOLE_TAG),
            )
        }
        Text(
            text = stringResource(Res.string.desktop_rework_help),
            style = ArdoiseTheme.textStyles.caption,
            color = colors.inkSecondary,
        )
        Caption(Res.string.desktop_rework_rotation)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
            ArdoiseButton(
                text = stringResource(Res.string.rotate_left),
                onClick = { rework.rotate(false) },
                variant = ArdoiseButtonVariant.Secondary,
                size = ArdoiseButtonSize.Small,
                icon = NotesIcons.RotateLeft,
                enabled = ready,
                tooltip = stringResource(Res.string.rotate_left_description),
                modifier = Modifier.testTag(REWORK_LEFT_TAG),
            )
            ArdoiseButton(
                text = stringResource(Res.string.rotate_right),
                onClick = { rework.rotate(true) },
                variant = ArdoiseButtonVariant.Secondary,
                size = ArdoiseButtonSize.Small,
                icon = NotesIcons.RotateRight,
                enabled = ready,
                tooltip = stringResource(Res.string.rotate_right_description),
                modifier = Modifier.testTag(REWORK_RIGHT_TAG),
            )
        }
        Caption(Res.string.page_color)
        Row(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
            for (mode in PageReworkState.COLOR_MODES) {
                ColorChoice(
                    label = stringResource(colorModeLabel(mode)),
                    preview = rework.previews[mode],
                    selected = rework.colorMode == mode,
                    enabled = ready,
                    onClick = { rework.chooseColor(mode) },
                    modifier =
                        Modifier.weight(1f).testTag(REWORK_COLOR_TAG + (mode?.name ?: "AUTO")),
                )
            }
        }
        Caption(Res.string.desktop_rework_result)
        val result = rework.previews[rework.colorMode]
        val shape = ArdoiseShapes.extraSmall
        Box(
            modifier =
                Modifier.width(RESULT_WIDTH)
                    .aspectRatio(result?.let { it.width.toFloat() / it.height } ?: A4)
                    .shadow(PAGE_SHADOW, shape)
                    .clip(shape)
                    .background(colors.surfaceRaised)
                    .testTag(REWORK_RESULT_TAG)
        ) {
            if (result != null) {
                Image(
                    bitmap = result,
                    contentDescription = stringResource(Res.string.desktop_rework_result),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

/** A title of the panel, in capitals (`.cap` of the maquette, 21d MP13). */
@Composable
private fun Caption(text: StringResource) {
    ArdoiseSectionCaption(stringResource(text))
}

/** A colour mode with its preview (`.fo` of the maquette): the one chosen on the accent. */
@Composable
private fun ColorChoice(
    label: String,
    preview: ImageBitmap?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = ArdoiseTheme.colors
    val shape = ArdoiseShapes.extraSmall
    Column(
        modifier =
            modifier
                .clip(ArdoiseShapes.small)
                .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .ardoiseFocusRing(colors, ArdoiseShapes.small)
                .semantics {
                    this.selected = selected
                    contentDescription = label
                },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(if (selected) colors.accent else Color.Transparent)
                    .padding(CHOICE_BORDER)
        ) {
            Box(
                Modifier.fillMaxWidth()
                    .aspectRatio(preview?.let { it.width.toFloat() / it.height } ?: A4)
                    .clip(shape)
                    .background(colors.surfaceRaised)
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
        Text(
            text = label,
            style = ArdoiseTheme.textStyles.caption,
            color = if (selected) colors.onAccentSoft else colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun colorModeLabel(mode: PageColorMode?): StringResource =
    when (mode) {
        null -> Res.string.color_mode_auto
        PageColorMode.COLOR -> Res.string.color_mode_color
        PageColorMode.GRAYSCALE -> Res.string.color_mode_gray
        PageColorMode.BLACK_AND_WHITE -> Res.string.color_mode_black_and_white
    }

private const val SHIFT_STEP = 10
private const val QUARTER = 90f
private const val HELD_SCALE = 1.35f
private const val FRAME_FILL_ALPHA = 0.1f
private const val LOUPE_ZOOM = 3f
private const val A4 = 210f / 297f
private val PANEL_WIDTH = 260.dp
private val STAGE_PADDING = 24.dp
private val MESSAGE_WIDTH = 360.dp
private val HANDLE_RADIUS = 7.dp
private val EDGE_HANDLE = 12.dp
private val FRAME_LINE = 2.dp
private val LOUPE_RADIUS = 56.dp
private val LOUPE_GAP = 28.dp
private val LOUPE_BORDER = 3.dp
private val RETICLE_ARM = 9.dp
private val RESULT_WIDTH = 110.dp
private val CHOICE_BORDER = 2.dp
private val PAGE_SHADOW = 2.dp
