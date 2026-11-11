package com.klaver.notes.desktop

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
 * --control <commande>      envoie une commande à l'app déjà lancée avec ce dossier de données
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
    val control: String? = null,
    val help: Boolean = false,
) {
    companion object {
        const val DEFAULT_CAPTURE_DELAY_MILLIS = 1500L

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
              --control <commande>      envoie une commande à l'app déjà lancée avec ce dossier de données :
                                        status | pairing open | pairing close | pairing accept <code> |
                                        pairing reject | forget <identité> | send <identité> <texte> | received
              --help                    affiche cette aide
            """
                .trimIndent()

        /** Lit les arguments ; lève [IllegalArgumentException] si l'un d'eux est invalide. */
        fun parse(args: Array<String>): LaunchOptions {
            var options = LaunchOptions()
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
                        "--control" -> options.copy(control = value())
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
            return options
        }

        private const val MAX_PORT = 65535
    }
}
