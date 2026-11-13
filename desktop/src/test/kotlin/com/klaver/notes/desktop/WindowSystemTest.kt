package com.klaver.notes.desktop

import androidx.compose.ui.awt.ComposePanel
import com.klaver.notes.desktop.WindowSystems.WaylandToolkit
import java.io.File
import java.nio.file.Files
import javax.swing.SwingUtilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/** Sous-étape 24b : choix de la boîte à outils de la fenêtre, options, raccourcis. */
class WindowSystemTest {
    private val runtime: File = Files.createTempDirectory("notes-wayland").toFile()
    private val session = mapOf("XDG_RUNTIME_DIR" to runtime.path, "WAYLAND_DISPLAY" to "wl-test")

    private fun resolve(requested: WindowSystem, toolkit: WaylandToolkit) =
        WindowSystems.resolve(requested, session, toolkit)

    @Test
    fun waylandIsUsedOnlyInAWaylandSessionWithTheToolkitOfTheJbr() {
        // Pas de socket : pas de session Wayland
        assertEquals(WindowSystem.X11, resolve(WindowSystem.WAYLAND, WaylandToolkit.COMPLETE))
        File(runtime, "wl-test").createNewFile()
        assertEquals(WindowSystem.WAYLAND, resolve(WindowSystem.WAYLAND, WaylandToolkit.COMPLETE))
        // Demandé : même avec le WLToolkit d'Android Studio
        assertEquals(WindowSystem.WAYLAND, resolve(WindowSystem.WAYLAND, WaylandToolkit.BASIC))
        assertEquals(WindowSystem.X11, resolve(WindowSystem.WAYLAND, WaylandToolkit.ABSENT))
        assertEquals(WindowSystem.X11, resolve(WindowSystem.X11, WaylandToolkit.COMPLETE))
        assertEquals(
            WindowSystem.X11,
            WindowSystems.resolve(WindowSystem.WAYLAND, emptyMap(), WaylandToolkit.COMPLETE),
        )
        // Un chemin absolu dans WAYLAND_DISPLAY
        val socket = File(runtime, "wayland-abs").apply { createNewFile() }
        assertEquals(
            WindowSystem.WAYLAND,
            WindowSystems.resolve(
                WindowSystem.WAYLAND,
                mapOf("WAYLAND_DISPLAY" to socket.path),
                WaylandToolkit.COMPLETE,
            ),
        )
    }

    @Test
    fun theDefaultChoiceNeedsACompleteToolkit() {
        File(runtime, "wl-test").createNewFile()
        val complete = resolve(WindowSystem.AUTO, WaylandToolkit.COMPLETE)
        assertEquals(WindowSystems.DEFAULT_AUTO, complete)
        assertEquals(WindowSystem.X11, resolve(WindowSystem.AUTO, WaylandToolkit.BASIC))
        assertEquals(WindowSystem.X11, resolve(WindowSystem.AUTO, WaylandToolkit.ABSENT))
    }

    @Test
    fun parsesTheOptions() {
        val defaults = LaunchOptions.parse(emptyArray(), emptyMap())
        assertEquals(WindowSystem.AUTO, defaults.windowSystem)
        assertEquals(null, defaults.uiScale)
        assertEquals(
            WindowSystem.WAYLAND,
            LaunchOptions.parse(arrayOf("--window-system", "wayland")).windowSystem,
        )
        assertEquals(
            WindowSystem.X11,
            LaunchOptions.parse(emptyArray(), mapOf(WindowSystem.ENV to "X11")).windowSystem,
        )
        // L'option l'emporte sur la variable
        assertEquals(
            WindowSystem.AUTO,
            LaunchOptions.parse(
                    arrayOf("--window-system=auto"),
                    mapOf(WindowSystem.ENV to "wayland"),
                )
                .windowSystem,
        )
        assertEquals(1.15f, LaunchOptions.parse(arrayOf("--ui-scale", "1.15")).uiScale)
        assertEquals(1.15f, LaunchOptions.parse(arrayOf("--ui-scale=115%")).uiScale!!, 1e-6f)
        assertEquals(1.25f, LaunchOptions.parse(arrayOf("--ui-scale", "1,25")).uiScale)
        listOf(
                arrayOf("--window-system", "mir"),
                arrayOf("--ui-scale", "0"),
                arrayOf("--ui-scale", "9"),
                arrayOf("--ui-scale", "grand"),
            )
            .forEach { args ->
                assertThrows(args.joinToString(" "), IllegalArgumentException::class.java) {
                    LaunchOptions.parse(args)
                }
            }
    }

    /**
     * The shortcuts of [PanelWindow] go the way of those of the window of Compose: if an update of
     * Compose removes it, this test says so (the window would only keep Ctrl+Q).
     */
    @Test
    fun composeStillHasTheWayOfTheShortcutsOfTheWindow() {
        val field = ComposePanel::class.java.getDeclaredField(PanelWindow.CONTAINER_FIELD)
        val method = PanelWindow.keyListenersMethod(field.type)
        assertEquals(2, method.parameterCount)
        // Not shown yet: no content, nothing set
        var set = true
        SwingUtilities.invokeAndWait {
            set = PanelWindow.setKeyEventListeners(ComposePanel(), { false }, { false })
        }
        assertFalse(set)
    }
}
