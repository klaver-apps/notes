package com.klaver.notes.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.backup.BackupService
import com.klaver.notes.desktop.data.DataDirectoryInUseException
import com.klaver.notes.desktop.data.KeyLostException
import com.klaver.notes.desktop.data.KeyPlace
import com.klaver.notes.desktop.data.KeyUnavailableException
import com.klaver.notes.desktop.data.KeyVault
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.WalletRefusedException
import com.klaver.notes.desktop.integration.AppIcon
import com.klaver.notes.desktop.integration.AppRequest
import com.klaver.notes.desktop.integration.AppWindows
import com.klaver.notes.desktop.integration.Autostart
import com.klaver.notes.desktop.integration.DesktopTray
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.lock.FileLockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.lock.PolkitAuthenticator
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.reminders.ReminderService
import com.klaver.notes.desktop.settings.AppLanguage
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.DesktopIntegration
import com.klaver.notes.desktop.settings.DesktopSettings
import com.klaver.notes.desktop.settings.LocalBackups
import com.klaver.notes.desktop.settings.LocalDesktopIntegration
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.AppCommands
import com.klaver.notes.desktop.sync.ControlSocket
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import java.awt.AWTError
import java.awt.Color as AwtColor
import java.awt.Dimension
import java.awt.Frame
import java.awt.Toolkit
import java.awt.Window as AwtWindow
import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.RootPaneContainer
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun main(args: Array<String>) {
    val options =
        try {
            LaunchOptions.parse(args)
        } catch (e: IllegalArgumentException) {
            System.err.println(e.message)
            System.err.println(LaunchOptions.USAGE)
            exitProcess(EXIT_USAGE)
        }
    if (options.help) {
        println(LaunchOptions.USAGE)
        return
    }
    // Avant tout accès à AWT : le mode sans fenêtre ne doit pas se connecter à l'affichage
    if (options.headless) System.setProperty("java.awt.headless", "true")

    val dataDir = resolveDataDirectory(options.dataDir)
    options.control?.let { exitProcess(sendControlCommand(dataDir, it)) }
    // Une seule app par dossier de données (sous-étape 16) : un second lancement montre la fenêtre
    // de la première, puis s'arrête
    handOver(dataDir, options)?.let { exitProcess(it) }
    // rwx------ (sous-étape 21) : avant le journal, qui y écrit
    prepareDataDirectory(dataDir)
    AppLog.setup(dataDir)
    AppLog.info("Démarrage de $APP_NAME, dossier de données : ${dataDir.path}")
    // The font cache of PDFBox in the cache of the app, not ~/.pdfbox.cache (A8 of the final
    // review of archive/document-scanning): before any PDF is read
    usePdfBoxFontCache(resolveCacheDirectory(dataDir))
    // La boîte à outils de la fenêtre (sous-étape 24b) : avant tout accès à AWT
    if (!options.headless) {
        val windowSystem = WindowSystems.configure(options.windowSystem)
        AppLog.info("Système de fenêtres : ${windowSystem.name.lowercase()}")
    }
    // Dossier d'essai (sous-étape 23) : dit par une marque dans le dossier, jamais par son
    // emplacement
    if (options.trial && !NotesStorage.markTrialDirectory(dataDir)) {
        AppLog.error(
            "--trial refusé : ce dossier est celui de l'utilisateur, ou contient déjà des données " +
                "sans être un dossier d'essai"
        )
        exitProcess(EXIT_USAGE)
    }

    val storage = openStorage(dataDir, options)
    // Pièces jointes en clair le temps d'un usage (enregistrement, lecture, fichier ouvert
    // ailleurs) : dans la mémoire de la session, vidées à l'arrêt (sous-étape 12)
    PrivateTemp.sweep(dataDir)
    val temp = PrivateTemp.forThisProcess(dataDir)
    // La clé de cet ordinateur est fermée par la clé des données
    val sync =
        if (options.sync) {
            SyncService(
                dataDir,
                SyncOptions(options.syncPort, options.discovery),
                storage.identityStore(),
                storage,
            )
        } else null
    // Le dernier enregistrement de l'éditeur se fait quand la fenêtre se ferme : attendu avant
    // de fermer les données
    val writes = PendingWrites()
    // Réglages (sous-étape 14) : settings.json du dossier de données ; la langue choisie s'applique
    // avant la fenêtre
    val settings = SettingsStore.inDataDir(dataDir)
    AppLanguage.apply(settings[AppSettings.Language])
    // Dates, heures, premier jour de la semaine et nombres suivent les préférences de la session,
    // pas la langue de l'app (qui ne donne que les mots) ; une capture garde ceux de sa langue
    if (options.captureFile == null) SystemFormats.detect()
    // La fenêtre va et vient, l'app reste (sous-étape 16) : barre système, demandes d'un second
    // lancement
    val windows = AppWindows()
    val headless = if (options.headless) HeadlessRunner() else null
    val tray =
        if (options.headless || options.captureFile != null) null
        else DesktopTray(windows, sync?.state, settings).also { it.start() }
    // Sauvegardes (sous-étape 15) : les sauvegardes automatiques tournent avec ou sans fenêtre
    val backups = BackupService(storage, settings, temp, storage.backupPassword())
    // Rappels (sous-étape 17) : notifications du bureau, avec ou sans fenêtre ; un clic ouvre la
    // note. Ni en mode sans fenêtre, ni pour une capture
    val reminders =
        if (options.headless || options.captureFile != null) null
        else
            ReminderService(
                storage.database,
                settings,
                dataDir,
                { id -> windows.request(AppRequest.OpenNote(id)) },
            )
    val control =
        startControl(
            dataDir,
            sync,
            storage,
            temp,
            AppControl(windows, tray, headless, reminders),
            storage,
            backups,
        )
    sync?.start()
    backups.start()
    reminders?.start()
    val running =
        RunningApp(storage, sync, control, tray, writes, temp, settings, backups, reminders)
    // Arrêt par un signal alors que la fenêtre est ouverte : l'app dit quand même au revoir au
    // réseau, retire son canal de commandes et ferme sa base
    Runtime.getRuntime().addShutdownHook(Thread(running::close, "notes-stop"))
    var openedWindow = false
    val success =
        try {
            if (headless != null) {
                headless.run()
                true
            } else {
                // Notes masquées et verrouillage de l'app (sous-étape 13) : mot de passe de la
                // session demandé par polkit, options dans lock.properties du dossier de données.
                // Gardé d'une fenêtre à l'autre : une fenêtre fermée compte comme réduite.
                val lock =
                    NotesLock(PolkitAuthenticator(), FileLockSettingsStore.inDataDir(dataDir))
                // Une capture n'a pas de barre système : sa fenêtre fermée arrête l'app
                val desktop =
                    DesktopIntegration(
                        Autostart.fromEnvironment(),
                        tray?.shown ?: MutableStateFlow(false),
                    )
                runDesktop(
                    options,
                    storage,
                    sync,
                    writes,
                    temp,
                    settings,
                    lock,
                    windows,
                    desktop,
                    backups,
                ) {
                    openedWindow = true
                }
            }
        } finally {
            running.close()
        }
    AppLog.info("Arrêt de $APP_NAME")
    if (openedWindow) letWindowSystemSettle()
    // Explicite : sans cela les fils d'AWT retiennent le processus quelques secondes
    exitProcess(if (success) 0 else 1)
}

/**
 * Un second lancement avec le même dossier de données : demande à l'app déjà lancée de montrer sa
 * fenêtre (sur une nouvelle note avec `--new-note`) ; rien avec `--background`. Renvoie le code de
 * sortie, ou `null` si aucune app ne tourne avec ce dossier.
 */
private fun handOver(dataDir: File, options: LaunchOptions): Int? {
    if (options.headless || options.captureFile != null) return null
    val command =
        when {
            options.background -> "ping"
            options.newNote -> "window new-note"
            else -> "window show"
        }
    val answer =
        try {
            ControlSocket.send(dataDir, command)
        } catch (_: IOException) {
            return null
        }
    if (answer.startsWith("ok")) {
        println("$APP_NAME est déjà lancée avec le dossier de données ${dataDir.path}")
        return 0
    }
    System.err.println(
        "Une autre app utilise le dossier de données ${dataDir.path} sans fenêtre : $answer"
    )
    return EXIT_ALREADY_RUNNING
}

/** Ce que le canal de commandes demande à la fenêtre et à l'app. */
private class AppControl(
    private val windows: AppWindows,
    private val tray: DesktopTray?,
    private val headless: HeadlessRunner?,
    private val reminders: ReminderService?,
) : AppCommands {
    override fun reminders(action: String): String? {
        val reminders = reminders ?: return null
        return when (action) {
            "close" -> "".also { reminders.alarms.closeAll() }
            else -> reminders.statusJson()
        }
    }

    override fun window(request: AppRequest): Boolean {
        if (headless != null) return false
        // Fermer une fenêtre qui n'est pas ouverte : rien à faire (pas de demande en attente)
        if (request == AppRequest.CLOSE_WINDOW && !windows.windowOpen.value) return true
        windows.request(request)
        return true
    }

    override fun quit() {
        headless?.requestStop() ?: windows.request(AppRequest.QUIT)
    }

    override fun statusJson(): String = buildJsonObject {
        put("window", windows.windowOpen.value)
        put("tray", tray?.shown?.value == true)
        put("headless", headless != null)
    }
        .toString()
}

/**
 * Attend que la boîte à outils ait fini de traiter la fermeture de la fenêtre avant d'arrêter le
 * processus. Sans cela l'arrêt se bloque une fois sur deux, pour toujours : juste après la
 * destruction de la fenêtre, le fil d'AWT (`AWT-XAWT`) traite encore ses derniers événements dans
 * Xlib, verrou de l'affichage tenu ; l'arrêt de la JVM le fige là, puis la bibliothèque OpenGL, en
 * se déchargeant, attend ce verrou (constaté avec gdb sur le processus bloqué, avec ou sans
 * synchro). Ce n'est qu'une attente, pas une garantie : elle couvre largement les quelques
 * millisecondes que prend ce traitement.
 */
private fun letWindowSystemSettle() {
    try {
        Toolkit.getDefaultToolkit().sync()
        Thread.sleep(WINDOW_SETTLE_MILLIS)
    } catch (_: InterruptedException) {
        // Arrêt demandé entre-temps
    } catch (_: AWTError) {
        // Pas de boîte à outils : rien à attendre
    }
}

private const val WINDOW_SETTLE_MILLIS = 500L

/**
 * Ce que l'app tient ouvert, fermé dans l'ordre (une seule fois) : les derniers enregistrements
 * attendus, la barre système, le canal de commandes, la synchro, puis les données.
 */
private class RunningApp(
    private val storage: NotesStorage,
    private val sync: SyncService?,
    private val control: ControlSocket,
    private val tray: DesktopTray?,
    private val writes: PendingWrites,
    private val temp: PrivateTemp,
    private val settings: SettingsStore,
    private val backups: BackupService,
    private val reminders: ReminderService?,
) {
    private val closed = AtomicBoolean(false)

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            if (!writes.awaitAll(WRITES_TIMEOUT_MILLIS)) {
                AppLog.warning("Arrêt avant la fin d'un enregistrement")
            }
            // Avant les réglages et les données : la sauvegarde en cours se termine
            backups.close()
            reminders?.close()
            settings.close()
            tray?.close()
            control.close()
            sync?.close()
        } finally {
            try {
                storage.close()
            } finally {
                temp.clear()
            }
        }
    }
}

/** Le temps laissé au dernier enregistrement de l'éditeur avant l'arrêt. */
private const val WRITES_TIMEOUT_MILLIS = 5_000L

/**
 * Ouvre les données de l'app (clé, base chiffrée, pièces jointes), en les créant au premier
 * lancement. Dossier déjà utilisé par une autre instance : arrêt, code [EXIT_ALREADY_RUNNING]. Clé
 * introuvable ou base illisible : arrêt, code [EXIT_DATA_UNAVAILABLE] ; rien n'est supprimé.
 */
private fun openStorage(dataDir: File, options: LaunchOptions): NotesStorage {
    val isUserDataDir = NotesStorage.isUserDataDirectory(dataDir)
    // Démarrée avec la session (--background), l'app peut passer avant le portefeuille du bureau :
    // elle attend qu'il réponde (sous-étape 16), sauf si l'utilisateur a refusé de l'ouvrir
    val deadline = System.nanoTime() + WALLET_WAIT_NANOS
    var storage: NotesStorage? = null
    while (storage == null) {
        storage =
            try {
                NotesStorage.open(dataDir, options.keyStore, isUserDataDir)
            } catch (e: DataDirectoryInUseException) {
                AppLog.error("Démarrage impossible : ${e.message}")
                exitProcess(EXIT_ALREADY_RUNNING)
            } catch (e: IOException) {
                if (options.background && isWaitingForWallet(e) && System.nanoTime() < deadline) {
                    AppLog.warning(
                        "Clé des données pas encore lisible, nouvel essai : ${e.message}"
                    )
                    Thread.sleep(WALLET_RETRY_MILLIS)
                    null
                } else {
                    AppLog.error(
                        "Démarrage impossible, données inaccessibles (rien n'est supprimé)",
                        e,
                    )
                    exitProcess(EXIT_DATA_UNAVAILABLE)
                }
            }
    }
    storage.walletFailure?.let {
        AppLog.warning("Portefeuille du bureau inutilisable, clé gardée dans un fichier", it)
    }
    if (storage.keyMovedToWallet) {
        AppLog.info("Clé des données déplacée de son fichier vers le portefeuille du bureau")
    }
    val place =
        when (storage.keyPlace) {
            KeyPlace.WALLET -> "portefeuille du bureau (KDE Wallet)"
            KeyPlace.FILE -> "fichier ${KeyVault.KEY_FILE} du dossier de données"
        }
    if (options.sampleData) {
        when {
            !NotesStorage.isTrialDirectory(dataDir) ->
                AppLog.warning("--sample-data ignoré : pas un dossier d'essai (option --trial)")
            storage.database.readBlocking { noteCount() } > 0 ->
                AppLog.info("--sample-data ignoré : la base contient déjà des notes")
            else -> AppLog.info("Jeu de notes d'essai écrit : ${SampleData.fill(storage)} notes")
        }
    }
    cleanAttachments(storage)
    val (notes, revision) = storage.database.readBlocking { noteCount() to revision() }
    AppLog.info(
        "Base ouverte : $notes notes, révision $revision ; clé " +
            (if (storage.keyCreated) "créée, " else "") +
            "gardée dans : $place"
    )
    return storage
}

/**
 * La clé est dans le portefeuille du bureau, qui ne répond pas encore (pas encore lancé avec la
 * session, ou sa question à l'utilisateur restée sans réponse) : à réessayer. Pas une clé perdue,
 * ni un portefeuille que l'utilisateur a refusé d'ouvrir.
 */
private fun isWaitingForWallet(e: IOException): Boolean {
    if (e !is KeyUnavailableException || e is KeyLostException) return false
    return generateSequence(e.cause) { it.cause }.none { it is WalletRefusedException }
}

/** Combien de temps l'app démarrée avec la session attend le portefeuille, et entre deux essais. */
private const val WALLET_WAIT_NANOS = 15 * 60 * 1_000_000_000L
private const val WALLET_RETRY_MILLIS = 20_000L

/**
 * Supprime en fond les fichiers de pièces jointes qu'aucune note ne désigne plus depuis un jour
 * (note supprimée définitivement, pièce jointe retirée, réception abandonnée).
 */
private fun cleanAttachments(storage: NotesStorage) {
    Thread(
            {
                try {
                    val deleted = storage.attachments.deleteUnused()
                    if (deleted > 0) AppLog.info("Pièces jointes inutilisées supprimées : $deleted")
                    // Le texte des pages des documents que la recherche ne connaît pas encore
                    // (fichiers arrivés pendant l'arrêt), sans celui des pages supprimées
                    storage.pageTexts.refresh()
                } catch (e: IOException) {
                    AppLog.warning("Nettoyage des pièces jointes interrompu", e)
                } catch (_: IllegalStateException) {
                    // L'app s'arrête déjà : la base est fermée
                }
            },
            "notes-attachments-cleanup",
        )
        .apply { isDaemon = true }
        .start()
}

/**
 * Démarre le canal de commandes (les commandes d'essai, et la main passée par un second lancement).
 * Une autre instance déjà lancée avec le même dossier de données : arrêt, code
 * [EXIT_ALREADY_RUNNING].
 */
private fun startControl(
    dataDir: File,
    sync: SyncService?,
    storage: NotesStorage,
    temp: PrivateTemp,
    app: AppCommands,
    toClose: AutoCloseable,
    backups: BackupService,
): ControlSocket {
    val control = ControlSocket(dataDir, sync, storage, temp, app, backups)
    try {
        control.start()
    } catch (e: IOException) {
        AppLog.error("Démarrage impossible : ${e.message}")
        toClose.close()
        exitProcess(EXIT_ALREADY_RUNNING)
    }
    return control
}

/** Envoie une commande à l'app déjà lancée et affiche sa réponse ; renvoie le code de sortie. */
private fun sendControlCommand(dataDir: File, command: String): Int =
    try {
        val answer = ControlSocket.send(dataDir, command)
        println(answer)
        if (answer.startsWith("ok")) 0 else 1
    } catch (e: IOException) {
        System.err.println("Aucune app lancée avec le dossier de données ${dataDir.path}")
        EXIT_NOT_RUNNING
    }

/**
 * Une option invalide, ou `--trial` refusé (dossier de l'utilisateur, dossier qui a déjà des
 * notes).
 */
const val EXIT_USAGE = 2

/** `--control` : aucune app ne tourne avec ce dossier de données. */
const val EXIT_NOT_RUNNING = 3

/** Une autre instance utilise déjà ce dossier de données. */
const val EXIT_ALREADY_RUNNING = 4

/** La clé des données est introuvable ou la base est illisible : rien n'est ouvert ni supprimé. */
const val EXIT_DATA_UNAVAILABLE = 5

/** Comment une fenêtre s'est fermée. */
private enum class WindowEnd {
    /** Fermée, l'app reste dans la barre système. */
    CLOSED,

    /** L'app s'arrête. */
    QUIT,

    /** La capture demandée par `--capture` a échoué : l'app s'arrête (code 1). */
    CAPTURE_FAILED,
}

/**
 * L'app avec un bureau : ouvre la fenêtre (sauf avec `--background`), la rouvre à chaque demande
 * (barre système, second lancement) tant que l'app n'est pas quittée. Renvoie false si la capture
 * demandée par `--capture` a échoué.
 */
private fun runDesktop(
    options: LaunchOptions,
    storage: NotesStorage,
    sync: SyncService?,
    writes: PendingWrites,
    temp: PrivateTemp,
    settings: SettingsStore,
    lock: NotesLock,
    windows: AppWindows,
    desktop: DesktopIntegration,
    backups: BackupService,
    onWindow: () -> Unit,
): Boolean {
    // Taille et place de la dernière fenêtre, pour la suivante
    val geometry = WindowGeometry()
    var next: AppRequest? =
        when {
            options.background -> null
            options.newNote -> AppRequest.NEW_NOTE
            else -> AppRequest.SHOW
        }
    if (next == null) AppLog.info("Démarré dans la barre système, sans fenêtre")
    var first = true
    while (true) {
        val request = next ?: windows.next()
        next = null
        if (request == AppRequest.QUIT || windows.quitting) return true
        if (request == AppRequest.CLOSE_WINDOW) continue
        // Ce qui était dû pendant l'absence de fenêtre (verrouillage après son délai), avant que
        // rien ne s'affiche
        lock.onWindowMinimized(false)
        onWindow()
        val end =
            try {
                openWindow(
                    // Les écrans et la note demandés au lancement : la première fenêtre seulement
                    if (first) options
                    else LaunchOptions(theme = options.theme, uiScale = options.uiScale),
                    storage,
                    sync,
                    writes,
                    temp,
                    settings,
                    lock,
                    windows,
                    desktop,
                    backups,
                    geometry,
                    newNote = request == AppRequest.NEW_NOTE,
                    openNote = (request as? AppRequest.OpenNote)?.id,
                    takeFocus =
                        request != AppRequest.SHOW_UNFOCUSED &&
                            (request as? AppRequest.OpenNote)?.raise != false,
                )
            } finally {
                windows.setWindowOpen(false)
            }
        first = false
        when (end) {
            WindowEnd.CLOSED -> {
                AppLog.info("Fenêtre fermée, $APP_NAME reste dans la barre système")
                lock.onWindowMinimized(true)
            }
            WindowEnd.QUIT -> return true
            WindowEnd.CAPTURE_FAILED -> return false
        }
    }
}

/** Ouvre la fenêtre principale et attend sa fermeture. */
private fun openWindow(
    options: LaunchOptions,
    storage: NotesStorage,
    sync: SyncService?,
    writes: PendingWrites,
    temp: PrivateTemp,
    settings: SettingsStore,
    lock: NotesLock,
    windows: AppWindows,
    desktop: DesktopIntegration,
    backups: BackupService,
    geometry: WindowGeometry,
    newNote: Boolean,
    openNote: String?,
    takeFocus: Boolean,
): WindowEnd {
    nameWindowClass()
    // L'échelle que le bureau demande aux applications X11 qui se mettent à l'échelle elles-mêmes
    // (sous-étape 24b), sauf --ui-scale
    val uiScale = options.uiScale ?: DesktopScale.fromDesktop()
    if (uiScale != 1f) AppLog.info("Contenu de la fenêtre agrandi ×$uiScale")
    val frame =
        WindowFrame(
            // Agrandie avec le contenu
            size = DpSize(WINDOW_WIDTH * uiScale, WINDOW_HEIGHT * uiScale),
            geometry = geometry,
            // Une capture, ou une fenêtre ouverte par un script d'essai, ne prend pas le clavier :
            // elle s'ouvre pendant que l'utilisateur travaille ailleurs
            focusable = options.captureFile == null && takeFocus,
            canStayInBackground = {
                options.captureFile == null &&
                    settings[DesktopSettings.RunInBackground] &&
                    desktop.trayShown.value
            },
        )
    val content: MainWindowContent = { window, state, shortcuts, onEnd ->
        CompositionLocalProvider(
            LocalDesktopIntegration provides desktop,
            LocalBackups provides backups,
            // Ce que Compose n'a pas encore dessiné (premier affichage, fenêtre agrandie ou
            // étirée) prend le fond du thème au lieu du blanc
            LocalWindowBackground provides window::fillWith,
            // La note affichée dans le titre de la fenêtre (barre des tâches, Alt+Tab). La fenêtre
            // de Compose ne remet son titre que quand le sien change (jamais : APP_NAME)
            LocalWindowTitle provides { title -> (window as? Frame)?.title = title },
        ) {
            MainWindow(
                window,
                state,
                shortcuts,
                options,
                uiScale,
                storage,
                sync,
                writes,
                temp,
                settings,
                lock,
                windows,
                newNote = newNote,
                openNote = openNote,
                close = { onEnd(frame.closing()) },
                onEnd = onEnd,
            )
        }
    }
    // Sous Wayland (WLToolkit), la fenêtre de Compose ne peut pas dessiner : une fenêtre de Swing
    // porte le contenu (sous-étape 24b)
    return if (WindowSystems.isWaylandToolkit()) runPanelWindow(frame, content)
    else runComposeWindow(frame, content)
}

/** Ce que la fenêtre principale demande à ce qui la porte (fenêtre de Compose ou de Swing). */
private class WindowFrame(
    val size: DpSize,
    val geometry: WindowGeometry,
    val focusable: Boolean,
    val canStayInBackground: () -> Boolean,
) {
    /** Fermer la fenêtre : l'app reste en fond, ou s'arrête. */
    fun closing(): WindowEnd = if (canStayInBackground()) WindowEnd.CLOSED else WindowEnd.QUIT

    /** Ctrl+Q quitte l'app (synchro comprise), d'où que vienne le clavier. */
    fun isQuit(event: KeyEvent): Boolean =
        event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.Q
}

/** Le contenu de la fenêtre principale : la fenêtre AWT, son état, ses raccourcis, sa fin. */
private typealias MainWindowContent =
    @Composable (AwtWindow, WindowState, AppShortcuts, (WindowEnd) -> Unit) -> Unit

/** La fenêtre de Compose (X11, XWayland) : rendu OpenGL de Skia sur la surface de la fenêtre. */
private fun runComposeWindow(frame: WindowFrame, content: MainWindowContent): WindowEnd {
    var end = WindowEnd.QUIT
    // Sans arrêt du processus par Compose : la fonction rend la main, l'app s'arrête elle-même
    // (synchro fermée, code de sortie) ou garde la synchro et la barre système
    application(exitProcessOnExit = false) {
        // La taille et la place de la fenêtre fermée avant celle-ci, sinon celles par défaut
        val state = remember { frame.geometry.newState(frame.size) }
        val shortcuts = remember { AppShortcuts() }
        // La fenêtre AWT, connue une fois la fenêtre composée (gardée d'une recomposition à
        // l'autre)
        val shown = remember { arrayOfNulls<AwtWindow>(1) }
        val onEnd: (WindowEnd) -> Unit = {
            end = it
            frame.geometry.record(state)
            // Agrandie, elle clignoterait pendant l'animation de fermeture de KWin
            if (state.placement == WindowPlacement.Maximized && !state.isMinimized) {
                shown[0]?.let(X11Close::makeTransparent)
            }
            exitApplication()
        }
        LaunchedEffect(state) {
            snapshotFlow { Triple(state.size, state.position, state.placement) }
                .collect { frame.geometry.record(state) }
        }
        // Ouverte agrandie, à la taille de la dernière fenêtre agrandie : KWin la rétablit à cette
        // taille-là, la taille normale se remet à son premier rétablissement
        val normal = remember {
            frame.geometry.normal().takeIf { state.placement == WindowPlacement.Maximized }
        }
        if (normal != null) {
            LaunchedEffect(state) {
                snapshotFlow { state.placement }.first { it == WindowPlacement.Floating }
                normal.applyTo(state)
            }
        }
        Window(
            onCloseRequest = { onEnd(frame.closing()) },
            title = APP_NAME,
            state = state,
            focusable = frame.focusable,
            onPreviewKeyEvent = { event ->
                frame.isQuit(event).also { if (it) onEnd(WindowEnd.QUIT) }
            },
            // Raccourcis quand rien dans le contenu n'a le focus (après un dialogue)
            onKeyEvent = shortcuts::handle,
        ) {
            shown[0] = window
            content(window, state, shortcuts, onEnd)
        }
    }
    return end
}

/**
 * La fenêtre de Swing qui porte Compose ([PanelWindow]), pour la boîte à outils Wayland : ouverte
 * et fermée sur le fil de l'interface, attendue ici.
 */
private fun runPanelWindow(frame: WindowFrame, content: MainWindowContent): WindowEnd {
    val end = CompletableFuture<WindowEnd>()
    val onEnd: (WindowEnd) -> Unit = { end.complete(it) }
    val shortcuts = AppShortcuts()
    var window: PanelWindow? = null
    SwingUtilities.invokeAndWait {
        window =
            PanelWindow(
                    APP_NAME,
                    frame.size,
                    frame.geometry,
                    frame.focusable,
                    onCloseRequest = { onEnd(frame.closing()) },
                    onPreviewKeyEvent = { event ->
                        frame.isQuit(event).also { if (it) onEnd(WindowEnd.QUIT) }
                    },
                    onKeyEvent = shortcuts::handle,
                    onQuitKey = { onEnd(WindowEnd.QUIT) },
                )
                .also { it.show { content(it.frame, it.state, shortcuts, onEnd) } }
    }
    val result = end.join()
    // La composition est rendue avec la fenêtre : l'éditeur ouvert enregistre sa note
    SwingUtilities.invokeAndWait { window?.dispose() }
    return result
}

/**
 * Nomme la classe X11 des fenêtres (`WM_CLASS`) comme l'entrée du menu des applications
 * (`com.klaver.notes`) : la barre des tâches de Plasma y trouve le nom et l'icône de l'app. Sans
 * l'option `--add-opens java.desktop/sun.awt.X11=ALL-UNNAMED` (paquet, `:desktop:run`), le nom
 * reste celui que donne AWT (d'après la classe principale).
 */
private fun nameWindowClass() {
    try {
        val toolkit = Toolkit.getDefaultToolkit()
        if (toolkit.javaClass.name != "sun.awt.X11.XToolkit") return
        val field = toolkit.javaClass.getDeclaredField("awtAppClassName")
        field.isAccessible = true
        if (field.get(null) != WINDOW_CLASS) {
            field.set(null, WINDOW_CLASS)
            AppLog.info("Classe des fenêtres X11 : $WINDOW_CLASS")
        }
    } catch (e: ReflectiveOperationException) {
        AppLog.info("Classe des fenêtres X11 laissée à AWT (${e.javaClass.simpleName})")
    } catch (e: RuntimeException) {
        // InaccessibleObjectException : sans --add-opens
        AppLog.info("Classe des fenêtres X11 laissée à AWT (${e.javaClass.simpleName})")
    }
}

/** La classe X11 des fenêtres, le nom de l'entrée du menu des applications. */
const val WINDOW_CLASS = "com.klaver.notes"

/**
 * Le contenu de la fenêtre principale, quelle que soit la fenêtre qui le porte : l'app, les
 * demandes de la barre système et d'un second lancement, l'icône, la capture de `--capture`.
 */
@Composable
private fun MainWindow(
    window: AwtWindow,
    state: WindowState,
    shortcuts: AppShortcuts,
    options: LaunchOptions,
    uiScale: Float,
    storage: NotesStorage,
    sync: SyncService?,
    writes: PendingWrites,
    temp: PrivateTemp,
    settings: SettingsStore,
    lock: NotesLock,
    windows: AppWindows,
    newNote: Boolean,
    openNote: String?,
    close: () -> Unit,
    onEnd: (WindowEnd) -> Unit,
) {
    // Ce que la barre système et un second lancement demandent à la fenêtre ouverte
    val actions = remember { Channel<(MainModel) -> Unit>(Channel.UNLIMITED) }
    val actionFlow = remember(actions) { actions.receiveAsFlow() }
    LaunchedEffect(lock, state) {
        var known: Boolean? = null
        snapshotFlow { state.isMinimized }
            .collect { minimized ->
                // Au journal : sous Wayland, le compositeur ne dit pas toujours qu'il a réduit la
                // fenêtre (sous-étape 24b)
                if (known != null)
                    AppLog.info(if (minimized) "Fenêtre réduite" else "Fenêtre rétablie")
                known = minimized
                lock.onWindowMinimized(minimized)
            }
    }
    UiScale(uiScale) {
        NotesApp(
            // Forcé par --theme, sinon celui des réglages
            darkTheme = options.theme?.isDark(isSystemInDarkTheme()),
            storage = storage,
            sync = sync,
            showDevices = options.showDevices,
            showSettings = options.showSettings,
            shortcuts = shortcuts,
            writes = writes,
            openNote = options.openNote,
            temp = temp,
            lock = lock,
            settings = settings,
            actions = actionFlow,
        )
    }
    LaunchedEffect(Unit) {
        // L'icône de l'app (barre des tâches, alt+tab), dessinée hors du fil de l'interface
        window.iconImages =
            withContext(Dispatchers.Default) { AppIcon.WINDOW_SIZES.map(AppIcon::image) }
    }
    LaunchedEffect(Unit) {
        if (newNote) actions.trySend(MainModel::newNoteFromOutside)
        if (openNote != null) actions.trySend { it.openReminderNote(openNote) }
        while (true) {
            when (val request = windows.receive()) {
                AppRequest.SHOW -> raise(window, state)
                AppRequest.SHOW_UNFOCUSED -> state.isMinimized = false
                AppRequest.NEW_NOTE -> {
                    raise(window, state)
                    actions.trySend(MainModel::newNoteFromOutside)
                }
                AppRequest.CLOSE_WINDOW -> close()
                AppRequest.QUIT -> onEnd(WindowEnd.QUIT)
                is AppRequest.OpenNote -> {
                    if (request.raise) raise(window, state) else state.isMinimized = false
                    val id = request.id
                    actions.trySend { it.openReminderNote(id) }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        // En dessous, la barre de recherche et une colonne de cartes ne tiennent plus
        window.minimumSize =
            Dimension(
                (MIN_WINDOW_WIDTH * uiScale).roundToInt(),
                (MIN_WINDOW_HEIGHT * uiScale).roundToInt(),
            )
        // Taille et échelle connues seulement une fois la fenêtre affichée
        while (!window.isShowing || window.width == 0) delay(WINDOW_POLL_MILLIS)
        windows.setWindowOpen(true)
        AppLog.info(describeWindow(window))
    }
    LaunchedEffect(Unit) {
        // Le fond de la fenêtre X (X11Background) : le thème l'a donné avant qu'elle existe
        while (!window.isShowing) delay(WINDOW_POLL_MILLIS)
        if (X11Background.apply(window, window.background)) {
            AppLog.info("Fond X11 de la fenêtre : celui du thème")
        }
    }
    val captureFile = options.captureFile
    if (captureFile != null) {
        LaunchedEffect(captureFile) {
            delay(options.captureDelayMillis)
            onEnd(
                if (captureAndReport(window, captureFile)) WindowEnd.QUIT
                else WindowEnd.CAPTURE_FAILED
            )
        }
    }
}

/**
 * La couleur dont la fenêtre est remplie où Compose n'a pas encore dessiné : celle de la fenêtre et
 * de son contenu Swing (blanche par défaut), et le fond de sa fenêtre X ([X11Background]).
 */
private fun AwtWindow.fillWith(color: Color) {
    val awt = AwtColor(color.toArgb())
    background = awt
    (this as? RootPaneContainer)?.contentPane?.background = awt
    X11Background.apply(this, awt)
}

/** Montre la fenêtre au premier plan (réduite : rétablie). */
private fun raise(window: AwtWindow, state: WindowState) {
    state.isMinimized = false
    window.isVisible = true
    window.toFront()
    window.requestFocus()
}

private suspend fun captureAndReport(window: AwtWindow, file: File): Boolean =
    try {
        val image = captureWindowContent(window)
        withContext(Dispatchers.IO) { writePng(image, file) }
        AppLog.info(
            "Capture de la fenêtre : ${file.absolutePath} (${image.width}x${image.height} px)"
        )
        true
    } catch (e: IllegalStateException) {
        AppLog.error("Capture de la fenêtre impossible", e)
        false
    } catch (e: IOException) {
        AppLog.error("Écriture de la capture impossible : ${file.absolutePath}", e)
        false
    }

private const val WINDOW_POLL_MILLIS = 50L
// Wide enough for the menu, the list and the editor side by side (nouveau design, sous-étape 04)
private val WINDOW_WIDTH = 1280.dp
private val WINDOW_HEIGHT = 680.dp
private const val MIN_WINDOW_WIDTH = 400
private const val MIN_WINDOW_HEIGHT = 360
