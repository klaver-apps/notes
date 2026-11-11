package com.klaver.notes.shared

import kotlin.test.Test
import kotlin.test.assertTrue

/** Test commun d'exemple : tourne sur la JVM (`jvmTest`) et sur Android (`testAndroidHostTest`). */
class PlatformTest {
    @Test
    fun currentPlatformIsKnown() {
        assertTrue(currentPlatform in Platform.entries)
    }
}
