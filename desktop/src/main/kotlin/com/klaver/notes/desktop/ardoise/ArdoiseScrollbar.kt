package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max

/**
 * Vertical scrollbar of the design, to lay on the end edge of a scrolling content: the discreet
 * thumb of Commons' `ScrollThumbDrawable` (thin, translucent ink-secondary at rest, darker on hover
 * and while held), which can be grabbed and dragged, and a click on the track scrolls by one page.
 * Nothing as long as the whole content fits.
 *
 * The touch counterpart of Commons (`Modifier.verticalScrollbar`, `ArdoiseScrollbar.kt`, moved
 * there by 22b of `archive/document-scanning`) only shows where the scroll goes and is never held:
 * here the mouse holds the thumb, nothing of it to port.
 */
@Composable
fun ArdoiseVerticalScrollbar(adapter: ScrollbarAdapter, modifier: Modifier = Modifier) {
    if (adapter.viewportSize <= 0.0 || adapter.contentSize <= adapter.viewportSize) return
    val colors = ArdoiseTheme.colors
    val style =
        remember(colors) {
            ScrollbarStyle(
                minimalHeight = THUMB_MIN_HEIGHT,
                thickness = THUMB_WIDTH,
                shape = ArdoisePillShape,
                hoverDurationMillis = ArdoiseIntegers.durationState,
                unhoverColor = colors.inkSecondary.copy(alpha = REST_ALPHA),
                hoverColor = colors.inkSecondary.copy(alpha = HELD_ALPHA),
            )
        }
    VerticalScrollbar(
        adapter,
        modifier = modifier.fillMaxHeight().padding(end = THUMB_END_INSET),
        style = style,
    )
}

/** The scrollbar of a `verticalScroll` content ([ScrollState]). */
@Composable
fun rememberArdoiseScrollbarAdapter(scroll: ScrollState): ScrollbarAdapter =
    remember(scroll) { ScrollStateScrollbarAdapter(scroll) }

/**
 * The scrollbar of a masonry grid ([LazyStaggeredGridState]), which Compose does not provide (lists
 * and grids only): the height of the items that are not composed is estimated by the average height
 * of the items shown.
 */
@Composable
fun rememberArdoiseScrollbarAdapter(grid: LazyStaggeredGridState): ScrollbarAdapter =
    remember(grid) { StaggeredGridScrollbarAdapter(grid) }

private class ScrollStateScrollbarAdapter(private val scroll: ScrollState) : ScrollbarAdapter {
    override val scrollOffset: Double
        get() = scroll.value.toDouble()

    override val contentSize: Double
        get() = scroll.maxValue.toDouble() + scroll.viewportSize

    override val viewportSize: Double
        get() = scroll.viewportSize.toDouble()

    override suspend fun scrollTo(scrollOffset: Double) {
        scroll.scrollTo(scrollOffset.toInt())
    }
}

/**
 * The items shown give the average height of an item (columns included: the height they cover
 * divided by their number); those before and after are counted at that height. The positions of the
 * items start from the beginning of the content after the top margin (`viewportStartOffset` is
 * minus that margin).
 */
private class StaggeredGridScrollbarAdapter(private val grid: LazyStaggeredGridState) :
    ScrollbarAdapter {

    /** What scrolls before the top of the view, the whole content, the height of an item. */
    private class Estimate(val scrolled: Double, val content: Double, val perItem: Double)

    private fun estimate(): Estimate? {
        val info = grid.layoutInfo
        val items = info.visibleItemsInfo
        if (items.isEmpty()) return null
        val first = items.minOf { it.index }
        val last = items.maxOf { it.index }
        val top = items.minOf { it.offset.y }
        val bottom = items.maxOf { it.offset.y + it.size.height }
        val perItem = (bottom - top + info.mainAxisItemSpacing).toDouble() / (last - first + 1)
        val scrolled = max(0.0, first * perItem - top)
        val after = (info.totalItemsCount - 1 - last) * perItem
        val content =
            scrolled + info.beforeContentPadding + bottom + after + info.afterContentPadding
        return Estimate(scrolled, max(content, viewportSize), perItem)
    }

    override val scrollOffset: Double
        get() = estimate()?.scrolled ?: 0.0

    override val contentSize: Double
        get() = estimate()?.content ?: 0.0

    override val viewportSize: Double
        get() = grid.layoutInfo.viewportSize.height.toDouble()

    override suspend fun scrollTo(scrollOffset: Double) {
        val estimate = estimate() ?: return
        val distance = scrollOffset - estimate.scrolled
        if (abs(distance) <= viewportSize) {
            // The thumb dragged: the items follow to the pixel
            grid.scrollBy(distance.toFloat())
        } else {
            // Far (a click on the track, a big jump): the item estimated at that place
            val total = grid.layoutInfo.totalItemsCount
            val index = (scrollOffset / estimate.perItem).toInt().coerceIn(0, max(0, total - 1))
            grid.scrollToItem(index, (scrollOffset - index * estimate.perItem).toInt())
        }
    }
}

// Thumb of Commons' ScrollThumbDrawable (constants of its code, not design tokens): 6 dp wide at
// 5 dp from the end edge, at least 48 dp high, ink-secondary at 30% at rest and 60% while held
private val THUMB_WIDTH = 6.dp
private val THUMB_END_INSET = 5.dp
private val THUMB_MIN_HEIGHT = 48.dp
private const val REST_ALPHA = 0.3f
private const val HELD_ALPHA = 0.6f
