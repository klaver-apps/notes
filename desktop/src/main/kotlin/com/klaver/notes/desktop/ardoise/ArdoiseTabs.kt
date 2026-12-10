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
 *
 * [colored] : [containerColor] est la couleur de la note, que l'onglet garde aussi inactif, plus
 * foncée ([inactiveTabColor]), titre en ink pour rester lisible (P11 de 21c,
 * `archive/document-scanning`, demandé par l'utilisateur).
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
 * La couleur [color] d'une note dans son onglet inactif : plus foncée, mêlée à la teinte la plus
 * sombre du thème (ink en clair, surface-tabs en sombre). [shade] : la part de cet assombrissement
 * (1 : l'onglet inactif ; moins au survol, entre lui et l'onglet actif). Le titre en ink garde un
 * contraste d'au moins 4,5:1 sur les couleurs de la palette des notes, dans les deux thèmes
 * (`EditorTabColorTest`).
 */
fun inactiveTabColor(color: Color, colors: ArdoiseColors, shade: Float = 1f): Color {
    val darkest = if (colors.isDark) colors.surfaceTabs else colors.ink
    val part = (if (colors.isDark) DARK_TAB_SHADE else LIGHT_TAB_SHADE) * shade
    return lerp(color.copy(alpha = 1f), darkest, part)
}

/** La part de l'assombrissement d'un onglet inactif coloré : en clair, en sombre ; au survol. */
private const val LIGHT_TAB_SHADE = 0.12f
private const val DARK_TAB_SHADE = 0.35f
private const val HOVER_SHADE = 0.5f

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

/** Étiquettes de test des fondus de la barre : des onglets cachés avant, après. */
const val TAB_BAR_FADE_START_TAG = "tab-bar-fade-start"
const val TAB_BAR_FADE_END_TAG = "tab-bar-fade-end"

/**
 * La barre des onglets (`.tabs`) : hauteur tab-bar-height, fond surface-tabs, trait line en bas que
 * l'onglet actif recouvre. Quand les onglets dépassent, la barre **défile** au lieu de les rétrécir
 * (un titre garde sa largeur jusqu'à tab-max-width) : molette, glissement horizontal du pavé
 * tactile, ou l'onglet actif qui vient se montrer. Un fondu vers surface-tabs au bord gauche ou
 * droit dit qu'il y a des onglets cachés de ce côté (P7 de 21c, `archive/document-scanning`).
 *
 * Sous X11 (l'app passe par XWayland), le glissement horizontal du pavé tactile arrive en boutons X
 * 6 et 7, qu'AWT ne prend pas pour une molette mais pour les boutons 4 et 5 (`XWindow`, pressés
 * puis relâchés à chaque pas) : la barre les prend pour un pas vers la gauche ou la droite.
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
            // Plus il reste d'onglets cachés d'un côté (jusqu'à la largeur du fondu), plus le fondu
            // est marqué : rien quand un onglet n'est caché que d'un pixel (arrondi de la barre)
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
 * De combien d'onglets (en hauteur d'onglet) un évènement fait défiler la barre, `null` s'il ne la
 * fait pas défiler : la molette verticale (la molette horizontale, elle, est celle de
 * `horizontalScroll`), et un pas du glissement horizontal du pavé tactile sous X11 (bouton AWT 4 :
 * vers la gauche, 5 : vers la droite).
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

/** Les boutons X 6 et 7 (défilement à gauche, à droite) tels qu'AWT les nomme. */
internal const val X11_SCROLL_LEFT = 4
internal const val X11_SCROLL_RIGHT = 5

/**
 * Le fondu d'un bord de la barre, sur toute sa hauteur (il ne prend pas la souris) : absent quand
 * moins d'un pixel d'onglets est caché de ce côté ([hidden]), plein à partir de [width].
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
