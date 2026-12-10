package com.klaver.notes.scancore

import com.klaver.notes.scancore.rework.PageReworkContract
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.BeforeClass
import org.junit.Test
import org.opencv.imgcodecs.Imgcodecs

/**
 * The pages of reference of the computer (sous-étape 19 of `archive/document-scanning`), which the
 * phone compares with its own (`PageReworkDeviceTest`): made again here, they are the same to the
 * bit. `NOTES_RECORD_FIXTURES=1` records them again (after a change of `reworkPage` or of the
 * cases), in `scan-core/src/fixtures/rework/`.
 */
class PageReworkFixturesTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun load() {
            OpenCvTestLibrary.load()
        }
    }

    private fun resource(path: String): ByteArray? =
        javaClass.getResourceAsStream("/$path")?.use { it.readBytes() }

    @Test
    fun thePagesOfReferenceAreThePagesTheComputerMakes() {
        val record = System.getenv("NOTES_RECORD_FIXTURES") == "1"
        val made =
            PageReworkContract.cases.associate { case ->
                case.name to PageReworkContract.make(case, resource("scan/${case.photo}")!!)
            }
        if (record) {
            val folder = File(System.getenv("NOTES_FIXTURES_DIR")!!, "rework").apply { mkdirs() }
            val digests = made.map { (name, page) ->
                val thumbnail = PageReworkContract.thumbnail(page.bytes)
                check(Imgcodecs.imwrite(File(folder, "$name.png").path, thumbnail))
                thumbnail.release()
                PageReworkContract.Digest.of(name, page)
            }
            File(folder, "rework.digest").writeText(digests.joinToString("\n", postfix = "\n"))
            return
        }
        val digests = PageReworkContract.parseDigests(String(resource("rework/rework.digest")!!))
        assertThat(digests.keys).containsExactlyInAnyOrderElementsOf(made.keys)
        for ((name, page) in made) {
            assertThat(PageReworkContract.Digest.of(name, page))
                .describedAs(name)
                .isEqualTo(digests[name])
            val expected =
                Imgcodecs.imdecode(
                    org.opencv.core.MatOfByte(*resource("rework/$name.png")!!),
                    Imgcodecs.IMREAD_COLOR,
                )
            val thumbnail = PageReworkContract.thumbnail(page.bytes)
            val difference = PageReworkContract.difference(expected, thumbnail)
            assertThat(difference.mean).describedAs(name).isLessThan(0.01)
        }
    }

    @Test
    fun theToleranceTellsAColourChangedOrAPageCutElsewhere() {
        // What the tolerance must not let through: another colour mode, another frame
        val photo = resource("scan/fairscan-img01.jpg")!!
        val cases = PageReworkContract.cases.associateBy { it.name }
        val auto = PageReworkContract.make(cases.getValue("img01-auto"), photo)
        val color =
            PageReworkContract.make(
                cases
                    .getValue("img01-auto")
                    .copy(colorMode = org.fairscan.imageprocessing.ColorMode.BLACK_AND_WHITE),
                photo,
            )
        val whole = PageReworkContract.make(cases.getValue("img01-whole"), photo)
        val autoThumb = PageReworkContract.thumbnail(auto.bytes)
        assertThat(
                PageReworkContract.difference(
                        autoThumb,
                        PageReworkContract.thumbnail(color.bytes),
                    )
                    .withinTolerance
            )
            .isFalse()
        assertThat(
                PageReworkContract.difference(
                        autoThumb,
                        PageReworkContract.thumbnail(whole.bytes),
                    )
                    .withinTolerance
            )
            .isFalse()
    }
}
