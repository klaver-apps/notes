package com.klaver.notes.presentation.view.note.document

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import kotlinx.coroutines.delay

/**
 * Where the thumb of a scrollbar is on its track, both from 0 to 1: its top ([start]) and its
 * [length], the part of the content in view.
 */
internal data class ThumbSpan(val start: Float, val length: Float)

/** The thumb of a scroll of [viewport] pixels, `null` when all of it is in view. */
internal fun ScrollState.thumb(viewport: Float): ThumbSpan? {
    if (maxValue <= 0 || maxValue == Int.MAX_VALUE || viewport <= 0f) return null
    val total = viewport + maxValue
    return ThumbSpan(value / total, viewport / total)
}

/**
 * The thumb of a list, `null` when all of it is in view. Its items not in view are taken as large
 * as those in view (the pages of a PDF are alike).
 */
internal fun LazyListLayoutInfo.thumb(): ThumbSpan? {
    val items = visibleItemsInfo
    if (items.isEmpty() || totalItemsCount == 0) return null
    val viewport = viewportSize.height.toFloat()
    if (viewport <= 0f) return null
    val step = items.sumOf { it.size }.toFloat() / items.size + mainAxisItemSpacing
    val total =
        beforeContentPadding + step * totalItemsCount - mainAxisItemSpacing + afterContentPadding
    if (total <= viewport + 1f) return null
    val first = items.first()
    val scrolled = (first.index * step - first.offset).coerceIn(0f, total - viewport)
    return ThumbSpan(scrolled / total, viewport / total)
}

/** How long a scrollbar stays bright after a scroll. */
private const val SCROLLBAR_LINGER_MS = 800L

/** The thumb at rest: there, to say there is more to scroll to, without being in the way. */
private const val SCROLLBAR_REST_ALPHA = 0.3f

/** The thumb while scrolling, and a moment after. */
private const val SCROLLBAR_SCROLLING_ALPHA = 0.7f

private val SCROLLBAR_WIDTH = 4.dp
private val SCROLLBAR_MIN_LENGTH = 32.dp
private val SCROLLBAR_TRACK_INSET = 4.dp

/**
 * A discreet scrollbar at the end of what it is put on (A30 of 21b, asked by the user: nothing said
 * the pages of a PDF nor the text of a page could be scrolled): a thin thumb, faint at rest,
 * brighter while scrolling and a moment after. It only shows where the scroll goes, it is not held.
 * [endInset]: from the end edge.
 */
private fun Modifier.verticalScrollbar(
    scrolling: () -> Boolean,
    endInset: Dp,
    thumb: (viewport: Float) -> ThumbSpan?,
): Modifier = composed {
    val color = ArdoiseTheme.colors.inkSecondary
    var bright by remember { mutableStateOf(false) }
    val moving = scrolling()
    LaunchedEffect(moving) {
        if (moving) bright = true
        else {
            delay(SCROLLBAR_LINGER_MS)
            bright = false
        }
    }
    val alpha by
        animateFloatAsState(
            if (bright) SCROLLBAR_SCROLLING_ALPHA else SCROLLBAR_REST_ALPHA,
            label = "scrollbar",
        )
    drawWithContent {
        drawContent()
        val span = thumb(size.height) ?: return@drawWithContent
        val inset = SCROLLBAR_TRACK_INSET.toPx()
        val track = size.height - 2 * inset
        if (track <= 0f) return@drawWithContent
        val length =
            (span.length * track).coerceAtLeast(SCROLLBAR_MIN_LENGTH.toPx()).coerceAtMost(track)
        val free = 1f - span.length
        val top =
            inset + if (free > 0f) (span.start / free).coerceIn(0f, 1f) * (track - length) else 0f
        val width = SCROLLBAR_WIDTH.toPx()
        val left =
            if (layoutDirection == LayoutDirection.Rtl) endInset.toPx()
            else size.width - endInset.toPx() - width
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(width, length),
            cornerRadius = CornerRadius(width / 2),
            alpha = alpha,
        )
    }
}

/** A discreet scrollbar for the list [state] (see [verticalScrollbar]). */
internal fun Modifier.verticalScrollbar(state: LazyListState, endInset: Dp = 4.dp): Modifier =
    verticalScrollbar({ state.isScrollInProgress }, endInset) { state.layoutInfo.thumb() }

/**
 * A discreet scrollbar for the scroll [state] (see [verticalScrollbar]); put before its
 * `verticalScroll`, on what does not scroll.
 */
internal fun Modifier.verticalScrollbar(state: ScrollState, endInset: Dp = 4.dp): Modifier =
    verticalScrollbar({ state.isScrollInProgress }, endInset) { viewport -> state.thumb(viewport) }
