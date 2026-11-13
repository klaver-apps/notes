package com.klaver.notes.desktop

import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.data.KeyStorePreference
import com.klaver.notes.desktop.sync.ControlSocket
import com.klaver.notes.shared.transport.SyncTransport
import java.io.File

/**
 * Options de lancement de l'app desktop.
 *
 * ```
 * --data-dir <dossier>      dossier de données (sinon $NOTES_DATA_DIR, sinon XDG, voir DataDirectory)
 * --headless                démarre sans fenêtre ; s'arrête sur SIGTERM ou SIGINT
 * --capture <fichier.png>   ouvre la fenêtre, enregistre le rendu de son contenu en PNG, puis quitte
 * --capture-delay <ms>      délai avant la capture (défaut 1500)
 * --sync-port <port>        port TCP de la synchro (défaut 47231 ; 0 : choisi par le système)
 * --no-discovery            n'annonce pas l'app sur le réseau local (mDNS)
 * --no-sync                 n'écoute pas le réseau du tout
 * --devices                 ouvre la fenêtre sur l'écran des appareils
 * --settings                ouvre la fenêtre sur les réglages
 * --control <commande>      envoie une commande à l'app déjà lancée avec ce dossier de données (liste :
 *                           ControlSocket.COMMANDS et TRIAL_COMMANDS, reprise par l'aide)
 * --key-store <choix>       où garder la clé des données : auto (défaut), wallet ou file
 * --trial                   dossier d'essai : marque un dossier de données neuf (jamais celui de
 *                           l'utilisateur), où les commandes d'essai de --control sont acceptées
 * --sample-data             remplit une base vide avec le jeu de notes d'essai
 * --theme <choix>           thème forcé : system (celui de la session), light ou dark ; sans : celui des réglages
 * --open-note <identité>    ouvre cette note dans l'éditeur au lancement
 * --background              démarre dans la barre système, sans fenêtre (démarrage avec la session)
 * --new-note                ouvre la fenêtre sur une nouvelle note (celle de l'app déjà lancée s'il y en a une)
 * --window-system <choix>   boîte à outils de la fenêtre : auto (défaut, X11), wayland ou x11 (sous-étape 24b)
 * --ui-scale <facteur>      agrandit le contenu de la fenêtre (1.15, ou 115 %) ; défaut : l'échelle du bureau
 * --help                    affiche l'aide
 * ```
 *
 * Chaque option avec valeur accepte aussi la forme `--option=valeur`.
 */
data class LaunchOptions(
    val dataDir: File? = null,
    val headless: Boolean = false,
    val captureFile: File? = null,
    val captureDelayMillis: Long = DEFAULT_CAPTURE_DELAY_MILLIS,
    val syncPort: Int = SyncTransport.PORT,
    val discovery: Boolean = true,
    val sync: Boolean = true,
    val showDevices: Boolean = false,
    val showSettings: Boolean = false,
    val control: String? = null,
    val keyStore: KeyStorePreference = KeyStorePreference.AUTO,
    val sampleData: Boolean = false,
    /** Marque le dossier de données comme dossier d'essai (sous-étape 23). */
    val trial: Boolean = false,
    /** Thème forcé (essais, captures) ; `null` : celui des réglages. */
    val theme: ArdoiseThemeMode? = null,
    val openNote: String? = null,
    /** Démarre sans fenêtre, dans la barre système (sous-étape 16). */
    val background: Boolean = false,
    /** Ouvre la fenêtre sur une nouvelle note. */
    val newNote: Boolean = false,
    /** La boîte à outils de la fenêtre (sous-étape 24b), choisie avant tout accès à AWT. */
    val windowSystem: WindowSystem = WindowSystem.AUTO,
    /**
     * Agrandissement du contenu de la fenêtre (densité de Compose) ; `null` : celui que demande le
     * bureau ([DesktopScale]).
     */
    val uiScale: Float? = null,
    val help: Boolean = false,
) {
    companion object {
        const val DEFAULT_CAPTURE_DELAY_MILLIS = 1500L

        private const val HELP_INDENT = 40
        private const val HELP_WIDTH = 108

        /** [syntaxes] separated by " | ", in lines indented under the descriptions of the help. */
        private fun commands(syntaxes: List<String>): String {
            val lines = ArrayList<String>()
            var line = StringBuilder()
            for ((index, syntax) in syntaxes.withIndex()) {
                val item = if (index < syntaxes.size - 1) "$syntax |" else syntax
                if (line.isNotEmpty() && HELP_INDENT + line.length + 1 + item.length > HELP_WIDTH) {
                    lines += line.toString()
                    line = StringBuilder()
                }
                if (line.isNotEmpty()) line.append(' ')
                line.append(item)
            }
            if (line.isNotEmpty()) lines += line.toString()
            // The indentation of the help, which trimIndent() then takes 12 spaces of
            return lines.joinToString("\n") { " ".repeat(HELP_INDENT + 12) + it }
        }

        val USAGE =
            """
            Usage : notes-desktop [options]
              --data-dir <dossier>      dossier de données (défaut : ${'$'}$DATA_DIR_ENV, sinon ${'$'}XDG_DATA_HOME/$DATA_DIR_NAME)
              --headless                démarre sans fenêtre ; s'arrête sur SIGTERM ou SIGINT
              --capture <fichier.png>   ouvre la fenêtre, enregistre le rendu de son contenu en PNG, puis quitte
              --capture-delay <ms>      délai avant la capture (défaut $DEFAULT_CAPTURE_DELAY_MILLIS)
              --sync-port <port>        port TCP de la synchro (défaut ${SyncTransport.PORT} ; 0 : choisi par le système)
              --no-discovery            n'annonce pas l'app sur le réseau local (mDNS)
              --no-sync                 n'écoute pas le réseau du tout
              --devices                 ouvre la fenêtre sur l'écran des appareils
              --settings                ouvre la fenêtre sur les réglages
              --control <commande>      envoie une commande à l'app déjà lancée avec ce dossier de données :
${commands(ControlSocket.COMMANDS)}
                                        pour les essais (acceptées seulement dans un dossier d'essai,
                                        voir --trial, comme pairing open, pairing accept et data dump) :
${commands(ControlSocket.TRIAL_COMMANDS)}
                                        (ce que fait chacune : commentaire de ControlSocket)
              --key-store <choix>       où garder la clé des données : auto (défaut : le portefeuille du bureau
                                        pour le dossier de données de l'utilisateur, un fichier sinon), wallet
                                        ou file (défaut : ${'$'}${KeyStorePreference.ENV})
              --trial                   dossier d'essai : marque un dossier de données neuf, donné par
                                        --data-dir, où les commandes d'essai de --control et --sample-data
                                        sont acceptées ; refusé pour le dossier de l'utilisateur et pour
                                        un dossier qui contient déjà des notes sans cette marque
              --sample-data             remplit une base vide avec le jeu de notes d'essai (dossier d'essai
                                        seulement)
              --theme <choix>           thème forcé : system (celui de la session), light ou dark ;
                                        sans cette option, celui des réglages
              --open-note <identité>    ouvre cette note dans l'éditeur au lancement (essais, captures)
              --background              démarre dans la barre système, sans fenêtre (démarrage avec la
                                        session) ; rien si l'app est déjà lancée
              --new-note                ouvre la fenêtre sur une nouvelle note ; l'app déjà lancée avec
                                        ce dossier de données le fait si elle tourne
              --window-system <choix>   boîte à outils de la fenêtre : auto (défaut : ${WindowSystems.DEFAULT_AUTO.name.lowercase()},
                                        par XWayland sous Wayland), x11, ou wayland (WLToolkit du JBR :
                                        net sans réglage du bureau, mais dessiné par le processeur, lent
                                        en grande fenêtre) ; défaut : ${'$'}${WindowSystem.ENV}
              --ui-scale <facteur>      agrandit le contenu de la fenêtre (1.15 ou 115 % ; 1 : jamais) ;
                                        sans cette option, l'échelle que le bureau demande aux applications
                                        X11 qui se mettent à l'échelle elles-mêmes (XSETTINGS)
              --help                    affiche cette aide
            """
                .trimIndent()

        /**
         * Lit les arguments ; lève [IllegalArgumentException] si l'un d'eux est invalide.
         *
         * @param environment pour la valeur par défaut de `--key-store` (`NOTES_KEY_STORE`)
         */
        fun parse(
            args: Array<String>,
            environment: Map<String, String> = System.getenv(),
        ): LaunchOptions {
            var options = LaunchOptions()
            environment[KeyStorePreference.ENV]
                ?.takeIf { it.isNotBlank() }
                ?.let { options = options.copy(keyStore = KeyStorePreference.parse(it)) }
            environment[WindowSystem.ENV]
                ?.takeIf { it.isNotBlank() }
                ?.let { options = options.copy(windowSystem = WindowSystem.parse(it)) }
            var index = 0
            while (index < args.size) {
                val arg = args[index]
                val name = arg.substringBefore('=')
                val inlineValue = if ('=' in arg) arg.substringAfter('=') else null
                fun value(): String =
                    inlineValue
                        ?: args.getOrNull(++index)
                        ?: throw IllegalArgumentException("Valeur manquante pour $name")
                options =
                    when (name) {
                        "--data-dir" -> options.copy(dataDir = File(value()))
                        "--headless" -> options.copy(headless = true)
                        "--capture" -> options.copy(captureFile = File(value()))
                        "--capture-delay" -> {
                            val raw = value()
                            val delay =
                                raw.toLongOrNull()?.takeIf { it >= 0 }
                                    ?: throw IllegalArgumentException(
                                        "Délai de capture invalide : $raw"
                                    )
                            options.copy(captureDelayMillis = delay)
                        }
                        "--sync-port" -> {
                            val raw = value()
                            val port =
                                raw.toIntOrNull()?.takeIf { it in 0..MAX_PORT }
                                    ?: throw IllegalArgumentException("Port invalide : $raw")
                            options.copy(syncPort = port)
                        }
                        "--no-discovery" -> options.copy(discovery = false)
                        "--no-sync" -> options.copy(sync = false)
                        "--devices" -> options.copy(showDevices = true)
                        "--settings" -> options.copy(showSettings = true)
                        "--control" -> options.copy(control = value())
                        "--key-store" -> options.copy(keyStore = KeyStorePreference.parse(value()))
                        "--sample-data" -> options.copy(sampleData = true)
                        "--trial" -> options.copy(trial = true)
                        "--theme" -> options.copy(theme = parseTheme(value()))
                        "--open-note" -> options.copy(openNote = value())
                        "--background" -> options.copy(background = true)
                        "--new-note" -> options.copy(newNote = true)
                        "--window-system" ->
                            options.copy(windowSystem = WindowSystem.parse(value()))
                        "--ui-scale" -> options.copy(uiScale = parseScale(value()))
                        "--help",
                        "-h" -> options.copy(help = true)
                        else -> throw IllegalArgumentException("Option inconnue : $arg")
                    }
                index++
            }
            require(!(options.headless && options.captureFile != null)) {
                "--capture demande une fenêtre : incompatible avec --headless"
            }
            require(!(options.headless && options.showDevices)) {
                "--devices demande une fenêtre : incompatible avec --headless"
            }
            require(!(options.headless && options.showSettings)) {
                "--settings demande une fenêtre : incompatible avec --headless"
            }
            require(!(options.headless && options.openNote != null)) {
                "--open-note demande une fenêtre : incompatible avec --headless"
            }
            require(!(options.headless && options.background)) {
                "--background garde l'icône de la barre système : incompatible avec --headless"
            }
            require(!(options.headless && options.newNote)) {
                "--new-note demande une fenêtre : incompatible avec --headless"
            }
            require(!(options.background && options.captureFile != null)) {
                "--capture demande une fenêtre : incompatible avec --background"
            }
            return options
        }

        private fun parseTheme(value: String): ArdoiseThemeMode =
            when (value.lowercase()) {
                "system" -> ArdoiseThemeMode.System
                "light" -> ArdoiseThemeMode.Light
                "dark" -> ArdoiseThemeMode.Dark
                else ->
                    throw IllegalArgumentException("Thème inconnu : $value (system, light, dark)")
            }

        /** `1.15`, `1,15` ou `115 %` (de 0,5 à 4). */
        private fun parseScale(value: String): Float {
            val text = value.replace(" ", "").replace(',', '.')
            val scale =
                if (text.endsWith("%")) text.removeSuffix("%").toFloatOrNull()?.div(100f)
                else text.toFloatOrNull()
            return scale?.takeIf { it in MIN_UI_SCALE..MAX_UI_SCALE }
                ?: throw IllegalArgumentException("Échelle invalide : $value (de 0.5 à 4)")
        }

        private const val MAX_PORT = 65535
        private const val MIN_UI_SCALE = 0.5f
        private const val MAX_UI_SCALE = 4f
    }
}
