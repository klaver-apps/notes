package com.klaver.notes.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState

/**
 * Size, position and state (maximised or not) of the last main window, so that the next one, opened
 * again from the system tray or the task bar, opens at the same place and at the same size. Kept in
 * memory from one window to the next, as long as the app runs.
 *
 * A maximised window opens again at the size and the place of the last maximised window: KWin shows
 * a window at the size it asks for before maximising it, and the added part stays white while
 * Compose draws it. KWin then restores it to that size: the normal size ([normal]) is then set back
 * by hand.
 */
class WindowGeometry {
    private var size: DpSize? = null
    private var position: WindowPosition? = null
    private var maximized = false
    private var maximizedSize: DpSize? = null
    private var maximizedPosition: WindowPosition? = null

    /** The state of a new window: that of the previous one, else [default] in the centre. */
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

    /** Remembers the state of the window that closes (or that moves). */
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
            // Full screen: neither one nor the other
            WindowPlacement.Fullscreen -> Unit
        }
    }

    /**
     * The normal size and place known at the opening of a window, to set back when it is restored
     * the first time if it opened maximised; null without a known normal window.
     */
    fun normal(): Normal? = size?.let { Normal(it, position) }

    /** The size and the place of a window neither maximised nor minimised. */
    data class Normal(val size: DpSize, val position: WindowPosition?) {
        fun applyTo(state: WindowState) {
            state.size = size
            if (position != null) state.position = position
        }
    }

    /** Remembers the state of a Swing window (Wayland: the compositor places the window). */
    fun record(size: DpSize?, maximized: Boolean) {
        this.maximized = maximized
        if (size != null) this.size = size
    }
}
