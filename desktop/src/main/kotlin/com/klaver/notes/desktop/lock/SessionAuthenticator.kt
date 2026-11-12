package com.klaver.notes.desktop.lock

/**
 * What the password of the session opens: the hidden notes, or the app once locked. Each one has
 * its own question (its polkit action, see [PolkitAuthenticator]).
 */
enum class AuthPurpose {
    HIDDEN_NOTES,
    APP,
}

/** Whether the password of the session can be asked on this computer. */
enum class AuthAvailability {
    AVAILABLE,

    /** polkit is there, but the action of Notes is not installed (`desktop/polkit`). */
    NOT_INSTALLED,

    /** No polkit on this computer (`pkcheck` missing). */
    NO_POLKIT,
}

/** The answer of the session to a question for its password. */
sealed interface AuthResult {
    /** The user typed the password of the session. */
    data object Success : AuthResult

    /** The user closed the dialog, or gave up after wrong passwords: nothing to tell. */
    data object Cancelled : AuthResult

    /** The password can't be asked: [availability] says why. */
    data class Unavailable(val availability: AuthAvailability) : AuthResult

    /** No authentication agent runs in the session (nothing would show the dialog). */
    data object NoAgent : AuthResult

    /** Something else went wrong (written in the log, never the password). */
    data object Failed : AuthResult
}

/**
 * Asks the user for the password of the Linux session (decision of the user: the hidden notes and
 * the lock of the app open with it, as the screen lock of the phone opens them on Android). The app
 * never sees, keeps or shows the password: the system asks for it in its own dialog.
 *
 * The real one is [PolkitAuthenticator]; the tests use a fake, never the password of the user.
 */
interface SessionAuthenticator {
    /** Whether [authenticate] can ask for the password (without asking it). */
    suspend fun availability(): AuthAvailability

    /**
     * Asks for the password of the session for [purpose], and waits for the answer of the user (the
     * dialog of the system). Cancelling the coroutine closes the question.
     */
    suspend fun authenticate(purpose: AuthPurpose): AuthResult
}

/** Never available (no authenticator given): the hidden notes stay locked. */
object UnavailableAuthenticator : SessionAuthenticator {
    override suspend fun availability() = AuthAvailability.NO_POLKIT

    override suspend fun authenticate(purpose: AuthPurpose) =
        AuthResult.Unavailable(AuthAvailability.NO_POLKIT)
}
