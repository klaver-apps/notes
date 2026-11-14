package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Sous-étape 27: the note held by an editor on both devices (changes not saved yet on each side),
 * changed on both, then given back in any order while the messages move in any order: both changes
 * are kept on both devices. The engine in memory never loses one (3 000 orders); the scenario
 * `simultane` of `scripts/sync-e2e.sh` sometimes does on the Pixel 7 (see the notes of 27).
 */
class SyncBothHeldTest {
    @Test
    fun bothHeldThenReleasedInAnyOrderLoseNothing() {
        val failures = ArrayList<String>()
        for (seed in 0 until 3000) {
            val random = Random(seed)
            val link = Link()
            val id = noteId(1)
            link.phone.put(id, Note(title = "S", body = "milieu", modifiedTimestamp = 10))
            link.sync()
            link.phone.editing += id
            link.computer.editing += id
            link.phone.put(id, Note(title = "S", body = "milieu\nfin", modifiedTimestamp = 20))
            link.computer.put(id, Note(title = "S", body = "début\nmilieu", modifiedTimestamp = 11))
            var phoneHeld = true
            var computerHeld = true
            var steps = 0
            while ((phoneHeld || computerHeld) && steps < 200) {
                steps++
                when (random.nextInt(8)) {
                    0 -> link.onPhone.localChanged()
                    1 -> link.onComputer.localChanged()
                    2 -> link.phoneSends()
                    3 -> link.computerSends()
                    4 -> link.phoneReceives()
                    5 -> link.computerReceives()
                    6 ->
                        if (phoneHeld && random.nextInt(4) == 0) {
                            phoneHeld = false
                            link.phone.editing -= id
                            link.onPhone.localChanged()
                        }
                    7 ->
                        if (computerHeld && random.nextInt(4) == 0) {
                            computerHeld = false
                            link.computer.editing -= id
                            link.onComputer.localChanged()
                        }
                }
            }
            link.phone.editing -= id
            link.computer.editing -= id
            link.sync()
            link.sync()
            val p = link.phone.note(id)?.body
            val c = link.computer.note(id)?.body
            if (p != "début\nmilieu\nfin" || c != "début\nmilieu\nfin")
                failures +=
                    "seed $seed: phone=$p computer=$c settled=${link.onPhone.isSettled}/${link.onComputer.isSettled}"
        }
        assertEquals(emptyList<String>(), failures.take(10), "${failures.size} failures")
    }
}
