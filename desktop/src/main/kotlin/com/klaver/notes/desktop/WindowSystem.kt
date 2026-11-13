package com.klaver.notes.desktop

import java.awt.Toolkit
import java.io.File

/**
 * Comment la fenêtre de l'app atteint l'écran (sous-étape 24b).
 *
 * Sous Plasma Wayland, une fenêtre AWT passe d'ordinaire par XWayland (`XToolkit`) : à une échelle
 * fractionnaire (1,15), l'app dessine à l'échelle 1 et KWin agrandit l'image, d'où un rendu flou.
 * La boîte à outils Wayland du JBR (`WLToolkit`) parle directement au compositeur : l'app dessine à
 * l'échelle entière supérieure (2) et KWin réduit l'image, comme macOS, ce qui reste net.
 */
enum class WindowSystem {
    /** Le choix par défaut de l'app (voir [WindowSystems.DEFAULT_AUTO]). */
    AUTO,

    /** La boîte à outils Wayland du JBR (`WLToolkit`), si la session est Wayland. */
    WAYLAND,

    /** X11 : directement, ou par XWayland dans une session Wayland. */
    X11;

    companion object {
        /** Variable d'environnement qui donne la valeur par défaut de `--window-system`. */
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

/** Le choix de la boîte à outils AWT, fait avant tout accès à AWT. */
object WindowSystems {
    /** Ce que [WindowSystem.AUTO] donne dans une session Wayland. */
    val DEFAULT_AUTO = WindowSystem.X11

    private const val WAYLAND_TOOLKIT = "sun.awt.wl.WLToolkit"
    private const val SKIKO_RENDER_API = "skiko.renderApi"

    /** Ce que la JVM sait faire sous Wayland. */
    enum class WaylandToolkit {
        /** Pas de `WLToolkit` (JVM autre que le JBR). */
        ABSENT,

        /**
         * `WLToolkit` sans barre de titre dessinée par le compositeur ni glisser-déposer (JBR
         * d'Android Studio, 21.0.6) : seulement sur demande (`--window-system wayland`).
         */
        BASIC,

        /** `WLToolkit` complet (JBR 21.0.11, celui du paquet). */
        COMPLETE,
    }

    /**
     * Ce qui sera utilisé : Wayland seulement dans une session Wayland (`WAYLAND_DISPLAY`, socket
     * présente) avec une JVM qui a `WLToolkit` (le JBR), complet pour le choix par défaut ; X11
     * sinon.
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
     * Choisit la boîte à outils pour toute la vie du processus : à appeler avant tout accès à AWT
     * (fenêtre, `Toolkit`, polices). Renvoie ce qui a été choisi.
     */
    fun configure(requested: WindowSystem): WindowSystem {
        val chosen = resolve(requested)
        if (chosen == WindowSystem.WAYLAND) {
            System.setProperty("awt.toolkit.name", "WLToolkit")
            // L'identité Wayland de la fenêtre (app_id), comme la classe X11 : Plasma y trouve
            // l'entrée du menu, son nom et son icône
            System.setProperty("awt.app.id", WINDOW_CLASS)
            // Barre de titre dessinée par KWin (thème du bureau), pas par le JBR
            System.setProperty("sun.awt.wl.WindowDecorationStyle", "server")
            // Compose dessine dans une image que Swing pose sur la fenêtre : Skia sur le
            // processeur, l'essai d'OpenGL (par GLX, sans X11 ici) échoue toujours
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

    /** La boîte à outils AWT en service est-elle celle de Wayland ? (Initialise AWT.) */
    fun isWaylandToolkit(): Boolean = Toolkit.getDefaultToolkit().javaClass.name == WAYLAND_TOOLKIT

    /** Ce que la JVM en service sait faire sous Wayland. */
    fun waylandToolkit(): WaylandToolkit =
        when {
            !hasClass(WAYLAND_TOOLKIT) -> WaylandToolkit.ABSENT
            // Barre de titre de KWin (xdg-decoration), arrivée avec le glisser-déposer
            hasClass("sun.awt.wl.ServerSideFrameDecoration") &&
                hasClass("sun.awt.wl.WLDropTargetContextPeer") -> WaylandToolkit.COMPLETE
            else -> WaylandToolkit.BASIC
        }

    private fun hasClass(name: String): Boolean =
        try {
            // Sans l'initialiser : WLToolkit ouvrirait la connexion au compositeur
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
