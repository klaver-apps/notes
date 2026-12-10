package com.klaver.notes.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposePanel
import androidx.compose.ui.awt.RenderSettings
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import java.awt.AlphaComposite
import java.awt.BorderLayout
import java.awt.Frame
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.lang.reflect.Method
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.RepaintManager
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * A window whose Compose content is drawn by Swing (`ComposePanel` rendered on the `Graphics` of
 * Swing), for the Wayland toolkit of the JBR (sous-étape 24b): the Compose window (`ComposeWindow`)
 * draws on a native surface that AWT does not give under `WLToolkit` ("Can't lock DrawingSurface").
 * Same services as the Compose window for the app: size, minimised state ([state]), close
 * requested, shortcuts before and after the content.
 *
 * To create, show and close on the UI thread (EDT).
 */
@OptIn(ExperimentalComposeUiApi::class)
class PanelWindow(
    title: String,
    size: DpSize,
    private val geometry: WindowGeometry,
    focusable: Boolean,
    private val onCloseRequest: () -> Unit,
    private val onPreviewKeyEvent: (KeyEvent) -> Boolean,
    private val onKeyEvent: (KeyEvent) -> Boolean,
    private val onQuitKey: () -> Unit,
) {
    val frame = JFrame(title)
    val state = WindowState(size = geometry.newState(size).size)

    /** The size of the window when it is neither maximised nor minimised. */
    private var normalSize: DpSize? = null
    private val panel = ComposePanel(renderSettings = RenderSettings.SwingGraphics())

    /** Fallback if Compose changes: Ctrl+Q only, read on the AWT event. */
    private val quitFallback = KeyEventDispatcher { event ->
        val quit =
            event.id == AwtKeyEvent.KEY_PRESSED &&
                event.keyCode == AwtKeyEvent.VK_Q &&
                event.isControlDown &&
                event.isFrom(frame)
        if (quit) {
            event.consume()
            onQuitKey()
        }
        quit
    }

    init {
        frame.defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
        frame.focusableWindowState = focusable
        frame.addWindowListener(
            object : WindowAdapter() {
                override fun windowClosing(e: WindowEvent) = onCloseRequest()
            }
        )
        frame.addWindowStateListener { event ->
            state.isMinimized = event.newState and Frame.ICONIFIED != 0
        }
        frame.contentPane = ContentPane().apply { add(panel) }
        // Compose already draws a whole image each time: copying it into the Swing buffer before
        // the window costs one more pass over all the pixels (sous-étape 24b, measured: 16 → 23
        // frames per second in full screen, 90 → 110 at the default size)
        RepaintManager.currentManager(frame).isDoubleBufferingEnabled = false
        // One AWT unit is one dp, as in the Compose window
        val initial = geometry.newState(size)
        frame.setSize(initial.size.width.value.toInt(), initial.size.height.value.toInt())
        frame.setLocationRelativeTo(null)
        if (initial.placement == WindowPlacement.Maximized) {
            frame.extendedState = Frame.MAXIMIZED_BOTH
        }
        // The compositor places the window: only the size of the normal window is kept
        frame.addComponentListener(
            object : ComponentAdapter() {
                override fun componentResized(e: ComponentEvent) {
                    if (frame.extendedState and (Frame.MAXIMIZED_BOTH or Frame.ICONIFIED) == 0) {
                        normalSize = DpSize(frame.width.dp, frame.height.dp)
                    }
                }
            }
        )
    }

    /** Shows the window with its content. */
    fun show(content: @Composable () -> Unit) {
        panel.setContent {
            // "Restore" asked by the app (system tray, second launch)
            LaunchedEffect(Unit) {
                snapshotFlow { state.isMinimized }
                    .collect { minimized ->
                        val iconified = frame.extendedState and Frame.ICONIFIED != 0
                        if (iconified != minimized) {
                            frame.extendedState =
                                if (minimized) frame.extendedState or Frame.ICONIFIED
                                else frame.extendedState and Frame.ICONIFIED.inv()
                        }
                    }
            }
            content()
        }
        frame.isVisible = true
        // The content exists once the window is displayable
        if (!setKeyEventListeners(panel, onPreviewKeyEvent, onKeyEvent)) {
            AppLog.warning(
                "Raccourcis de la fenêtre indisponibles (Compose a changé) : Ctrl+Q seul"
            )
            KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .addKeyEventDispatcher(quitFallback)
        }
    }

    /** Closes the window and releases what it holds (composition, memory of Skia). */
    fun dispose() {
        geometry.record(
            normalSize,
            maximized = frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH,
        )
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(quitFallback)
        frame.dispose()
    }

    /**
     * The background of the window: opaque so that Swing starts its drawing here, but without
     * painting it (Compose covers everything), and the Compose image laid as it is (`Src`) rather
     * than blended with what is below: Java2D then takes a direct copy instead of its general loop.
     */
    private class ContentPane : JPanel(BorderLayout()) {
        init {
            isOpaque = true
        }

        override fun paintComponent(g: Graphics) = Unit

        override fun paint(g: Graphics) {
            (g as? Graphics2D)?.composite = AlphaComposite.Src
            super.paint(g)
        }
    }

    private fun AwtKeyEvent.isFrom(window: JFrame): Boolean {
        val source = component ?: return false
        return source === window || SwingUtilities.getWindowAncestor(source) === window
    }

    internal companion object {
        /**
         * The shortcuts of the window, before the content (Ctrl+Q) then those the content did not
         * take (nothing has the focus, after a dialog): what `onPreviewKeyEvent` and `onKeyEvent`
         * of the Compose window do, by the same path (`ComposeContainer`), which `ComposePanel`
         * does not expose. Returns false if Compose no longer has this path (`WindowSystemTest`
         * tells it at the update of Compose).
         */
        fun setKeyEventListeners(
            panel: ComposePanel,
            onPreviewKeyEvent: (KeyEvent) -> Boolean,
            onKeyEvent: (KeyEvent) -> Boolean,
        ): Boolean =
            try {
                val container =
                    ComposePanel::class
                        .java
                        .getDeclaredField(CONTAINER_FIELD)
                        .apply { isAccessible = true }
                        .get(panel)
                if (container != null) {
                    keyListenersMethod(container.javaClass)
                        .invoke(container, onPreviewKeyEvent, onKeyEvent)
                }
                container != null
            } catch (_: ReflectiveOperationException) {
                false
            } catch (_: RuntimeException) {
                false
            }

        fun keyListenersMethod(container: Class<*>): Method =
            container.getMethod(
                "setKeyEventListeners",
                Function1::class.java,
                Function1::class.java,
            )

        const val CONTAINER_FIELD = "_composeContainer"
    }
}
