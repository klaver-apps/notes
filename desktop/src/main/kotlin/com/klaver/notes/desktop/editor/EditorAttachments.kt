package com.klaver.notes.desktop.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.X11_SCROLL_LEFT
import com.klaver.notes.desktop.ardoise.X11_SCROLL_RIGHT
import com.klaver.notes.desktop.ardoise.ardoiseFocusRing
import com.klaver.notes.desktop.attachments.AttachmentAvailability
import com.klaver.notes.desktop.attachments.ImportErrorReason
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.attachments.audio.PlayerStatus
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.main.DarkBadge
import com.klaver.notes.desktop.main.Thumbnails
import com.klaver.notes.desktop.main.rememberThumbnail
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_images
import com.klaver.notes.desktop.resources.adding_files
import com.klaver.notes.desktop.resources.attach_file
import com.klaver.notes.desktop.resources.audio_recordings
import com.klaver.notes.desktop.resources.cant_add_files
import com.klaver.notes.desktop.resources.cant_add_images
import com.klaver.notes.desktop.resources.cant_load_image
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.count
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_audio_recording_forever
import com.klaver.notes.desktop.resources.delete_file
import com.klaver.notes.desktop.resources.delete_image_forever
import com.klaver.notes.desktop.resources.desktop_adding_files_progress
import com.klaver.notes.desktop.resources.desktop_attachment_waiting
import com.klaver.notes.desktop.resources.desktop_audio_needs_ffmpeg
import com.klaver.notes.desktop.resources.desktop_cant_play_audio
import com.klaver.notes.desktop.resources.desktop_drop_to_attach
import com.klaver.notes.desktop.resources.desktop_open_file
import com.klaver.notes.desktop.resources.desktop_open_with_default_app
import com.klaver.notes.desktop.resources.image_format_not_supported
import com.klaver.notes.desktop.resources.invalid_image
import com.klaver.notes.desktop.resources.more_options
import com.klaver.notes.desktop.resources.next
import com.klaver.notes.desktop.resources.pause
import com.klaver.notes.desktop.resources.play
import com.klaver.notes.desktop.resources.previous
import com.klaver.notes.desktop.resources.record_audio
import com.klaver.notes.desktop.resources.save_as
import com.klaver.notes.desktop.resources.unknown_error
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTargetDropEvent
import java.awt.event.MouseWheelEvent
import java.io.File
import java.io.IOException
import java.net.URI
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EDITOR_IMAGES_TAG = "editor-images"
const val EDITOR_FILE_TAG = "editor-file-"
const val EDITOR_AUDIO_TAG = "editor-audio-"
const val EDITOR_PLAYER_TAG = "editor-player"
const val EDITOR_AUDIO_WAVEFORM_TAG = "editor-audio-waveform"
const val EDITOR_AUDIO_PLAY_TAG = "editor-audio-play"
const val EDITOR_ADD_TAG = "editor-add"

/** Where the file of each attachment stands. */
typealias Availability = Map<Pair<AttachmentKind, String>, AttachmentAvailability>

internal fun Availability.of(kind: AttachmentKind, name: String) =
    this[kind to name] ?: AttachmentAvailability.MISSING

/**
 * What "Attach…" of the toolbar offers from the files: images, a file, a recording (the "+" of the
 * bottom bar of before, as the one of Android).
 */
@Composable
internal fun attachmentItems(controller: AttachmentsController): List<ArdoiseMenuItem> =
    listOf(
        ArdoiseMenuItem(
            stringResource(Res.string.add_images),
            controller::addImages,
            NotesIcons.AddImages,
        ),
        ArdoiseMenuItem(
            stringResource(Res.string.attach_file),
            controller::attachFiles,
            NotesIcons.TextFile,
        ),
        ArdoiseMenuItem(
            stringResource(Res.string.record_audio),
            { controller.recording = true },
            NotesIcons.RecordAudio,
        ),
    )

/**
 * The images of the note, above its title, as the pager of Android: one at a time (4:3, cropped);
 * when there are several, their place ("2 / 3") in a corner and a dot per image under them, the one
 * shown in accent, always visible (G2 of 21g); the previous and the next one under the pointer; a
 * click shows it in the whole window. The wheel and the touchpad over the images show the next or
 * the previous one (G3 of 21g, [ImageWheel]).
 */
@Composable
internal fun ImagePager(
    images: List<NoteFile>,
    thumbnails: Thumbnails,
    availability: Availability,
    ink: Color,
    onOpen: (Int) -> Unit,
) {
    val pager = rememberPagerState { images.size }
    val scope = rememberCoroutineScope()
    // The images added are shown (Android scrolls to them)
    var count by remember { mutableStateOf(images.size) }
    LaunchedEffect(images.size) {
        if (images.size > count) pager.scrollToPage(images.size - 1)
        count = images.size
    }
    if (images.isEmpty()) return
    var hovered by remember { mutableStateOf(false) }
    val wheel = remember { ImageWheel() }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(IMAGE_HEIGHT)
                    .testTag(EDITOR_IMAGES_TAG)
                    .hoverChanges { hovered = it }
                    .onGloballyPositioned { wheel.placed(it.positionInWindow(), uptimeMillis()) }
                    .imageWheel(
                        wheel,
                        pager,
                        canMove = { direction ->
                            pager.targetPage + direction in 0 until pager.pageCount
                        },
                    ) { step ->
                        val target = pager.targetPage + step
                        scope.launch { pager.animateScrollToPage(target) }
                    }
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { it }) { page
                ->
                val image = images.getOrNull(page) ?: return@HorizontalPager
                Box(
                    modifier = Modifier.fillMaxSize().clickable(role = Role.Image) { onOpen(page) },
                    contentAlignment = Alignment.Center,
                ) {
                    AttachmentImage(
                        image,
                        thumbnails,
                        availability.of(AttachmentKind.IMAGE, image.localName),
                        ink,
                        ContentScale.Crop,
                    )
                }
            }
            if (images.size > 1) {
                ImagePosition(
                    stringResource(Res.string.count, pager.currentPage + 1, images.size),
                    Modifier.align(Alignment.TopEnd).padding(ArdoiseDimens.space2),
                )
                if (hovered) {
                    if (pager.currentPage > 0) {
                        RoundButton(
                            ArdoiseIcons.ChevronLeft,
                            stringResource(Res.string.previous),
                            Modifier.align(Alignment.CenterStart).padding(ArdoiseDimens.space2),
                        ) {
                            scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                        }
                    }
                    if (pager.currentPage < images.size - 1) {
                        RoundButton(
                            ArdoiseIcons.ChevronRight,
                            stringResource(Res.string.next),
                            Modifier.align(Alignment.CenterEnd).padding(ArdoiseDimens.space2),
                        ) {
                            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                        }
                    }
                }
            }
        }
        if (images.size > 1) ImageDots(images.size, pager.currentPage, ink)
    }
}

/**
 * The wheel and the touchpad over images ([ImageWheel]): [onStep] (1, -1) to the next or the
 * previous image when [canMove] there, one per gesture; the events are taken before the element and
 * its parents (the initial pass), but left to them past the last image or before the first one.
 * [key] restarts the listening when it changes; [canMove] and [onStep] are read when the events
 * come (they must read the current state, not capture it).
 */
internal fun Modifier.imageWheel(
    wheel: ImageWheel,
    key: Any?,
    canMove: (Int) -> Boolean,
    onStep: (Int) -> Unit,
): Modifier =
    pointerInput(wheel, key) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val delta = imageWheelDelta(event) ?: continue
                val step = wheel.scrolled(delta, uptimeMillis(), canMove) ?: continue
                event.changes.forEach { it.consume() }
                if (step != 0) onStep(step)
            }
        }
    }

/**
 * How much an event over the images of a note scrolls (in notches of the wheel, > 0 towards the
 * next image), `null` if it doesn't: the wheel and the touchpad (vertical or sideways), and a step
 * of the touchpad sideways under X11 (AWT buttons 4 and 5, see `ArdoiseTabBar`).
 */
private fun imageWheelDelta(event: PointerEvent): Float? =
    when (event.type) {
        PointerEventType.Scroll -> {
            val delta = event.changes.fold(Offset.Zero) { sum, change -> sum + change.scrollDelta }
            val along = if (abs(delta.y) >= abs(delta.x)) delta.y else delta.x
            along.takeIf { it != 0f }
        }
        PointerEventType.Press -> {
            val awt = event.awtEventOrNull
            when {
                awt == null || awt is MouseWheelEvent -> null
                awt.button == X11_SCROLL_LEFT -> -1f
                awt.button == X11_SCROLL_RIGHT -> 1f
                else -> null
            }
        }
        else -> null
    }

/**
 * The wheel and the touchpad over the images of a note (G3 of 21g): the next or the previous image,
 * **one per gesture**. A gesture is a run of events closer than [gapMillis]: the touchpad gives
 * many small steps, or under X11 many whole notches, for one stroke of two fingers, which must not
 * skip images; its steps add up to a notch ([notch]) before the image changes, then the rest of the
 * gesture is taken without effect. A notch of a mouse, alone, is a gesture: an image.
 *
 * No loop: towards an image that doesn't exist (past the last one, before the first one) the events
 * go on to the note, which scrolls. A gesture that starts while the images move (the note scrolling
 * under the pointer, brought them there) goes on to the note too, whole: a scroll of the note
 * doesn't turn into a change of image on the way.
 */
internal class ImageWheel(
    private val gapMillis: Long = GESTURE_GAP_MILLIS,
    private val notch: Float = 1f,
) {
    private var last = Long.MIN_VALUE / 2
    private var movedAt = Long.MIN_VALUE / 2
    private var where: Offset? = null
    private var sum = 0f
    private var changed = false
    private var forNote = false

    /** The images are at [position] in the window, at [now]: they moved if it changed. */
    fun placed(position: Offset, now: Long) {
        if (position != where) {
            if (where != null) movedAt = now
            where = position
        }
    }

    /**
     * A scroll of [delta] notches (> 0: towards the next image) at [now]; [canMove] says whether
     * there is an image in a direction (1, -1). Returns the image to move by (1, -1), 0 to take the
     * event without moving, `null` to leave it to the note.
     */
    fun scrolled(delta: Float, now: Long, canMove: (Int) -> Boolean): Int? {
        if (now - last > gapMillis) {
            sum = 0f
            changed = false
            forNote = now - movedAt <= gapMillis
        }
        last = now
        if (forNote) return null
        if (changed) return 0
        val direction = if (delta > 0f) 1 else -1
        if (!canMove(direction)) {
            sum = 0f
            return null
        }
        if (sum != 0f && (sum > 0f) != (delta > 0f)) sum = 0f
        sum += delta
        if (abs(sum) < notch - EPSILON) return 0
        changed = true
        sum = 0f
        return direction
    }

    private companion object {
        const val EPSILON = 0.001f
    }
}

/**
 * A dot per image under the images of a note, the one shown in accent, the others in the ink of the
 * note, faint (as Android's `ImageDotsView`). Equidistant; when they don't fit, those around the
 * one shown (the "page controls" rule of the design: clipped if too many).
 */
@Composable
private fun ImageDots(count: Int, current: Int, ink: Color) {
    val accent = ArdoiseTheme.colors.accent
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space2),
        contentAlignment = Alignment.Center,
    ) {
        val capacity = ((maxWidth + DOT_GAP) / (DOT_SIZE + DOT_GAP)).toInt().coerceAtLeast(1)
        Row(horizontalArrangement = Arrangement.spacedBy(DOT_GAP)) {
            for (index in visibleDots(count, current, capacity)) {
                val selected = index == current
                Box(
                    Modifier.size(DOT_SIZE)
                        .background(
                            if (selected) accent else ink.copy(alpha = DOT_ALPHA),
                            CircleShape,
                        )
                        .testTag(EDITOR_IMAGE_DOT_TAG)
                        .semantics { this.selected = selected }
                )
            }
        }
    }
}

/** The dots drawn: all of them, or the [capacity] around [current] when they don't fit. */
internal fun visibleDots(count: Int, current: Int, capacity: Int): IntRange {
    if (count <= 0) return IntRange.EMPTY
    if (count <= capacity) return 0 until count
    val start = (current - capacity / 2).coerceIn(0, count - capacity)
    return start until start + capacity
}

private val DOT_SIZE = 6.dp
private val DOT_GAP = 6.dp
private const val DOT_ALPHA = 0.3f

/** A dot under the images of a note, one per image (G2 of 21g, tests). */
const val EDITOR_IMAGE_DOT_TAG = "editor-image-dot"

/** An image of the note: read, waiting for the synchronisation, or missing. */
@Composable
internal fun AttachmentImage(
    image: NoteFile,
    thumbnails: Thumbnails,
    availability: AttachmentAvailability,
    ink: Color,
    scale: ContentScale,
) {
    // Read again once its file arrives
    val result =
        if (availability == AttachmentAvailability.PRESENT) {
            rememberThumbnail(thumbnails, image.localName)
        } else Thumbnails.Result.Missing
    when (result) {
        is Thumbnails.Result.Loaded ->
            Image(
                bitmap = result.image,
                contentDescription = image.originalName,
                contentScale = scale,
                modifier = Modifier.fillMaxSize(),
            )
        Thumbnails.Result.Missing ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
                modifier = Modifier.padding(ArdoiseDimens.space6),
            ) {
                if (availability == AttachmentAvailability.WAITING) {
                    ArdoiseProgressIndicator(stringResource(Res.string.desktop_attachment_waiting))
                } else {
                    Icon(
                        ArdoiseIcons.BrokenImage,
                        contentDescription = null,
                        tint = ink.copy(alpha = SECONDARY_ALPHA),
                    )
                }
                Text(
                    text =
                        stringResource(
                            if (availability == AttachmentAvailability.WAITING) {
                                Res.string.desktop_attachment_waiting
                            } else Res.string.cant_load_image
                        ),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = ink.copy(alpha = SECONDARY_ALPHA),
                )
            }
        null -> Unit
    }
}

/** "2 / 3" on an image, in the badge of the number of pages of a document (G2 of 21g). */
@Composable
internal fun ImagePosition(text: String, modifier: Modifier = Modifier) {
    DarkBadge(ArdoiseIcons.Image, text, modifier)
}

/** A round button over an image (previous, next). */
@Composable
internal fun RoundButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(modifier.background(ArdoiseTheme.colors.scrim, CircleShape)) {
        ArdoiseIconButton(icon, label, onClick, tint = Color.White)
    }
}

/**
 * The files of the note, under its title, as the chips of Android: a click opens one with the
 * application of its type, a PDF in the viewer of Notes (P10 of 21c, [PdfViewer]); a right click
 * (or the menu key) offers to open it, a PDF with the default app too ([onOpenWithDefaultApp]),
 * save it elsewhere, delete it (Android: a long touch).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FileChips(
    files: List<NoteFile>,
    availability: Availability,
    ink: Color,
    editable: Boolean,
    onOpen: (NoteFile) -> Unit,
    onSaveAs: (NoteFile) -> Unit,
    onDelete: (NoteFile) -> Unit,
    onOpenWithDefaultApp: (NoteFile) -> Unit = onOpen,
) {
    if (files.isEmpty()) return
    FlowRow(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space6,
                    end = ArdoiseDimens.space6,
                    top = ArdoiseDimens.space1,
                    bottom = ArdoiseDimens.space2,
                ),
        horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
        verticalArrangement = Arrangement.spacedBy(CHIP_SPACING),
    ) {
        files.forEach { file ->
            FileChip(
                file,
                availability.of(AttachmentKind.FILE, file.localName),
                ink,
                editable,
                onOpen,
                onSaveAs,
                onDelete,
                onOpenWithDefaultApp,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FileChip(
    file: NoteFile,
    availability: AttachmentAvailability,
    ink: Color,
    editable: Boolean,
    onOpen: (NoteFile) -> Unit,
    onSaveAs: (NoteFile) -> Unit,
    onDelete: (NoteFile) -> Unit,
    onOpenWithDefaultApp: (NoteFile) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ArdoiseDimens.radiusSm)
    val faded = availability != AttachmentAvailability.PRESENT
    Box {
        Row(
            modifier =
                Modifier.heightIn(min = FILE_CHIP_HEIGHT)
                    .widthIn(max = FILE_CHIP_MAX_WIDTH)
                    .clip(shape)
                    .background(ink.copy(alpha = CHIP_ALPHA))
                    .onPointerEvent(PointerEventType.Press) { event ->
                        if (event.buttons.isSecondaryPressed) menu = true
                    }
                    .clickable(role = Role.Button) { onOpen(file) }
                    .padding(start = ArdoiseDimens.space2, end = ArdoiseDimens.space3)
                    .testTag(EDITOR_FILE_TAG + file.originalName),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        ) {
            if (availability == AttachmentAvailability.WAITING) {
                ArdoiseProgressIndicator(
                    stringResource(Res.string.desktop_attachment_waiting),
                    Modifier.size(ArdoiseDimens.iconSmall),
                )
            } else {
                Icon(
                    if (file.isPdf) NotesIcons.Document else iconOfMimeType(file.mimeType),
                    contentDescription = null,
                    tint = ink.copy(alpha = if (faded) SECONDARY_ALPHA else 1f),
                    modifier = Modifier.size(ArdoiseDimens.iconSmall),
                )
            }
            Text(
                text = file.originalName.ifEmpty { file.localName },
                style = ArdoiseTheme.textStyles.subtext,
                color = ink.copy(alpha = if (faded) SECONDARY_ALPHA else 1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ArdoiseDropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            groups =
                listOfNotNull(
                    listOf(
                        ArdoiseMenuItem(
                            stringResource(Res.string.desktop_open_file),
                            { onOpen(file) },
                            if (file.isPdf) NotesIcons.Document else ArdoiseIcons.OpenInNew,
                        )
                    ) +
                        listOfNotNull(
                            if (file.isPdf) {
                                ArdoiseMenuItem(
                                    stringResource(Res.string.desktop_open_with_default_app),
                                    { onOpenWithDefaultApp(file) },
                                    ArdoiseIcons.OpenInNew,
                                )
                            } else null,
                            ArdoiseMenuItem(
                                stringResource(Res.string.save_as),
                                { onSaveAs(file) },
                                NotesIcons.SaveAs,
                            ),
                        ),
                    if (editable) {
                        listOf(
                            ArdoiseMenuItem(
                                stringResource(Res.string.delete),
                                { onDelete(file) },
                                NotesIcons.Delete,
                                destructive = true,
                            )
                        )
                    } else null,
                ),
        )
    }
}

/**
 * Whether this file is a PDF, by its type or else by its name: it opens in the viewer of Notes (P10
 * of 21c).
 */
internal val NoteFile.isPdf: Boolean
    get() =
        mimeType.equals(PDF_MIME_TYPE, ignoreCase = true) ||
            (mimeType.isBlank() || mimeType == "application/octet-stream") &&
                originalName.endsWith(".pdf", ignoreCase = true)

internal const val PDF_MIME_TYPE = "application/pdf"

/**
 * The icon of a file by its type, as `PreviewFileVH` of Android; a PDF has the one of the documents
 * (P10 of 21c: the icon of a text file looked stretched beside its name).
 */
internal fun iconOfMimeType(mimeType: String): ImageVector =
    when {
        mimeType.equals(PDF_MIME_TYPE, ignoreCase = true) -> NotesIcons.Document
        mimeType.startsWith("image/") -> NotesIcons.AddImages
        mimeType.startsWith("video/") -> NotesIcons.Video
        mimeType.startsWith("audio/") -> NotesIcons.RecordAudio
        mimeType.startsWith("application/zip") -> NotesIcons.Archive
        else -> NotesIcons.TextFile
    }

/**
 * The recordings of the note, at its end, as Android ("Audio recordings", then the date and the
 * length of each one). A click opens the player of the recording in its row (Android: a screen of
 * its own).
 */
@Composable
internal fun AudioSection(
    audios: List<NoteAudio>,
    controller: AttachmentsController,
    availability: Availability,
    ink: Color,
    accent: Color,
    editable: Boolean,
) {
    if (audios.isEmpty()) return
    var open by remember { mutableStateOf<NoteAudio?>(null) }
    if (open != null && open !in audios) open = null
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.audio_recordings),
            style = ArdoiseTheme.textStyles.label,
            color = ink,
            modifier =
                Modifier.padding(
                    start = ArdoiseDimens.space6,
                    end = ArdoiseDimens.space6,
                    top = ArdoiseDimens.space4,
                    bottom = ArdoiseDimens.space3,
                ),
        )
        audios.forEach { audio ->
            val state = availability.of(AttachmentKind.AUDIO, audio.name)
            if (open == audio) {
                AudioPlayerRow(audio, controller, state, ink, accent, editable) { open = null }
            } else {
                AudioRow(audio, state, ink, accent) {
                    if (controller.checkPresent(state)) open = audio
                }
            }
        }
    }
}

/**
 * A recording, before it is clicked (`recycler_audio` of Android): in the same box as its player, a
 * waveform, its date and its length, and a play button that can be seen. A click anywhere on it
 * (the button included) opens the player, which plays at once.
 */
@Composable
private fun AudioRow(
    audio: NoteAudio,
    availability: AttachmentAvailability,
    ink: Color,
    accent: Color,
    onClick: () -> Unit,
) {
    val present = availability == AttachmentAvailability.PRESENT
    val shape = RoundedCornerShape(ArdoiseDimens.radiusMd)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space1)
                // The focus ring of the design (with the keyboard only), outside the clip
                .ardoiseFocusRing(ArdoiseTheme.colors, shape)
                .clip(shape)
                .clickable(role = Role.Button, onClick = onClick)
                .background(ink.copy(alpha = CHIP_ALPHA))
                .padding(ArdoiseDimens.space2)
                .testTag(EDITOR_AUDIO_TAG + audio.name),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            ArdoiseIcons.Waveform,
            contentDescription = null,
            tint = ink.copy(alpha = SECONDARY_ALPHA),
            modifier =
                Modifier.padding(horizontal = ArdoiseDimens.space2)
                    .testTag(EDITOR_AUDIO_WAVEFORM_TAG),
        )
        Column(modifier = Modifier.weight(1f).padding(end = ArdoiseDimens.space2)) {
            Text(
                text = formatRecordingDate(audio.timestamp),
                style = ArdoiseTheme.textStyles.subtext,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = audio.duration?.let(::formatElapsed) ?: "-",
                style = ArdoiseTheme.textStyles.caption,
                color = ink.copy(alpha = SECONDARY_ALPHA),
            )
        }
        if (availability == AttachmentAvailability.WAITING) {
            ArdoiseProgressIndicator(
                stringResource(Res.string.desktop_attachment_waiting),
                Modifier.size(ArdoiseDimens.iconSmall),
            )
            Spacer(Modifier.size(ArdoiseDimens.space2))
        }
        // The play button: a ring and the triangle in the accent (the ink on a colored note)
        val buttonColor = accent.copy(alpha = if (present) 1f else SECONDARY_ALPHA)
        Box(
            modifier =
                Modifier.size(ArdoiseDimens.controlMd)
                    .border(ArdoiseDimens.controlBorder, buttonColor, CircleShape)
                    .testTag(EDITOR_AUDIO_PLAY_TAG),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                ArdoiseIcons.PlayArrowFill,
                contentDescription = stringResource(Res.string.play),
                tint = buttonColor,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
            )
        }
    }
}

/**
 * The player of a recording, in place of its row (`PlayAudioActivity` of Android): play or pause,
 * the place played on a bar that jumps where it is clicked, the time, and its menu ("Save as…",
 * "Delete"). The player stops when the row closes or the editor goes away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioPlayerRow(
    audio: NoteAudio,
    controller: AttachmentsController,
    availability: AttachmentAvailability,
    ink: Color,
    accent: Color,
    editable: Boolean,
    onClose: () -> Unit,
) {
    var handle by remember(audio) { mutableStateOf<NoteAttachments.PlayerHandle?>(null) }
    var failed by remember(audio) { mutableStateOf(false) }
    LaunchedEffect(audio) {
        try {
            handle = controller.player(audio).also { it.player.play() }
        } catch (e: IOException) {
            AppLog.warning("Enregistrement illisible : ${e.javaClass.simpleName}")
            failed = true
        }
    }
    DisposableEffect(audio) { onDispose { handle?.close() } }
    val player = handle?.player
    val playerState = player?.state?.collectAsState()?.value
    var position by remember(audio) { mutableLongStateOf(0L) }
    var dragging by remember(audio) { mutableStateOf<Float?>(null) }
    LaunchedEffect(player, playerState?.status) {
        val current = player ?: return@LaunchedEffect
        position = current.positionMillis
        while (playerState?.status == PlayerStatus.PLAYING) {
            delay(POSITION_TICK_MILLIS)
            position = current.positionMillis
        }
        position = current.positionMillis
    }
    val duration = playerState?.durationMillis ?: audio.duration
    val playing = playerState?.status == PlayerStatus.PLAYING
    val error = failed || playerState?.status == PlayerStatus.ERROR
    var menu by remember { mutableStateOf(false) }
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space1)
                .clip(RoundedCornerShape(ArdoiseDimens.radiusMd))
                .background(ink.copy(alpha = CHIP_ALPHA))
                .padding(ArdoiseDimens.space2)
                .testTag(EDITOR_PLAYER_TAG)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArdoiseIconButton(
                if (playing) ArdoiseIcons.PauseFill else ArdoiseIcons.PlayArrowFill,
                stringResource(if (playing) Res.string.pause else Res.string.play),
                { player?.toggle() },
                enabled = player != null && !error,
                tint = ink,
                disabledTint = ink.copy(alpha = ArdoiseDimens.stateDisabled),
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = ArdoiseDimens.space1)) {
                Text(
                    text = formatRecordingDate(audio.timestamp),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        if (error) {
                            stringResource(
                                if (controller.devices.ffmpeg == null) {
                                    Res.string.desktop_audio_needs_ffmpeg
                                } else Res.string.desktop_cant_play_audio
                            )
                        } else {
                            val shown =
                                dragging?.let { (it * (duration ?: 0)).toLong() } ?: position
                            formatElapsed(shown) + " / " + (duration?.let(::formatElapsed) ?: "-")
                        },
                    style = ArdoiseTheme.textStyles.caption,
                    color = if (error) ink else ink.copy(alpha = SECONDARY_ALPHA),
                )
            }
            Box {
                ArdoiseIconButton(
                    ArdoiseIcons.MoreVert,
                    stringResource(Res.string.more_options),
                    { menu = true },
                    tint = ink,
                )
                ArdoiseDropdownMenu(
                    expanded = menu,
                    onDismissRequest = { menu = false },
                    groups =
                        listOfNotNull(
                            listOf(
                                ArdoiseMenuItem(
                                    stringResource(Res.string.save_as),
                                    {
                                        controller.saveAs(
                                            AttachmentKind.AUDIO,
                                            audio.name,
                                            recordingFileName(audio),
                                            availability,
                                        )
                                    },
                                    NotesIcons.SaveAs,
                                )
                            ),
                            if (editable) {
                                listOf(
                                    ArdoiseMenuItem(
                                        stringResource(Res.string.delete),
                                        { controller.deletion = AttachmentDeletion.Audio(audio) },
                                        NotesIcons.Delete,
                                        destructive = true,
                                    )
                                )
                            } else null,
                        ),
                )
            }
            ArdoiseIconButton(
                ArdoiseIcons.Close,
                stringResource(Res.string.close),
                onClose,
                tint = ink,
            )
        }
        val fraction =
            dragging
                ?: if (duration != null && duration > 0) {
                    (position.toFloat() / duration).coerceIn(0f, 1f)
                } else 0f
        val sliderColors =
            SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = ink.copy(alpha = TRACK_ALPHA),
            )
        val sliderInteraction = remember { MutableInteractionSource() }
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                val target = dragging
                dragging = null
                if (target != null && duration != null && player != null) {
                    val millis = (target * duration).toLong()
                    player.seek(millis)
                    position = millis
                }
            },
            enabled = player != null && duration != null && !error,
            colors = sliderColors,
            interactionSource = sliderInteraction,
            // Thin, as the seek bar of the player of Android
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = sliderInteraction,
                    colors = sliderColors,
                    enabled = player != null && duration != null && !error,
                    thumbSize = DpSize(SLIDER_THUMB_WIDTH, SLIDER_THUMB_HEIGHT),
                )
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    colors = sliderColors,
                    enabled = player != null && duration != null && !error,
                    modifier = Modifier.height(SLIDER_TRACK_HEIGHT),
                    drawStopIndicator = null,
                    thumbTrackGapSize = SLIDER_GAP,
                )
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ArdoiseDimens.space2),
        )
    }
}

/** The name proposed when a recording is saved elsewhere: its date, as Android. */
internal fun recordingFileName(audio: NoteAudio): String {
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss")
    val extension = audio.name.substringAfterLast('.', "")
    return formatter.format(Date(audio.timestamp)) + if (extension.isEmpty()) "" else ".$extension"
}

/** The date of a recording, as `AudioAdapter` of Android (`DateFormat` FULL, SHORT). */
internal fun formatRecordingDate(timestamp: Long): String =
    SystemFormats.dateTimeFormat(DateFormat.FULL, DateFormat.SHORT).format(Date(timestamp))

/** A length as `DateUtils.formatElapsedTime` of Android: "0:42", "12:05", "1:02:03". */
internal fun formatElapsed(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / MILLIS
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val rest = seconds % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, rest)
    else "%d:%02d".format(minutes, rest)
}

/** Files being added: "Adding files", their count and a bar (the progress dialog of Android). */
@Composable
internal fun ImportProgress(progress: Pair<Int, Int>?, ink: Color) {
    if (progress == null) return
    // Only when it lasts: most files are added at once
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(PROGRESS_DELAY_MILLIS)
        shown = true
    }
    if (!shown) return
    val (done, total) = progress
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = ArdoiseDimens.space6, vertical = ArdoiseDimens.space2)
    ) {
        val label = stringResource(Res.string.adding_files)
        Text(
            text = stringResource(Res.string.desktop_adding_files_progress, label, done, total),
            style = ArdoiseTheme.textStyles.subtext,
            color = ink,
        )
        // The design's bar (A10 of the final review of archive/document-scanning): the accent on
        // its track, without the gap nor the stop point of Material 3
        ArdoiseProgressIndicator(
            label,
            modifier = Modifier.padding(top = ArdoiseDimens.space1),
            linear = true,
            progress = { if (total == 0) 0f else done.toFloat() / total },
        )
    }
}

/** The dialogs of the attachments: files not added, "Delete…?". */
@Composable
internal fun AttachmentDialogs(controller: AttachmentsController, onClosed: () -> Unit) {
    controller.importErrors?.let { errors ->
        val count = errors.errors.size
        ArdoiseDialog(
            title =
                pluralStringResource(
                    if (errors.images) Res.plurals.cant_add_images else Res.plurals.cant_add_files,
                    count,
                    count,
                ),
            onDismissRequest = {
                controller.importErrors = null
                onClosed()
            },
            dismissLabel = stringResource(Res.string.close),
        ) {
            errors.errors.forEach { error ->
                Column(modifier = Modifier.padding(vertical = ArdoiseDimens.space1)) {
                    Text(error.name, style = ArdoiseTheme.textStyles.body)
                    Text(
                        stringResource(
                            when (error.reason) {
                                ImportErrorReason.FORMAT_NOT_SUPPORTED ->
                                    Res.string.image_format_not_supported
                                ImportErrorReason.INVALID_IMAGE -> Res.string.invalid_image
                                ImportErrorReason.UNKNOWN -> Res.string.unknown_error
                            }
                        ),
                        style = ArdoiseTheme.textStyles.subtext,
                        color = ArdoiseTheme.colors.inkSecondary,
                    )
                }
            }
        }
    }
    controller.deletion?.let { deletion ->
        ArdoiseConfirmationDialog(
            title =
                when (deletion) {
                    is AttachmentDeletion.Image -> stringResource(Res.string.delete_image_forever)
                    is AttachmentDeletion.File ->
                        stringResource(Res.string.delete_file, deletion.file.originalName)
                    is AttachmentDeletion.Audio ->
                        stringResource(Res.string.delete_audio_recording_forever)
                },
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                controller.confirmDeletion()
                onClosed()
            },
            onCancel = {
                controller.deletion = null
                onClosed()
            },
            destructive = true,
        )
    }
}

/**
 * Takes files dragged from the desktop (a file manager): images to the images, the rest to the
 * files. [onHover] says when files are over the note.
 *
 * The target is the same object for as long as the note is shown: Compose keeps for the whole drag
 * the targets that said they take the files when it started, and a target made again by a
 * recomposition (the note shown under the files, [onHover]) would be a new node no one asked, the
 * window then refusing the files (P6 of 21c, `archive/document-scanning`).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun rememberFileDropTarget(
    onHover: (Boolean) -> Unit,
    onDrop: (List<File>) -> Unit,
): DragAndDropTarget {
    val hover by rememberUpdatedState(onHover)
    val drop by rememberUpdatedState(onDrop)
    return remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = hover(true)

            override fun onExited(event: DragAndDropEvent) = hover(false)

            override fun onEnded(event: DragAndDropEvent) = hover(false)

            override fun onDrop(event: DragAndDropEvent): Boolean {
                hover(false)
                val data = event.dragData() as? DragData.FilesList ?: return false
                event.acceptAsCopy()
                drop(droppedFiles(data.readFiles()))
                return true
            }
        }
    }
}

/** Files dragged from the desktop go to [target] ([rememberFileDropTarget]) when [enabled]. */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
internal fun Modifier.fileDropTarget(enabled: Boolean, target: DragAndDropTarget): Modifier =
    if (!enabled) this
    else
        dragAndDropTarget(
            shouldStartDragAndDrop = { event -> event.dragData() is DragData.FilesList },
            target = target,
        )

/**
 * Answers a drop as a copy when the source allows it: the files stay where they are (the app keeps
 * its own copy), whatever the file manager asked (Dolphin asks "move" in an X11 session).
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun DragAndDropEvent.acceptAsCopy() {
    val drop = nativeEvent as? DropTargetDropEvent ?: return
    if (drop.sourceActions and DnDConstants.ACTION_COPY != 0) {
        drop.acceptDrop(DnDConstants.ACTION_COPY)
    }
}

/** The files of the addresses dropped (`file:` addresses only). */
internal fun droppedFiles(uris: List<String>): List<File> = uris.mapNotNull { uri ->
    try {
        URI(uri).takeIf { it.scheme == "file" }?.let(::File)
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: java.net.URISyntaxException) {
        null
    }
}

/** What the note shows while files are dragged over it. */
@Composable
internal fun DropOverlay(visible: Boolean, accent: Color) {
    if (!visible) return
    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(accent.copy(alpha = DROP_ALPHA))
                .border(DROP_BORDER, accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.desktop_drop_to_attach),
            style = ArdoiseTheme.textStyles.headline,
            color = ArdoiseTheme.colors.onAccent,
            modifier =
                Modifier.background(accent, ArdoiseShapes.medium)
                    .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space2),
        )
    }
}

/** Follows the mouse over the element: [onChange] (`true` when over it). */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.hoverChanges(onChange: (Boolean) -> Unit): Modifier =
    onPointerEvent(PointerEventType.Enter) { onChange(true) }
        .onPointerEvent(PointerEventType.Exit) { onChange(false) }

/**
 * The pause that ends a gesture of the wheel or of the touchpad over the images of a note: the
 * events closer than this are the same gesture (G3 of 21g).
 */
internal const val GESTURE_GAP_MILLIS = 200L

/** A clock for the gestures over the images (the events and the layout read the same). */
private fun uptimeMillis(): Long = System.nanoTime() / 1_000_000

/** The height of the images in the editor: 4:3 of the column (Android), at most this. */
private val IMAGE_HEIGHT = 320.dp
private val FILE_CHIP_HEIGHT = 40.dp
private val FILE_CHIP_MAX_WIDTH = 280.dp
private val CHIP_SPACING = 6.dp
private val DROP_BORDER = 2.dp
private val SLIDER_THUMB_WIDTH = 4.dp
private val SLIDER_THUMB_HEIGHT = 20.dp
private val SLIDER_TRACK_HEIGHT = 4.dp
private val SLIDER_GAP = 3.dp
private const val CHIP_ALPHA = 0.08f
private const val SECONDARY_ALPHA = 0.72f
private const val TRACK_ALPHA = 0.2f
private const val DROP_ALPHA = 0.12f
private const val POSITION_TICK_MILLIS = 100L
private const val PROGRESS_DELAY_MILLIS = 400L
private const val MILLIS = 1000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3600L
