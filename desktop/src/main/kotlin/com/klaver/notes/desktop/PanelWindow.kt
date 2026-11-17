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
 * Une fenêtre dont le contenu Compose est dessiné par Swing (`ComposePanel` rendu sur le `Graphics`
 * de Swing), pour la boîte à outils Wayland du JBR (sous-étape 24b) : la fenêtre de Compose
 * (`ComposeWindow`) dessine sur une surface native qu'AWT ne donne pas sous `WLToolkit` (« Can't
 * lock DrawingSurface »). Mêmes services que la fenêtre de Compose pour l'app : taille, état réduit
 * ([state]), fermeture demandée, raccourcis avant et après le contenu.
 *
 * À créer, montrer et fermer sur le fil de l'interface (EDT).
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

    /** La taille de la fenêtre quand elle n'est ni agrandie ni réduite. */
    private var normalSize: DpSize? = null
    private val panel = ComposePanel(renderSettings = RenderSettings.SwingGraphics())

    /** Repli si Compose change : Ctrl+Q seulement, lu sur l'événement d'AWT. */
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
        // Compose dessine déjà une image entière à chaque fois : la recopier dans le tampon de
        // Swing
        // avant la fenêtre coûte un passage de plus sur tous les pixels (sous-étape 24b, mesuré :
        // 16 → 23 images par seconde en plein écran, 90 → 110 à la taille par défaut)
        RepaintManager.currentManager(frame).isDoubleBufferingEnabled = false
        // Une unité AWT vaut un dp, comme dans la fenêtre de Compose
        val initial = geometry.newState(size)
        frame.setSize(initial.size.width.value.toInt(), initial.size.height.value.toInt())
        frame.setLocationRelativeTo(null)
        if (initial.placement == WindowPlacement.Maximized) {
            frame.extendedState = Frame.MAXIMIZED_BOTH
        }
        // Le compositeur place la fenêtre : seule la taille de la fenêtre normale est retenue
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

    /** Montre la fenêtre avec son contenu. */
    fun show(content: @Composable () -> Unit) {
        panel.setContent {
            // « Rétablir » demandé par l'app (barre système, second lancement)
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
        // Le contenu existe une fois la fenêtre affichable
        if (!setKeyEventListeners(panel, onPreviewKeyEvent, onKeyEvent)) {
            AppLog.warning(
                "Raccourcis de la fenêtre indisponibles (Compose a changé) : Ctrl+Q seul"
            )
            KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .addKeyEventDispatcher(quitFallback)
        }
    }

    /** Ferme la fenêtre et rend ce qu'elle tient (composition, mémoire de Skia). */
    fun dispose() {
        geometry.record(
            normalSize,
            maximized = frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH,
        )
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(quitFallback)
        frame.dispose()
    }

    /**
     * Le fond de la fenêtre : opaque pour que Swing commence ses dessins ici, mais sans le peindre
     * (Compose couvre tout), et l'image de Compose posée telle quelle (`Src`) plutôt que mélangée à
     * ce qui est dessous : Java2D prend alors une copie directe au lieu de sa boucle générale.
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
         * Les raccourcis de la fenêtre, avant le contenu (Ctrl+Q) puis ceux que le contenu n'a pas
         * pris (rien n'a le focus, après un dialogue) : ce que font `onPreviewKeyEvent` et
         * `onKeyEvent` de la fenêtre de Compose, par la même voie (`ComposeContainer`), que
         * `ComposePanel` ne montre pas. Renvoie false si Compose n'a plus cette voie
         * (`WindowSystemTest` le dit à la mise à jour de Compose).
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
