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
 * Barre de défilement verticale d'Ardoise, à poser sur le bord de fin d'un contenu qui défile : le
 * pouce discret de `ScrollThumbDrawable` de Commons (fin, ink-secondary translucide au repos, plus
 * foncé au survol et quand on le tient), qu'on peut attraper et faire glisser, et un clic sur la
 * piste fait défiler d'une page. Rien tant que le contenu tient en entier.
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

/** La barre d'un contenu de `verticalScroll` ([ScrollState]). */
@Composable
fun rememberArdoiseScrollbarAdapter(scroll: ScrollState): ScrollbarAdapter =
    remember(scroll) { ScrollStateScrollbarAdapter(scroll) }

/**
 * La barre d'une grille en maçonnerie ([LazyStaggeredGridState]), que Compose ne fournit pas
 * (listes et grilles seulement) : la hauteur des éléments qui ne sont pas composés est estimée par
 * celle, moyenne, des éléments affichés.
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
 * Les éléments affichés donnent la hauteur moyenne d'un élément (les colonnes comprises : la
 * hauteur qu'ils couvrent divisée par leur nombre) ; ceux d'avant et d'après sont comptés à cette
 * hauteur. Les positions des éléments partent du début du contenu après la marge du haut
 * (`viewportStartOffset` est négatif de cette marge).
 */
private class StaggeredGridScrollbarAdapter(private val grid: LazyStaggeredGridState) :
    ScrollbarAdapter {

    /** Ce qui défile avant le haut de la vue, le contenu en entier, la hauteur d'un élément. */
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
            // Le pouce glissé : les éléments suivent au pixel près
            grid.scrollBy(distance.toFloat())
        } else {
            // Loin (un clic sur la piste, un grand saut) : l'élément estimé à cette place
            val total = grid.layoutInfo.totalItemsCount
            val index = (scrollOffset / estimate.perItem).toInt().coerceIn(0, max(0, total - 1))
            grid.scrollToItem(index, (scrollOffset - index * estimate.perItem).toInt())
        }
    }
}

// Pouce de ScrollThumbDrawable de Commons (constantes de son code, pas des jetons Ardoise) : 6 dp
// de large à 5 dp du bord de fin, 48 dp de haut au moins, ink-secondary à 30 % au repos et 60 %
// quand on le tient
private val THUMB_WIDTH = 6.dp
private val THUMB_END_INSET = 5.dp
private val THUMB_MIN_HEIGHT = 48.dp
private const val REST_ALPHA = 0.3f
private const val HELD_ALPHA = 0.6f
