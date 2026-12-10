package com.klaver.notes.desktop.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.editor.acceptAsCopy
import com.klaver.notes.desktop.editor.droppedFiles
import com.klaver.notes.desktop.editor.tabTitle
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_drop_add_to
import com.klaver.notes.desktop.resources.desktop_drop_add_to_summary
import com.klaver.notes.desktop.resources.desktop_drop_files
import com.klaver.notes.desktop.resources.desktop_drop_new_document_summary
import com.klaver.notes.desktop.resources.new_document
import java.awt.dnd.DropTargetDragEvent
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags of the drop zones, for the tests: followed by the [DropZone]. */
const val DROP_ZONE_TAG = "drop-zone-"

/** Tag of the badge "N files" that follows the pointer, for the tests. */
const val DROP_BADGE_TAG = "drop-badge"

/**
 * The zones where files dragged from the desktop are dropped (design P4 A, sous-étape 17 of
 * `archive/document-scanning`), over the column and the editor of a screen of notes: on the column
 * of a screen of the documents or of the notes (17.1 of 21e), "New document"; on the tab of a
 * document, "Add to “title”" (a note open keeps its own drop, its attachments). They show as soon
 * as files are dragged over the window, the one under the pointer in the accent, with a badge of
 * the number of files that follows the pointer; no question after the drop.
 *
 * The targets are there all the time (a target is asked whether it takes the files when the drag
 * starts), invisible and without effect on the mouse until files are dragged. What a drop does is
 * the model's ([MainModel.drop]), tested without the interface.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun DocumentDropZones(model: MainModel, listShown: Boolean, editorShown: Boolean) {
    val drag by model.drag.collectAsState()
    val tab by model.editors.active.collectAsState()
    var origin by remember { mutableStateOf(Offset.Zero) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    val shown by rememberUpdatedState(listShown to editorShown)

    // One target per zone for as long as the zones are there: Compose keeps for the whole drag
    // the targets that said they take the files when it started; a target made again by a
    // recomposition (the zones shown at the start of the drag, the zone under the pointer) is a
    // new node that no one asked, and the window then refuses the files (P6 of 21c)
    val targets =
        remember(model) {
            DropZone.entries.associateWith { zone ->
                object : DragAndDropTarget {
                    override fun onStarted(event: DragAndDropEvent) {
                        val (list, editor) = shown
                        model.startDrag(model.dropZones(list, editor), fileCount(event))
                    }

                    override fun onEntered(event: DragAndDropEvent) {
                        pointer = pointerOf(event)
                        model.hoverDrop(zone, true)
                    }

                    override fun onMoved(event: DragAndDropEvent) {
                        pointer = pointerOf(event)
                    }

                    override fun onExited(event: DragAndDropEvent) = model.hoverDrop(zone, false)

                    override fun onEnded(event: DragAndDropEvent) {
                        pointer = null
                        model.endDrag()
                    }

                    override fun onDrop(event: DragAndDropEvent): Boolean {
                        pointer = null
                        val data = event.dragData() as? DragData.FilesList ?: return false
                        event.acceptAsCopy()
                        return model.drop(zone, droppedFiles(data.readFiles())) != null
                    }
                }
            }
        }

    fun Modifier.dropTarget(zone: DropZone): Modifier =
        dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                event.dragData() is DragData.FilesList &&
                    zone in model.dropZones(listShown, editorShown)
            },
            target = targets.getValue(zone),
        )

    Box(modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (listShown) {
                Box(
                    modifier =
                        (if (editorShown) Modifier.width(ArdoiseDimens.listPaneWidth)
                            else Modifier.weight(1f))
                            .fillMaxHeight()
                            .dropTarget(DropZone.NEW_DOCUMENT)
                ) {
                    val current = drag
                    if (current != null && DropZone.NEW_DOCUMENT in current.zones) {
                        Zone(
                            DropZone.NEW_DOCUMENT,
                            current.over == DropZone.NEW_DOCUMENT,
                            ArdoiseIcons.AddPhotoAlternate,
                            stringResource(Res.string.new_document),
                            stringResource(Res.string.desktop_drop_new_document_summary),
                        )
                    }
                }
            }
            if (editorShown) {
                Box(
                    modifier =
                        Modifier.weight(1f).fillMaxHeight().dropTarget(DropZone.OPEN_DOCUMENT)
                ) {
                    val current = drag
                    val note = tab?.note
                    if (
                        current != null && DropZone.OPEN_DOCUMENT in current.zones && note != null
                    ) {
                        Zone(
                            DropZone.OPEN_DOCUMENT,
                            current.over == DropZone.OPEN_DOCUMENT,
                            NotesIcons.Document,
                            stringResource(
                                Res.string.desktop_drop_add_to,
                                tabTitle(note, isNew = false),
                            ),
                            stringResource(Res.string.desktop_drop_add_to_summary),
                        )
                    }
                }
            }
        }
        val count = drag?.count
        val at = pointer
        if (count != null && at != null) {
            val offset = at - origin
            val gap = with(LocalDensity.current) { ArdoiseDimens.space4.toPx() }
            Row(
                modifier =
                    Modifier.offset {
                            IntOffset((offset.x + gap).roundToInt(), (offset.y + gap).roundToInt())
                        }
                        .testTag(DROP_BADGE_TAG)
                        .background(ArdoiseTheme.colors.inverseSurface, ArdoiseShapes.small)
                        .padding(
                            horizontal = ArdoiseDimens.space2,
                            vertical = ArdoiseDimens.space1,
                        ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
            ) {
                Icon(
                    ArdoiseIcons.Image,
                    contentDescription = null,
                    tint = ArdoiseTheme.colors.inverseInk,
                    modifier = Modifier.size(ArdoiseDimens.iconXs),
                )
                Text(
                    pluralStringResource(Res.plurals.desktop_drop_files, count, count),
                    style = ArdoiseTheme.textStyles.caption,
                    color = ArdoiseTheme.colors.inverseInk,
                )
            }
        }
    }
}

/**
 * Where the pointer is in the window, in pixels of the composition: the AWT event of the drag gives
 * it in points of the window, which the scale of AWT makes pixels (as Compose does for the drag
 * itself), never the density of the composition (the scale of the desktop the app applies itself,
 * `UiScale`: the badge was 15 % off at the scale 1.15). `null` when the event is not one of AWT.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun pointerOf(event: DragAndDropEvent): Offset? {
    val drag = event.nativeEvent as? DropTargetDragEvent ?: return null
    val scale =
        drag.dropTargetContext.component?.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
    return Offset((drag.location.x * scale).toFloat(), (drag.location.y * scale).toFloat())
}

/** How many files are dragged, `null` when the desktop doesn't tell it before the drop. */
@OptIn(ExperimentalComposeUiApi::class)
private fun fileCount(event: DragAndDropEvent): Int? =
    try {
        (event.dragData() as? DragData.FilesList)?.readFiles()?.size
    } catch (_: Exception) {
        // Some desktops give the files only once dropped
        null
    }

/**
 * A zone (`.dz .zone` of the maquette): a dashed frame, in the accent under the pointer, dimmed
 * otherwise, with its icon, its name and what a drop does there.
 */
@Composable
private fun Zone(
    zone: DropZone,
    over: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String,
) {
    val colors = ArdoiseTheme.colors
    val border = if (over) colors.accent else colors.lineStrong
    val fill =
        if (over) colors.accentSoft.copy(alpha = ZONE_ALPHA)
        else colors.surface.copy(alpha = DIM_ALPHA)
    val content = if (over) colors.onAccentSoft else colors.inkSecondary
    val radius = ArdoiseDimens.radiusLg
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(ArdoiseDimens.space3)
                .background(fill, ArdoiseShapes.large)
                .drawBehind {
                    val width = ZONE_BORDER.toPx()
                    drawRoundRect(
                        color = border,
                        cornerRadius = CornerRadius(radius.toPx()),
                        style =
                            Stroke(
                                width = width,
                                pathEffect =
                                    PathEffect.dashPathEffect(
                                        floatArrayOf(DASH.toPx(), DASH.toPx())
                                    ),
                            ),
                    )
                }
                .padding(ArdoiseDimens.space5)
                .testTag(DROP_ZONE_TAG + zone),
        verticalArrangement =
            Arrangement.spacedBy(ArdoiseDimens.space3, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(ArdoiseDimens.iconEmpty),
        )
        Text(
            title,
            style = ArdoiseTheme.textStyles.bodyEmphasis,
            color = content,
            textAlign = TextAlign.Center,
        )
        Text(
            summary,
            style = ArdoiseTheme.textStyles.subtext,
            color = content,
            textAlign = TextAlign.Center,
        )
    }
}

private const val ZONE_ALPHA = 0.88f
private const val DIM_ALPHA = 0.8f

// Dimensions of the zones that Ardoise does not name (`.dz .zone` of the maquette)
private val ZONE_BORDER = 2.5.dp
private val DASH = 8.dp
