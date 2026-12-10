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
    // Before any access to AWT: the mode without a window must not connect to the display
    if (options.headless) System.setProperty("java.awt.headless", "true")

    val dataDir = resolveDataDirectory(options.dataDir)
    options.control?.let { exitProcess(sendControlCommand(dataDir, it)) }
    // A single app per data folder (sous-étape 16): a second launch shows the window of the first
    // one, then stops
    handOver(dataDir, options)?.let { exitProcess(it) }
    // rwx------ (sous-étape 21): before the log, which writes in it
    prepareDataDirectory(dataDir)
    AppLog.setup(dataDir)
    AppLog.info("Démarrage de $APP_NAME, dossier de données : ${dataDir.path}")
    // The font cache of PDFBox in the cache of the app, not ~/.pdfbox.cache (A8 of the final
    // review of archive/document-scanning): before any PDF is read
    usePdfBoxFontCache(resolveCacheDirectory(dataDir))
    // The toolkit of the window (sous-étape 24b): before any access to AWT
    if (!options.headless) {
        val windowSystem = WindowSystems.configure(options.windowSystem)
        AppLog.info("Système de fenêtres : ${windowSystem.name.lowercase()}")
    }
    // Trial folder (sous-étape 23): told by a mark in the folder, never by its location
    if (options.trial && !NotesStorage.markTrialDirectory(dataDir)) {
        AppLog.error(
            "--trial refusé : ce dossier est celui de l'utilisateur, ou contient déjà des données " +
                "sans être un dossier d'essai"
        )
        exitProcess(EXIT_USAGE)
    }

    val storage = openStorage(dataDir, options)
    // Attachments in clear for the time of a use (recording, playback, file opened elsewhere): in
    // the memory of the session, emptied at shutdown (sous-étape 12)
    PrivateTemp.sweep(dataDir)
    val temp = PrivateTemp.forThisProcess(dataDir)
    // The key of this computer is sealed by the data key
    val sync =
        if (options.sync) {
            SyncService(
                dataDir,
                SyncOptions(options.syncPort, options.discovery),
                storage.identityStore(),
                storage,
            )
        } else null
    // The last save of the editor happens when the window closes: awaited before closing the data
    val writes = PendingWrites()
    // Settings (sous-étape 14): settings.json of the data folder; the chosen language applies
    // before the window
    val settings = SettingsStore.inDataDir(dataDir)
    AppLanguage.apply(settings[AppSettings.Language])
    // Dates, times, first day of the week and numbers follow the preferences of the session, not
    // the language of the app (which only gives the words); a capture keeps those of its language
    if (options.captureFile == null) SystemFormats.detect()
    // The window comes and goes, the app stays (sous-étape 16): system tray, requests of a second
    // launch
    val windows = AppWindows()
    val headless = if (options.headless) HeadlessRunner() else null
    val tray =
        if (options.headless || options.captureFile != null) null
        else DesktopTray(windows, sync?.state, settings).also { it.start() }
    // Backups (sous-étape 15): the automatic backups run with or without a window
    val backups = BackupService(storage, settings, temp, storage.backupPassword())
    // Reminders (sous-étape 17): desktop notifications, with or without a window; a click opens the
    // note. Neither in the mode without a window, nor for a capture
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
    // Stopped by a signal while the window is open: the app still says goodbye to the network,
    // removes its command channel and closes its database
    Runtime.getRuntime().addShutdownHook(Thread(running::close, "notes-stop"))
    var openedWindow = false
    val success =
        try {
            if (headless != null) {
                headless.run()
                true
            } else {
                // Hidden notes and lock of the app (sous-étape 13): password of the session
                // asked by polkit, options in lock.properties of the data folder.
                // Kept from one window to the next: a closed window counts as minimised.
                val lock =
                    NotesLock(PolkitAuthenticator(), FileLockSettingsStore.inDataDir(dataDir))
                // A capture has no system tray: closing its window stops the app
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
    // Explicit: without it the threads of AWT hold the process for a few seconds
    exitProcess(if (success) 0 else 1)
}

/**
 * A second launch with the same data folder: asks the app already launched to show its window (on a
 * new note with `--new-note`); nothing with `--background`. Returns the exit code, or `null` if no
 * app runs with this folder.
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

/** What the command channel asks of the window and of the app. */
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
        // Closing a window that is not open: nothing to do (no pending request)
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
 * Waits for the toolkit to finish handling the closing of the window before stopping the process.
 * Without it the shutdown hangs one time out of two, forever: just after the window is destroyed,
 * the AWT thread (`AWT-XAWT`) is still handling its last events in Xlib, holding the display lock;
 * the shutdown of the JVM freezes it there, then the OpenGL library, while unloading, waits for
 * that lock (seen with gdb on the hung process, with or without sync). It is only a wait, not a
 * guarantee: it amply covers the few milliseconds this handling takes.
 */
private fun letWindowSystemSettle() {
    try {
        Toolkit.getDefaultToolkit().sync()
        Thread.sleep(WINDOW_SETTLE_MILLIS)
    } catch (_: InterruptedException) {
        // Stop requested meanwhile
    } catch (_: AWTError) {
        // No toolkit: nothing to wait for
    }
}

private const val WINDOW_SETTLE_MILLIS = 500L

/**
 * What the app holds open, closed in order (only once): the last saves awaited, the system tray,
 * the command channel, the sync, then the data.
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
            // Before the settings and the data: the backup in progress finishes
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

/** The time left to the last save of the editor before the shutdown. */
private const val WRITES_TIMEOUT_MILLIS = 5_000L

/**
 * Opens the data of the app (key, encrypted database, attachments), creating them at the first
 * launch. Folder already used by another instance: stop, code [EXIT_ALREADY_RUNNING]. Key not found
 * or database unreadable: stop, code [EXIT_DATA_UNAVAILABLE]; nothing is deleted.
 */
private fun openStorage(dataDir: File, options: LaunchOptions): NotesStorage {
    val isUserDataDir = NotesStorage.isUserDataDirectory(dataDir)
    // Started with the session (--background), the app can come before the desktop wallet: it
    // waits for it to answer (sous-étape 16), unless the user refused to open it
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
 * The key is in the desktop wallet, which does not answer yet (not launched with the session yet,
 * or its question to the user left unanswered): to try again. Not a lost key, nor a wallet the user
 * refused to open.
 */
private fun isWaitingForWallet(e: IOException): Boolean {
    if (e !is KeyUnavailableException || e is KeyLostException) return false
    return generateSequence(e.cause) { it.cause }.none { it is WalletRefusedException }
}

/** How long the app started with the session waits for the wallet, and between two tries. */
private const val WALLET_WAIT_NANOS = 15 * 60 * 1_000_000_000L
private const val WALLET_RETRY_MILLIS = 20_000L

/**
 * Deletes in the background the attachment files that no note has referred to for a day (note
 * deleted for good, attachment removed, reception abandoned).
 */
private fun cleanAttachments(storage: NotesStorage) {
    Thread(
            {
                try {
                    val deleted = storage.attachments.deleteUnused()
                    if (deleted > 0) AppLog.info("Pièces jointes inutilisées supprimées : $deleted")
                    // The text of the pages of the documents that the search does not know yet
                    // (files arrived during the shutdown), without that of the deleted pages
                    storage.pageTexts.refresh()
                } catch (e: IOException) {
                    AppLog.warning("Nettoyage des pièces jointes interrompu", e)
                } catch (_: IllegalStateException) {
                    // The app is already stopping: the database is closed
                }
            },
            "notes-attachments-cleanup",
        )
        .apply { isDaemon = true }
        .start()
}

/**
 * Starts the command channel (the trial commands, and the hand-over by a second launch). Another
 * instance already launched with the same data folder: stop, code [EXIT_ALREADY_RUNNING].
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

/** Sends a command to the app already launched and prints its answer; returns the exit code. */
private fun sendControlCommand(dataDir: File, command: String): Int =
    try {
        val answer = ControlSocket.send(dataDir, command)
        println(answer)
        if (answer.startsWith("ok")) 0 else 1
    } catch (e: IOException) {
        System.err.println("Aucune app lancée avec le dossier de données ${dataDir.path}")
        EXIT_NOT_RUNNING
    }

/** An invalid option, or `--trial` refused (folder of the user, folder that already has notes). */
const val EXIT_USAGE = 2

/** `--control`: no app runs with this data folder. */
const val EXIT_NOT_RUNNING = 3

/** Another instance already uses this data folder. */
const val EXIT_ALREADY_RUNNING = 4

/** The data key cannot be found or the database is unreadable: nothing is opened or deleted. */
const val EXIT_DATA_UNAVAILABLE = 5

/** How a window was closed. */
private enum class WindowEnd {
    /** Closed, the app stays in the system tray. */
    CLOSED,

    /** The app stops. */
    QUIT,

    /** The capture asked by `--capture` failed: the app stops (code 1). */
    CAPTURE_FAILED,
}

/**
 * The app with a desktop: opens the window (except with `--background`), opens it again at each
 * request (system tray, second launch) as long as the app is not quit. Returns false if the capture
 * asked by `--capture` failed.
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
    // Size and position of the last window, for the next one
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
        // What was due while there was no window (lock after its delay), before anything is shown
        lock.onWindowMinimized(false)
        onWindow()
        val end =
            try {
                openWindow(
                    // The screens and the note asked at launch: the first window only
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

/** Opens the main window and waits for it to close. */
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
    // The scale the desktop asks of the X11 applications that scale themselves (sous-étape 24b),
    // unless --ui-scale
    val uiScale = options.uiScale ?: DesktopScale.fromDesktop()
    if (uiScale != 1f) AppLog.info("Contenu de la fenêtre agrandi ×$uiScale")
    val frame =
        WindowFrame(
            // Enlarged with the content
            size = DpSize(WINDOW_WIDTH * uiScale, WINDOW_HEIGHT * uiScale),
            geometry = geometry,
            // A capture, or a window opened by a trial script, does not take the keyboard: it opens
            // while the user works elsewhere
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
            // What Compose has not drawn yet (first display, window maximised or stretched)
            // takes the background of the theme instead of white
            LocalWindowBackground provides window::fillWith,
            // The note shown in the title of the window (task bar, Alt+Tab). The Compose window
            // only sets its title again when its own changes (never: APP_NAME)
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
    // Under Wayland (WLToolkit), the Compose window cannot draw: a Swing window carries the
    // content (sous-étape 24b)
    return if (WindowSystems.isWaylandToolkit()) runPanelWindow(frame, content)
    else runComposeWindow(frame, content)
}

/** What the main window asks of what carries it (Compose or Swing window). */
private class WindowFrame(
    val size: DpSize,
    val geometry: WindowGeometry,
    val focusable: Boolean,
    val canStayInBackground: () -> Boolean,
) {
    /** Close the window: the app stays in the background, or stops. */
    fun closing(): WindowEnd = if (canStayInBackground()) WindowEnd.CLOSED else WindowEnd.QUIT

    /** Ctrl+Q quits the app (sync included), wherever the keyboard comes from. */
    fun isQuit(event: KeyEvent): Boolean =
        event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.Q
}

/** The content of the main window: the AWT window, its state, its shortcuts, its end. */
private typealias MainWindowContent =
    @Composable (AwtWindow, WindowState, AppShortcuts, (WindowEnd) -> Unit) -> Unit

/** The Compose window (X11, XWayland): OpenGL rendering of Skia on the surface of the window. */
private fun runComposeWindow(frame: WindowFrame, content: MainWindowContent): WindowEnd {
    var end = WindowEnd.QUIT
    // Without Compose stopping the process: the function returns, the app stops by itself (sync
    // closed, exit code) or keeps the sync and the system tray
    application(exitProcessOnExit = false) {
        // The size and position of the window closed before this one, else the default ones
        val state = remember { frame.geometry.newState(frame.size) }
        val shortcuts = remember { AppShortcuts() }
        // The AWT window, known once the window is composed (kept from one recomposition to the
        // next)
        val shown = remember { arrayOfNulls<AwtWindow>(1) }
        val onEnd: (WindowEnd) -> Unit = {
            end = it
            frame.geometry.record(state)
            // Maximised, it would flicker during the closing animation of KWin
            if (state.placement == WindowPlacement.Maximized && !state.isMinimized) {
                shown[0]?.let(X11Close::makeTransparent)
            }
            exitApplication()
        }
        LaunchedEffect(state) {
            snapshotFlow { Triple(state.size, state.position, state.placement) }
                .collect { frame.geometry.record(state) }
        }
        // Opened maximised, at the size of the last maximised window: KWin restores it to that
        // size, the normal size comes back at its first restore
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
            // Shortcuts when nothing in the content has the focus (after a dialog)
            onKeyEvent = shortcuts::handle,
        ) {
            shown[0] = window
            content(window, state, shortcuts, onEnd)
        }
    }
    return end
}

/**
 * The Swing window that carries Compose ([PanelWindow]), for the Wayland toolkit: opened and closed
 * on the UI thread, awaited here.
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
    // The composition is disposed with the window: the open editor saves its note
    SwingUtilities.invokeAndWait { window?.dispose() }
    return result
}

/**
 * Names the X11 class of the windows (`WM_CLASS`) as the entry of the applications menu
 * (`com.klaver.notes`): the Plasma task bar finds there the name and the icon of the app. Without
 * the option `--add-opens java.desktop/sun.awt.X11=ALL-UNNAMED` (package, `:desktop:run`), the name
 * stays the one AWT gives (from the main class).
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
        // InaccessibleObjectException: without --add-opens
        AppLog.info("Classe des fenêtres X11 laissée à AWT (${e.javaClass.simpleName})")
    }
}

/** The X11 class of the windows, the name of the entry of the applications menu. */
const val WINDOW_CLASS = "com.klaver.notes"

/**
 * The content of the main window, whatever the window that carries it: the app, the requests of the
 * system tray and of a second launch, the icon, the capture of `--capture`.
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
    // What the system tray and a second launch ask of the open window
    val actions = remember { Channel<(MainModel) -> Unit>(Channel.UNLIMITED) }
    val actionFlow = remember(actions) { actions.receiveAsFlow() }
    LaunchedEffect(lock, state) {
        var known: Boolean? = null
        snapshotFlow { state.isMinimized }
            .collect { minimized ->
                // To the log: under Wayland, the compositor does not always say it minimised the
                // window (sous-étape 24b)
                if (known != null)
                    AppLog.info(if (minimized) "Fenêtre réduite" else "Fenêtre rétablie")
                known = minimized
                lock.onWindowMinimized(minimized)
            }
    }
    UiScale(uiScale) {
        NotesApp(
            // Forced by --theme, else the one of the settings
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
        // The icon of the app (task bar, alt+tab), drawn off the UI thread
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
        // Below this, the search bar and a column of cards no longer fit
        window.minimumSize =
            Dimension(
                (MIN_WINDOW_WIDTH * uiScale).roundToInt(),
                (MIN_WINDOW_HEIGHT * uiScale).roundToInt(),
            )
        // Size and scale known only once the window is shown
        while (!window.isShowing || window.width == 0) delay(WINDOW_POLL_MILLIS)
        windows.setWindowOpen(true)
        AppLog.info(describeWindow(window))
    }
    LaunchedEffect(Unit) {
        // The background of the X window (X11Background): the theme gave it before it existed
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
 * The colour the window is filled with where Compose has not drawn yet: that of the window and of
 * its Swing content (white by default), and the background of its X window ([X11Background]).
 */
private fun AwtWindow.fillWith(color: Color) {
    val awt = AwtColor(color.toArgb())
    background = awt
    (this as? RootPaneContainer)?.contentPane?.background = awt
    X11Background.apply(this, awt)
}

/** Shows the window in the foreground (minimised: restored). */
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
// Wide enough for the menu, the list and the editor side by side (new design, sous-étape 04)
private val WINDOW_WIDTH = 1280.dp
private val WINDOW_HEIGHT = 680.dp
private const val MIN_WINDOW_WIDTH = 400
private const val MIN_WINDOW_HEIGHT = 360
