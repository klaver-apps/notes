package com.klaver.notes.desktop.lock

import com.klaver.notes.desktop.AppLog
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** What a command printed and its exit code. */
data class CommandResult(val exitCode: Int, val output: String = "", val errors: String = "")

/** Runs a command of the system; replaced in the tests. */
fun interface CommandRunner {
    /**
     * Runs [command] and waits for its end. Cancelling the coroutine stops the command.
     *
     * @throws IOException if the command can't be started (missing)
     */
    suspend fun run(command: List<String>): CommandResult
}

/** Runs the commands for real, off the thread of the interface. */
object SystemCommandRunner : CommandRunner {
    override suspend fun run(command: List<String>): CommandResult =
        withContext(Dispatchers.IO) {
            val process =
                ProcessBuilder(command).redirectInput(ProcessBuilder.Redirect.from(NULL)).start()
            try {
                // Read aside: waiting for the end stays interruptible (cancelled coroutine)
                val output = readAside(process.inputStream)
                val errors = readAside(process.errorStream)
                val code = runInterruptible { process.waitFor() }
                CommandResult(
                    code,
                    output.get(STREAM_WAIT_MILLIS, TimeUnit.MILLISECONDS),
                    errors.get(STREAM_WAIT_MILLIS, TimeUnit.MILLISECONDS),
                )
            } catch (e: TimeoutException) {
                throw IOException("Sortie de ${command.first()} illisible", e)
            } catch (e: ExecutionException) {
                throw IOException("Sortie de ${command.first()} illisible", e)
            } finally {
                // Cancelled while the question is asked: the dialog of the system closes with it
                if (process.isAlive) process.destroy()
            }
        }

    private fun readAside(stream: InputStream): CompletableFuture<String> =
        CompletableFuture.supplyAsync {
            stream.bufferedReader().use { it.readText() }
        }

    private val NULL = File("/dev/null")
    private const val STREAM_WAIT_MILLIS = 2_000L
}

/**
 * The process the authorization is asked for: this app, as polkit wants it to be named (identity,
 * start time and owner, so that another process can't take its place).
 */
data class ProcessSubject(val pid: Long, val startTime: Long, val uid: Int) {
    /** The argument of `pkcheck --process`. */
    fun argument() = "$pid,$startTime,$uid"

    companion object {
        /** This process, read in `/proc`; `null` if it can't be read. */
        fun current(): ProcessSubject? =
            try {
                val pid = ProcessHandle.current().pid()
                val stat = Files.readString(Paths.get("/proc/$pid/stat"))
                val uid = Files.getAttribute(Paths.get("/proc/$pid"), "unix:uid") as Int
                ProcessSubject(pid, startTimeOf(stat), uid)
            } catch (e: IOException) {
                AppLog.warning("Processus de l'app illisible dans /proc", e)
                null
            } catch (e: UnsupportedOperationException) {
                AppLog.warning("Propriétaire du processus inconnu", e)
                null
            } catch (e: IllegalArgumentException) {
                AppLog.warning("Processus de l'app illisible dans /proc", e)
                null
            }

        /**
         * The start time of a process (field 22 of `/proc/<pid>/stat`), after its name, which is
         * between parentheses and may hold spaces or parentheses itself.
         */
        fun startTimeOf(stat: String): Long {
            val fields = stat.substringAfterLast(')').trim().split(' ')
            // Fields 3 and after: the start time is the 22nd field, the 20th after the name
            return requireNotNull(fields.getOrNull(START_TIME_INDEX)?.toLongOrNull()) {
                "Champ de l'heure de démarrage absent"
            }
        }

        private const val START_TIME_INDEX = 19
    }
}

/**
 * Asks for the password of the session through polkit (`pkcheck`): the authentication agent of the
 * desktop (polkit-kde-agent on Plasma) shows its own dialog, with the user of the session; the app
 * only learns whether it was typed. Each question asks again (`auth_self`, nothing kept by polkit):
 * the app decides how long its notes stay open.
 *
 * The actions of Notes ([actionId]) are described by `desktop/polkit/com.klaver.notes.policy`,
 * installed in `/usr/share/polkit-1/actions` (by the package, or by the user while trying the app):
 * without them, polkit refuses the question at once ([AuthAvailability.NOT_INSTALLED]).
 */
class PolkitAuthenticator(
    private val runner: CommandRunner = SystemCommandRunner,
    private val subject: () -> ProcessSubject? = ProcessSubject::current,
) : SessionAuthenticator {

    override suspend fun availability(): AuthAvailability =
        try {
            // Asks nothing: whether the actions are known
            val result = runner.run(listOf(PKACTION, "--action-id", actionId(AuthPurpose.APP)))
            if (result.exitCode == 0) AuthAvailability.AVAILABLE else AuthAvailability.NOT_INSTALLED
        } catch (_: IOException) {
            AuthAvailability.NO_POLKIT
        }

    override suspend fun authenticate(purpose: AuthPurpose): AuthResult {
        val subject = subject() ?: return AuthResult.Failed
        val result =
            try {
                runner.run(
                    listOf(
                        PKCHECK,
                        "--action-id",
                        actionId(purpose),
                        "--process",
                        subject.argument(),
                        "--allow-user-interaction",
                    )
                )
            } catch (_: IOException) {
                return AuthResult.Unavailable(AuthAvailability.NO_POLKIT)
            }
        return when (result.exitCode) {
            EXIT_AUTHORIZED -> AuthResult.Success
            EXIT_NOT_AUTHORIZED,
            EXIT_DISMISSED -> AuthResult.Cancelled
            EXIT_NO_AGENT -> {
                AppLog.warning("Aucun agent d'authentification polkit dans la session")
                AuthResult.NoAgent
            }
            else ->
                if (result.errors.contains(NOT_REGISTERED)) {
                    AppLog.warning("Action polkit de Notes non installée : ${actionId(purpose)}")
                    AuthResult.Unavailable(AuthAvailability.NOT_INSTALLED)
                } else {
                    AppLog.warning(
                        "Question polkit impossible (code ${result.exitCode}) : " +
                            result.errors.trim()
                    )
                    AuthResult.Failed
                }
        }
    }

    companion object {
        const val PKCHECK = "pkcheck"
        const val PKACTION = "pkaction"

        /** The polkit action of [purpose] (`desktop/polkit/com.klaver.notes.policy`). */
        fun actionId(purpose: AuthPurpose): String =
            when (purpose) {
                AuthPurpose.HIDDEN_NOTES -> "com.klaver.notes.show-hidden-notes"
                AuthPurpose.APP -> "com.klaver.notes.unlock"
            }

        // Exit codes of pkcheck (man pkcheck)
        const val EXIT_AUTHORIZED = 0
        const val EXIT_NOT_AUTHORIZED = 1
        const val EXIT_NO_AGENT = 2
        const val EXIT_DISMISSED = 3
        const val EXIT_ERROR = 127

        /** What polkit says of an action it doesn't know. */
        private const val NOT_REGISTERED = "is not registered"
    }
}
