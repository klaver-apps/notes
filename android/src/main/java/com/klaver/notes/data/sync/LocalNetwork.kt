package com.klaver.notes.data.sync

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException

/** What [isOnLocalNetwork] needs to know of a network interface of the phone. */
data class LocalInterface(
    val name: String,
    val up: Boolean,
    val loopback: Boolean,
    val pointToPoint: Boolean,
    val addresses: List<InetAddress>,
)

/** The network interfaces of the phone; none if the system doesn't tell them. */
fun localInterfaces(): List<LocalInterface> =
    try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().map {
            LocalInterface(
                name = it.name,
                up = it.isUp,
                loopback = it.isLoopback,
                pointToPoint = it.isPointToPoint,
                addresses = it.inetAddresses.toList(),
            )
        }
    } catch (_: SocketException) {
        emptyList()
    }

/**
 * Whether the phone is on a local network now. A network that can't be told ([connectivity]
 * missing) counts as one: the device is then simply tried.
 *
 * The phone that shares its connection (hotspot, USB) is on one too, though the network it uses is
 * the mobile one: the devices that use its connection are reached by an interface of its own, that
 * no network of the system describes. Such an interface is up, has a private IPv4 address, and
 * isn't a link to a single peer (the mobile network, a VPN) nor an interface of the mobile network.
 *
 * @param interfaces the network interfaces of the phone
 */
fun isOnLocalNetwork(
    connectivity: ConnectivityManager?,
    interfaces: () -> List<LocalInterface>,
): Boolean {
    if (connectivity == null) return true
    val network = connectivity.activeNetwork
    val capabilities = network?.let { connectivity.getNetworkCapabilities(it) }
    if (
        capabilities != null &&
            (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
    ) {
        return true
    }
    val mobile = mobileInterfaces(connectivity)
    return interfaces().any { local ->
        local.up &&
            !local.loopback &&
            !local.pointToPoint &&
            local.name !in mobile &&
            local.addresses.any { it is Inet4Address && it.isSiteLocalAddress }
    }
}

/** The interfaces of the mobile networks of the phone. */
private fun mobileInterfaces(connectivity: ConnectivityManager): Set<String> =
    @Suppress("DEPRECATION")
    connectivity.allNetworks
        .filter {
            connectivity
                .getNetworkCapabilities(it)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        }
        .mapNotNullTo(HashSet()) { connectivity.getLinkProperties(it)?.interfaceName }
