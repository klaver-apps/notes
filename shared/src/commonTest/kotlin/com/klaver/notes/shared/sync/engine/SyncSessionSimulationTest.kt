package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.merge.MergeOptions
import com.klaver.notes.shared.merge.TextConflictPolicy
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Two devices that change notes and labels while their sessions talk, message by message, in any
 * order: changes that cross on the channel, channels cut at any point, notes open in an editor,
 * files. Whatever the order, once they can talk to the end both hold the same notes and the same
 * labels, and no word typed on either is lost.
 */
class SyncSessionSimulationTest {

    private class User(val name: String, var store: MemorySyncStore) {
        var clock = 1_000L
        var created = 0

        /** A copy of the data of the device, and the step it was made at. */
        var copy: MemorySyncStore? = null
        var copiedAt = 0
    }

    private fun Note.text() = title + "\n" + body + "\n" + items.joinToString("\n") { it.body }

    private fun User.edit(
        random: Random,
        step: Int,
        tags: MutableMap<String, String>,
        deletions: Boolean,
    ) {
        clock += random.nextLong(1, 500)
        val tag = "$name$step"
        val ids = store.notes.keys.toList()
        if (ids.isEmpty() || random.nextInt(12) == 0) {
            val id = noteId(if (name == "p") 1_000 + created++ else 2_000 + created++)
            val note =
                if (random.nextBoolean())
                    Note(
                        title = "New $tag",
                        body = "first $tag",
                        timestamp = clock,
                        modifiedTimestamp = clock,
                    )
                else
                    Note(
                        type = NoteType.LIST,
                        title = "List $tag",
                        items = listOf(NoteItem("item $tag")),
                        timestamp = clock,
                        modifiedTimestamp = clock,
                    )
            store.put(id, note)
            tags[tag] = id
            return
        }
        val id = ids.random(random)
        val current = store.note(id) ?: return
        val changed: Note? =
            when (random.nextInt(if (deletions) 11 else 10)) {
                0 -> current.copy(pinned = !current.pinned)
                1 -> current.copy(color = listOf("DEFAULT", "#FAAFA9", "#FFCC80").random(random))
                2 -> current.copy(folder = NoteFolder.entries.random(random))
                3 -> {
                    val labels = store.labelTexts
                    if (labels.isEmpty()) current
                    else current.copy(labels = (current.labels + labels.random(random)).distinct())
                }
                4 -> current.copy(hidden = !current.hidden)
                5 -> {
                    val name = "$tag.jpg"
                    store.addAttachment(
                        AttachmentKind.IMAGE,
                        name,
                        ByteArray(random.nextInt(0, 3_000)) { (it + step).toByte() },
                    )
                    current.copy(
                        images = current.images + NoteFile(name),
                        modifiedTimestamp = clock,
                    )
                }
                6 ->
                    current.copy(title = current.title + " $tag", modifiedTimestamp = clock).also {
                        tags[tag] = id
                    }
                10 -> null
                else -> {
                    tags[tag] = id
                    if (current.type == NoteType.NOTE) {
                        val lines = current.body.split("\n").toMutableList()
                        if (random.nextBoolean())
                            lines.add(random.nextInt(lines.size + 1), "line $tag")
                        else {
                            val at = random.nextInt(lines.size)
                            lines[at] = lines[at] + " $tag"
                        }
                        current.copy(body = lines.joinToString("\n"), modifiedTimestamp = clock)
                    } else {
                        val items = current.items.toMutableList()
                        if (items.isEmpty() || random.nextBoolean()) {
                            items.add(random.nextInt(items.size + 1), NoteItem("item $tag"))
                        } else {
                            val at = random.nextInt(items.size)
                            items[at] =
                                items[at].copy(
                                    body = items[at].body + " $tag",
                                    checked = random.nextBoolean(),
                                )
                        }
                        current.copy(items = items, modifiedTimestamp = clock)
                    }
                }
            }
        if (changed == null) store.delete(id) else store.put(id, changed)
    }

    private fun User.editLabels(random: Random, step: Int) {
        val labels = store.labelTexts
        when {
            labels.isEmpty() || random.nextInt(3) == 0 ->
                store.addLabel(
                    labelId((if (name == "p") 1_000 else 2_000) + step),
                    "label-$name$step",
                )
            random.nextInt(4) == 0 -> store.deleteLabel(labels.random(random))
            else -> {
                val target = "renamed-$name$step"
                if (target !in labels) store.renameLabel(labels.random(random), target)
            }
        }
    }

    /**
     * @param copies whether a device may be put back as it was earlier (an older copy of its data:
     *   a backup of the system, a snapshot). What it wrote since the copy is gone, unless the other
     *   device got it; nothing else is lost
     * @param realPhone a phone without marks, as Notes Android was before its database 16: it keeps
     *   neither how far it sent nor how far it saw of the computer (`SyncPeerState.sentRevision`,
     *   `seenRevision`), the computer does. With [copies], what is then not seen is left out
     *   ([SyncKnownLimitsTest]): only the computer is put back, and no note is open in an editor of
     *   the phone
     */
    private fun simulate(
        seed: Int,
        deletions: Boolean,
        options: MergeOptions = MergeOptions(),
        copies: Boolean = false,
        realPhone: Boolean = false,
    ) {
        val random = Random(seed)
        val link =
            Link(
                phone = MemorySyncStore("phone-database-1", ::testFingerprint, !realPhone),
                options = options,
                limits = SyncLimits(notesPerBatch = 3, batchesInFlight = 2, fileChunkBytes = 700),
            )
        val phone = User("p", link.phone)
        val computer = User("c", link.computer)
        // The clocks disagree
        computer.clock = if (random.nextBoolean()) 900_000_000L else 1L
        link.phone.addLabel(labelId(1), "Work")
        link.phone.put(
            noteId(1),
            Note(
                title = "Trip",
                body = "Book the train\nPack the bags\nWater the plants",
                labels = listOf("Work"),
                timestamp = 5,
                modifiedTimestamp = 10,
            ),
        )
        link.phone.put(
            noteId(2),
            Note(
                type = NoteType.LIST,
                title = "Chores",
                items =
                    listOf(
                        NoteItem("Kitchen"),
                        NoteItem("Sink", isChild = true),
                        NoteItem("Garden"),
                    ),
                timestamp = 6,
                modifiedTimestamp = 11,
            ),
        )
        link.computer.put(
            noteId(3),
            Note(title = "Ideas", body = "One\nTwo", timestamp = 7, modifiedTimestamp = 12),
        )
        if (random.nextBoolean()) link.run()

        val tags = LinkedHashMap<String, String>()
        val goneFiles = HashSet<String>()
        repeat(random.nextInt(5, 60)) { step ->
            when (random.nextInt(if (copies) 26 else 24)) {
                24 -> {
                    val user = if (random.nextBoolean() && !realPhone) phone else computer
                    if (user.copy == null) {
                        user.copy = user.store.copy()
                        user.copiedAt = step
                    }
                }
                25 -> {
                    val user = if (random.nextBoolean() && !realPhone) phone else computer
                    val copy = user.copy
                    if (copy != null) {
                        link.putBack(user.store, copy)
                        user.store = copy
                        user.copy = null
                        // What the device wrote since is gone with it, unless it was sent
                        val gone = { tag: String ->
                            tag.startsWith(user.name) && tag.drop(1).toInt() >= user.copiedAt
                        }
                        tags.keys.removeAll(gone)
                        // And the files it added since, unless the other device got them
                        for (lost in 0..step) {
                            if (gone("${user.name}$lost")) goneFiles += "${user.name}$lost.jpg"
                        }
                    }
                }
                0,
                1,
                2 -> phone.edit(random, step, tags, deletions)
                3,
                4,
                5 -> computer.edit(random, step, tags, deletions)
                6 ->
                    if (random.nextBoolean()) phone.editLabels(random, step)
                    else computer.editLabels(random, step)
                7,
                8,
                9 -> link.phoneSends()
                10,
                11,
                12 -> link.computerSends()
                13,
                14,
                15 -> link.computerReceives()
                16,
                17,
                18 -> link.phoneReceives()
                19 -> link.onPhone.localChanged()
                20 -> link.onComputer.localChanged()
                21 -> link.connect()
                22 -> {
                    val onPhone = random.nextBoolean() && !(realPhone && copies)
                    val store = if (onPhone) link.phone else link.computer
                    if (store.editing.isEmpty())
                        store.notes.keys.randomOrNull(random)?.let { store.editing += it }
                    else store.editing.clear()
                }
                else -> link.run()
            }
        }
        link.phone.editing.clear()
        link.computer.editing.clear()
        if (random.nextBoolean()) link.connect()
        link.sync()

        try {
            link.assertSettled()
            link.assertSameNotes()
            if (!deletions) {
                for ((tag, id) in tags) {
                    val copies =
                        link.phone.notes
                            .filterKeys { it != id }
                            .values
                            .joinToString("\n") { it.text() }
                    val note = assertNotNull(link.phone.note(id), "note of '$tag' lost")
                    assertTrue(
                        Regex("\\b$tag\\b").containsMatchIn(note.text() + "\n" + copies),
                        "'$tag' lost in $id\n${note.text()}",
                    )
                }
            }
            // Every file a note names is on both devices
            for (store in listOf(link.phone, link.computer)) {
                for (note in store.notes.values) {
                    for (image in note.images) {
                        if (image.localName in goneFiles) continue
                        assertNotNull(
                            store.attachment(AttachmentKind.IMAGE, image.localName),
                            "file ${image.localName} missing",
                        )
                    }
                }
                assertEquals(
                    emptyList(),
                    store.pendingAttachments().filter { it.name !in goneFiles },
                )
            }
            // The base of each note is the note both hold
            for ((id, note) in link.phone.notes) {
                assertEquals(note, link.phone.shownBase(Link.COMPUTER, id), "base on the phone")
                assertEquals(note, link.computer.shownBase(Link.PHONE, id), "base on the computer")
            }
            // And they stay there: nothing more to say, now or in another session
            link.sent.clear()
            link.sync()
            link.connect()
            link.run()
            link.assertSettled()
            assertEquals(
                emptyList(),
                link.sent.filter {
                    // A file gone with an older copy put back is asked for at each session
                    "\"type\":\"changes\"" in it ||
                        ("\"type\":\"attachment" in it && goneFiles.isEmpty())
                },
            )
        } catch (e: AssertionError) {
            throw AssertionError("seed $seed: ${e.message}", e)
        }
    }

    @Test
    fun changesInAnyOrder() {
        repeat(5_000) { simulate(it, deletions = false) }
    }

    @Test
    fun changesAndDeletionsInAnyOrder() {
        repeat(5_000) { simulate(it, deletions = true) }
    }

    @Test
    fun olderCopiesOfTheDataPutBackInAnyOrder() {
        repeat(4_000) { simulate(it, deletions = false, copies = true) }
        repeat(2_000) { simulate(it, deletions = true, copies = true) }
    }

    /**
     * A phone that keeps neither mark (`SyncPeerState.sentRevision`, `seenRevision`), as Notes
     * Android before its database 16, or with a row just migrated: less than the computer of what
     * they exchanged.
     */
    @Test
    fun changesInAnyOrderWithAPhoneWithoutMarks() {
        repeat(2_000) { simulate(it, deletions = false, realPhone = true) }
        repeat(2_000) { simulate(it, deletions = true, realPhone = true) }
    }

    /**
     * Older copies of the data of the computer, with a phone without marks: seen whatever the
     * order, but for the two cases of [SyncKnownLimitsTest], left out here (120 000 scenarios were
     * run once without a failure, sous-étape 25). With its marks, as Notes Android keeps them since
     * its database 16, the phone is the device of [olderCopiesOfTheDataPutBackInAnyOrder].
     */
    @Test
    fun olderCopiesOfTheComputerPutBackWithAPhoneWithoutMarks() {
        repeat(4_000) { simulate(it, deletions = false, copies = true, realPhone = true) }
        repeat(2_000) { simulate(it, deletions = true, copies = true, realPhone = true) }
    }

    @Test
    fun conflictsKeptAsCopies() {
        val copies = MergeOptions(TextConflictPolicy.CONFLICT_COPY)
        repeat(2_500) { simulate(it, deletions = false, copies) }
        repeat(2_500) { simulate(it, deletions = true, copies) }
    }
}
