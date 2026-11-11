package com.klaver.notes.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Window as AwtWindow
import java.io.File
import java.io.IOException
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
    dataDir.mkdirs()
    AppLog.setup(dataDir)
    AppLog.info("Démarrage de $APP_NAME, dossier de données : ${dataDir.path}")

    val success =
        if (options.headless) {
            HeadlessRunner().run()
            true
        } else {
            runWindow(options)
        }
    AppLog.info("Arrêt de $APP_NAME")
    if (!success) exitProcess(1)
}

/** Ouvre la fenêtre principale ; renvoie false si la capture demandée par `--capture` a échoué. */
private fun runWindow(options: LaunchOptions): Boolean {
    var success = true
    application { MainWindow(options, onCaptureFailed = { success = false }) }
    return success
}

@Composable
private fun ApplicationScope.MainWindow(options: LaunchOptions, onCaptureFailed: () -> Unit) {
    val state = rememberWindowState(width = 960.dp, height = 680.dp)
    Window(onCloseRequest = ::exitApplication, title = APP_NAME, state = state) {
        NotesApp(darkTheme = isSystemInDarkTheme())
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
