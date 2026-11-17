package com.klaver.notes.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import org.junit.Assert.assertEquals
import org.junit.Test

/** La fenêtre rouverte après sa fermeture a la taille et la position de la précédente. */
class WindowGeometryTest {
    private val default = DpSize(1280.dp, 680.dp)

    @Test
    fun theFirstWindowHasTheDefaultSizeAndPlace() {
        val state = WindowGeometry().newState(default)
        assertEquals(default, state.size)
        assertEquals(WindowPosition.PlatformDefault, state.position)
        assertEquals(WindowPlacement.Floating, state.placement)
    }

    @Test
    fun theNextWindowKeepsSizeAndPositionOfTheClosedOne() {
        val geometry = WindowGeometry()
        val closed = geometry.newState(default)
        closed.size = DpSize(900.dp, 500.dp)
        closed.position = WindowPosition(120.dp, 80.dp)
        geometry.record(closed)

        val next = geometry.newState(default)
        assertEquals(DpSize(900.dp, 500.dp), next.size)
        assertEquals(WindowPosition(120.dp, 80.dp), next.position)
    }

    @Test
    fun aMaximizedWindowReopensMaximizedAndKeepsItsNormalSize() {
        val geometry = WindowGeometry()
        val closed = geometry.newState(default)
        closed.size = DpSize(900.dp, 500.dp)
        closed.position = WindowPosition(120.dp, 80.dp)
        geometry.record(closed)
        // Agrandie : la taille de l'écran ne remplace pas celle de la fenêtre normale
        closed.placement = WindowPlacement.Maximized
        closed.size = DpSize(1920.dp, 1080.dp)
        closed.position = WindowPosition(0.dp, 0.dp)
        geometry.record(closed)

        val next = geometry.newState(default)
        assertEquals(WindowPlacement.Maximized, next.placement)
        assertEquals(DpSize(900.dp, 500.dp), next.size)
        assertEquals(WindowPosition(120.dp, 80.dp), next.position)
    }

    @Test
    fun aMinimizedWindowDoesNotChangeTheMemory() {
        val geometry = WindowGeometry()
        val closed = geometry.newState(default)
        closed.size = DpSize(900.dp, 500.dp)
        geometry.record(closed)
        closed.isMinimized = true
        closed.size = DpSize(10.dp, 10.dp)
        geometry.record(closed)

        assertEquals(DpSize(900.dp, 500.dp), geometry.newState(default).size)
    }

    @Test
    fun aSwingWindowKeepsItsSizeAndMaximizedState() {
        val geometry = WindowGeometry()
        geometry.record(DpSize(900.dp, 500.dp), maximized = true)
        val next = geometry.newState(default)
        assertEquals(DpSize(900.dp, 500.dp), next.size)
        assertEquals(WindowPlacement.Maximized, next.placement)
    }
}
