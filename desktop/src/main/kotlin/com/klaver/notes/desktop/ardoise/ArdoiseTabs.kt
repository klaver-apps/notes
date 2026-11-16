package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Onglets d'éditeurs (maquette, classes `.tabs`, `.tab`, `.tb`, `.x`). Pas d'état « modifié » :
 * tout est enregistré en permanence (décision du 14/11/2026). Les textes sont en paramètre.
 */

/**
 * Un onglet (`.tab`) : [icon] du type de note, [title] coupé avec des points de suspension au-delà
 * de tab-max-width, bouton de fermeture ([closeLabel] est son nom accessible). L'onglet actif
 * ([selected]) a la hauteur tab-height et le fond [containerColor] (la couleur de la note, comme
 * son panneau), titre en semibold ; l'inactif est plus bas d'un trait, fond hover, et surface-high
 * au survol. Bord line en haut et sur les côtés, coins hauts radius-sm. [first] : l'onglet touche
 * le bord gauche de la barre, sans bord ni coin à gauche. L'onglet actif se fait voir dans une
 * barre qui défile. Un clic du milieu sur l'onglet le ferme ; [closeTooltip] : l'infobulle du
 * bouton de fermeture (avec son raccourci), [closeLabel] reste son nom accessible.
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
            hovered -> colors.surfaceHigh
            else -> colors.hover
        }
    val content = if (selected) colors.ink else colors.inkSecondary
    val weight = if (selected) ArdoiseIntegers.weightSemibold else ArdoiseIntegers.weightMedium
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) {
        if (selected) {
            // Après la première mesure : à la composition, la barre ne connaît pas encore sa taille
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
 * Bord line d'un onglet (haut et côtés, pas de bord bas) : un rectangle arrondi plus haut que
 * l'onglet, rogné à ses limites. [flushStart] : le bord gauche est hors de l'onglet.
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

/**
 * La barre des onglets (`.tabs`) : hauteur tab-bar-height, fond surface-tabs, trait line en bas que
 * l'onglet actif recouvre. Quand les onglets dépassent, la barre **défile** (molette, glissement
 * horizontal, ou l'onglet actif qui vient se montrer) au lieu de les rétrécir : un titre garde sa
 * largeur jusqu'à tab-max-width.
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
        Row(
            modifier =
                Modifier.weight(1f)
                    .fillMaxHeight()
                    .pointerInput(scroll, wheelStep) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Scroll) continue
                                val delta =
                                    event.changes.fold(Offset.Zero) { sum, change ->
                                        sum + change.scrollDelta
                                    }
                                if (delta.x == 0f && delta.y != 0f && scroll.maxValue > 0) {
                                    scroll.dispatchRawDelta(delta.y * wheelStep)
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
    }
}
