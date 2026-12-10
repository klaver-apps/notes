package com.klaver.notes.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The scale of the content of the window that the desktop asks for (sous-étape 24b).
 *
 * Under Plasma Wayland, an X11 application (the app goes through XWayland) is either enlarged by
 * KWin (default setting: enlarged image, blurry at 1.15), or left at the real size of the screen
 * when the user chooses "X11 applications: apply scaling themselves". In that case, KDE publishes
 * the scale in the XSETTINGS (`Gdk/UnscaledDPI` = 96 × the scale × 1024, as for GTK) and it is up
 * to the app to enlarge itself: AWT only knows whole scales, so the app enlarges the content
 * through the Compose density ([UiScale]). Sharp rendering to the pixel, by the graphics card.
 */
object DesktopScale {
    private const val BASE_DPI = 96.0
    private const val XSETTINGS_DPI_UNIT = 1024.0
    private const val MIN_SCALE = 0.5
    private const val MAX_SCALE = 4.0

    /** The scale asked by the desktop, read on the AWT toolkit in use (1 otherwise). */
    fun fromDesktop(): Float {
        if (GraphicsEnvironment.isHeadless()) return 1f
        val toolkit = Toolkit.getDefaultToolkit()
        // Under native Wayland, the compositor gives the scale itself
        if (WindowSystems.isWaylandToolkit()) return 1f
        val awtScale =
            GraphicsEnvironment.getLocalGraphicsEnvironment()
                .defaultScreenDevice
                .defaultConfiguration
                .defaultTransform
                .scaleX
        return fromXSettings({ toolkit.getDesktopProperty("gnome.$it") }, awtScale)
    }

    /**
     * @param setting an XSETTINGS value of the desktop
     *   (`Toolkit.getDesktopProperty("gnome.<name>")`)
     * @param awtScale the scale AWT already applies to the window (`GDK_SCALE`)
     */
    fun fromXSettings(setting: (String) -> Any?, awtScale: Double): Float {
        val unscaledDpi = number(setting("Gdk/UnscaledDPI"))
        val desktop =
            if (unscaledDpi != null) {
                val windowFactor = number(setting("Gdk/WindowScalingFactor")) ?: 1.0
                unscaledDpi / XSETTINGS_DPI_UNIT / BASE_DPI * windowFactor
            } else {
                number(setting("Xft/DPI"))?.let { it / XSETTINGS_DPI_UNIT / BASE_DPI } ?: 1.0
            }
        if (desktop !in MIN_SCALE..MAX_SCALE || awtScale <= 0) return 1f
        // To the hundredth: 113049 / 1024 / 96 = 1.1499…
        val scale = ((desktop / awtScale) * 100).roundToInt() / 100f
        return if (abs(scale - 1f) < 0.01f || scale < MIN_SCALE) 1f else scale
    }

    private fun number(value: Any?): Double? = (value as? Number)?.toDouble()?.takeIf { it > 0 }
}

/**
 * Enlarges the content by [factor]: the Compose density, hence the text, the margins and the
 * images, without changing the scale of AWT (see [DesktopScale], `--ui-scale`).
 */
@Composable
fun UiScale(factor: Float, content: @Composable () -> Unit) {
    if (factor == 1f) {
        content()
        return
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * factor, density.fontScale),
        content = content,
    )
}
