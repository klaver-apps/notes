package com.klaver.notes.presentation.view.note.document.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The journal of the camera (A33 of 21b): its lines name the thread and the time. */
class CameraLogTest {

    @Test
    fun aLineNamesTheTimeTheThreadAndTheMessage() {
        assertEquals(
            "up=1234 tid=42 [main] bindToLifecycle: begin",
            CameraLog.format(42, "main", 1234, "bindToLifecycle: begin"),
        )
    }

    @Test
    fun anObjectIsNamedByItsClassAndItsIdentity() {
        val one = Any()
        val another = Any()
        assertTrue(CameraLog.ref(one).startsWith("Object@"))
        assertEquals(CameraLog.ref(one), CameraLog.ref(one))
        assertTrue(CameraLog.ref(one) != CameraLog.ref(another))
        assertEquals("null", CameraLog.ref(null))
    }

    @Test
    fun aMessageIsNotBuiltWhenTheJournalIsOff() {
        val before = CameraLog.enabled
        CameraLog.enabled = false
        try {
            var built = false
            CameraLog.d {
                built = true
                "never"
            }
            assertEquals(false, built)
        } finally {
            CameraLog.enabled = before
        }
    }
}
