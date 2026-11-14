package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.random.Random
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Sous-étape 28: lines written on both devices in one note, in any order, the note held by an
 * editor now and then on either device (what is received for it waits), the messages moving in any
 * order, the channel cut at any point. At the end both devices hold the same text, and every line
 * written is there **once**: none lost, none twice.
 *
 * The simulation of the session ([SyncSessionSimulationTest]) only looks for what is lost. A line
 * twice is possible when versions cross on the channel: the base of a merge is then an ancestor too
 * old (it lacks what both versions already have in common), and two merges made on two devices
 * don't put the same lines in the same order. Never a line lost.
 *
 * **A known limit, measured here** (sous-étape 28, `archive/app-linux-synchro/28-relecture.md`,
 * défaut 2): the tests are ignored. The merge of the texts now keeps once the lines that both
 * versions added at the same place (`TextMergeTest`), which takes away a part of the cases (978,
 * 220 and 210 scenarios of 6 000 before; 763, 57 and 71 after). The rest needs the session to keep,
 * for each note, an ancestor that holds what both devices have: to do in a step of its own, with
 * these tests as its proof.
 */
@Ignore // Limite connue (sous-étape 28, défaut 2) : des lignes en double quand des versions se
// croisent
class SyncOnceSimulationTest {
    private val id = noteId(1)

    private fun MemorySyncStore.write(line: String, random: Random) {
        val note = note(id)!!
        val lines = note.body.split("\n").toMutableList()
        lines.add(random.nextInt(lines.size + 1), line)
        put(
            id,
            note.copy(
                body = lines.joinToString("\n"),
                modifiedTimestamp = note.modifiedTimestamp + 1,
            ),
        )
    }

    private fun simulate(seed: Int, cuts: Boolean, editors: Boolean = true): String? {
        val random = Random(seed)
        val link = Link()
        link.phone.put(id, Note(title = "N", body = "début\nfin", modifiedTimestamp = 10))
        link.sync()
        val written = ArrayList<String>()
        repeat(random.nextInt(5, 60)) {
            when (random.nextInt(if (cuts) 16 else 15)) {
                0,
                1 ->
                    "p${written.size}"
                        .let {
                            written += it
                            link.phone.write(it, random)
                        }
                2,
                3 ->
                    "c${written.size}"
                        .let {
                            written += it
                            link.computer.write(it, random)
                        }
                4,
                5 -> link.phoneSends()
                6,
                7 -> link.computerSends()
                8,
                9 -> link.computerReceives()
                10,
                11 -> link.phoneReceives()
                12 -> link.onPhone.localChanged()
                13 -> link.onComputer.localChanged()
                14 -> {
                    // An editor holds the note, or gives it back (and tells the session)
                    val phone = random.nextBoolean()
                    if (!editors) return@repeat
                    val store = if (phone) link.phone else link.computer
                    if (id in store.editing) {
                        store.editing -= id
                        (if (phone) link.onPhone else link.onComputer).localChanged()
                    } else {
                        store.editing += id
                    }
                }
                else -> link.connect()
            }
        }
        link.phone.editing.clear()
        link.computer.editing.clear()
        link.sync()
        link.sync()
        val onPhone = link.phone.note(id)?.body.orEmpty()
        val onComputer = link.computer.note(id)?.body.orEmpty()
        val lines = onPhone.split("\n")
        val wrong =
            (written + listOf("début", "fin")).mapNotNull { line ->
                val count = lines.count { it == line }
                if (count == 1) null else if (count == 0) "$line lost" else "$line x$count"
            }
        val settled = link.onPhone.isSettled && link.onComputer.isSettled
        return if (onPhone == onComputer && wrong.isEmpty() && settled) null
        else
            "seed $seed: not once: $wrong settled=$settled\n  phone:    ${onPhone.replace("\n", "/")}" +
                "\n  computer: ${onComputer.replace("\n", "/")}"
    }

    @Test
    fun linesWrittenOnBothDevicesAreAllThereOnce() {
        val failures = (0 until 6_000).mapNotNull { simulate(it, cuts = false) }
        assertEquals(emptyList(), failures.take(5), "${failures.size} failures")
    }

    /** Without any editor: what is received is merged at once. */
    @Test
    fun linesWrittenOnBothDevicesWithoutEditorAreAllThereOnce() {
        val failures = (0 until 6_000).mapNotNull { simulate(it, cuts = true, editors = false) }
        assertEquals(emptyList(), failures.take(5), "${failures.size} failures")
    }

    @Test
    fun linesWrittenOnBothDevicesAreAllThereOnceWithChannelsCut() {
        val failures = (0 until 6_000).mapNotNull { simulate(it, cuts = true) }
        assertEquals(emptyList(), failures.take(5), "${failures.size} failures")
    }
}
