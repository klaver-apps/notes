package com.klaver.notes.desktop.lock

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The questions to polkit, with a fake `pkcheck` (what is asked, what each answer means), and, on
 * the real system, only what asks no password: the action of Notes known or not, this process as
 * polkit names it, a command stopped with its coroutine.
 */
class PolkitAuthenticatorTest {
    private val subject = ProcessSubject(pid = 4242, startTime = 987_654, uid = 1000)

    /** A `pkcheck` that answers [result] (or fails to start), and keeps what it was asked. */
    private class FakeRunner(var result: () -> CommandResult) : CommandRunner {
        val commands = mutableListOf<List<String>>()

        override suspend fun run(command: List<String>): CommandResult {
            commands += command
            return result()
        }
    }

    private fun authenticator(runner: CommandRunner) = PolkitAuthenticator(runner) { subject }

    @Test
    fun itAsksPolkitForThisProcessWithTheDialogOfTheSession() = runBlocking {
        val runner = FakeRunner { CommandResult(0) }
        assertEquals(
            AuthResult.Success,
            authenticator(runner).authenticate(AuthPurpose.HIDDEN_NOTES),
        )
        authenticator(runner).authenticate(AuthPurpose.APP)
        assertEquals(
            listOf(
                listOf(
                    "pkcheck",
                    "--action-id",
                    "com.klaver.notes.show-hidden-notes",
                    "--process",
                    "4242,987654,1000",
                    "--allow-user-interaction",
                ),
                listOf(
                    "pkcheck",
                    "--action-id",
                    "com.klaver.notes.unlock",
                    "--process",
                    "4242,987654,1000",
                    "--allow-user-interaction",
                ),
            ),
            runner.commands,
        )
    }

    @Test
    fun eachAnswerOfPkcheckMeansSomething() = runBlocking {
        fun answer(code: Int, errors: String = ""): AuthResult = runBlocking {
            authenticator(FakeRunner { CommandResult(code, errors = errors) })
                .authenticate(AuthPurpose.HIDDEN_NOTES)
        }
        assertEquals(AuthResult.Success, answer(0))
        // Wrong passwords then given up, or the dialog closed
        assertEquals(AuthResult.Cancelled, answer(1, "Not authorized."))
        assertEquals(AuthResult.Cancelled, answer(3, "Authorization request dismissed"))
        assertEquals(AuthResult.NoAgent, answer(2))
        assertEquals(
            AuthResult.Unavailable(AuthAvailability.NOT_INSTALLED),
            answer(
                127,
                "Error checking for authorization com.klaver.notes.show-hidden-notes: " +
                    "GDBus.Error:org.freedesktop.PolicyKit1.Error.Failed: Action " +
                    "com.klaver.notes.show-hidden-notes is not registered",
            ),
        )
        assertEquals(AuthResult.Failed, answer(127, "Error getting process"))
        assertEquals(
            AuthResult.Unavailable(AuthAvailability.NO_POLKIT),
            authenticator(FakeRunner { throw IOException("pkcheck: not found") })
                .authenticate(AuthPurpose.APP),
        )
        // This process can't be named: nothing is asked
        assertEquals(
            AuthResult.Failed,
            PolkitAuthenticator(FakeRunner { CommandResult(0) }) { null }
                .authenticate(AuthPurpose.APP),
        )
    }

    @Test
    fun theActionIsLookedForWithoutAskingAnything() = runBlocking {
        val runner = FakeRunner { CommandResult(0) }
        assertEquals(AuthAvailability.AVAILABLE, authenticator(runner).availability())
        assertEquals(
            listOf("pkaction", "--action-id", "com.klaver.notes.unlock"),
            runner.commands[0],
        )
        runner.result = { CommandResult(1, errors = "No action with action id") }
        assertEquals(AuthAvailability.NOT_INSTALLED, authenticator(runner).availability())
        runner.result = { throw IOException("pkaction: not found") }
        assertEquals(AuthAvailability.NO_POLKIT, authenticator(runner).availability())
    }

    /**
     * The policy given to the user (and to the package) declares the actions the app asks for, each
     * one asking the password of the session every time, never kept, never "yes".
     */
    @Test
    fun thePolicyDeclaresTheActionsOfTheApp() {
        val policy = File("polkit/com.klaver.notes.policy")
        assertTrue(policy.absolutePath, policy.isFile)
        val document =
            javax.xml.parsers.DocumentBuilderFactory.newInstance()
                .apply { isValidating = false }
                .apply {
                    setFeature(
                        "http://apache.org/xml/features/nonvalidating/load-external-dtd",
                        false,
                    )
                }
                .newDocumentBuilder()
                .parse(policy)
        val actions = document.getElementsByTagName("action")
        val declared =
            (0 until actions.length).associate { index ->
                val action = actions.item(index) as org.w3c.dom.Element
                val defaults =
                    listOf("allow_any", "allow_inactive", "allow_active").map {
                        action.getElementsByTagName(it).item(0).textContent.trim()
                    }
                action.getAttribute("id") to defaults
            }
        assertEquals(
            AuthPurpose.entries.map { PolkitAuthenticator.actionId(it) }.toSet(),
            declared.keys,
        )
        declared.values.forEach { assertEquals(List(3) { "auth_self" }, it) }
    }

    @Test
    fun theStartTimeIsReadAfterTheNameOfTheProcess() {
        // A name with spaces and parentheses, as `/proc/<pid>/stat` writes it
        val stat =
            "4242 (java (notes) x) S 1 4242 4242 0 -1 4194560 100 0 0 0 5 3 0 0 20 0 30 0 " +
                "987654 4000000 1000 18446744073709551615"
        assertEquals(987_654L, ProcessSubject.startTimeOf(stat))
    }

    @Test
    fun thisProcessIsReadInProc() {
        assumeTrue(File("/proc/self/stat").isFile)
        val current = ProcessSubject.current()
        assertNotNull(current)
        current!!
        assertEquals(ProcessHandle.current().pid(), current.pid)
        assertTrue(current.startTime > 0)
        assertEquals(current, ProcessSubject.current())
    }

    /** The real polkit, without any question: is the action of Notes there (installed or not). */
    @Test
    fun theRealPolkitSaysWhetherTheActionIsInstalled() = runBlocking {
        assumeTrue(onPath("pkaction"))
        val availability = PolkitAuthenticator().availability()
        assertTrue(
            availability == AuthAvailability.AVAILABLE ||
                availability == AuthAvailability.NOT_INSTALLED
        )
    }

    /**
     * The real `pkcheck` accepts this process as it is named, without asking anything (no
     * `--allow-user-interaction`): an action of the system that never asks a password in a session.
     */
    @Test
    fun theRealPkcheckKnowsThisProcess() = runBlocking {
        assumeTrue(onPath("pkcheck"))
        val action = "org.freedesktop.login1.inhibit-block-idle"
        assumeTrue(SystemCommandRunner.run(listOf("pkaction", "--action-id", action)).exitCode == 0)
        val subject = ProcessSubject.current()!!.argument()
        val result =
            SystemCommandRunner.run(listOf("pkcheck", "--action-id", action, "--process", subject))
        // Authorized or not, but never an error on the process
        assertTrue(result.errors, result.exitCode in 0..2)
    }

    @Test
    fun aCommandStopsWithItsCoroutine() = runBlocking {
        assumeTrue(onPath("sleep"))
        val started = System.nanoTime()
        val running = async(Dispatchers.Default) { SystemCommandRunner.run(listOf("sleep", "30")) }
        delay(300)
        withTimeout(5_000) {
            running.cancel()
            running.join()
        }
        assertTrue((System.nanoTime() - started) / 1_000_000 < 5_000)
    }

    private fun onPath(tool: String) =
        System.getenv("PATH").orEmpty().split(File.pathSeparatorChar).any {
            File(it, tool).canExecute()
        }
}
