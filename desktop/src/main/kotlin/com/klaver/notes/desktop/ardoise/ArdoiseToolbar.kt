package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

/*
 * Toolbar of the editor and grid / list selector of the notes column (mockup, classes `.edbar`,
 * `.ibtn`, `.ibtn.on`, `.ibtn.fmt`, `.vsep`, `.seg`). The 32 dp buttons (control-sm) are those of
 * the mouse; `ArdoiseIconButton` stays the 48 dp touch button.
 */

/** 1 dp stroke at the bottom of an element, in [color] (bottom border of tab bars and toolbars). */
internal fun Modifier.ardoiseBottomLine(color: Color): Modifier = drawBehind {
    val width = ArdoiseDimens.lineWidth.toPx()
    drawRect(color, Offset(0f, size.height - width), Size(size.width, width))
}

/** The shape of an [ArdoiseToolButton]: round (`.ibtn`) or with radius-sm corners (`.ibtn.fmt`). */
enum class ArdoiseToolButtonShape {
    /** Action button: round, ink-secondary icon. */
    Round,
    /** Text formatting button: radius-sm corners, ink icon. */
    Format,
}

/**
 * Icon button of the toolbar, a control-sm square. [label] is its accessible name and its tooltip.
 * [selected]: `null` for a simple action; `true` / `false` for a two-state button (bold, italic),
 * active in accent-soft with the [selectedIcon] icon and announced as selected. [open]: the popup
 * of the button (menu, row, dialog) is open, discreet [openColor] background (hover without a given
 * colour), without the accent of a button that is on. Hover: hover background. [tooltip] `false`:
 * no tooltip, [label] stays its name ("−" and "+" of the zoom of the documents, P17 of 21c).
 */
@Composable
fun ArdoiseToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: ArdoiseToolButtonShape = ArdoiseToolButtonShape.Round,
    selected: Boolean? = null,
    selectedIcon: ImageVector = icon,
    enabled: Boolean = true,
    open: Boolean = false,
    openColor: Color = Color.Unspecified,
    tooltip: Boolean = true,
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val active = selected == true
    val buttonShape: Shape =
        if (shape == ArdoiseToolButtonShape.Round) ArdoisePillShape else ArdoiseShapes.small
    val container =
        when {
            active -> colors.accentSoft
            open -> openColor.takeOrElse { colors.hover }
            hovered && enabled -> colors.hover
            else -> Color.Transparent
        }
    val tint =
        when {
            active -> colors.onAccentSoft
            shape == ArdoiseToolButtonShape.Format -> colors.ink
            else -> colors.inkSecondary
        }
    val button: @Composable () -> Unit = {
        Box(
            modifier =
                modifier
                    .size(ArdoiseDimens.controlSm)
                    .ardoiseFocusRing(colors, buttonShape)
                    .clip(buttonShape)
                    .background(container)
                    .hoverable(source)
                    .clickable(
                        enabled = enabled,
                        interactionSource = source,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .then(
                        if (selected != null) Modifier.semantics { this.selected = active }
                        else Modifier
                    )
                    .semantics { this[ToolButtonOpenKey] = open }
                    .alpha(if (enabled) 1f else ArdoiseDimens.stateDisabled),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (active) selectedIcon else icon,
                contentDescription = label,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
                tint = tint,
            )
        }
    }
    if (tooltip) ArdoiseTooltip(label, content = button) else button()
}

/** For the tests: is the popup of an [ArdoiseToolButton] (menu, row, dialog) open? */
val ToolButtonOpenKey = SemanticsPropertyKey<Boolean>("ToolButtonOpen")

/** Vertical separator of a toolbar (`.vsep`): line stroke the height of an icon. */
@Composable
fun ArdoiseToolbarSeparator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(horizontal = ArdoiseDimens.space1)
            .width(ArdoiseDimens.lineWidth)
            .height(ArdoiseDimens.iconSmall)
            .background(ArdoiseTheme.colors.line)
    )
}

/**
 * Toolbar of the editor (`.edbar`): toolbar-height, buttons in a row with a space-1 gap, line
 * stroke at the bottom. The background is that of its parent (the colour of the note).
 */
@Composable
fun ArdoiseToolbar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ArdoiseDimens.toolbarHeight)
                .ardoiseBottomLine(ArdoiseTheme.colors.line)
                .padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        content = content,
    )
}

/** An option of an [ArdoiseIconSegmented]: its icon and its name (accessible and tooltip). */
data class ArdoiseIconSegment(val icon: ImageVector, val label: String)

/**
 * Segmented selector of icon buttons (`.seg`, grid / list): surface-high pill track, accent-soft
 * active segment, each button a control-sm square. [label] names the group. A click on the segment
 * already active does nothing.
 */
@Composable
fun ArdoiseIconSegmented(
    segments: List<ArdoiseIconSegment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier =
            modifier
                .clip(ArdoisePillShape)
                .background(colors.surfaceHigh)
                .padding(ArdoiseDimens.space1)
                .selectableGroup()
                .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        segments.forEachIndexed { index, segment ->
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val isSelected = index == selectedIndex
            ArdoiseTooltip(segment.label) {
                Box(
                    modifier =
                        Modifier.size(ArdoiseDimens.controlSm)
                            .ardoiseFocusRing(colors, ArdoisePillShape)
                            .clip(ArdoisePillShape)
                            .background(
                                when {
                                    isSelected -> colors.accentSoft
                                    hovered -> colors.hover
                                    else -> Color.Transparent
                                }
                            )
                            .hoverable(source)
                            .selectable(
                                selected = isSelected,
                                interactionSource = source,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { if (!isSelected) onSelect(index) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        segment.icon,
                        contentDescription = segment.label,
                        modifier = Modifier.size(ArdoiseDimens.iconXs),
                        tint = if (isSelected) colors.onAccentSoft else colors.inkSecondary,
                    )
                }
            }
        }
    }
}
