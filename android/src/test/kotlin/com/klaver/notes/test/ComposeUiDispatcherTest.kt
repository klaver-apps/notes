package com.klaver.notes.test

import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowPausedLooper

/**
 * The dispatcher of Compose on the main thread (`AndroidUiDispatcher`) is a static of the
 * Robolectric sandbox, kept from one test class to the next; the queue of the main looper is
 * emptied between two tests. A test that ends while the dispatcher has posted its message (a frame
 * or a coroutine still to run) leaves it waiting for a message that will never come: from then on,
 * no coroutine of the composition runs in that JVM (`produceState`, `LaunchedEffect`), and the
 * pages of the documents are never drawn in the images of the tests that come after (step 21 of
 * archive/document-scanning: 22 tests red in the full suite, green alone).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
class ComposeUiDispatcherTest {

    @Test
    fun aCoroutineOfTheUiDispatcherRunsAfterTheLooperWasEmptiedWithItsMessagePending() {
        // A test that ends with a coroutine of the composition still to run
        CoroutineScope(AndroidUiDispatcher.Main).launch {}
        // Between two tests, Robolectric empties the queue of the main looper: the message of the
        // dispatcher is lost
        ShadowPausedLooper.resetLoopers()

        // The next test
        unstickComposeUiDispatchers()
        var ran = false
        CoroutineScope(AndroidUiDispatcher.Main).launch { ran = true }
        ShadowLooper.idleMainLooper()

        assertTrue("a coroutine of the UI dispatcher runs", ran)
    }
}
