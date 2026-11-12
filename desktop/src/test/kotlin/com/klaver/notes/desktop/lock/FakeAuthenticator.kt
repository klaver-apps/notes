package com.klaver.notes.desktop.lock

import java.util.Collections
import kotlinx.coroutines.CompletableDeferred

/**
 * The password of the session as the tests give it: never the real one, never a dialog. Each
 * question answers [answer]; with [gate], it waits for it first (a user typing).
 */
class FakeAuthenticator(
    @Volatile var availability: AuthAvailability = AuthAvailability.AVAILABLE,
    @Volatile var answer: AuthResult = AuthResult.Success,
) : SessionAuthenticator {
    /** The questions asked, in order. */
    val asked: MutableList<AuthPurpose> = Collections.synchronizedList(mutableListOf())

    @Volatile var gate: CompletableDeferred<Unit>? = null

    override suspend fun availability(): AuthAvailability = availability

    override suspend fun authenticate(purpose: AuthPurpose): AuthResult {
        asked += purpose
        gate?.await()
        return answer
    }
}
