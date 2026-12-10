package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * C1 of 21f of `archive/document-scanning`: "the sync doesn't give enough information, I just have
 * 'Synchronising... File: 0%'; a global progress bar on the 2 devices would be good". Each device
 * counts what the two exchange both ways (notes, files, bytes), the same on both
 * ([SyncSession.amount]).
 */
class SyncAmountTest {

    /** What each device shows after each message, the oldest first. */
    private class Watched(val phone: List<SyncAmount>, val computer: List<SyncAmount>)

    /** As [Link.run], one message at a time, looking at both devices after each one. */
    private fun Link.runWatching(): Watched {
        val phone = ArrayList<SyncAmount>()
        val computer = ArrayList<SyncAmount>()
        fun look() {
            phone += onPhone.amount
            computer += onComputer.amount
        }
        var steps = 0
        while (true) {
            var moved = false
            if (phoneSends()) moved = true.also { look() }
            if (computerReceives()) moved = true.also { look() }
            if (computerSends()) moved = true.also { look() }
            if (phoneReceives()) moved = true.also { look() }
            if (!moved) return Watched(phone, computer)
            check(++steps < 50_000) { "The devices never stop talking" }
        }
    }

    private fun assertMovesForward(amounts: List<SyncAmount>, device: String) {
        for ((before, after) in amounts.zipWithNext()) {
            // (counted from zero again once both devices are up to date)
            if (after.isEmpty) continue
            assertTrue(after.done >= before.done, "$device: $before then $after")
            assertTrue(after.bytesDone >= before.bytesDone, "$device: $before then $after")
            assertTrue(after.done <= after.total, "$device: $after")
            assertTrue(after.bytesDone <= after.bytesTotal, "$device: $after")
        }
    }

    @Test
    fun bothDevicesCountTheNotesAndTheFilesExchangedBothWays() {
        val link = Link(limits = SyncLimits(fileChunkBytes = 1_000))
        for (number in 1..3) link.phone.put(noteId(number), Note(title = "Phone $number"))
        link.computer.put(noteId(4), Note(title = "Computer"))
        val photo = ByteArray(10_000) { (it * 7).toByte() }
        link.computer.addAttachment(AttachmentKind.IMAGE, "photo.jpg", photo)
        link.computer.put(noteId(5), Note(title = "Scan", images = listOf(NoteFile("photo.jpg"))))

        val watched = link.runWatching()

        link.assertSettled()
        // 3 notes one way, 2 notes and 1 file the other way: the same on both devices
        assertEquals(6, watched.phone.maxOf { it.total }, "${watched.phone}")
        assertEquals(6, watched.computer.maxOf { it.total }, "${watched.computer}")
        assertEquals(10_000L, watched.phone.maxOf { it.bytesTotal })
        assertEquals(10_000L, watched.computer.maxOf { it.bytesTotal })
        // Everything was seen done before they were up to date
        assertTrue(watched.phone.any { it.done == 6 && it.bytesDone == 10_000L })
        assertTrue(watched.computer.any { it.done == 6 && it.bytesDone == 10_000L })
        // The file moves the bar as it comes, piece by piece
        val pieces = watched.phone.map { it.bytesDone }.filter { it in 1..9_999 }.distinct()
        assertTrue(pieces.size >= 5, "$pieces")
        assertMovesForward(watched.phone, "phone")
        assertMovesForward(watched.computer, "computer")
        // Up to date: nothing left to show
        assertTrue(link.onPhone.amount.isEmpty, "${link.onPhone.amount}")
        assertTrue(link.onComputer.amount.isEmpty, "${link.onComputer.amount}")
    }

    @Test
    fun theReceiverKnowsFromTheFirstMessageHowManyNotesFollow() {
        // Many more notes than the messages in flight take
        val link = Link(limits = SyncLimits(notesPerBatch = 5, batchesInFlight = 1))
        for (number in 1..30) link.phone.put(noteId(number), Note(title = "Note $number"))
        var computerFirst: SyncAmount? = null
        var phoneFirst: SyncAmount? = null
        var steps = 0
        while (computerFirst == null) {
            check(++steps < 1_000)
            if (link.phoneSends()) {
                if (phoneFirst == null && !link.onPhone.amount.isEmpty) {
                    phoneFirst = link.onPhone.amount
                }
            }
            link.computerReceives()
            if (!link.onComputer.amount.isEmpty) computerFirst = link.onComputer.amount
            link.computerSends()
            link.phoneReceives()
        }
        // The first message has 5 notes, and says 25 follow
        assertEquals(30, phoneFirst?.total, "$phoneFirst")
        assertEquals(30, computerFirst.total, "$computerFirst")

        val watched = link.runWatching()

        link.assertSettled()
        assertEquals(30, link.computer.notes.size)
        assertEquals(30, watched.computer.maxOf { it.total })
        assertEquals(30, watched.phone.maxOf { it.total })
        assertMovesForward(watched.computer, "computer")
    }

    @Test
    fun theDeviceThatSendsTheFilesKnowsThoseToCome() {
        val link = Link(limits = SyncLimits(fileChunkBytes = 1_000))
        val names = listOf("one.jpg", "two.jpg", "three.jpg")
        for ((index, name) in names.withIndex()) {
            link.computer.addAttachment(
                AttachmentKind.IMAGE,
                name,
                ByteArray(5_000) { (it + index).toByte() },
            )
        }
        link.computer.put(noteId(1), Note(title = "Scans", images = names.map(::NoteFile)))

        val watched = link.runWatching()

        link.assertSettled()
        // 1 note, 3 files of 5 000 bytes: told by the first request of the phone
        val sending = watched.computer.filter { it.bytesTotal > 0 }
        assertEquals(4, sending.first().total, "$sending")
        assertEquals(15_000L, sending.first().bytesTotal, "$sending")
        assertEquals(4, watched.phone.maxOf { it.total })
        assertEquals(15_000L, watched.phone.maxOf { it.bytesTotal })
        assertMovesForward(watched.computer, "computer")
        assertMovesForward(watched.phone, "phone")
    }

    @Test
    fun withAnAppOfBeforeWhatCameIsStillCounted() {
        // The phone as an app of the format 3: it tells nothing of what follows
        val link = Link(limits = SyncLimits(notesPerBatch = 5, batchesInFlight = 1))
        for (number in 1..12) link.phone.put(noteId(number), Note(title = "Note $number"))
        val computer = ArrayList<SyncAmount>()
        var steps = 0
        while (true) {
            var moved = false
            while (link.phoneSends()) {
                moved = true
                val sent = link.toComputer.removeLast()
                link.toComputer.addLast(Outgoing(asFormat3(sent.text), sent.bytes))
            }
            while (link.computerReceives()) {
                moved = true
                computer += link.onComputer.amount
            }
            while (link.computerSends()) moved = true
            while (link.phoneReceives()) moved = true
            if (!moved) break
            check(++steps < 1_000)
        }

        link.assertSettled()
        assertEquals(12, link.computer.notes.size)
        assertMovesForward(computer, "computer")
        // Never more than there was
        assertTrue(computer.all { it.total <= 12 }, "$computer")
    }

    /** [text] as an app of the format 3 writes it: without what the format 4 tells. */
    private fun asFormat3(text: String): String {
        val content = SyncFormat.json.parseToJsonElement(text).jsonObject
        val kept =
            content.filterKeys { it !in setOf("left", "size", "more", "moreBytes") }.toMutableMap()
        kept["format"] = JsonPrimitive(3)
        // ("more" of a message of notes is of the format 3: kept)
        if (content["type"] == JsonPrimitive("changes")) content["more"]?.let { kept["more"] = it }
        return JsonObject(kept).toString()
    }
}
