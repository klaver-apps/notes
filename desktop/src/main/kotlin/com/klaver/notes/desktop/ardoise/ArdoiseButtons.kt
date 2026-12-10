package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.loading_progress
import org.jetbrains.compose.resources.stringResource

/**
 * Variants of the Ardoise button: a single [Filled] per screen, a destructive action never as the
 * main one.
 */
enum class ArdoiseButtonVariant {
    Filled,
    Tonal,
    Secondary,
    Plain,
    Danger,
    DangerPlain,
}

/**
 * Sizes: [Large] control-lg (52dp), [Medium] control-md (40dp), [Small] control-sm (32dp): the
 * button of a toolbar (`.dbtn.s` of the documents mockup), subtext text in label weight on one line
 * (cut with "…" when short of room), margins space-2 on the icon side and space-3.
 */
enum class ArdoiseButtonSize {
    Large,
    Medium,
    Small,
}

/** Stroke widths of the progress indicators (as in Commons' Compose). */
object ArdoiseProgressDefaults {
    val stroke = 3.dp
    val smallStroke = 2.5.dp
    val linearHeight = 4.dp
}

/**
 * The Ardoise button, as a pill (Button): [text] is a verb in the infinitive ("Créer la liste").
 * [loading] replaces the icon with an indicator and disables the button. [compact]: margins of
 * space-4 instead of space-5, for a column or bar button ("New note" of the mockup). [tooltip]: its
 * tooltip and its accessible name, with the shortcut ("New note (Ctrl+N)").
 */
@Composable
fun ArdoiseButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ArdoiseButtonVariant = ArdoiseButtonVariant.Filled,
    size: ArdoiseButtonSize = ArdoiseButtonSize.Medium,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    block: Boolean = false,
    compact: Boolean = false,
    tooltip: String? = null,
) {
    if (tooltip != null) {
        // Name and tooltip with the shortcut of the button ("Nouvelle note (Ctrl+N)")
        ArdoiseTooltip(tooltip) {
            ArdoiseButton(
                text,
                onClick,
                modifier.semantics { contentDescription = tooltip },
                variant,
                size,
                icon,
                enabled,
                loading,
                block,
                compact,
                tooltip = null,
            )
        }
        return
    }
    val colors = ArdoiseTheme.colors
    val height =
        when (size) {
            ArdoiseButtonSize.Large -> ArdoiseDimens.controlLg
            ArdoiseButtonSize.Medium -> ArdoiseDimens.controlMd
            ArdoiseButtonSize.Small -> ArdoiseDimens.controlSm
        }
    val loadingLabel = stringResource(Res.string.loading_progress)
    val buttonModifier =
        modifier
            .ardoiseFocusRing(colors, ArdoisePillShape)
            .then(if (block) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = height)
            .then(if (loading) Modifier.semantics { stateDescription = loadingLabel } else Modifier)
    val padding =
        when {
            size == ArdoiseButtonSize.Small ->
                PaddingValues(
                    start =
                        if (icon != null || loading) ArdoiseDimens.space2 else ArdoiseDimens.space3,
                    end = ArdoiseDimens.space3,
                )
            else ->
                PaddingValues(
                    horizontal = if (compact) ArdoiseDimens.space4 else ArdoiseDimens.space5
                )
        }
    val isEnabled = enabled && !loading
    val content: @Composable () -> Unit = {
        ButtonContent(text, icon, loading, small = size == ArdoiseButtonSize.Small)
    }
    when (variant) {
        ArdoiseButtonVariant.Filled ->
            Button(onClick, buttonModifier, isEnabled, ArdoisePillShape, contentPadding = padding) {
                content()
            }
        ArdoiseButtonVariant.Tonal ->
            FilledTonalButton(
                onClick,
                buttonModifier,
                isEnabled,
                ArdoisePillShape,
                contentPadding = padding,
            ) {
                content()
            }
        ArdoiseButtonVariant.Secondary ->
            Button(
                onClick,
                buttonModifier,
                isEnabled,
                ArdoisePillShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceHigh,
                        contentColor = colors.ink,
                    ),
                contentPadding = padding,
            ) {
                content()
            }
        ArdoiseButtonVariant.Danger ->
            Button(
                onClick,
                buttonModifier,
                isEnabled,
                ArdoisePillShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.dangerSoft,
                        contentColor = colors.onDangerSoft,
                    ),
                contentPadding = padding,
            ) {
                content()
            }
        ArdoiseButtonVariant.Plain ->
            TextButton(
                onClick,
                buttonModifier,
                isEnabled,
                ArdoisePillShape,
                contentPadding = padding,
            ) {
                content()
            }
        ArdoiseButtonVariant.DangerPlain ->
            TextButton(
                onClick,
                buttonModifier,
                isEnabled,
                ArdoisePillShape,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.danger),
                contentPadding = padding,
            ) {
                content()
            }
    }
}

/**
 * The [ArdoiseButtonVariant.Plain] buttons of [content] written in ink, not in accent: a text
 * button next to a filled button (`.dbtn.t` of the documents mockup: "Add pages…", "Cancel" next to
 * "Done", "Apply", "Export…").
 */
@Composable
fun ArdoiseInkButtons(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(primary = ArdoiseTheme.colors.ink),
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector?, loading: Boolean, small: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            loading ->
                CircularProgressIndicator(
                    modifier = Modifier.size(ArdoiseDimens.iconSmall),
                    color = LocalContentColor.current,
                    strokeWidth = ArdoiseProgressDefaults.smallStroke,
                )
            icon != null ->
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(ArdoiseDimens.iconSmall),
                )
        }
        if (loading || icon != null) Spacer(Modifier.width(ArdoiseDimens.space2))
        if (small) {
            Text(
                text = text,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontSize = ArdoiseDimens.textSubtext,
                        lineHeight = ArdoiseDimens.lineSubtext,
                    ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Icon button (48dp touch target) in ink, never the accent except [selected] (two-state action:
 * [selectedIcon] icon and announced as selected). [label] is the accessible name and the tooltip.
 * [tint] and [disabledTint]: on a note colour, the ink that reads on it.
 */
@Composable
fun ArdoiseIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean? = null,
    selectedIcon: ImageVector = icon,
    tint: Color = ArdoiseTheme.colors.ink,
    disabledTint: Color = ArdoiseTheme.colors.inkTertiary,
) {
    val colors = ArdoiseTheme.colors
    val isSelected = selected == true
    ArdoiseTooltip(label) {
        IconButton(
            onClick = onClick,
            modifier =
                modifier
                    .ardoiseFocusRing(colors, ArdoisePillShape)
                    .then(
                        if (selected != null) {
                            Modifier.semantics {
                                role = Role.Button
                                this.selected = isSelected
                            }
                        } else Modifier
                    ),
            enabled = enabled,
            colors =
                IconButtonDefaults.iconButtonColors(
                    contentColor = if (isSelected) colors.accent else tint,
                    disabledContentColor = disabledTint,
                ),
        ) {
            Icon(if (isSelected) selectedIcon else icon, contentDescription = label)
        }
    }
}

/**
 * Tooltip of the computer (mouse hover): [text] in subtext, inverse-surface, radius-sm. The design
 * system does not describe it (the phone has no hover): same colours as the snackbar.
 *
 * It is laid beside the component, centred on it, never over it (P17 of 21c): under it, or above it
 * with [above]; on the opposite side when there is no room in the window. Laid near the pointer
 * (default placement of `TooltipArea`), it came up over the pointer at the bottom of the window and
 * took the clicks of the component.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArdoiseTooltip(
    text: String,
    modifier: Modifier = Modifier,
    above: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    TooltipArea(
        tooltip = {
            Surface(
                shape = ArdoiseShapes.small,
                color = colors.inverseSurface,
                contentColor = colors.inverseInk,
                shadowElevation = ArdoiseTheme.floatElevation,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier =
                        Modifier.padding(
                            horizontal = ArdoiseDimens.space2,
                            vertical = ArdoiseDimens.space1,
                        ),
                )
            }
        },
        modifier = modifier,
        delayMillis = TOOLTIP_DELAY_MILLIS,
        tooltipPlacement = if (above) AboveComponent else BelowComponent,
        content = content,
    )
}

/** Beside the component, centred on it, never over it: see [ArdoiseTooltip]. */
@OptIn(ExperimentalFoundationApi::class)
private class BesideComponent(private val above: Boolean) : TooltipPlacement {
    @Composable
    override fun positionProvider(cursorPosition: Offset): PopupPositionProvider {
        val density = LocalDensity.current
        val gap = with(density) { ArdoiseDimens.space1.roundToPx() }
        return remember(gap) { BesidePositionProvider(above, gap) }
    }
}

@OptIn(ExperimentalFoundationApi::class) private val AboveComponent = BesideComponent(true)

@OptIn(ExperimentalFoundationApi::class) private val BelowComponent = BesideComponent(false)

/**
 * The tooltip [gap] away from the edge of the component (above it if [above]), on the other side
 * when it does not fit in the window there, and moved sideways to stay in the window.
 */
internal class BesidePositionProvider(private val above: Boolean, private val gap: Int) :
    PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val over = anchorBounds.top - gap - popupContentSize.height
        val under = anchorBounds.bottom + gap
        val fitsOver = over >= gap
        val fitsUnder = under + popupContentSize.height + gap <= windowSize.height
        val y =
            when {
                above && (fitsOver || !fitsUnder) -> over
                !above && (fitsUnder || !fitsOver) -> under
                above -> under
                else -> over
            }
        val centred = anchorBounds.center.x - popupContentSize.width / 2
        val x =
            centred.coerceAtMost(windowSize.width - gap - popupContentSize.width).coerceAtLeast(gap)
        return IntOffset(x, y)
    }
}

private const val TOOLTIP_DELAY_MILLIS = 600
