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
 * L'échelle du contenu de la fenêtre que demande le bureau (sous-étape 24b).
 *
 * Sous Plasma Wayland, une application X11 (l'app passe par XWayland) est soit agrandie par KWin
 * (réglage par défaut : image agrandie, floue à 1,15), soit laissée à la taille réelle de l'écran
 * quand l'utilisateur choisit « Applications X11 : appliquer la mise à l'échelle elles-mêmes ».
 * Dans ce cas, KDE publie l'échelle dans les XSETTINGS (`Gdk/UnscaledDPI` = 96 × l'échelle × 1024,
 * comme pour GTK) et c'est à l'app de s'agrandir : AWT ne connaît que les échelles entières, l'app
 * agrandit donc le contenu par la densité de Compose ([UiScale]). Rendu net au pixel près, par la
 * carte graphique.
 */
object DesktopScale {
    private const val BASE_DPI = 96.0
    private const val XSETTINGS_DPI_UNIT = 1024.0
    private const val MIN_SCALE = 0.5
    private const val MAX_SCALE = 4.0

    /** L'échelle demandée par le bureau, lue sur la boîte à outils AWT en service (1 sinon). */
    fun fromDesktop(): Float {
        if (GraphicsEnvironment.isHeadless()) return 1f
        val toolkit = Toolkit.getDefaultToolkit()
        // Sous Wayland natif, le compositeur donne l'échelle lui-même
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
     * @param setting une valeur XSETTINGS du bureau (`Toolkit.getDesktopProperty("gnome.<nom>")`)
     * @param awtScale l'échelle qu'AWT applique déjà à la fenêtre (`GDK_SCALE`)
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
        // Au centième : 113049 / 1024 / 96 = 1,1499…
        val scale = ((desktop / awtScale) * 100).roundToInt() / 100f
        return if (abs(scale - 1f) < 0.01f || scale < MIN_SCALE) 1f else scale
    }

    private fun number(value: Any?): Double? = (value as? Number)?.toDouble()?.takeIf { it > 0 }
}

/**
 * Agrandit le contenu de [factor] : la densité de Compose, donc le texte, les marges et les images,
 * sans changer l'échelle d'AWT (voir [DesktopScale], `--ui-scale`).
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
