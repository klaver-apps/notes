package com.klaver.notes.shared.transport

import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A pairing waiting for the users: both devices show [code], the user compares them and answers on
 * each device ([accept] or [reject]). The devices are paired once both have accepted; each one then
 * keeps the key of the other ([PairedDeviceStore]).
 *
 * The same class on both devices. It is over ([result]) when both users have answered, when one
 * refuses, when the channel is cut, or after [TransportTimings.pairingMillis].
 *
 * @property peer the other device: the name it gave, and the key it proved to hold
 * @property code the six digits to compare, the same on both screens unless someone sits between
 *   the two devices
 */
class PairingSession
internal constructor(
    private val channel: ControlChannel,
    val peer: PeerDevice,
    val code: String,
    private val devices: PairedDeviceStore,
    private val timings: TransportTimings,
    /** The device to keep once paired ([peer], plus what this end knows about reaching it). */
    private val paired: () -> PairedDevice,
) {
    enum class Result {
        /** Both users accepted: the devices are paired. */
        PAIRED,

        /** The user of this device refused. */
        REJECTED_HERE,

        /** The user of the other device refused. */
        REJECTED_THERE,

        /** The channel was cut, or nobody answered in time. */
        FAILED,
    }

    private val lock = Any()
    private var acceptedHere: Boolean? = null
    private var acceptedThere: Boolean? = null
    private val done = CountDownLatch(1)
    private val listeners = CopyOnWriteArrayList<(Result) -> Unit>()

    /** `null` while the pairing is going on. */
    @Volatile
    var result: Result? = null
        private set

    /** Whether the user of this device has accepted and the other one is still awaited. */
    val isWaitingForPeer: Boolean
        get() = synchronized(lock) { result == null && acceptedHere == true }

    internal fun start() {
        channel.plain.soTimeout = timings.pairingMillis
        daemon("notes-sync-pairing") { readLoop() }
    }

    /** The user of this device says that the codes are the same. */
    fun accept() = answer(true)

    /** The user of this device refuses, or closes the question. */
    fun reject() = answer(false)

    private fun answer(accepted: Boolean) {
        val sent =
            synchronized(lock) {
                if (result != null || acceptedHere != null) return
                // The answer counts once it is on its way: the other thread must not conclude,
                // and close, between the decision and its sending
                try {
                    channel.send(PairConfirm(accepted))
                    acceptedHere = accepted
                    true
                } catch (_: IOException) {
                    false
                }
            }
        if (sent) evaluate() else finish(Result.FAILED)
    }

    /** Waits for the end of the pairing. */
    fun await(): Result {
        done.await()
        return checkNotNull(result)
    }

    /** Like [await], for at most [timeoutMillis]; `null` if the pairing is still going on. */
    fun await(timeoutMillis: Long): Result? =
        if (done.await(timeoutMillis, TimeUnit.MILLISECONDS)) result else null

    /** [listener] is called once with the result, at once if the pairing is already over. */
    fun onResult(listener: (Result) -> Unit) {
        listeners += listener
        val result = result
        if (result != null && listeners.remove(listener)) listener(result)
    }

    private fun readLoop() {
        try {
            while (result == null) {
                val message = channel.receive()
                if (message is PairConfirm) {
                    synchronized(lock) {
                        if (acceptedThere == null) acceptedThere = message.accepted
                    }
                    evaluate()
                }
            }
            // The answer of this device may still be on its way: let the other end read it
            channel.closeAfterDelivery(timings.closeMillis)
        } catch (_: IOException) {
            // The end of the channel is not a failure when both answers are known: the other
            // device concluded and closed first, while the thread that answered here was between
            // sending its answer and concluding (sous-étape 23: one device paired, the other
            // one "failed")
            finish(outcome() ?: Result.FAILED)
            channel.abort()
        }
    }

    /** What the answers known so far say, `null` while one that matters is missing. */
    private fun outcome(): Result? =
        synchronized(lock) {
            when {
                acceptedHere == false -> Result.REJECTED_HERE
                acceptedThere == false -> Result.REJECTED_THERE
                acceptedHere == true && acceptedThere == true -> Result.PAIRED
                else -> null
            }
        }

    private fun evaluate() {
        finish(outcome() ?: return)
    }

    private fun finish(outcome: Result) {
        var final = outcome
        synchronized(lock) {
            if (result != null) return
            if (outcome == Result.PAIRED) {
                try {
                    devices.save(paired())
                } catch (_: IOException) {
                    final = Result.FAILED
                }
            }
            result = final
        }
        // Listeners first (the server forgets the session there): whoever waits for the result
        // then finds the server free for another pairing
        try {
            listeners.forEach { if (listeners.remove(it)) it(final) }
        } finally {
            done.countDown()
        }
        // Wakes the reader if it waits for an answer that will not matter any more: it closes
        try {
            channel.plain.soTimeout = timings.closeMillis
            if (final != Result.PAIRED) channel.plain.shutdownOutput()
        } catch (_: IOException) {}
    }
}
