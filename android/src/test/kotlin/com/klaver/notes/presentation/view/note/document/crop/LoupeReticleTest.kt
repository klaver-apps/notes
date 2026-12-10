package com.klaver.notes.presentation.view.note.document.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A4 of sous-étape 21b (`archive/document-scanning`): the reticle of the loupe of the crop (design
 * M3 B, "the cross on the corner held") was white only, so it could not be seen on a white sheet of
 * paper. It is seen on white and on black.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [36])
class LoupeReticleTest {

    /** The luminances of the pixels of the reticle drawn on [background], on its arms. */
    private fun reticleOn(background: Color): List<Float> {
        val bitmap = ImageBitmap(60, 60)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(60f, 60f)) {
            drawRect(background)
            drawReticle(Offset(30f, 30f), 9f)
        }
        val pixels = bitmap.toPixelMap()
        // Along the horizontal arm and around it, away from the centre
        return (22..26).flatMap { x -> (28..32).map { y -> pixels[x, y].luminance() } }
    }

    @Test
    fun theReticleIsSeenOnWhitePaper() {
        assertThat(reticleOn(Color.White).min()).isLessThan(0.4f)
    }

    @Test
    fun theReticleIsSeenOnBlack() {
        assertThat(reticleOn(Color.Black).max()).isGreaterThan(0.4f)
    }
}
