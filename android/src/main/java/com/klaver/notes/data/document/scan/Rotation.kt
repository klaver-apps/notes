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
package com.klaver.notes.data.document.scan

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `Rotation` of `app/…/domain/Page.kt`,
// with the turns of a quarter that the crop and the tools of a page ask for (sous-étape 11).

/** A rotation of a page, clockwise (`PageSettings.rotation`). */
enum class Rotation(val degrees: Int) {
    R0(0),
    R90(90),
    R180(180),
    R270(270);

    fun add(other: Rotation): Rotation = fromDegrees((degrees + other.degrees) % 360)

    /** This rotation and a quarter of a turn more, clockwise or not. */
    fun turned(clockwise: Boolean): Rotation = add(if (clockwise) R90 else R270)

    /** The number of quarters of a turn, clockwise, from 0 to 3. */
    val quarters: Int
        get() = degrees / 90

    companion object {
        fun fromDegrees(deg: Int): Rotation = entries.first {
            it.degrees == ((deg % 360 + 360) % 360)
        }
    }
}
