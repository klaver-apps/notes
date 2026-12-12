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
 * Compose theme of the shared design for the Linux app. All the values come from the code generated from
 * Commons (ArdoiseColors, ArdoiseDimens, ArdoiseModeTokens, ArdoiseTextStyles, ArdoiseIcons,
 * ArdoiseEasing: task :desktop:generateArdoise); this file only wires them to Material 3, as the
 * Compose theme of Commons (compose/theme/ardoise) does on Android.
 */

/** Access to the design tokens of the current theme, on top of `MaterialTheme`. */
object ArdoiseTheme {
    val colors: ArdoiseColors
        @Composable @ReadOnlyComposable get() = LocalArdoiseColors.current

    val textStyles: ArdoiseTextStyles
        @Composable @ReadOnlyComposable get() = LocalArdoiseTextStyles.current

    /** The values that change between light and dark (shadow, scrim…). */
    val mode: ArdoiseModeTokens
        @Composable @ReadOnlyComposable get() = LocalArdoiseModeTokens.current

    /** Elevation of what floats (dialog, menu, snackbar, FAB): none in high contrast. */
    val floatElevation: Dp
        @Composable
        @ReadOnlyComposable
        get() =
            if (LocalArdoiseColors.current.isHighContrast) ArdoiseDimens.elevationNone
            else LocalArdoiseModeTokens.current.elevationFloat

    /** Opacity of the scrim behind the dialogs and the sheets. */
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

/** Choice of the theme: the system one, or forced light / dark. */
enum class ArdoiseThemeMode {
    System,
    Light,
    Dark;

    /** True if the dark theme applies, [systemDark] being the theme of the system. */
    fun isDark(systemDark: Boolean): Boolean =
        when (this) {
            System -> systemDark
            Light -> false
            Dark -> true
        }
}

/** Default accent on the computer (no accent from the wallpaper as on the phone). */
val DefaultArdoiseAccent = ArdoiseAccent.Mint

/** Material 3 shapes of the design: radius-sm, radius-md, radius-lg, radius-xl. */
val ArdoiseShapes =
    Shapes(
        extraSmall = RoundedCornerShape(ArdoiseDimens.radiusSm),
        small = RoundedCornerShape(ArdoiseDimens.radiusSm),
        medium = RoundedCornerShape(ArdoiseDimens.radiusMd),
        large = RoundedCornerShape(ArdoiseDimens.radiusLg),
        extraLarge = RoundedCornerShape(ArdoiseDimens.radiusXl),
    )

/** radius-full: pill (buttons, search, switches, avatars). */
val ArdoisePillShape: RoundedCornerShape = CircleShape

/** Top corners of a sheet (radius-xl). */
val ArdoiseSheetShape: Shape =
    RoundedCornerShape(
        topStart = CornerSize(ArdoiseDimens.radiusXl),
        topEnd = CornerSize(ArdoiseDimens.radiusXl),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp),
    )

/**
 * The accent of the theme, for an area that takes the dark colours whatever the theme (the photo of
 * the crop, sous-étape 19 of `archive/document-scanning`): `ardoiseColors(true, …, accent)`.
 */
val LocalArdoiseAccent = staticCompositionLocalOf { DefaultArdoiseAccent }

/**
 * The colours of the light ([dark] `false`) or dark theme of the design whatever the theme shown,
 * with the accent of the app: for what is drawn on a paper page (always light) or on a photo, which
 * the mockup sets in both themes (badges of a page, scrim of a photo).
 */
@Composable
fun ardoisePalette(dark: Boolean): ArdoiseColors {
    val accent = LocalArdoiseAccent.current
    val highContrast = LocalArdoiseColors.current.isHighContrast
    return remember(dark, highContrast, accent) { ardoiseColors(dark, highContrast, accent) }
}

/**
 * The theme of the design: colours (light, dark, high contrast, accent), Figtree typography, shapes
 * and state layers. [darkTheme] follows the theme of the system by default.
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
                // The menu of a right click in a text: the one of the design, in the app's language
                LocalContextMenuRepresentation provides ArdoiseContextMenuRepresentation,
                LocalLocalization provides ardoiseTextMenuLocalization(),
                content = content,
            )
        }
    }
}

/** Opacities of the state layers (state-hover, state-pressed, state-focus, state-dragged). */
val ArdoiseRippleAlpha =
    RippleAlpha(
        draggedAlpha = ArdoiseDimens.stateDragged,
        focusedAlpha = ArdoiseDimens.stateFocus,
        hoveredAlpha = ArdoiseDimens.stateHover,
        pressedAlpha = ArdoiseDimens.statePressedAlpha,
    )

/** The Material 3 `ColorScheme` of the design (same mapping as the Compose theme of Commons). */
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

/** Mapping of the seven text styles of the design to the text roles of Material 3. */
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

/** surface-edge border: invisible in the standard themes, visible in high contrast. */
@Composable
@ReadOnlyComposable
fun Modifier.ardoiseSurfaceEdge(shape: Shape = RectangleShape): Modifier {
    val colors = LocalArdoiseColors.current
    return if (colors.isHighContrast) border(ArdoiseDimens.lineWidth, colors.surfaceEdge, shape)
    else this
}

/**
 * Border of a menu (dropdown menu, right-click menu, popover): a thin `line` stroke in the standard
 * themes, surface-edge in high contrast (a single border: it replaces [ardoiseSurfaceEdge]). Like
 * Commons' `ardoiseMenuBorder`.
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
 * Keyboard focus ring (focus-ring): a bg-coloured gap then the accent ring, around the element and
 * following its shape. To be placed before the `clickable` of the element. On the computer, the Tab
 * key shows it.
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

/** For the tests: is the focus ring of an element drawn right now? */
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
     * Like `:focus-visible` on the web: the ring is drawn only if the last gesture was on the
     * keyboard (Tab, arrows), never after a mouse click. Read in the drawing and the semantics, so
     * tracked (the input mode is a state).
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
