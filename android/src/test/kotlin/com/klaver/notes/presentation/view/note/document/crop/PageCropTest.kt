package com.klaver.notes.presentation.view.note.document.crop

import com.klaver.notes.data.document.scan.Rotation
import com.klaver.notes.data.document.scan.toQuad
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import kotlin.math.abs
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.Test

/**
 * The crop of a page (sous-étape 11, design M3 B): the frame shown on the photo turned as the page,
 * kept on the photo as its pixels are; what "Apply" changes.
 */
class PageCropTest {

    /** The sheet on a photo in landscape, before rotation. */
    private val sheet =
        PageQuad(
            PagePoint(0.36, 0.08),
            PagePoint(0.68, 0.11),
            PagePoint(0.66, 0.92),
            PagePoint(0.33, 0.89),
        )

    private fun page(quad: PageQuad? = sheet, rotation: Int = 90) =
        NotePage(
            id = "page".padEnd(32, '0'),
            original = NoteFile("photo.jpg", "", "image/jpeg"),
            processed = "page.jpg",
            settings =
                PageSettings(
                    quad = quad,
                    rotation = rotation,
                    colorMode = PageColorMode.GRAYSCALE,
                    autoColorMode = PageColorMode.COLOR,
                ),
        )

    private fun Quad.points() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    private fun assertSameCorners(actual: Quad, expected: Quad) {
        expected.points().forEach { point ->
            assertThat(
                    actual.points().any { abs(it.x - point.x) < 1e-9 && abs(it.y - point.y) < 1e-9 }
                )
                .describedAs("$point in $actual")
                .isTrue()
        }
    }

    @Test
    fun theFrameIsShownOnThePhotoTurned() {
        // A quarter of a turn clockwise: the top left of the photo goes to the top right
        val shown = PageCrop.toShown(WHOLE_IMAGE, Rotation.R90)
        assertSameCorners(shown, WHOLE_IMAGE)

        val corner = Quad(Point(0.0, 0.0), Point(0.2, 0.0), Point(0.2, 0.1), Point(0.0, 0.1))
        val turned = PageCrop.toShown(corner, Rotation.R90)
        assertSameCorners(
            turned,
            Quad(Point(0.9, 0.0), Point(1.0, 0.0), Point(1.0, 0.2), Point(0.9, 0.2)),
        )
        // And back
        Rotation.entries.forEach { rotation ->
            assertSameCorners(
                PageCrop.toOriginal(PageCrop.toShown(sheet.toQuad(), rotation), rotation),
                sheet.toQuad(),
            )
        }
    }

    @Test
    fun nothingChangedNothingToApply() {
        val crop = PageCrop(page(), number = 3)

        assertSameCorners(crop.quad!!, sheet.toQuad())
        assertThat(crop.change()).isNull()
        // Turned all the way round
        repeat(4) { crop.rotate(clockwise = true) }
        assertThat(crop.change()).isNull()
    }

    @Test
    fun aTurnInTheCropTurnsTheFrameWithThePhoto() {
        val crop = PageCrop(page(rotation = 90), number = 1)

        crop.rotate(clockwise = false)

        val change = requireNotNull(crop.change())
        assertThat(change.rotation).isEqualTo(0)
        // The frame stays that of the sheet on the photo
        assertSameCorners(change.quad!!.toQuad(), sheet.toQuad())
    }

    @Test
    fun theWholeImageAndAFrameFound() {
        val crop = PageCrop(page(), number = 1)

        crop.wholeImage()
        val whole = requireNotNull(crop.change())
        assertSameCorners(whole.quad!!.toQuad(), WHOLE_IMAGE)
        assertThat(whole.rotation).isEqualTo(90)

        val found = Quad(Point(0.1, 0.1), Point(0.9, 0.12), Point(0.88, 0.9), Point(0.12, 0.88))
        crop.setQuad(found)
        assertSameCorners(crop.change()!!.quad!!.toQuad(), found)
    }

    @Test
    fun aPageWithoutAFrameStartsOnTheWholePhotoAndKeepsNoneIfOnlyTurned() {
        val crop = PageCrop(page(quad = null), number = 1)

        assertSameCorners(crop.quad!!, WHOLE_IMAGE)
        crop.rotate(clockwise = true)

        val change = requireNotNull(crop.change())
        // Still the photo as it is: no frame, no enhancement (`reworkPage`)
        assertThat(change.quad).isNull()
        assertThat(change.rotation).isEqualTo(180)
    }

    @Test
    fun aChangeKeepsTheOtherSettings() {
        val crop = PageCrop(page(), number = 1)
        crop.rotate(clockwise = true)

        val settings = crop.change()!!.applyTo(page().settings!!)

        assertThat(settings.rotation).isEqualTo(180)
        assertThat(settings.colorMode).isEqualTo(PageColorMode.GRAYSCALE)
        assertThat(settings.autoColorMode).isEqualTo(PageColorMode.COLOR)
        // The same frame: kept as it was, not turned back and forth
        assertThat(settings.quad).isEqualTo(sheet)
    }
}
