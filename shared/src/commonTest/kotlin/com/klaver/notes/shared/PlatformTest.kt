package com.klaver.notes.shared

import kotlin.test.Test
import kotlin.test.assertTrue

/** Sample shared test: runs on the JVM (`jvmTest`) and on Android (`testAndroidHostTest`). */
class PlatformTest {
    @Test
    fun currentPlatformIsKnown() {
        assertTrue(currentPlatform in Platform.entries)
    }
}
