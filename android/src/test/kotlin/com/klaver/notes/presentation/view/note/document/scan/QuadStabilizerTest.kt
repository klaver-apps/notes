package com.klaver.notes.presentation.view.note.document.scan

import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.Test

/** The frame of the page is shown once it stayed in place three frames (FairScan's stabiliser). */
class QuadStabilizerTest {

    private fun quad(shift: Double = 0.0) =
        Quad(
            Point(10.0 + shift, 10.0),
            Point(100.0 + shift, 12.0),
            Point(98.0 + shift, 140.0),
            Point(12.0 + shift, 138.0),
        )

    @Test
    fun aFrameIsShownOnceItStayedThreeFrames() {
        val stabilizer = QuadStabilizer()

        assertThat(stabilizer.update(quad())).isNull()
        assertThat(stabilizer.update(quad(2.0))).isNull()
        assertThat(stabilizer.update(quad(4.0))).isEqualTo(quad(4.0))
        assertThat(stabilizer.update(quad(5.0))).isEqualTo(quad(5.0))
    }

    @Test
    fun aFrameThatJumpsStartsAgain() {
        val stabilizer = QuadStabilizer()
        repeat(3) { stabilizer.update(quad()) }

        assertThat(stabilizer.update(quad(50.0))).isNull()
        assertThat(stabilizer.update(quad(50.0))).isNull()
        assertThat(stabilizer.update(quad(50.0))).isEqualTo(quad(50.0))
    }

    @Test
    fun noFrameStartsAgain() {
        val stabilizer = QuadStabilizer()
        repeat(3) { stabilizer.update(quad()) }

        assertThat(stabilizer.update(null)).isNull()
        assertThat(stabilizer.update(quad())).isNull()
    }

    @Test
    fun theFrameShownMovesTowardsTheNewOne() {
        val moved = lerpQuad(quad(), quad(10.0), 0.5f)

        assertThat(moved.topLeft.x).isEqualTo(15.0)
        assertThat(moved.bottomRight.x).isEqualTo(103.0)
    }
}
