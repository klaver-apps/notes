package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two devices that change a note and exchange it in any order, as the engine of the synchronisation
 * is meant to use [mergeNote]: each keeps the base that [NoteMerge.base] gives, and takes as base
 * the version it sent once the other one says it has it. Whatever the order, both end with the same
 * note and nothing written on either is lost.
 */
class SyncSimulationTest {

    private val id = "0123456789abcdef0123456789abcdef"

    private class Device(val name: String) {
        var note: Note? = null
        var deleted = false
        var base: Note? = null
        var clock = 1_000L
        val copies = HashMap<String, Note>()
    }

    /**
     * [from] sends what it has to [to], which merges and answers.
     *
     * @param acknowledged whether the answer reaches [from] (a connection can be lost before)
     */
    private fun deliver(from: Device, to: Device, acknowledged: Boolean = true) {
        val sent = from.note
        if (sent == null && !from.deleted) return
        val merge = mergeNote(id, to.base, to.note, to.deleted, sent, options)
        when (merge.local) {
            MergeAction.WRITE -> {
                to.note = merge.note
                to.deleted = false
            }
            MergeAction.DELETE -> {
                to.note = null
                to.deleted = true
            }
            MergeAction.NONE -> {}
        }
        assertEquals(merge.note, to.note)
        to.base = merge.base
        merge.copies.forEach { to.copies[it.id] = it.note }
        if (merge.conflicts.isNotEmpty()) conflicts++
        // The other device has the version sent, merged or not: the base of the sender
        if (acknowledged) from.base = sent
    }

    /** How many merges kept two versions of the same words. */
    private var conflicts = 0

    private var options = MergeOptions()

    private fun settle(a: Device, b: Device) {
        repeat(3) {
            deliver(a, b)
            deliver(b, a)
        }
        assertEquals(a.note, b.note, "both devices end with the same note")
        // And they stay there
        val before = a.note
        deliver(a, b)
        deliver(b, a)
        assertEquals(before, a.note)
        assertEquals(before, b.note)
    }

    private fun Device.edit(
        random: Random,
        tags: MutableList<String>,
        step: Int,
        deletions: Boolean,
    ) {
        val current = note
        if (current == null) return
        clock += random.nextLong(1, 500)
        val tag = "$name$step"
        val changed =
            when (random.nextInt(if (deletions) 9 else 8)) {
                0 -> current.copy(pinned = !current.pinned)
                1 -> current.copy(color = listOf("DEFAULT", "#FAAFA9", "#FFCC80").random(random))
                2 -> current.copy(folder = NoteFolder.entries.random(random))
                3 -> current.copy(labels = (current.labels + tag).takeLast(3))
                4 ->
                    current.copy(
                        images = current.images + NoteFile("$tag.jpg"),
                        modifiedTimestamp = clock,
                    )
                5 ->
                    current.copy(title = current.title + " $tag", modifiedTimestamp = clock).also {
                        tags.add(tag)
                    }
                8 -> null
                else -> {
                    tags.add(tag)
                    if (current.type == NoteType.NOTE) {
                        val lines = current.body.split("\n").toMutableList()
                        if (random.nextBoolean()) {
                            lines.add(random.nextInt(lines.size + 1), "line $tag")
                        } else {
                            val at = random.nextInt(lines.size)
                            lines[at] = lines[at] + " $tag"
                        }
                        current.copy(body = lines.joinToString("\n"), modifiedTimestamp = clock)
                    } else {
                        val items = current.items.toMutableList()
                        when {
                            items.isEmpty() || random.nextInt(3) == 0 ->
                                items.add(
                                    random.nextInt(items.size + 1),
                                    NoteItem("item $tag", isChild = random.nextBoolean()),
                                )
                            random.nextBoolean() -> {
                                val at = random.nextInt(items.size)
                                items[at] =
                                    items[at].copy(
                                        body = items[at].body + " $tag",
                                        checked = random.nextBoolean(),
                                    )
                            }
                            else -> {
                                val moved = items.removeAt(random.nextInt(items.size))
                                items.add(
                                    random.nextInt(items.size + 1),
                                    moved.copy(body = moved.body + " $tag"),
                                )
                            }
                        }
                        current.copy(items = items, modifiedTimestamp = clock)
                    }
                }
            }
        if (changed == null) {
            note = null
            deleted = true
        } else {
            note = changed.canonical()
        }
    }

    private fun Note.text() = title + "\n" + body + "\n" + items.joinToString("\n") { it.body }

    private fun simulate(seed: Int, start: Note, deletions: Boolean, lostAnswers: Boolean) {
        val random = Random(seed)
        conflicts = 0
        val phone = Device("p")
        val pc = Device("c")
        // The clocks disagree
        pc.clock = if (random.nextBoolean()) 900_000_000L else 1L
        phone.note = start
        deliver(phone, pc)
        assertEquals(start, pc.note)
        val tags = ArrayList<String>()
        repeat(random.nextInt(1, 30)) { step ->
            when (random.nextInt(5)) {
                0 -> deliver(phone, pc, acknowledged = !lostAnswers || random.nextInt(3) > 0)
                1 -> deliver(pc, phone, acknowledged = !lostAnswers || random.nextInt(3) > 0)
                2 -> phone.edit(random, tags, step, deletions)
                else -> pc.edit(random, tags, step, deletions)
            }
        }
        settle(phone, pc)
        if (!deletions) {
            // (with conflict copies, what the note doesn't keep is in a copy)
            val copies = (phone.copies.values + pc.copies.values).joinToString("\n") { it.text() }
            val text = phone.note!!.text()
            for (tag in tags) {
                assertTrue(
                    Regex("\\b$tag\\b").containsMatchIn(text + "\n" + copies),
                    "seed $seed: '$tag' lost in\n$text",
                )
            }
            // Each word typed once is there once, unless both devices rewrote the same words:
            // then both versions are there, with the words they share
            val content = phone.note!!.text()
            for (tag in tags.takeIf { conflicts == 0 }.orEmpty()) {
                assertTrue(
                    Regex("\\b$tag\\b").findAll(content).count() <= 1,
                    "seed $seed: '$tag' twice in\n$content",
                )
            }
        }
    }

    private val textNote =
        Note(
            title = "Trip",
            body = "Book the train\nPack the bags\nWater the plants",
            timestamp = 5,
            modifiedTimestamp = 10,
        )

    private val listNote =
        Note(
            type = NoteType.LIST,
            title = "Chores",
            timestamp = 5,
            modifiedTimestamp = 10,
            items =
                listOf(
                    NoteItem("Kitchen"),
                    NoteItem("Sink", isChild = true),
                    NoteItem("Oven", isChild = true),
                    NoteItem("Garden"),
                    NoteItem("Lawn", isChild = true),
                    NoteItem("Garage"),
                ),
        )

    @Test
    fun textChangedOnBothDevicesInAnyOrder() {
        repeat(8000) { simulate(it, textNote, deletions = false, lostAnswers = false) }
    }

    @Test
    fun listChangedOnBothDevicesInAnyOrder() {
        repeat(8000) { simulate(it, listNote, deletions = false, lostAnswers = false) }
    }

    @Test
    fun answersLostOnTheWay() {
        repeat(8000) { simulate(it, textNote, deletions = false, lostAnswers = true) }
        repeat(8000) { simulate(it, listNote, deletions = false, lostAnswers = true) }
    }

    @Test
    fun conflictsKeptAsCopies() {
        options = MergeOptions(TextConflictPolicy.CONFLICT_COPY)
        repeat(4000) { simulate(it, textNote, deletions = false, lostAnswers = false) }
        repeat(4000) { simulate(it, listNote, deletions = false, lostAnswers = true) }
    }

    @Test
    fun changesAndDeletionsInAnyOrder() {
        repeat(8000) { simulate(it, textNote, deletions = true, lostAnswers = false) }
        repeat(8000) { simulate(it, listNote, deletions = true, lostAnswers = true) }
    }
}
