package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.merge.MergeOptions
import com.klaver.notes.shared.merge.hash128
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * A fingerprint for the tests in memory: not SHA-256, but 64 characters that follow the content.
 */
fun testFingerprint(content: ByteArray): String {
    val text = content.joinToString(",")
    return hash128(text) + hash128("again$text")
}

/**
 * Two devices in memory and what is on its way between them, as a channel would carry it: in order,
 * each way. The tests decide what moves when.
 */
class Link(
    phone: MemorySyncStore = MemorySyncStore("phone-database-1", ::testFingerprint),
    computer: MemorySyncStore = MemorySyncStore("computer-database-1", ::testFingerprint),
    private val options: MergeOptions = MergeOptions(),
    private val limits: SyncLimits = SyncLimits(),
) {
    var phone = phone
        private set

    var computer = computer
        private set

    var clock = 1_000L
    lateinit var onPhone: SyncSession
        private set

    lateinit var onComputer: SyncSession
        private set

    val toComputer = ArrayDeque<Outgoing>()
    val toPhone = ArrayDeque<Outgoing>()

    /** Every message sent, for the tests that count them. */
    val sent = ArrayList<String>()

    init {
        connect()
    }

    /** A new channel: what was on its way is lost, both devices start a new session. */
    fun connect() {
        if (::onPhone.isInitialized) {
            onPhone.close()
            onComputer.close()
        }
        toComputer.clear()
        toPhone.clear()
        onPhone = SyncSession(phone, PHONE, COMPUTER, { clock }, options, limits)
        onComputer = SyncSession(computer, COMPUTER, PHONE, { clock }, options, limits)
    }

    /**
     * An older copy of the data of a device ([MemorySyncStore.copy]) is put back in place of
     * [current]: the channel is cut, the device goes on from what it held then.
     */
    fun putBack(current: MemorySyncStore, copy: MemorySyncStore) {
        if (current === phone) phone = copy else computer = copy
        connect()
    }

    /** The phone writes its next message on the channel; `false` if it has nothing to say. */
    fun phoneSends(): Boolean = send(onPhone, toComputer)

    fun computerSends(): Boolean = send(onComputer, toPhone)

    private fun send(session: SyncSession, queue: ArrayDeque<Outgoing>): Boolean {
        val outgoing = session.nextOutgoing() ?: return false
        queue.addLast(outgoing)
        sent += outgoing.text
        return true
    }

    /** The computer reads the next message of the phone; `false` if none is on its way. */
    fun computerReceives(): Boolean = deliver(toComputer, onComputer)

    fun phoneReceives(): Boolean = deliver(toPhone, onPhone)

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

    /** Lets the two devices talk until neither has anything to say. */
    fun run(maxSteps: Int = 20_000) {
        var steps = 0
        while (true) {
            var moved = false
            while (phoneSends()) moved = true
            while (computerReceives()) moved = true
            while (computerSends()) moved = true
            while (phoneReceives()) moved = true
            if (!moved) return
            if (++steps > maxSteps) fail("The devices never stop talking")
        }
    }

    /**
     * Lets the two devices talk until neither has anything to say, as on a real network where the
     * messages cross: both say all they have to say, then each one reads what the other one said.
     * ([run] lets one device answer everything before the other one says anything: no message of
     * the two ever crosses another one.)
     */
    fun runCrossing(maxSteps: Int = 20_000) {
        var steps = 0
        while (true) {
            var moved = false
            while (phoneSends()) moved = true
            while (computerSends()) moved = true
            while (computerReceives()) moved = true
            while (phoneReceives()) moved = true
            if (!moved) return
            if (++steps > maxSteps) fail("The devices never stop talking")
        }
    }

    /**
     * Both devices say something changed on them, then talk until they are done.
     *
     * @param crossing with [runCrossing] rather than [run]
     */
    fun sync(crossing: Boolean = false) {
        onPhone.localChanged()
        onComputer.localChanged()
        if (crossing) runCrossing() else run()
    }

    fun assertSettled() {
        assertNull(onPhone.failure)
        assertNull(onComputer.failure)
        assertTrue(onPhone.isSettled, "the phone is not settled")
        assertTrue(onComputer.isSettled, "the computer is not settled")
    }

    fun assertSameNotes() {
        val different =
            (phone.notes.keys + computer.notes.keys).filter { phone.note(it) != computer.note(it) }
        if (different.isNotEmpty()) {
            fail(
                "The devices don't hold the same notes: " +
                    different.joinToString("\n") {
                        "$it\n  phone:    ${phone.note(it)}\n  computer: ${computer.note(it)}"
                    }
            )
        }
        assertEquals(phone.labels().labels, computer.labels().labels, "and the same labels")
    }

    companion object {
        const val PHONE = "phone000000000000000000000000001"
        const val COMPUTER = "computer000000000000000000000002"
    }
}

fun noteId(number: Int): String = "note" + number.toString().padStart(28, '0')

fun labelId(number: Int): String = "label" + number.toString().padStart(27, '0')

/** The base kept for [id] with [peer], its labels named as the device names them now. */
fun MemorySyncStore.shownBase(peer: String, id: String) =
    base(peer, id)?.let { LabelNames(labels().labels).untagged(it) }
