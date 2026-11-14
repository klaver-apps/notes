package com.klaver.notes.desktop.integration

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/** What the system tray, a second launch, a notification or the window ask of the app. */
sealed interface AppRequest {
    /** Show the window: open it again if it was closed, else bring it to the front. */
    data object SHOW : AppRequest

    /** The same, on a new note. */
    data object NEW_NOTE : AppRequest

    /**
     * Show the window without taking the focus from the window in use (trials by a script:
     * `--control "window show-unfocused"`).
     */
    data object SHOW_UNFOCUSED : AppRequest

    /** Close the window, as its close button does (trials by a script). */
    data object CLOSE_WINDOW : AppRequest

    /** Stop the app (synchronisation included). */
    data object QUIT : AppRequest

    /**
     * Show the window on the note [id] (the notification of a reminder, sous-étape 17); without
     * taking the focus when not [raise] (trials by a script, sous-étape 27).
     */
    data class OpenNote(val id: String, val raise: Boolean = true) : AppRequest
}

/**
 * The life of the app with a desktop (sous-étape 16): the window comes and goes, the app stays (the
 * synchronisation, the system tray) until it is asked to quit.
 *
 * The requests ([request], from any thread) are taken one by one, each by one taker: the open
 * window while there is one ([receive], `MainWindow` in `Main.kt`), else the main loop ([next]),
 * which opens the window again. None is lost between the two.
 */
class AppWindows {
    private val requests = Channel<AppRequest>(Channel.UNLIMITED)

    private val _windowOpen = MutableStateFlow(false)

    /** A window is shown (from its first display to its closing). */
    val windowOpen: StateFlow<Boolean> = _windowOpen.asStateFlow()

    @Volatile
    var quitting = false
        private set

    fun request(request: AppRequest) {
        if (request == AppRequest.QUIT) quitting = true
        requests.trySend(request)
    }

    /** The next request (for the main loop, while no window is open); waits for it. */
    fun next(): AppRequest = runBlocking { requests.receive() }

    /** The next request for the open window; suspends until there is one. */
    suspend fun receive(): AppRequest = requests.receive()

    fun setWindowOpen(open: Boolean) {
        _windowOpen.value = open
    }
}
