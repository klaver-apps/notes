package com.klaver.notes.desktop.lock

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex

/** Why the password of the session could not be asked (a dialog of the window says it). */
enum class LockProblem {
    /** The polkit action of Notes is not installed. */
    NOT_INSTALLED,
    /** No polkit on this computer. */
    NO_POLKIT,
    /** No authentication agent in the session. */
    NO_AGENT,
    FAILED,
}

/**
 * The locks of the app, as `HiddenNotes` and `LockedActivity` of Notes Android, with the password
 * of the Linux session in place of the screen lock of the phone ([SessionAuthenticator]):
 * - **the hidden notes** are only listed once unlocked ([unlockHiddenNotes]); they lock again when
 *   their screens are left (the main window calls [lockHiddenNotes]), when the window is minimised,
 *   after [HIDDEN_NOTES_IDLE_MILLIS] without use, and with the app;
 * - **the app** (option of the settings, off by default, [LockSettings]) starts locked and locks
 *   again after [LockSettings.delay] without use, or as soon as the window is left with
 *   [LockDelay.IMMEDIATELY]; its window then shows only the lock screen.
 *
 * "Use" is a key or a move of the mouse in the window ([onActivity]); the window tells when it is
 * left or minimised ([onWindowFocus], [onWindowMinimized]) and calls [check] every second. The
 * dialog of the system takes the focus while it asks: that is not leaving the window.
 *
 * Its functions can be called from any thread; [unlockHiddenNotes], [unlockApp] and [setAppLock]
 * wait for the answer of the user (one question at a time).
 */
class NotesLock(
    private val authenticator: SessionAuthenticator,
    private val store: LockSettingsStore = LockSettingsStore.inMemory(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val settings: StateFlow<LockSettings> = store.settings

    private val _appLocked = MutableStateFlow(store.settings.value.appLock)

    /** The app is locked: its window shows only the lock screen. */
    val appLocked: StateFlow<Boolean> = _appLocked.asStateFlow()

    private val _hiddenNotesLocked = MutableStateFlow(true)

    /** The hidden notes are locked: never listed, never opened. */
    val hiddenNotesLocked: StateFlow<Boolean> = _hiddenNotesLocked.asStateFlow()

    private val _hiddenNotesRelocks = MutableStateFlow(0)

    /**
     * How many times the hidden notes were locked again after being unlocked: each one is seen,
     * even if [hiddenNotesLocked] was read only before and after (what was shown of them is then
     * forgotten, sous-étape 21).
     */
    val hiddenNotesRelocks: StateFlow<Int> = _hiddenNotesRelocks.asStateFlow()

    private val _authenticating = MutableStateFlow<AuthPurpose?>(null)

    /** The question asked now, `null` if none. */
    val authenticating: StateFlow<AuthPurpose?> = _authenticating.asStateFlow()

    private val _problems = MutableSharedFlow<LockProblem>(extraBufferCapacity = PROBLEMS_BUFFER)

    /** Why a question could not be asked. */
    val problems: SharedFlow<LockProblem> = _problems.asSharedFlow()

    private val question = Mutex()

    @Volatile private var lastActivity = clock()
    @Volatile private var minimized = false

    // --- Unlock ---

    /**
     * Unlocks the hidden notes: asks for the password of the session; `true` once typed (at once if
     * they are already unlocked). Never while the app is locked.
     */
    suspend fun unlockHiddenNotes(): Boolean {
        if (!_hiddenNotesLocked.value) return true
        if (_appLocked.value) return false
        return ask(AuthPurpose.HIDDEN_NOTES) { _hiddenNotesLocked.value = false }
    }

    /** Unlocks the app: asks for the password of the session; `true` once typed. */
    suspend fun unlockApp(): Boolean {
        if (!_appLocked.value) return true
        return ask(AuthPurpose.APP) { _appLocked.value = false }
    }

    /**
     * Asks the question of [purpose], then [onSuccess] if the password was typed. `false` without
     * asking if another question is being asked.
     */
    private suspend fun ask(purpose: AuthPurpose, onSuccess: () -> Unit): Boolean {
        if (!question.tryLock()) return false
        try {
            _authenticating.value = purpose
            val result = authenticator.authenticate(purpose)
            lastActivity = clock()
            val problem =
                when (result) {
                    AuthResult.Success -> {
                        onSuccess()
                        return true
                    }
                    AuthResult.Cancelled -> null
                    is AuthResult.Unavailable -> result.availability.problem()
                    AuthResult.NoAgent -> LockProblem.NO_AGENT
                    AuthResult.Failed -> LockProblem.FAILED
                }
            problem?.let { _problems.tryEmit(it) }
            return false
        } finally {
            _authenticating.value = null
            question.unlock()
        }
    }

    // --- Lock ---

    /** Locks the hidden notes (their screens are left). */
    fun lockHiddenNotes() {
        if (!_hiddenNotesLocked.getAndUpdate { true }) _hiddenNotesRelocks.update { it + 1 }
    }

    /** Locks the app now if its lock is on, and the hidden notes in any case. */
    fun lockApp() {
        lockHiddenNotes()
        if (settings.value.appLock) _appLocked.value = true
    }

    /**
     * Before notes are hidden: whether their password can be asked on this computer (else they
     * could not be opened again here, and a dialog says why), as `HiddenNotes.checkCanHide` of
     * Android.
     */
    suspend fun checkCanHide(): Boolean {
        val availability = authenticator.availability()
        if (availability == AuthAvailability.AVAILABLE) return true
        _problems.tryEmit(availability.problem())
        return false
    }

    // --- Settings ---

    /**
     * Turns the lock of the app on or off. Turning it on asks for the password of the session
     * first: the user knows it, and it can be asked here (else the app could not be opened again);
     * `false` if it was not typed.
     */
    suspend fun setAppLock(enabled: Boolean): Boolean {
        if (enabled == settings.value.appLock) return true
        if (enabled && !ask(AuthPurpose.APP) {}) return false
        store.update { it.copy(appLock = enabled) }
        if (!enabled) _appLocked.value = false
        lastActivity = clock()
        return true
    }

    suspend fun setDelay(delay: LockDelay) {
        store.update { it.copy(delay = delay) }
        lastActivity = clock()
    }

    // --- Use of the window ---

    /** A key or a move of the mouse in the window. */
    fun onActivity() {
        lastActivity = clock()
    }

    /**
     * The window got ([focused]) or lost the focus. Lost while no question is asked: the time
     * without use starts, and the app locks at once with [LockDelay.IMMEDIATELY].
     */
    fun onWindowFocus(focused: Boolean) {
        if (focused) {
            // Back to the window: what was due while away
            check()
            lastActivity = clock()
            return
        }
        if (_authenticating.value != null) return
        lastActivity = clock()
        if (settings.value.delay == LockDelay.IMMEDIATELY) lockApp()
    }

    /** The window was minimised, or shown again: minimised, the hidden notes lock at once. */
    fun onWindowMinimized(minimized: Boolean) {
        this.minimized = minimized
        if (!minimized) {
            onWindowFocus(true)
            return
        }
        if (_authenticating.value != null) return
        lastActivity = clock()
        lockHiddenNotes()
        if (settings.value.delay == LockDelay.IMMEDIATELY) lockApp()
    }

    /** Locks what has been left without use for its delay (called every second by the window). */
    fun check() {
        if (_authenticating.value != null) return
        val idle = clock() - lastActivity
        if (!_hiddenNotesLocked.value && (minimized || idle >= HIDDEN_NOTES_IDLE_MILLIS)) {
            lockHiddenNotes()
        }
        val settings = settings.value
        if (
            settings.appLock &&
                !_appLocked.value &&
                settings.delay != LockDelay.IMMEDIATELY &&
                idle >= settings.delay.millis
        ) {
            lockApp()
        }
    }

    companion object {
        /** The hidden notes lock after this time without use (the window left or untouched). */
        const val HIDDEN_NOTES_IDLE_MILLIS = 2 * 60_000L

        /** How often the window calls [check]. */
        const val CHECK_PERIOD_MILLIS = 1_000L

        private const val PROBLEMS_BUFFER = 4

        /** Never unlocked (tests, captures): no password can be asked. */
        fun unavailable() = NotesLock(UnavailableAuthenticator)
    }
}

private fun AuthAvailability.problem(): LockProblem =
    when (this) {
        AuthAvailability.NOT_INSTALLED -> LockProblem.NOT_INSTALLED
        AuthAvailability.NO_POLKIT,
        AuthAvailability.AVAILABLE -> LockProblem.NO_POLKIT
    }
