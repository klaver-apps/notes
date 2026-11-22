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
package com.klaver.notes.scancore.pdf

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `AndroidPdfWriterTest` (the cases of
// `constrainToMaxFormat`); the size of a page in points and its physical size added by Notes.

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.offset
import org.fairscan.imageprocessing.CameraIntrinsics
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.Test

class PdfPageSizeTest {

    @Test
    fun `portrait smaller than A4 is unchanged`() {
        val (w, h) = constrainToMaxFormat(100.0, 150.0)
        assertThat(w).isEqualTo(100.0)
        assertThat(h).isEqualTo(150.0)
    }

    @Test
    fun `portrait taller than A4 is constrained preserving ratio`() {
        val (w, h) = constrainToMaxFormat(210.0, 400.0)
        assertThat(h).isCloseTo(297.0, offset(0.1))
        assertThat(w / h).isCloseTo(210.0 / 400.0, offset(0.001))
    }

    @Test
    fun `landscape wider than A4 is constrained preserving ratio`() {
        val (w, h) = constrainToMaxFormat(300.0, 200.0)
        assertThat(w).isCloseTo(297.0, offset(0.1))
        assertThat(w / h).isCloseTo(300.0 / 200.0, offset(0.001))
    }

    @Test
    fun `exactly A4 is unchanged`() {
        val (w, h) = constrainToMaxFormat(210.0, 297.0)
        assertThat(w).isCloseTo(210.0, offset(0.001))
        assertThat(h).isCloseTo(297.0, offset(0.001))
    }

    @Test
    fun `exactly Letter is unchanged`() {
        val (w, h) = constrainToMaxFormat(215.9, 279.4)
        assertThat(w).isCloseTo(215.9, offset(0.001))
        assertThat(h).isCloseTo(279.4, offset(0.001))
    }

    @Test
    fun `landscape orientation is preserved`() {
        val (w, h) = constrainToMaxFormat(400.0, 250.0)
        assertThat(w).isGreaterThan(h)
    }

    @Test
    fun `landscape smaller than A4 is unchanged`() {
        val (w, h) = constrainToMaxFormat(297.0, 150.0)
        assertThat(w).isCloseTo(297.0, offset(0.001))
        assertThat(h).isCloseTo(150.0, offset(0.001))
    }

    @Test
    fun `without a physical size a page is an A4 sheet on its longer side`() {
        val portrait = pdfPageSize(1000, 2000)
        assertThat(portrait.height).isCloseTo(297f * 72 / 25.4f, offset(0.01f))
        assertThat(portrait.width / portrait.height).isCloseTo(0.5f, offset(0.001f))
        val landscape = pdfPageSize(3000, 2000)
        // Longer side 297 mm, shorter 198 mm: within a Letter sheet
        assertThat(landscape.width).isCloseTo(297f * 72 / 25.4f, offset(0.01f))
        assertThat(landscape.height).isCloseTo(198f * 72 / 25.4f, offset(0.01f))
    }

    @Test
    fun `a physical size is kept in points`() {
        val size = pdfPageSize(10, 10, org.fairscan.imageprocessing.PaperFormats.A5)
        assertThat(size.width).isCloseTo(148f * 72 / 25.4f, offset(0.01f))
        assertThat(size.height).isCloseTo(210f * 72 / 25.4f, offset(0.01f))
    }

    @Test
    fun `the physical size of a page is known from its photo and turns with it`() {
        // A sheet seen in perspective from 400 mm by a lens of 4.4 mm on a sensor of 6.4 mm
        val quad = Quad(Point(0.30, 0.10), Point(0.70, 0.12), Point(0.72, 0.88), Point(0.28, 0.90))
        val optics = OpticalMeasures(CameraIntrinsics(4.4f, 6.4f), 400f)
        val upright = physicalPageSize(quad, 4000, 3000, optics, rotation = 0)
        val turned = physicalPageSize(quad, 4000, 3000, optics, rotation = 90)
        if (upright != null) {
            assertThat(turned!!.widthMm).isEqualTo(upright.heightMm)
            assertThat(turned.heightMm).isEqualTo(upright.widthMm)
        }
        // Without its optical measures, only a ratio: no physical size
        assertThat(physicalPageSize(quad, 4000, 3000, null, 0)).isNull()
        assertThat(physicalPageSize(quad, 0, 0, optics, 0)).isNull()
    }
}
