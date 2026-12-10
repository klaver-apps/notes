package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.documentcrop.toPageColorMode
import com.klaver.notes.documentcrop.toPageQuad
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.rework.PageReworkContract
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.sync.AttachmentKind
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pages of a document worked again on the computer (sous-étape 19 of
 * `archive/document-scanning`, D10, D25): from their photo, by the same code as the phone, written
 * only if the page did not change meanwhile; their text kept and to read again by the phone.
 */
class DocumentReworksTest {
    private val data = MainTestData()
    private val storage = data.storage
    private val reworks = DocumentReworks(storage)
    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

    @After
    fun tearDown() {
        data.close()
    }

    private fun pages(id: String): List<NotePage> = storage.documents.pages(id)!!

    private fun size(name: String): Pair<Int, Int> {
        val image = decodeOriginal(storage.attachments.readBytes(AttachmentKind.IMAGE, name))
        return (image.width() to image.height()).also { image.release() }
    }

    private fun exists(name: String) = storage.attachments.exists(AttachmentKind.IMAGE, name)

    private fun rework(id: String, pageId: String, change: (PageSettings) -> PageSettings) =
        runBlocking {
            reworks.rework(id, pageId, change)
        }

    @Test
    fun aPageTurnedIsMadeAgainFromItsPhotoAndKeepsItsTextToReadAgain() {
        val before = pages(lease).first()
        assertFalse(before.needsText)
        val (width, height) = size(before.processed!!)

        val result = rework(lease, before.id) { it.copy(rotation = 90) }

        assertEquals(ReworkResult.DONE, result)
        val after = pages(lease).first()
        assertNotEquals(before.processed, after.processed)
        assertEquals(before.original, after.original)
        assertEquals(90, after.settings!!.rotation)
        assertEquals(SampleData.PAGE_LEASE_1, after.original!!.localName)
        // A new file, the photo turned; the former one deleted, the photo kept
        assertTrue(exists(after.processed!!))
        assertFalse(exists(before.processed!!))
        assertTrue(exists(after.original!!.localName))
        val (newWidth, newHeight) = size(after.processed!!)
        assertTrue("$newWidth × $newHeight after $width × $height", newWidth > newHeight)
        // The text stays (the search finds the page), to read again by the phone (D25)
        assertEquals(before.text, after.text)
        assertTrue(after.needsText)
        val found = storage.database.readBlocking { notes(NoteQuery(keyword = "garantie")) }
        assertTrue(found.any { it.id == lease })
        // Nothing left behind
        assertTrue(reworks.working.value.isEmpty())
    }

    @Test
    fun blackAndWhiteIsAPngAndAutomaticComesBack() {
        val page = pages(lease)[1]
        assertEquals(
            ReworkResult.DONE,
            rework(lease, page.id) { it.copy(colorMode = PageColorMode.BLACK_AND_WHITE) },
        )
        val bw = pages(lease)[1]
        assertTrue(bw.processed!!.endsWith(".png"))
        assertEquals(PageColorMode.BLACK_AND_WHITE, bw.settings!!.colorMode)
        assertEquals(ReworkResult.DONE, rework(lease, page.id) { it.copy(colorMode = null) })
        assertTrue(pages(lease)[1].processed!!.endsWith(".jpg"))
        // The same settings again: nothing to do
        assertEquals(ReworkResult.UNCHANGED, rework(lease, page.id) { it })
    }

    /**
     * The page the computer makes is the page of reference of `scan-core/src/fixtures/rework/`, to
     * the bit: the one the Pixel 7 makes within the tolerance of `PageReworkContract`
     * (`PageReworkDeviceTest`).
     */
    @Test
    fun theComputerMakesThePageOfReferenceWhichThePhoneMakesToo() {
        val digests =
            PageReworkContract.parseDigests(
                String(javaClass.getResourceAsStream("/rework/rework.digest")!!.readBytes())
            )
        for (name in listOf("img01-gray-180", "img01-bw-270", "img02-auto")) {
            val case = PageReworkContract.cases.single { it.name == name }
            val photo = javaClass.getResourceAsStream("/scan/${case.photo}")!!.readBytes()
            val id =
                document(photo, PageSettings(autoColorMode = case.autoColorMode?.toPageColorMode()))
            val page = pages(id).single()
            val result =
                rework(id, page.id) {
                    it.copy(
                        quad = case.quad?.toPageQuad(),
                        rotation = case.rotation,
                        colorMode = case.colorMode?.toPageColorMode(),
                    )
                }
            assertEquals(name, ReworkResult.DONE, result)
            val made =
                storage.attachments.readBytes(AttachmentKind.IMAGE, pages(id).single().processed!!)
            assertEquals(name, digests.getValue(name).sha256, PageReworkContract.sha256(made))
        }
    }

    /** A document of one photo [photo] with [settings], already processed (its photo as page). */
    private fun document(photo: ByteArray, settings: PageSettings): String {
        val original = AttachmentStore.newAttachmentName("jpg")
        storage.attachments.add(AttachmentKind.IMAGE, original, photo.inputStream())
        val processed = AttachmentStore.newAttachmentName("jpg")
        storage.attachments.add(AttachmentKind.IMAGE, processed, photo.inputStream())
        return storage.documents
            .create(
                Note(
                    type = NoteType.DOCUMENT,
                    title = "Référence",
                    timestamp = data.now,
                    modifiedTimestamp = data.now,
                    pages =
                        listOf(
                            NotePage(
                                id = "f".repeat(32),
                                original = NoteFile(original, "photo.jpg", "image/jpeg"),
                                processed = processed,
                                settings = settings,
                            )
                        ),
                )
            )
            .id
    }

    @Test
    fun aPageChangedMeanwhileIsMadeAgainFromThePageAsItIsNow() {
        val page = pages(lease).first()
        val before = imageFiles().size
        var calls = 0
        val result =
            rework(lease, page.id) { from ->
                calls++
                if (calls == 1) {
                    // The phone sends the page worked there meanwhile (its colour)
                    val other = AttachmentStore.newAttachmentName("jpg")
                    storage.attachments.add(
                        AttachmentKind.IMAGE,
                        other,
                        storage.attachments
                            .readBytes(AttachmentKind.IMAGE, page.processed!!)
                            .inputStream(),
                    )
                    storage.documents.replaceProcessed(
                        lease,
                        page.id,
                        other,
                        from.copy(colorMode = PageColorMode.GRAYSCALE),
                    )
                }
                from.copy(rotation = 180)
            }
        assertEquals(ReworkResult.DONE, result)
        assertEquals(2, calls)
        val after = pages(lease).first()
        // Both changes: the colour of the phone, the rotation of the computer
        assertEquals(PageColorMode.GRAYSCALE, after.settings!!.colorMode)
        assertEquals(180, after.settings!!.rotation)
        // Of the files made, only the page written is left: the one of the first attempt (made
        // from the page before the phone's) and the phone's (replaced since) are deleted
        assertEquals(before, imageFiles().size)
    }

    /** The encrypted image files of the data folder. */
    private fun imageFiles(): List<String> =
        java.io
            .File(storage.dataDir, AttachmentStore.FOLDER)
            .resolve("images")
            .list()
            .orEmpty()
            .toList()

    @Test
    fun whatCantBeWorkedAgainIsSaid() {
        // A page of an imported PDF (D4)
        val pdf = pages(insurance).first { it.kind == NotePageKind.PDF }
        assertEquals(ReworkResult.GONE, rework(insurance, pdf.id) { it.copy(rotation = 90) })
        // No such page
        assertEquals(ReworkResult.GONE, rework(lease, "0".repeat(32)) { it })
        // Its photo not received yet
        val page = pages(lease).first()
        storage.documents.add(
            lease,
            listOf(
                page.copy(
                    id = "a".repeat(32),
                    original = page.original!!.copy(localName = "missing.jpg"),
                    processed = page.processed,
                    text = null,
                )
            ),
        )
        assertEquals(
            ReworkResult.NO_ORIGINAL,
            rework(lease, "a".repeat(32)) { it.copy(rotation = 90) },
        )
        // A photo that waits for its processing on the phone
        storage.documents.add(
            lease,
            listOf(
                page.copy(
                    id = "b".repeat(32),
                    processed = null,
                    text = null,
                )
            ),
        )
        assertEquals(
            ReworkResult.PROCESSING,
            rework(lease, "b".repeat(32)) { it.copy(rotation = 90) },
        )
    }

    @Test
    fun detectFindsTheSheetOnThePhotoAndThePreviewsFollowTheSettings() = runBlocking {
        val page = pages(lease).first()
        val photo = reworks.openPhoto(page)
        assertNotNull(photo)
        photo!!.use {
            assertEquals(620 to 877, it.width to it.height)
            val quad = reworks.detect(it)
            assertNotNull(quad)
            // The sheet of the sample photo: a twelfth of the width of margin all around
            val margin = 1.0 / 12
            for (point in
                listOf(quad!!.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)) {
                val x = if (point.x < 0.5) margin else 1 - margin
                val y = if (point.y < 0.5) margin * 620 / 877 else 1 - margin * 620 / 877
                assertTrue("$point", abs(point.x - x) < 0.02 && abs(point.y - y) < 0.02)
            }
            val previews =
                reworks.previews(
                    it,
                    PageSettings(quad = quad, rotation = 90),
                    listOf(
                        null,
                        PageColorMode.COLOR,
                        PageColorMode.GRAYSCALE,
                        PageColorMode.BLACK_AND_WHITE,
                    ),
                )
            assertEquals(4, previews.size)
            previews.values.forEach { image -> assertTrue(image.width > image.height) }
        }
        // Closed: nothing more is made from it
        assertNull(reworks.detect(photo))
    }

    @Test
    fun aPhotoNotOnThisComputerCantBeOpened() = runBlocking {
        val page = pages(lease).first()
        assertNull(
            reworks.openPhoto(page.copy(original = page.original!!.copy(localName = "x.jpg")))
        )
    }

    @Test
    fun pagesAreMovedAndRemovedWithTheirFiles() = runBlocking {
        val (first, second) = pages(lease)
        assertTrue(reworks.move(lease, second.id, 0))
        assertEquals(listOf(second.id, first.id), pages(lease).map { it.id })
        assertTrue(reworks.remove(lease, first.id))
        assertEquals(listOf(second.id), pages(lease).map { it.id })
        assertFalse(exists(first.processed!!))
        assertFalse(exists(first.original!!.localName))
        assertFalse(storage.attachments.exists(AttachmentKind.FILE, first.text!!.file))
    }
}
