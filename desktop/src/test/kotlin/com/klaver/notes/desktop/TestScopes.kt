package com.klaver.notes.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private const val CANCEL_TIMEOUT_MILLIS = 10_000L

/**
 * Cancels the scope and waits for its coroutines to end, before a test closes its database. A write
 * launched by the model and still running then (`MainModel.deleteLabel`) would otherwise throw
 * "Database closed" on another thread, and kotlinx-coroutines-test would report it as
 * `UncaughtExceptionsBeforeTest` in the next `runTest` of the JVM, in another class.
 */
fun CoroutineScope.cancelAndWait() {
    val job = coroutineContext.job
    runBlocking { withTimeout(CANCEL_TIMEOUT_MILLIS) { job.cancelAndJoin() } }
}
