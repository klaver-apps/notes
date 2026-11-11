package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.shared.transport.ServiceAdvert
import com.klaver.notes.shared.transport.SyncTransport
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.net.StandardProtocolFamily
import java.net.StandardSocketOptions
import java.nio.ByteBuffer
import java.nio.channels.ClosedSelectorException
import java.nio.channels.DatagramChannel
import java.nio.channels.MembershipKey
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * The records that announce this device, and the decision to answer a query: everything of the
 * responder that doesn't touch the network.
 *
 * The service instance is named after the identity of the device and its host after the start of
 * it: both are unique, so there is no name to defend against another device, and nothing collides
 * with the name the system (Avahi) announces for this computer.
 */
internal class MdnsService(private val advert: ServiceAdvert, private val port: Int) {
    val serviceName = "${SyncTransport.SERVICE_TYPE}.$DOMAIN"
    val instanceName = "${advert.id}.$serviceName"
    val hostName = "notes-${advert.id.take(HOST_ID_LENGTH)}.$DOMAIN"

    /** Everything about the service, as seen from the network where this device is [address]. */
    fun records(address: Inet4Address, ttl: Int = TTL_SECONDS): List<DnsRecord> =
        listOf(
            DnsMessage.ptr(serviceName, instanceName, ttl),
            DnsMessage.srv(instanceName, port, hostName, ttl),
            DnsMessage.txt(instanceName, advert.toAttributes(), ttl),
            DnsMessage.a(hostName, address.address, ttl),
        )

    /** The announcement sent without being asked; with [ttl] 0, the farewell. */
    fun announcement(address: Inet4Address, ttl: Int = TTL_SECONDS) =
        DnsMessage(isResponse = true, answers = records(address, ttl))

    /**
     * The answer to [query], or `null` when it asks nothing about this service or already knows the
     * answer. One answer tells everything (the service, where it listens, what it says about
     * itself), so that the device that asks needs no second question.
     *
     * @param legacy the query comes from a simple resolver (not from port 5353): the answer goes to
     *   it alone, repeats its question and must not be kept long
     */
    fun answer(query: DnsMessage, address: Inet4Address, legacy: Boolean = false): DnsMessage? {
        if (query.isResponse) return null
        val asked =
            query.questions.filter {
                it.klass == DnsMessage.CLASS_IN || it.klass == DnsMessage.CLASS_ANY
            }
        val aboutService = asked.any { question ->
            when (question.name) {
                serviceName -> question.type.isOneOf(DnsMessage.TYPE_PTR) && !query.knows()
                instanceName -> question.type.isOneOf(DnsMessage.TYPE_SRV, DnsMessage.TYPE_TXT)
                hostName -> question.type.isOneOf(DnsMessage.TYPE_A)
                else -> false
            }
        }
        val aboutTypes = asked.any {
            it.name == SERVICE_TYPES_NAME && it.type.isOneOf(DnsMessage.TYPE_PTR)
        }
        if (!aboutService && !aboutTypes) return null
        val ttl = if (legacy) LEGACY_TTL_SECONDS else TTL_SECONDS
        val answers = ArrayList<DnsRecord>()
        if (aboutTypes) answers += DnsMessage.ptr(SERVICE_TYPES_NAME, serviceName, ttl)
        if (aboutService) answers += records(address, ttl)
        return DnsMessage(
            id = if (legacy) query.id else 0,
            isResponse = true,
            questions = if (legacy) query.questions else emptyList(),
            answers = answers,
        )
    }

    private fun Int.isOneOf(vararg types: Int) = this == DnsMessage.TYPE_ANY || this in types

    /** Whether the sender of the query says it already has the service, for long enough. */
    private fun DnsMessage.knows(): Boolean {
        val target = DnsMessage.encodeName(instanceName)
        return answers.any {
            it.type == DnsMessage.TYPE_PTR &&
                it.name == serviceName &&
                it.ttl > TTL_SECONDS / 2 &&
                it.data.contentEquals(target)
        }
    }

    companion object {
        const val DOMAIN = "local"
        const val SERVICE_TYPES_NAME = "_services._dns-sd._udp.$DOMAIN"

        /**
         * How long the others keep the records. Short: if the app is killed without a farewell, the
         * phone stops listing the computer after two minutes.
         */
        const val TTL_SECONDS = 120
        const val LEGACY_TTL_SECONDS = 10
        private const val HOST_ID_LENGTH = 12
    }
}

/**
 * Announces the service of the synchronisation by mDNS on the local networks (IPv4), so that the
 * phone finds this computer: answers the queries about the service, announces it when it starts and
 * when an address changes, says farewell when it stops.
 *
 * It lives beside the mDNS daemon of the system (Avahi): its socket is bound to the multicast group
 * itself, so that it only gets what is sent to the group and takes nothing away from the daemon.
 */
internal class MdnsResponder(advert: ServiceAdvert, port: Int) {
    private val service = MdnsService(advert, port)
    private val group = InetAddress.getByName(GROUP) as Inet4Address
    private val groupAddress = InetSocketAddress(group, MDNS_PORT)

    @Volatile private var selector: Selector? = null
    @Volatile private var thread: Thread? = null

    /** What is announced on each interface, and what is planned for it. */
    private class Link(
        val nif: NetworkInterface,
        val address: Inet4Address,
        val prefixLength: Int,
        val membership: MembershipKey,
    ) {
        var announcementsLeft = ANNOUNCEMENTS
        var nextAnnouncement = System.nanoTime()
        var answerDue: Long? = null
        var lastSent = System.nanoTime() - MIN_INTERVAL_NANOS
    }

    /**
     * Starts announcing, on a thread of its own.
     *
     * @throws IOException if the mDNS port can't be shared (another program holds it for itself)
     */
    fun start() {
        val channel = DatagramChannel.open(StandardProtocolFamily.INET)
        try {
            channel.setOption(StandardSocketOptions.SO_REUSEADDR, true)
            try {
                channel.bind(groupAddress)
            } catch (_: SocketException) {
                // Systems that don't bind to a group: every address of the port
                channel.bind(InetSocketAddress(MDNS_PORT))
            }
            channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, MULTICAST_TTL)
            channel.setOption(StandardSocketOptions.IP_MULTICAST_LOOP, true)
            channel.configureBlocking(false)
            val selector = Selector.open()
            channel.register(selector, SelectionKey.OP_READ)
            this.selector = selector
            thread =
                Thread({ run(channel, selector) }, "notes-mdns").apply {
                    isDaemon = true
                    start()
                }
        } catch (e: IOException) {
            channel.close()
            throw e
        }
    }

    /** Says farewell and stops. */
    fun stop() {
        val thread = thread ?: return
        this.thread = null
        selector?.wakeup()
        thread.join(STOP_WAIT_MILLIS)
    }

    private fun run(channel: DatagramChannel, selector: Selector) {
        val links = ArrayList<Link>()
        val buffer = ByteBuffer.allocate(MAX_PACKET)
        var nextRefresh = System.nanoTime()
        try {
            while (thread != null) {
                val now = System.nanoTime()
                if (now >= nextRefresh) {
                    refresh(channel, links)
                    nextRefresh = now + REFRESH_NANOS
                }
                for (link in links) sendDue(channel, link, now)
                val wake = links.mapNotNull { it.nextWake() }.minOrNull() ?: nextRefresh
                val wait =
                    TimeUnit.NANOSECONDS.toMillis(minOf(wake, nextRefresh) - System.nanoTime())
                selector.select(wait.coerceIn(1, MAX_SELECT_MILLIS))
                selector.selectedKeys().clear()
                while (true) {
                    buffer.clear()
                    val source = channel.receive(buffer) as? InetSocketAddress ?: break
                    receive(channel, links, buffer.array(), buffer.position(), source)
                }
            }
            for (link in links) send(channel, link, service.announcement(link.address, ttl = 0))
        } catch (e: IOException) {
            AppLog.warning("Annonce mDNS interrompue", e)
        } catch (_: ClosedSelectorException) {
            // Stopped
        } finally {
            try {
                selector.close()
                channel.close()
            } catch (_: IOException) {}
        }
    }

    private fun Link.nextWake(): Long? =
        listOfNotNull(answerDue, nextAnnouncement.takeIf { announcementsLeft > 0 }).minOrNull()

    /** Follows the interfaces and their addresses: a network joined is announced to. */
    private fun refresh(channel: DatagramChannel, links: MutableList<Link>) {
        val current = localAddresses()
        val gone = links.filter { link ->
            current.none { it.first == link.nif && it.second == link.address }
        }
        for (link in gone) {
            links -= link
            if (links.none { it.membership === link.membership }) link.membership.drop()
        }
        for ((nif, address, prefixLength) in current) {
            if (links.any { it.nif == nif && it.address == address }) continue
            try {
                // One membership for each interface, whatever its addresses
                val membership =
                    links.firstOrNull { it.nif == nif }?.membership ?: channel.join(group, nif)
                links += Link(nif, address, prefixLength, membership)
                AppLog.info("Annonce mDNS sur ${nif.name} (${address.hostAddress})")
            } catch (e: IOException) {
                AppLog.warning("Annonce mDNS impossible sur ${nif.name}", e)
            }
        }
    }

    private fun sendDue(channel: DatagramChannel, link: Link, now: Long) {
        val answerDue = link.answerDue
        val announce = link.announcementsLeft > 0 && now >= link.nextAnnouncement
        if (!announce && (answerDue == null || now < answerDue)) return
        send(channel, link, service.announcement(link.address))
        link.answerDue = null
        link.lastSent = now
        if (announce) {
            link.announcementsLeft--
            link.nextAnnouncement = now + ANNOUNCEMENT_INTERVAL_NANOS
        }
    }

    private fun receive(
        channel: DatagramChannel,
        links: List<Link>,
        bytes: ByteArray,
        length: Int,
        source: InetSocketAddress,
    ) {
        val query = DnsMessage.parse(bytes, length) ?: return
        val from = source.address as? Inet4Address ?: return
        // The query came through the network that holds its sender
        val link = links.firstOrNull { it.holds(from) } ?: return
        val legacy = source.port != MDNS_PORT
        val answer = service.answer(query, link.address, legacy) ?: return
        if (legacy) {
            try {
                channel.send(ByteBuffer.wrap(answer.encode()), source)
            } catch (_: IOException) {
                // The asker is gone
            }
        } else if (link.answerDue == null) {
            // Answers to the group, a little later (others may answer too), at most once a second
            val jitter =
                TimeUnit.MILLISECONDS.toNanos(Random.nextLong(MIN_DELAY_MILLIS, MAX_DELAY_MILLIS))
            link.answerDue = maxOf(System.nanoTime() + jitter, link.lastSent + MIN_INTERVAL_NANOS)
        }
    }

    private fun Link.holds(other: Inet4Address): Boolean {
        val mask = if (prefixLength == 0) 0 else -1 shl (Int.SIZE_BITS - prefixLength)
        return (address.toInt() and mask) == (other.toInt() and mask)
    }

    private fun Inet4Address.toInt(): Int = ByteBuffer.wrap(address).int

    private fun send(channel: DatagramChannel, link: Link, message: DnsMessage) {
        try {
            channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, link.nif)
            channel.send(ByteBuffer.wrap(message.encode()), groupAddress)
        } catch (e: IOException) {
            // The interface went down: the next refresh drops it
            AppLog.logger.fine("mDNS: ${link.nif.name}: ${e.message}")
        }
    }

    private companion object {
        const val GROUP = "224.0.0.251"
        const val MDNS_PORT = 5353
        const val MULTICAST_TTL = 255
        const val MAX_PACKET = 9000
        const val ANNOUNCEMENTS = 3
        const val MIN_DELAY_MILLIS = 20L
        const val MAX_DELAY_MILLIS = 120L
        const val MAX_SELECT_MILLIS = 5_000L
        const val STOP_WAIT_MILLIS = 2_000L
        val ANNOUNCEMENT_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1)
        val MIN_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1)
        val REFRESH_NANOS = TimeUnit.SECONDS.toNanos(10)

        /** The IPv4 addresses of the interfaces a phone could be behind. */
        fun localAddresses(): List<Triple<NetworkInterface, Inet4Address, Int>> =
            try {
                NetworkInterface.networkInterfaces()
                    .filter {
                        it.isUp && !it.isLoopback && !it.isPointToPoint && it.supportsMulticast()
                    }
                    .toList()
                    .flatMap { nif ->
                        nif.interfaceAddresses.mapNotNull { address ->
                            (address.address as? Inet4Address)?.let {
                                Triple(nif, it, address.networkPrefixLength.toInt())
                            }
                        }
                    }
            } catch (_: SocketException) {
                emptyList()
            }
    }
}
