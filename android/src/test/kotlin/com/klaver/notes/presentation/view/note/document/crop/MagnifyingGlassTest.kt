/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.presentation.view.note.document.crop

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `app/src/test/…/ui/screens/crop/
// MagnifyingGlassTest.kt`. FairScan put the loupe above the finger (`computeLoupeCenter`); the
// design of Notes (M3 B) keeps it still in the corner opposite to the finger: the tests of the
// placement are those of `loupeCenterInCorner`.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/** Acceptable offset for float comparisons * */
private val FLOAT_OFFSET = org.assertj.core.data.Offset.offset(0.0001f)

class MagnifyingGlassTest {

    private val configPx = LoupeLayoutConfig(loupeRadius = 150f, screenMargin = 20f)
    private val container = IntSize(1080, 1600)

    // The centre of the loupe in each corner: margin + radius from the edges
    private val left = 170f
    private val right = 1080f - 170f
    private val top = 170f
    private val bottom = 1600f - 170f

    @Test
    fun fingerAtTheBottomLeft_loupeAtTheTopRight() {
        val result = loupeCenterInCorner(Offset(100f, 1500f), configPx, container)

        assertThat(result.x).isCloseTo(right, FLOAT_OFFSET)
        assertThat(result.y).isCloseTo(top, FLOAT_OFFSET)
    }

    @Test
    fun fingerAtTheTopLeft_loupeAtTheBottomRight() {
        val result = loupeCenterInCorner(Offset(100f, 100f), configPx, container)

        assertThat(result.x).isCloseTo(right, FLOAT_OFFSET)
        assertThat(result.y).isCloseTo(bottom, FLOAT_OFFSET)
    }

    @Test
    fun fingerAtTheTopRight_loupeAtTheBottomLeft() {
        val result = loupeCenterInCorner(Offset(1000f, 300f), configPx, container)

        assertThat(result.x).isCloseTo(left, FLOAT_OFFSET)
        assertThat(result.y).isCloseTo(bottom, FLOAT_OFFSET)
    }

    @Test
    fun fingerAtTheBottomRight_loupeAtTheTopLeft() {
        val result = loupeCenterInCorner(Offset(900f, 1200f), configPx, container)

        assertThat(result.x).isCloseTo(left, FLOAT_OFFSET)
        assertThat(result.y).isCloseTo(top, FLOAT_OFFSET)
    }

    @Test
    fun theLoupeNeverCoversTheFinger() {
        // Wherever the finger is, it is out of the circle of the loupe
        for (x in 0..1080 step 60) {
            for (y in 0..1600 step 80) {
                val finger = Offset(x.toFloat(), y.toFloat())
                val center = loupeCenterInCorner(finger, configPx, container)
                assertThat((finger - center).getDistance()).isGreaterThan(configPx.loupeRadius)
            }
        }
    }
}
