package com.klaver.notes.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState

/**
 * Taille, position et état (agrandie ou non) de la dernière fenêtre principale, pour que la
 * suivante, rouverte depuis la barre système ou la barre des tâches, s'ouvre au même endroit et à
 * la même taille. Gardé en mémoire d'une fenêtre à l'autre, tant que l'app tourne.
 *
 * Une fenêtre agrandie se rouvre à la taille et à la place de la dernière fenêtre agrandie : KWin
 * montre une fenêtre à la taille qu'elle demande avant de l'agrandir, et la partie ajoutée reste
 * blanche le temps que Compose la dessine. KWin la rétablit ensuite à cette taille-là : la taille
 * normale ([normal]) se remet alors à la main.
 */
class WindowGeometry {
    private var size: DpSize? = null
    private var position: WindowPosition? = null
    private var maximized = false
    private var maximizedSize: DpSize? = null
    private var maximizedPosition: WindowPosition? = null

    /** L'état d'une nouvelle fenêtre : celui de la précédente, sinon [default] au centre. */
    fun newState(default: DpSize): WindowState =
        if (maximized) {
            WindowState(
                placement = WindowPlacement.Maximized,
                position = maximizedPosition ?: position ?: WindowPosition.PlatformDefault,
                size = maximizedSize ?: size ?: default,
            )
        } else {
            WindowState(
                placement = WindowPlacement.Floating,
                position = position ?: WindowPosition.PlatformDefault,
                size = size ?: default,
            )
        }

    /** Retient l'état de la fenêtre qui se ferme (ou qui bouge). */
    fun record(state: WindowState) {
        if (state.isMinimized) return
        maximized = state.placement == WindowPlacement.Maximized
        val at = state.position.takeIf { it.isSpecified }
        when (state.placement) {
            WindowPlacement.Floating -> {
                size = state.size
                if (at != null) position = at
            }
            WindowPlacement.Maximized -> {
                maximizedSize = state.size
                if (at != null) maximizedPosition = at
            }
            // Plein écran : ni l'une ni l'autre
            WindowPlacement.Fullscreen -> Unit
        }
    }

    /**
     * La taille et la place normales connues à l'ouverture d'une fenêtre, à remettre quand elle est
     * rétablie la première fois si elle s'est ouverte agrandie ; null sans fenêtre normale connue.
     */
    fun normal(): Normal? = size?.let { Normal(it, position) }

    /** La taille et la place d'une fenêtre ni agrandie ni réduite. */
    data class Normal(val size: DpSize, val position: WindowPosition?) {
        fun applyTo(state: WindowState) {
            state.size = size
            if (position != null) state.position = position
        }
    }

    /** Retient l'état d'une fenêtre de Swing (Wayland : le compositeur place la fenêtre). */
    fun record(size: DpSize?, maximized: Boolean) {
        this.maximized = maximized
        if (size != null) this.size = size
    }
}
