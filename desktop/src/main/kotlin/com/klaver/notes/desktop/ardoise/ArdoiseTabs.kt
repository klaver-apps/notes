package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.awt.event.MouseWheelEvent

/*
 * Editor tabs (mockup, classes `.tabs`, `.tab`, `.tb`, `.x`). No "modified" state: everything is
 * saved all the time (decision of 14/11/2026). The texts are parameters.
 */

/**
 * A tab (`.tab`): [icon] of the note type, [title] cut with an ellipsis beyond tab-max-width, close
 * button ([closeLabel] is its accessible name). The active tab ([selected]) has the tab-height
 * height and the [containerColor] background (the colour of the note, like its panel), title in
 * semibold; the inactive one is one stroke lower, hover background, and surface-high on hover. Line
 * border at the top and on the sides, top corners radius-sm. [first]: the tab touches the left edge
 * of the bar, without border nor corner on the left. The active tab brings itself into view in a
 * scrolling bar. A middle click on the tab closes it; [closeTooltip]: the tooltip of the close
 * button (with its shortcut), [closeLabel] stays its accessible name.
 *
 * [colored]: [containerColor] is the colour of the note, which the tab also keeps when inactive,
 * darker ([inactiveTabColor]), title in ink to stay readable (P11 of 21c,
 * `archive/document-scanning`, asked for by the user).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ArdoiseTab(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    closeLabel: String,
    modifier: Modifier = Modifier,
    containerColor: Color = ArdoiseTheme.colors.surface,
    first: Boolean = false,
    closeTooltip: String = closeLabel,
    colored: Boolean = false,
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val radius = ArdoiseDimens.radiusSm
    val shape =
        RoundedCornerShape(
            topStart = if (first) 0.dp else radius,
            topEnd = radius,
        )
    val container =
        when {
            selected -> containerColor
            colored -> inactiveTabColor(containerColor, colors, if (hovered) HOVER_SHADE else 1f)
            hovered -> colors.surfaceHigh
            else -> colors.hover
        }
    val content = if (selected || colored) colors.ink else colors.inkSecondary
    val weight = if (selected) ArdoiseIntegers.weightSemibold else ArdoiseIntegers.weightMedium
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) {
        if (selected) {
            // After the first measure: at composition, the bar does not know its size yet
            withFrameNanos {}
            requester.bringIntoView()
        }
    }
    Row(
        modifier =
            modifier
                .bringIntoViewRequester(requester)
                .widthIn(max = ArdoiseDimens.tabMaxWidth)
                .height(ArdoiseDimens.tabHeight)
                .padding(bottom = if (selected) 0.dp else ArdoiseDimens.lineWidth)
                .fillMaxHeight()
                .ardoiseFocusRing(colors, shape)
                .clip(shape)
                .background(container)
                .tabBorder(colors.line, radius, first)
                .hoverable(source)
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (event.buttons.isTertiaryPressed) onClose()
                },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier.weight(1f, fill = false)
                    .fillMaxHeight()
                    .selectable(
                        selected = selected,
                        interactionSource = source,
                        indication = null,
                        role = Role.Tab,
                        onClick = onSelect,
                    )
                    .padding(start = ArdoiseDimens.space3, end = ArdoiseDimens.space1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(ArdoiseDimens.iconXs),
                tint = content,
            )
            Text(
                text = title,
                modifier = Modifier.weight(1f, fill = false),
                style = ArdoiseTheme.textStyles.subtext.withWeight(weight),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ArdoiseMiniButton(
            icon = ArdoiseIcons.Close,
            label = closeLabel,
            tooltip = closeTooltip,
            onClick = onClose,
            modifier = Modifier.padding(end = ArdoiseDimens.space2),
            tint = colors.inkSecondary,
        )
    }
}

/**
 * The colour [color] of a note in its inactive tab: darker, mixed with the darkest tint of the
 * theme (ink in light, surface-tabs in dark). [shade]: the share of this darkening (1: the inactive
 * tab; less on hover, between it and the active tab). The title in ink keeps a contrast of at least
 * 4.5:1 on the colours of the notes palette, in both themes (`EditorTabColorTest`).
 */
fun inactiveTabColor(color: Color, colors: ArdoiseColors, shade: Float = 1f): Color {
    val darkest = if (colors.isDark) colors.surfaceTabs else colors.ink
    val part = (if (colors.isDark) DARK_TAB_SHADE else LIGHT_TAB_SHADE) * shade
    return lerp(color.copy(alpha = 1f), darkest, part)
}

/** The share of the darkening of a coloured inactive tab: in light, in dark; on hover. */
private const val LIGHT_TAB_SHADE = 0.12f
private const val DARK_TAB_SHADE = 0.35f
private const val HOVER_SHADE = 0.5f

/**
 * Line border of a tab (top and sides, no bottom border): a rounded rectangle taller than the tab,
 * clipped to its bounds. [flushStart]: the left border is outside the tab.
 */
private fun Modifier.tabBorder(color: Color, radius: Dp, flushStart: Boolean) = drawBehind {
    val stroke = ArdoiseDimens.lineWidth.toPx()
    val corner = radius.toPx()
    val left = if (flushStart) -stroke else stroke / 2
    val rect =
        Rect(
            Offset(left, stroke / 2),
            Size(size.width - left - stroke / 2, size.height + corner * 2),
        )
    val path =
        Path().apply {
            addRoundRect(
                RoundRect(
                    rect,
                    topLeft = if (flushStart) CornerRadius.Zero else CornerRadius(corner),
                    topRight = CornerRadius(corner),
                    bottomRight = CornerRadius(corner),
                    bottomLeft = CornerRadius(corner),
                )
            )
        }
    clipRect(0f, 0f, size.width, size.height) { drawPath(path, color, style = Stroke(stroke)) }
}

/** Test tags of the fades of the bar: tabs hidden before, after. */
const val TAB_BAR_FADE_START_TAG = "tab-bar-fade-start"
const val TAB_BAR_FADE_END_TAG = "tab-bar-fade-end"

/**
 * The tab bar (`.tabs`): tab-bar-height height, surface-tabs background, line stroke at the bottom
 * that the active tab covers. When the tabs overflow, the bar **scrolls** instead of shrinking them
 * (a title keeps its width up to tab-max-width): mouse wheel, horizontal swipe of the touchpad, or
 * the active tab bringing itself into view. A fade to surface-tabs at the left or right edge tells
 * that there are hidden tabs on that side (P7 of 21c, `archive/document-scanning`).
 *
 * Under X11 (the app goes through XWayland), the horizontal swipe of the touchpad comes as X
 * buttons 6 and 7, which AWT does not take for a wheel but for buttons 4 and 5 (`XWindow`, pressed
 * then released at each step): the bar takes them for a step to the left or to the right.
 */
@Composable
fun ArdoiseTabBar(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = ArdoiseTheme.colors
    val scroll = rememberScrollState()
    val wheelStep = with(LocalDensity.current) { ArdoiseDimens.tabHeight.toPx() }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ArdoiseDimens.tabBarHeight)
                .background(colors.surfaceTabs)
                .ardoiseBottomLine(colors.line)
                .padding(end = ArdoiseDimens.space2),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier =
                    Modifier.fillMaxSize()
                        .pointerInput(scroll, wheelStep) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val step = scrollStep(event) ?: continue
                                    if (scroll.maxValue > 0) {
                                        scroll.dispatchRawDelta(step * wheelStep)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .horizontalScroll(scroll)
                        .selectableGroup(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
            ) {
                content()
            }
            // The more tabs remain hidden on one side (up to the width of the fade), the stronger
            // the fade: nothing when a tab is hidden by one pixel only (rounding of the bar)
            val fade = with(LocalDensity.current) { ArdoiseDimens.space8.toPx() }
            EdgeFade(
                hidden = scroll.value.toFloat(),
                width = fade,
                colors = listOf(colors.surfaceTabs, Color.Transparent),
                modifier = Modifier.align(Alignment.CenterStart).testTag(TAB_BAR_FADE_START_TAG),
            )
            EdgeFade(
                hidden = (scroll.maxValue - scroll.value).toFloat(),
                width = fade,
                colors = listOf(Color.Transparent, colors.surfaceTabs),
                modifier = Modifier.align(Alignment.CenterEnd).testTag(TAB_BAR_FADE_END_TAG),
            )
        }
    }
}

/**
 * By how many tabs (in tab height) an event scrolls the bar, `null` if it does not scroll it: the
 * vertical wheel (the horizontal wheel is that of `horizontalScroll`), and a step of the horizontal
 * swipe of the touchpad under X11 (AWT button 4: to the left, 5: to the right).
 */
private fun scrollStep(event: PointerEvent): Float? =
    when (event.type) {
        PointerEventType.Scroll -> {
            val delta = event.changes.fold(Offset.Zero) { sum, change -> sum + change.scrollDelta }
            if (delta.x == 0f && delta.y != 0f) delta.y else null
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

/** The X buttons 6 and 7 (scroll to the left, to the right) as AWT names them. */
internal const val X11_SCROLL_LEFT = 4
internal const val X11_SCROLL_RIGHT = 5

/**
 * The fade of an edge of the bar, over its whole height (it does not take the mouse): absent when
 * less than a pixel of tabs is hidden on that side ([hidden]), full from [width] on.
 */
@Composable
private fun EdgeFade(hidden: Float, width: Float, colors: List<Color>, modifier: Modifier) {
    if (hidden < 1f) return
    Box(
        modifier =
            modifier
                .width(ArdoiseDimens.space8)
                .fillMaxHeight()
                .alpha((hidden / width).coerceAtMost(1f))
                .background(Brush.horizontalGradient(colors))
    )
}
