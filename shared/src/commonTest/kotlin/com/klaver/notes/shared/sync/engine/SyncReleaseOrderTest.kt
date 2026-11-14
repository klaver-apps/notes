package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.random.Random
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Sous-étape 28: a note is given back by its editor while the session looks at what waits for it.
 * The editor of a device runs on another thread than its session: the note can be given back
 * between two looks of the session (`SyncStore.isEditing`), in the middle of the messages that wait
 * for it. The versions received for a note are still merged in the order they were sent: a later
 * version merged before an earlier one, the earlier one then looked like a change of the other
 * device and was written over the note, as received (never sent back). That is the loss seen rarely
 * in the scenario `simultane` of `scripts/sync-e2e.sh` on the Pixel 7 (sous-étape 27): the computer
 * held both changes, the phone had lost its own, and both said they were up to date.
 */
@Ignore // Relecture 28, défaut 1
class SyncReleaseOrderTest {

    /**
     * A device whose editor gives the note back right after the session saw it held: the next look
     * of the session, in the same pass, sees it free.
     */
    private class GivenBackMeanwhile(val device: MemorySyncStore) : SyncStore by device {
        /** How many looks from now the note is given back after (0: not armed). */
        var after = 0

        override fun isEditing(id: String): Boolean {
            val held = device.isEditing(id)
            if (held && after > 0 && --after == 0) device.editing -= id
            return held
        }
    }

    private class Devices {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent = false)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val racing = GivenBackMeanwhile(phone)
        val racingComputer = GivenBackMeanwhile(computer)
        val onPhone = SyncSession(racing, Link.PHONE, Link.COMPUTER, { 1_000L })
        val onComputer = SyncSession(racingComputer, Link.COMPUTER, Link.PHONE, { 1_000L })
        val toComputer = ArrayDeque<Outgoing>()
        val toPhone = ArrayDeque<Outgoing>()

        fun phoneSends(): Boolean = (onPhone.nextOutgoing()?.also(toComputer::addLast)) != null

        fun computerSends(): Boolean = (onComputer.nextOutgoing()?.also(toPhone::addLast)) != null

        fun phoneReceives(): Boolean {
            val outgoing = toPhone.removeFirstOrNull() ?: return false
            onPhone.receive(outgoing.text)
            return true
        }

        fun computerReceives(): Boolean {
            val outgoing = toComputer.removeFirstOrNull() ?: return false
            onComputer.receive(outgoing.text)
            return true
        }

        fun run() {
            while (true) {
                var moved = false
                while (phoneSends()) moved = true
                while (computerReceives()) moved = true
                while (computerSends()) moved = true
                while (phoneReceives()) moved = true
                if (!moved) return
            }
        }

        fun sync() {
            onPhone.localChanged()
            onComputer.localChanged()
            run()
        }
    }

    private val id = noteId(1)

    /** The note held on both devices and changed on both: each version waits on the other one. */
    private fun bothHeldAndChanged(): Devices {
        val devices = Devices()
        with(devices) {
            phone.put(id, Note(title = "S", body = "milieu", modifiedTimestamp = 10))
            sync()
            phone.editing += id
            computer.editing += id
            phone.put(id, Note(title = "S", body = "milieu\nfin", modifiedTimestamp = 20))
            computer.put(id, Note(title = "S", body = "début\nmilieu", modifiedTimestamp = 11))
            sync()
            assertEquals("milieu\nfin", phone.note(id)?.body)
            assertEquals("début\nmilieu", computer.note(id)?.body)
        }
        return devices
    }

    private fun Devices.assertBothChangesOnBoth(what: String = "") {
        sync()
        sync()
        assertEquals(
            "phone: début/milieu/fin, computer: début/milieu/fin",
            "phone: ${phone.note(id)?.body?.replace("\n", "/")}, " +
                "computer: ${computer.note(id)?.body?.replace("\n", "/")}",
            what,
        )
        assertEquals(true, onPhone.isSettled && onComputer.isSettled, "settled $what")
    }

    @Test
    fun aNoteGivenBackBetweenTwoMessagesThatWaitForItLosesNothing() {
        val devices = bothHeldAndChanged()
        with(devices) {
            // The computer gives the note back first: it merges the version of the phone, says
            // so, and sends the merged note. The phone still holds its note
            computer.editing -= id
            onComputer.localChanged()
            while (computerSends()) Unit
            // The acknowledgement, then the merged note: when it comes, the session of the phone
            // looks at the two messages that wait. The editor of the phone gives the note back
            // right after the first look
            while (toPhone.size > 1) phoneReceives()
            racing.after = 1
            phoneReceives()
            assertEquals(false, phone.isEditing(id), "the note was given back during the pass")
            // (what the editor tells the session once the note is given back)
            onPhone.localChanged()
            run()
            assertBothChangesOnBoth()
        }
    }

    @Test
    fun aNoteGivenBackBetweenTwoMessagesThatWaitForItOnTheComputerLosesNothing() {
        // The same the other way round: the phone gives the note back first, the editor of the
        // computer during the pass of its session
        val devices = bothHeldAndChanged()
        with(devices) {
            phone.editing -= id
            onPhone.localChanged()
            while (phoneSends()) Unit
            while (toComputer.size > 1) computerReceives()
            racingComputer.after = 1
            computerReceives()
            assertEquals(false, computer.isEditing(id), "the note was given back during the pass")
            onComputer.localChanged()
            run()
            assertBothChangesOnBoth()
        }
    }

    /**
     * Any order of the messages and of the two notes given back, each one at any look of its
     * session (the editor on its own thread).
     */
    @Test
    fun aNoteGivenBackAtAnyLookOfTheSessionLosesNothing() {
        val failures = ArrayList<String>()
        for (seed in 0 until 4_000) {
            val random = Random(seed)
            val devices = bothHeldAndChanged()
            with(devices) {
                // Several versions of the computer wait on the phone, as when the user goes on
                // writing there
                val more = random.nextInt(3)
                repeat(more) { number ->
                    computer.put(
                        id,
                        computer
                            .note(id)!!
                            .copy(
                                body = computer.note(id)!!.body + "\nplus$number",
                                modifiedTimestamp = 12L + number,
                            ),
                    )
                    onComputer.localChanged()
                    while (computerSends()) Unit
                    while (phoneReceives()) Unit
                }
                var steps = 0
                var computerHeld = true
                while ((phone.isEditing(id) || computerHeld) && steps < 300) {
                    steps++
                    when (random.nextInt(9)) {
                        0 -> onPhone.localChanged()
                        1 -> onComputer.localChanged()
                        2 -> phoneSends()
                        3 -> computerSends()
                        4 -> phoneReceives()
                        5 -> computerReceives()
                        // The editor of the phone gives the note back at one of the next looks
                        6 -> if (racing.after == 0) racing.after = random.nextInt(1, 5)
                        7 ->
                            if (computerHeld && random.nextInt(4) == 0) {
                                computerHeld = false
                                computer.editing -= id
                                onComputer.localChanged()
                            }
                        8 ->
                            if (!phone.isEditing(id)) onPhone.localChanged()
                            else if (random.nextInt(8) == 0) {
                                phone.editing -= id
                                onPhone.localChanged()
                            }
                    }
                }
                phone.editing -= id
                computer.editing -= id
                racing.after = 0
                sync()
                sync()
                val expected = (listOf("début", "milieu") + List(more) { "plus$it" } + "fin")
                val onPhoneNow = phone.note(id)?.body?.split("\n").orEmpty()
                val onComputerNow = computer.note(id)?.body?.split("\n").orEmpty()
                if (
                    onPhoneNow.sorted() != expected.sorted() ||
                        onComputerNow != onPhoneNow ||
                        !onPhone.isSettled ||
                        !onComputer.isSettled
                ) {
                    failures += "seed $seed: phone=$onPhoneNow computer=$onComputerNow"
                }
            }
        }
        assertEquals(emptyList(), failures.take(8), "${failures.size} failures")
    }
}
