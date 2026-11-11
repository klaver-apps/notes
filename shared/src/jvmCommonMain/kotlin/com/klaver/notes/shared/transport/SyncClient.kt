package com.klaver.notes.shared.transport

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.PublicKey
import java.security.SecureRandom

/**
 * The end that reaches the other one (the phone): asks a device that listens to be paired, then
 * opens channels to it. Every call blocks: off the main thread.
 */
class SyncClient(
    private val local: LocalDevice,
    private val devices: PairedDeviceStore,
    private val timings: TransportTimings = TransportTimings(),
) {
    /**
     * Opens a channel to a paired device.
     *
     * @param address where it listens; by default where it was reached the last time
     * @throws WrongDeviceException if another device answers at this address
     * @throws RefusedException if the device turns this one away: it has forgotten it
     *   ([Refusal.UNPAIRED]), or the two apps have no version of the protocol in common
     *   ([Refusal.VERSION])
     * @throws IOException if the device can't be reached, or the channel is cut
     */
    fun connect(device: PairedDevice, address: InetSocketAddress? = null): SyncConnection {
        val target =
            address
                ?: device.host?.let { InetSocketAddress(it, device.port) }
                ?: throw IOException("No address known for ${device.name}")
        return open(target, device.key(), ChannelPurpose.CONNECT) { channel, hello, version ->
            val peer =
                PeerDevice(device.id, cleanDeviceName(hello.name), hello.kind, channel.peerKey)
            val reached = device.copy(name = peer.name, kind = peer.kind).at(target)
            if (reached != device && devices.get(device.id) != null) {
                try {
                    devices.save(reached)
                } catch (_: IOException) {
                    // Name and address are only a help for the next time
                }
            }
            SyncConnection(channel, peer, version, timings) {
                    // The other device has forgotten this one
                    try {
                        devices.remove(device.id)
                    } catch (_: IOException) {}
                }
                .also { it.start() }
        }
    }

    /**
     * Asks the device that listens at [address] to be paired, and returns once both devices have
     * the code to show: the pairing then waits for the users ([PairingSession]).
     *
     * @throws RefusedException if the device doesn't take requests now ([Refusal.PAIRING_CLOSED],
     *   [Refusal.BUSY]) or speaks no common version ([Refusal.VERSION])
     * @throws IOException if the device can't be reached, or isn't a device of Notes
     */
    fun pair(address: InetSocketAddress): PairingSession =
        open(address, null, ChannelPurpose.PAIR) { channel, hello, _ ->
            val ownKey = local.identity.publicKey
            val ownNonce = ByteArray(PairingCode.NONCE_BYTES).also(SecureRandom()::nextBytes)
            val commitment = PairingCode.commitment(ownNonce, ownKey, channel.peerKey)
            channel.send(PairCommit(commitment.toBase64()))
            val peerNonce = channel.expect<PairNonce>().nonce.fromBase64()
            channel.send(PairReveal(ownNonce.toBase64()))
            val code = PairingCode.code(ownKey, channel.peerKey, ownNonce, peerNonce)
            val peer =
                PeerDevice(
                    deviceIdOf(channel.peerKey),
                    cleanDeviceName(hello.name),
                    hello.kind,
                    channel.peerKey,
                )
            PairingSession(channel, peer, code, devices, timings) {
                    PairedDevice.of(peer.publicKey, peer.name, peer.kind).at(address)
                }
                .also { it.start() }
        }

    /**
     * Forgets a paired device, and tells it when it can be reached so that it forgets this one too
     * (otherwise it finds out the next time: it is turned away).
     */
    fun forget(device: PairedDevice, address: InetSocketAddress? = null) {
        try {
            connect(device, address).unpairAndClose()
        } catch (_: IOException) {
            // Not reachable now
        }
        devices.remove(device.id)
    }

    private fun <T> open(
        address: InetSocketAddress,
        expected: PublicKey?,
        purpose: ChannelPurpose,
        then: (ControlChannel, Hello, Int) -> T,
    ): T {
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            socket.connect(address, timings.connectMillis)
            socket.soTimeout = timings.handshakeMillis
            val (tls, peerKey) =
                TlsChannel.handshake(socket, local.identity, expected, server = false)
            val channel = ControlChannel(socket, tls, peerKey)
            channel.send(
                Hello(
                    version = SyncTransport.VERSION,
                    oldest = SyncTransport.OLDEST_VERSION,
                    name = local.name,
                    kind = local.kind,
                    purpose = purpose.name,
                )
            )
            val hello = channel.expect<Hello>()
            hello.refusalOrNull()?.let { throw RefusedException(it) }
            val version =
                SyncTransport.agreeOnVersion(hello.version, hello.oldest)
                    ?: throw RefusedException(Refusal.VERSION)
            return then(channel, hello, version)
        } catch (e: IOException) {
            socket.closeQuietly()
            throw e
        } catch (e: IllegalArgumentException) {
            // An address that can't be one (port out of range, unresolved name)
            socket.closeQuietly()
            throw IOException(e.message, e)
        }
    }

    private fun PairedDevice.at(address: InetSocketAddress): PairedDevice =
        copy(host = address.address?.hostAddress ?: address.hostString, port = address.port)
}
