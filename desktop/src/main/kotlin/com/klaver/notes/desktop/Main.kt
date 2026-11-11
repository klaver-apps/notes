package com.klaver.notes.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.klaver.notes.desktop.sync.ControlSocket
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import java.awt.AWTError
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

    val sync = if (options.sync) startSync(dataDir, options) else null
    val success =
        try {
            if (options.headless) {
                HeadlessRunner().run()
                true
            } else {
                runWindow(options, sync?.service)
            }
        } finally {
            sync?.close()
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

/** La synchro de l'app et son canal de commandes, arrêtés ensemble (une seule fois). */
private class RunningSync(val service: SyncService, private val control: ControlSocket) {
    private val closed = AtomicBoolean(false)

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        control.close()
        service.close()
    }
}

/**
 * Démarre la synchro (écoute, annonce sur le réseau local) et le canal de commandes. Une autre
 * instance déjà lancée avec le même dossier de données : arrêt, code [EXIT_ALREADY_RUNNING].
 */
private fun startSync(dataDir: File, options: LaunchOptions): RunningSync {
    val service = SyncService(dataDir, SyncOptions(options.syncPort, options.discovery))
    val control = ControlSocket(dataDir, service)
    try {
        control.start()
    } catch (e: IOException) {
        AppLog.error("Démarrage impossible : ${e.message}")
        exitProcess(EXIT_ALREADY_RUNNING)
    }
    service.start()
    val running = RunningSync(service, control)
    // Arrêt par un signal alors que la fenêtre est ouverte : l'app dit quand même au revoir au
    // réseau et retire son canal de commandes
    Runtime.getRuntime().addShutdownHook(Thread(running::close, "notes-sync-stop"))
    return running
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

/** Ouvre la fenêtre principale ; renvoie false si la capture demandée par `--capture` a échoué. */
private fun runWindow(options: LaunchOptions, sync: SyncService?): Boolean {
    var success = true
    // Sans arrêt du processus par Compose : la fonction rend la main, l'app s'arrête elle-même
    // (synchro fermée, code de sortie)
    application(exitProcessOnExit = false) {
        MainWindow(options, sync, onCaptureFailed = { success = false })
    }
    return success
}

@Composable
private fun ApplicationScope.MainWindow(
    options: LaunchOptions,
    sync: SyncService?,
    onCaptureFailed: () -> Unit,
) {
    val state = rememberWindowState(width = 960.dp, height = 680.dp)
    Window(
        onCloseRequest = ::exitApplication,
        title = APP_NAME,
        state = state,
        // Une capture ne prend pas le clavier : la fenêtre s'ouvre pendant que l'utilisateur
        // travaille ailleurs
        focusable = options.captureFile == null,
    ) {
        NotesApp(
            darkTheme = isSystemInDarkTheme(),
            sync = sync,
            strings = Strings.of(),
            showDevices = options.showDevices,
        )
        LaunchedEffect(Unit) {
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
