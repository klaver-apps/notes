package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLocalization
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Thème Compose d'Ardoise pour l'app PC. Toutes les valeurs viennent du code généré depuis Commons
 * (ArdoiseColors, ArdoiseDimens, ArdoiseModeTokens, ArdoiseTextStyles, ArdoiseIcons, ArdoiseEasing :
 * tâche :desktop:generateArdoise) ; ce fichier ne fait que les relier à Material 3, comme le thème
 * Compose de Commons (compose/theme/ardoise) le fait sur Android.
 */

/** Accès aux jetons Ardoise du thème courant, en plus de `MaterialTheme`. */
object ArdoiseTheme {
    val colors: ArdoiseColors
        @Composable @ReadOnlyComposable get() = LocalArdoiseColors.current

    val textStyles: ArdoiseTextStyles
        @Composable @ReadOnlyComposable get() = LocalArdoiseTextStyles.current

    /** Les valeurs qui changent entre clair et sombre (ombre, voile…). */
    val mode: ArdoiseModeTokens
        @Composable @ReadOnlyComposable get() = LocalArdoiseModeTokens.current

    /** Élévation de ce qui flotte (dialogue, menu, snackbar, FAB) : aucune en contraste élevé. */
    val floatElevation: Dp
        @Composable
        @ReadOnlyComposable
        get() =
            if (LocalArdoiseColors.current.isHighContrast) ArdoiseDimens.elevationNone
            else LocalArdoiseModeTokens.current.elevationFloat

    /** Opacité du voile derrière les dialogues et les sheets. */
    val scrimAmount: Float
        @Composable
        @ReadOnlyComposable
        get() =
            with(LocalArdoiseModeTokens.current) {
                if (LocalArdoiseColors.current.isHighContrast) scrimAmountHc else scrimAmount
            }
}

val LocalArdoiseColors =
    staticCompositionLocalOf<ArdoiseColors> {
        error("ArdoiseColors absent : envelopper le contenu dans ArdoiseTheme")
    }

val LocalArdoiseTextStyles =
    staticCompositionLocalOf<ArdoiseTextStyles> {
        error("ArdoiseTextStyles absent : envelopper le contenu dans ArdoiseTheme")
    }

val LocalArdoiseModeTokens = staticCompositionLocalOf { ArdoiseModeTokens.Light }

/** Choix du thème : celui du système, ou clair / sombre forcé. */
enum class ArdoiseThemeMode {
    System,
    Light,
    Dark;

    /** Vrai si le thème sombre s'applique, [systemDark] étant le thème du système. */
    fun isDark(systemDark: Boolean): Boolean =
        when (this) {
            System -> systemDark
            Light -> false
            Dark -> true
        }
}

/** Accent par défaut sur le PC (pas d'accent du fond d'écran comme sur le téléphone). */
val DefaultArdoiseAccent = ArdoiseAccent.Mint

/** Formes Material 3 d'Ardoise : radius-sm, radius-md, radius-lg, radius-xl. */
val ArdoiseShapes =
    Shapes(
        extraSmall = RoundedCornerShape(ArdoiseDimens.radiusSm),
        small = RoundedCornerShape(ArdoiseDimens.radiusSm),
        medium = RoundedCornerShape(ArdoiseDimens.radiusMd),
        large = RoundedCornerShape(ArdoiseDimens.radiusLg),
        extraLarge = RoundedCornerShape(ArdoiseDimens.radiusXl),
    )

/** radius-full : pilule (boutons, recherche, interrupteurs, avatars). */
val ArdoisePillShape: RoundedCornerShape = CircleShape

/** Coins hauts d'une sheet (radius-xl). */
val ArdoiseSheetShape: Shape =
    RoundedCornerShape(
        topStart = CornerSize(ArdoiseDimens.radiusXl),
        topEnd = CornerSize(ArdoiseDimens.radiusXl),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp),
    )

/**
 * L'accent du thème, pour une zone qui prend les couleurs sombres quel que soit le thème (la photo
 * du recadrage, sous-étape 19 de `archive/document-scanning`) : `ardoiseColors(true, …, accent)`.
 */
val LocalArdoiseAccent = staticCompositionLocalOf { DefaultArdoiseAccent }

/**
 * Les couleurs du thème clair ([dark] `false`) ou sombre d'Ardoise quel que soit le thème affiché,
 * avec l'accent de l'app : pour ce qui est dessiné sur une page de papier (toujours claire) ou sur
 * une photo, que la maquette fixe dans les deux thèmes (badges d'une page, voile d'une photo).
 */
@Composable
fun ardoisePalette(dark: Boolean): ArdoiseColors {
    val accent = LocalArdoiseAccent.current
    val highContrast = LocalArdoiseColors.current.isHighContrast
    return remember(dark, highContrast, accent) { ardoiseColors(dark, highContrast, accent) }
}

/**
 * Le thème Ardoise : couleurs (clair, sombre, contraste élevé, accent), typographie Figtree, formes
 * et calques d'état. [darkTheme] suit par défaut le thème du système.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArdoiseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    accent: ArdoiseAccent = DefaultArdoiseAccent,
    content: @Composable () -> Unit,
) {
    val colors =
        remember(darkTheme, highContrast, accent) { ardoiseColors(darkTheme, highContrast, accent) }
    val fontFamily = ardoiseFontFamily()
    val textStyles = remember(fontFamily) { ardoiseTextStyles(fontFamily) }
    val mode = if (darkTheme) ArdoiseModeTokens.Dark else ArdoiseModeTokens.Light
    CompositionLocalProvider(
        LocalArdoiseColors provides colors,
        LocalArdoiseTextStyles provides textStyles,
        LocalArdoiseModeTokens provides mode,
        LocalArdoiseAccent provides accent,
    ) {
        MaterialTheme(
            colorScheme = remember(colors) { ardoiseColorScheme(colors) },
            typography = remember(textStyles) { ardoiseTypography(textStyles) },
            shapes = ArdoiseShapes,
        ) {
            CompositionLocalProvider(
                LocalRippleConfiguration provides
                    RippleConfiguration(rippleAlpha = ArdoiseRippleAlpha),
                // The menu of a right click in a text: the one of Ardoise, in the app's language
                LocalContextMenuRepresentation provides ArdoiseContextMenuRepresentation,
                LocalLocalization provides ardoiseTextMenuLocalization(),
                content = content,
            )
        }
    }
}

/** Opacités des calques d'état (state-hover, state-pressed, state-focus, state-dragged). */
val ArdoiseRippleAlpha =
    RippleAlpha(
        draggedAlpha = ArdoiseDimens.stateDragged,
        focusedAlpha = ArdoiseDimens.stateFocus,
        hoveredAlpha = ArdoiseDimens.stateHover,
        pressedAlpha = ArdoiseDimens.statePressedAlpha,
    )

/** Le `ColorScheme` Material 3 d'Ardoise (même correspondance que le thème Compose de Commons). */
fun ardoiseColorScheme(colors: ArdoiseColors): ColorScheme {
    val base = if (colors.isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        primaryContainer = colors.accentSoft,
        onPrimaryContainer = colors.onAccentSoft,
        inversePrimary = colors.inverseAccent,
        secondary = colors.accent,
        onSecondary = colors.onAccent,
        secondaryContainer = colors.accentSoft,
        onSecondaryContainer = colors.onAccentSoft,
        tertiary = colors.accent,
        onTertiary = colors.onAccent,
        tertiaryContainer = colors.accentSoft,
        onTertiaryContainer = colors.onAccentSoft,
        background = colors.bg,
        onBackground = colors.ink,
        surface = colors.bg,
        onSurface = colors.ink,
        surfaceVariant = colors.surfaceHigh,
        onSurfaceVariant = colors.inkSecondary,
        surfaceTint = Color.Transparent,
        inverseSurface = colors.inverseSurface,
        inverseOnSurface = colors.inverseInk,
        error = colors.danger,
        onError = colors.onDanger,
        errorContainer = colors.dangerSoft,
        onErrorContainer = colors.onDangerSoft,
        outline = colors.lineStrong,
        outlineVariant = colors.line,
        scrim = colors.scrim,
        surfaceBright = colors.surfaceRaised,
        surfaceDim = colors.bg,
        surfaceContainerLowest = colors.bg,
        surfaceContainerLow = colors.surface,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surfaceRaised,
        surfaceContainerHighest = colors.surfaceHigh,
    )
}

/** Correspondance des sept styles d'Ardoise avec les rôles de texte de Material 3. */
fun ardoiseTypography(styles: ArdoiseTextStyles): Typography =
    Typography(
        displayLarge = styles.largeTitle,
        displayMedium = styles.largeTitle,
        displaySmall = styles.largeTitle,
        headlineLarge = styles.largeTitle,
        headlineMedium = styles.title,
        headlineSmall = styles.title,
        titleLarge = styles.headline,
        titleMedium = styles.bodyEmphasis,
        titleSmall = styles.label,
        bodyLarge = styles.body,
        bodyMedium = styles.subtext,
        bodySmall = styles.caption,
        labelLarge = styles.label,
        labelMedium = styles.caption,
        labelSmall = styles.caption,
    )

/** Bord surface-edge : invisible dans les thèmes standards, visible en contraste élevé. */
@Composable
@ReadOnlyComposable
fun Modifier.ardoiseSurfaceEdge(shape: Shape = RectangleShape): Modifier {
    val colors = LocalArdoiseColors.current
    return if (colors.isHighContrast) border(ArdoiseDimens.lineWidth, colors.surfaceEdge, shape)
    else this
}

/**
 * Bord d'un menu (menu déroulant, menu du clic droit, popover) : un fin trait `line` dans les
 * thèmes standards, surface-edge en contraste élevé (un seul bord : il remplace
 * [ardoiseSurfaceEdge]). Comme `ardoiseMenuBorder` de Commons (« Ardoise separators »).
 */
@Composable
@ReadOnlyComposable
fun ardoiseMenuBorder(): BorderStroke {
    val colors = LocalArdoiseColors.current
    return BorderStroke(
        ArdoiseDimens.lineWidth,
        if (colors.isHighContrast) colors.surfaceEdge else colors.line,
    )
}

/**
 * Anneau de focus clavier (focus-ring) : un écart couleur bg puis l'anneau accent, autour de
 * l'élément et selon sa forme. À placer avant le `clickable` de l'élément. Sur le PC, la touche Tab
 * l'affiche.
 */
fun Modifier.ardoiseFocusRing(colors: ArdoiseColors, shape: Shape): Modifier =
    this then
        FocusRingElement(
            ringColor = colors.focus,
            gapColor = colors.bg,
            width =
                if (colors.isHighContrast) ArdoiseDimens.focusRingWidthHc
                else ArdoiseDimens.focusRingWidth,
            gap = ArdoiseDimens.focusRingGap,
            shape = shape,
        )

/** Pour les tests : l'anneau de focus d'un élément est-il dessiné en ce moment ? */
val FocusRingShownKey = SemanticsPropertyKey<Boolean>("FocusRingShown")
private var SemanticsPropertyReceiver.focusRingShown by FocusRingShownKey

private data class FocusRingElement(
    val ringColor: Color,
    val gapColor: Color,
    val width: Dp,
    val gap: Dp,
    val shape: Shape,
) : ModifierNodeElement<FocusRingNode>() {
    override fun create() = FocusRingNode(ringColor, gapColor, width, gap, shape)

    override fun InspectorInfo.inspectableProperties() {
        name = "ardoiseFocusRing"
        properties["ringColor"] = ringColor
        properties["width"] = width
        properties["shape"] = shape
    }

    override fun update(node: FocusRingNode) {
        node.ringColor = ringColor
        node.gapColor = gapColor
        node.width = width
        node.gap = gap
        node.shape = shape
        node.invalidateDraw()
    }
}

private class FocusRingNode(
    var ringColor: Color,
    var gapColor: Color,
    var width: Dp,
    var gap: Dp,
    var shape: Shape,
) :
    Modifier.Node(),
    FocusEventModifierNode,
    DrawModifierNode,
    SemanticsModifierNode,
    CompositionLocalConsumerModifierNode {
    private var focused = false

    /**
     * Comme `:focus-visible` du web : l'anneau n'est dessiné que si le dernier geste est au clavier
     * (Tab, flèches), jamais après un clic de souris. Lu dans le dessin et la sémantique, donc
     * suivi (le mode d'entrée est un état).
     */
    private val shown: Boolean
        get() = focused && currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard

    override fun SemanticsPropertyReceiver.applySemantics() {
        focusRingShown = shown
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (focused != focusState.hasFocus) {
            focused = focusState.hasFocus
            invalidateDraw()
            invalidateSemantics()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!shown) return
        val gapPx = gap.toPx()
        val ringPx = width.toPx()
        drawRing(gapColor, gapPx / 2, gapPx)
        drawRing(ringColor, gapPx + ringPx / 2, ringPx)
    }

    private fun ContentDrawScope.drawRing(color: Color, offset: Float, strokeWidth: Float) {
        val ringSize = Size(size.width + offset * 2, size.height + offset * 2)
        val outline = shape.createOutline(ringSize, layoutDirection, this)
        translate(-offset, -offset) {
            drawOutline(outline, color, style = Stroke(width = strokeWidth))
        }
    }
}
