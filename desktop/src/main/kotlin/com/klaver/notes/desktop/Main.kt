package com.klaver.notes.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.DataDirectoryInUseException
import com.klaver.notes.desktop.data.KeyPlace
import com.klaver.notes.desktop.data.KeyVault
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.lock.FileLockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.lock.PolkitAuthenticator
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.settings.AppLanguage
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.ControlSocket
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import java.awt.AWTError
import java.awt.Dimension
import java.awt.Toolkit
import java.awt.Window as AwtWindow
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

fun main(args: Array<String>) {
    val options =
        try {
            LaunchOptions.parse(args)
        } catch (e: IllegalArgumentException) {
            System.err.println(e.message)
            System.err.println(LaunchOptions.USAGE)
            exitProcess(2)
        }
    if (options.help) {
        println(LaunchOptions.USAGE)
        return
    }
    // Avant tout accès à AWT : le mode sans fenêtre ne doit pas se connecter à l'affichage
    if (options.headless) System.setProperty("java.awt.headless", "true")

    val dataDir = resolveDataDirectory(options.dataDir)
    options.control?.let { exitProcess(sendControlCommand(dataDir, it)) }
    dataDir.mkdirs()
    AppLog.setup(dataDir)
    AppLog.info("Démarrage de $APP_NAME, dossier de données : ${dataDir.path}")

    val storage = openStorage(dataDir, options)
    // Pièces jointes en clair le temps d'un usage (enregistrement, lecture, fichier ouvert
    // ailleurs) : dans la mémoire de la session, vidées à l'arrêt (sous-étape 12)
    PrivateTemp.sweep(dataDir)
    val temp = PrivateTemp.forThisProcess(dataDir)
    val sync = if (options.sync) startSync(dataDir, options, storage, temp) else null
    // Le dernier enregistrement de l'éditeur se fait quand la fenêtre se ferme : attendu avant
    // de fermer les données
    val writes = PendingWrites()
    // Réglages (sous-étape 14) : settings.json du dossier de données ; la langue choisie s'applique
    // avant la fenêtre
    val settings = SettingsStore.inDataDir(dataDir)
    AppLanguage.apply(settings[AppSettings.Language])
    val running = RunningApp(storage, sync, writes, temp, settings)
    // Arrêt par un signal alors que la fenêtre est ouverte : l'app dit quand même au revoir au
    // réseau, retire son canal de commandes et ferme sa base
    Runtime.getRuntime().addShutdownHook(Thread(running::close, "notes-stop"))
    val success =
        try {
            if (options.headless) {
                HeadlessRunner().run()
                true
            } else {
                runWindow(options, storage, sync?.service, writes, temp, settings)
            }
        } finally {
            running.close()
        }
    AppLog.info("Arrêt de $APP_NAME")
    if (!options.headless) letWindowSystemSettle()
    // Explicite : sans cela les fils d'AWT retiennent le processus quelques secondes
    exitProcess(if (success) 0 else 1)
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

/** La synchro de l'app et son canal de commandes, arrêtés ensemble. */
private class RunningSync(val service: SyncService, private val control: ControlSocket) {
    fun close() {
        control.close()
        service.close()
    }
}

/**
 * Ce que l'app tient ouvert, fermé dans l'ordre (une seule fois) : les derniers enregistrements
 * attendus, la synchro, puis les données.
 */
private class RunningApp(
    private val storage: NotesStorage,
    private val sync: RunningSync?,
    private val writes: PendingWrites,
    private val temp: PrivateTemp,
    private val settings: SettingsStore,
) {
    private val closed = AtomicBoolean(false)

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            if (!writes.awaitAll(WRITES_TIMEOUT_MILLIS)) {
                AppLog.warning("Arrêt avant la fin d'un enregistrement")
            }
            settings.close()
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
    val storage =
        try {
            NotesStorage.open(dataDir, options.keyStore, isUserDataDir)
        } catch (e: DataDirectoryInUseException) {
            AppLog.error("Démarrage impossible : ${e.message}")
            exitProcess(EXIT_ALREADY_RUNNING)
        } catch (e: IOException) {
            AppLog.error("Démarrage impossible, données inaccessibles (rien n'est supprimé)", e)
            exitProcess(EXIT_DATA_UNAVAILABLE)
        }
    storage.walletFailure?.let {
        AppLog.warning("Portefeuille du bureau inutilisable, clé gardée dans un fichier", it)
    }
    val place =
        when (storage.keyPlace) {
            KeyPlace.WALLET -> "portefeuille du bureau (KDE Wallet)"
            KeyPlace.FILE -> "fichier ${KeyVault.KEY_FILE} du dossier de données"
        }
    if (options.sampleData) {
        when {
            isUserDataDir -> AppLog.warning("--sample-data ignoré : dossier de données réel")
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
 * Supprime en fond les fichiers de pièces jointes qu'aucune note ne désigne plus depuis un jour
 * (note supprimée définitivement, pièce jointe retirée, réception abandonnée).
 */
private fun cleanAttachments(storage: NotesStorage) {
    Thread(
            {
                try {
                    val deleted = storage.attachments.deleteUnused()
                    if (deleted > 0) AppLog.info("Pièces jointes inutilisées supprimées : $deleted")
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
 * Démarre la synchro (écoute, annonce sur le réseau local) et le canal de commandes. Une autre
 * instance déjà lancée avec le même dossier de données : arrêt, code [EXIT_ALREADY_RUNNING].
 */
private fun startSync(
    dataDir: File,
    options: LaunchOptions,
    storage: NotesStorage,
    temp: PrivateTemp,
): RunningSync {
    // La clé de cet ordinateur est fermée par la clé des données
    val service =
        SyncService(
            dataDir,
            SyncOptions(options.syncPort, options.discovery),
            storage.identityStore(),
            storage,
        )
    val control = ControlSocket(dataDir, service, storage, temp)
    try {
        control.start()
    } catch (e: IOException) {
        AppLog.error("Démarrage impossible : ${e.message}")
        storage.close()
        exitProcess(EXIT_ALREADY_RUNNING)
    }
    service.start()
    return RunningSync(service, control)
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

/** `--control` : aucune app ne tourne avec ce dossier de données. */
const val EXIT_NOT_RUNNING = 3

/** Une autre instance utilise déjà ce dossier de données. */
const val EXIT_ALREADY_RUNNING = 4

/** La clé des données est introuvable ou la base est illisible : rien n'est ouvert ni supprimé. */
const val EXIT_DATA_UNAVAILABLE = 5

/** Ouvre la fenêtre principale ; renvoie false si la capture demandée par `--capture` a échoué. */
private fun runWindow(
    options: LaunchOptions,
    storage: NotesStorage,
    sync: SyncService?,
    writes: PendingWrites,
    temp: PrivateTemp,
    settings: SettingsStore,
): Boolean {
    var success = true
    // Sans arrêt du processus par Compose : la fonction rend la main, l'app s'arrête elle-même
    // (synchro fermée, code de sortie)
    application(exitProcessOnExit = false) {
        MainWindow(
            options,
            storage,
            sync,
            writes,
            temp,
            settings,
            onCaptureFailed = { success = false },
        )
    }
    return success
}

@Composable
private fun ApplicationScope.MainWindow(
    options: LaunchOptions,
    storage: NotesStorage,
    sync: SyncService?,
    writes: PendingWrites,
    temp: PrivateTemp,
    settings: SettingsStore,
    onCaptureFailed: () -> Unit,
) {
    val state = rememberWindowState(width = 960.dp, height = 680.dp)
    val shortcuts = remember { AppShortcuts() }
    // Notes masquées et verrouillage de l'app (sous-étape 13) : mot de passe de la session demandé
    // par polkit, options dans lock.properties du dossier de données
    val lock = remember {
        NotesLock(PolkitAuthenticator(), FileLockSettingsStore.inDataDir(storage.dataDir))
    }
    LaunchedEffect(lock, state) {
        snapshotFlow { state.isMinimized }.collect { lock.onWindowMinimized(it) }
    }
    Window(
        onCloseRequest = ::exitApplication,
        title = APP_NAME,
        state = state,
        // Une capture ne prend pas le clavier : la fenêtre s'ouvre pendant que l'utilisateur
        // travaille ailleurs
        focusable = options.captureFile == null,
        // Raccourcis quand rien dans le contenu n'a le focus (après un dialogue)
        onKeyEvent = shortcuts::handle,
    ) {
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
        )
        LaunchedEffect(Unit) {
            // En dessous, la barre de recherche et une colonne de cartes ne tiennent plus
            window.minimumSize = Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            // Taille et échelle connues seulement une fois la fenêtre affichée
            while (!window.isShowing || window.width == 0) delay(WINDOW_POLL_MILLIS)
            AppLog.info(describeWindow(window))
        }
        val captureFile = options.captureFile
        if (captureFile != null) {
            LaunchedEffect(captureFile) {
                delay(options.captureDelayMillis)
                if (!captureAndReport(window, captureFile)) onCaptureFailed()
                exitApplication()
            }
        }
    }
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
private const val MIN_WINDOW_WIDTH = 400
private const val MIN_WINDOW_HEIGHT = 360
