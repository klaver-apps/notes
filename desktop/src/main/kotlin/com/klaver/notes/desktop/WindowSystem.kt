package com.klaver.notes.desktop

import java.awt.Toolkit
import java.io.File

/**
 * How the window of the app reaches the screen (sous-étape 24b).
 *
 * Under Plasma Wayland, an AWT window usually goes through XWayland (`XToolkit`): at a fractional
 * scale (1.15), the app draws at scale 1 and KWin enlarges the image, hence a blurry rendering. The
 * Wayland toolkit of the JBR (`WLToolkit`) talks directly to the compositor: the app draws at the
 * next whole scale (2) and KWin shrinks the image, as macOS does, which stays sharp.
 */
enum class WindowSystem {
    /** The default choice of the app (see [WindowSystems.DEFAULT_AUTO]). */
    AUTO,

    /** The Wayland toolkit of the JBR (`WLToolkit`), if the session is Wayland. */
    WAYLAND,

    /** X11: directly, or through XWayland in a Wayland session. */
    X11;

    companion object {
        /** Environment variable that gives the default value of `--window-system`. */
        const val ENV = "NOTES_WINDOW_SYSTEM"

        fun parse(value: String): WindowSystem =
            when (value.lowercase()) {
                "auto" -> AUTO
                "wayland" -> WAYLAND
                "x11" -> X11
                else ->
                    throw IllegalArgumentException(
                        "Système de fenêtres inconnu : $value (auto, wayland, x11)"
                    )
            }
    }
}

/** The choice of the AWT toolkit, made before any access to AWT. */
object WindowSystems {
    /** What [WindowSystem.AUTO] gives in a Wayland session. */
    val DEFAULT_AUTO = WindowSystem.X11

    private const val WAYLAND_TOOLKIT = "sun.awt.wl.WLToolkit"
    private const val SKIKO_RENDER_API = "skiko.renderApi"

    /** What the JVM can do under Wayland. */
    enum class WaylandToolkit {
        /** No `WLToolkit` (a JVM other than the JBR). */
        ABSENT,

        /**
         * `WLToolkit` without a title bar drawn by the compositor nor drag and drop (JBR of Android
         * Studio, 21.0.6): only on request (`--window-system wayland`).
         */
        BASIC,

        /** Complete `WLToolkit` (JBR 21.0.11, the one of the package). */
        COMPLETE,
    }

    /**
     * What will be used: Wayland only in a Wayland session (`WAYLAND_DISPLAY`, socket present) with
     * a JVM that has `WLToolkit` (the JBR), complete for the default choice; X11 otherwise.
     */
    fun resolve(
        requested: WindowSystem,
        environment: Map<String, String> = System.getenv(),
        toolkit: WaylandToolkit = waylandToolkit(),
    ): WindowSystem {
        val usable =
            when (requested) {
                WindowSystem.X11 -> false
                WindowSystem.WAYLAND -> toolkit != WaylandToolkit.ABSENT
                WindowSystem.AUTO ->
                    DEFAULT_AUTO == WindowSystem.WAYLAND && toolkit == WaylandToolkit.COMPLETE
            }
        return if (usable && waylandSocket(environment)?.exists() == true) WindowSystem.WAYLAND
        else WindowSystem.X11
    }

    /**
     * Chooses the toolkit for the whole life of the process: to call before any access to AWT
     * (window, `Toolkit`, fonts). Returns what was chosen.
     */
    fun configure(requested: WindowSystem): WindowSystem {
        val chosen = resolve(requested)
        if (chosen == WindowSystem.WAYLAND) {
            System.setProperty("awt.toolkit.name", "WLToolkit")
            // The Wayland identity of the window (app_id), as the X11 class: Plasma finds there
            // the entry of the menu, its name and its icon
            System.setProperty("awt.app.id", WINDOW_CLASS)
            // Title bar drawn by KWin (theme of the desktop), not by the JBR
            System.setProperty("sun.awt.wl.WindowDecorationStyle", "server")
            // Compose draws in an image that Swing lays on the window: Skia on the CPU, the
            // attempt at OpenGL (through GLX, without X11 here) always fails
            if (System.getProperty(SKIKO_RENDER_API) == null) {
                System.setProperty(SKIKO_RENDER_API, "SOFTWARE")
            }
        } else if (requested == WindowSystem.WAYLAND) {
            AppLog.warning(
                "Wayland demandé mais indisponible (session X11 ou JVM sans WLToolkit) : X11"
            )
        }
        return chosen
    }

    /** Is the AWT toolkit in use the Wayland one? (Initialises AWT.) */
    fun isWaylandToolkit(): Boolean = Toolkit.getDefaultToolkit().javaClass.name == WAYLAND_TOOLKIT

    /** What the JVM in use can do under Wayland. */
    fun waylandToolkit(): WaylandToolkit =
        when {
            !hasClass(WAYLAND_TOOLKIT) -> WaylandToolkit.ABSENT
            // Title bar of KWin (xdg-decoration), arrived with drag and drop
            hasClass("sun.awt.wl.ServerSideFrameDecoration") &&
                hasClass("sun.awt.wl.WLDropTargetContextPeer") -> WaylandToolkit.COMPLETE
            else -> WaylandToolkit.BASIC
        }

    private fun hasClass(name: String): Boolean =
        try {
            // Without initialising it: WLToolkit would open the connection to the compositor
            Class.forName(name, false, ClassLoader.getPlatformClassLoader())
            true
        } catch (_: ClassNotFoundException) {
            false
        } catch (_: LinkageError) {
            false
        }

    private fun waylandSocket(environment: Map<String, String>): File? {
        val display = environment["WAYLAND_DISPLAY"]?.takeIf { it.isNotBlank() } ?: return null
        if (display.startsWith("/")) return File(display)
        val runtime = environment["XDG_RUNTIME_DIR"]?.takeIf { it.isNotBlank() } ?: return null
        return File(runtime, display)
    }
}
