package com.klaver.notes.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import androidx.test.core.app.ApplicationProvider
import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

/**
 * Whether the phone is on a local network ([isOnLocalNetwork]), where the synchronisation looks for
 * the computer. The interfaces follow those of a phone seen with adb (addresses replaced).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class LocalNetworkTest {
    private lateinit var connectivity: ConnectivityManager

    @Before
    fun setUp() {
        connectivity =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(ConnectivityManager::class.java)
        shadowOf(connectivity).clearAllNetworks()
    }

    /** The active network of the phone: its transport, and its interface. */
    @Suppress("DEPRECATION")
    private fun activeNetwork(transport: Int, interfaceName: String) {
        val type =
            if (transport == NetworkCapabilities.TRANSPORT_CELLULAR) {
                ConnectivityManager.TYPE_MOBILE
            } else {
                ConnectivityManager.TYPE_WIFI
            }
        val info =
            ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED,
                type,
                0,
                true,
                NetworkInfo.State.CONNECTED,
            )
        val network = ShadowNetwork.newInstance(type)
        val shadow = shadowOf(connectivity)
        shadow.addNetwork(network, info)
        shadow.setActiveNetworkInfo(info)
        shadow.setNetworkCapabilities(
            network,
            ShadowNetworkCapabilities.newInstance().also {
                shadowOf(it).addTransportType(transport)
            },
        )
        shadow.setLinkProperties(
            network,
            LinkProperties().apply { this.interfaceName = interfaceName },
        )
    }

    private fun up(name: String, vararg addresses: String, pointToPoint: Boolean = false) =
        LocalInterface(
            name = name,
            up = true,
            loopback = false,
            pointToPoint = pointToPoint,
            addresses = addresses.map(InetAddress::getByName),
        )

    private val loopback =
        LocalInterface("lo", true, true, false, listOf(InetAddress.getByName("127.0.0.1")))

    /** The mobile network of the Pixel 9a: IPv6 on rmnet1, IPv4 by the translation (clat). */
    private val mobile =
        listOf(up("rmnet1", "2001:db8::1234"), up("v4-rmnet1", "192.0.0.4", pointToPoint = true))

    @Test
    fun `the phone that shares its connection is on a local network`() {
        // The Pixel 9a is the hotspot of the laptop: it uses the mobile network, the laptop is
        // reached by wlan1, which no network of the system describes
        activeNetwork(NetworkCapabilities.TRANSPORT_CELLULAR, "rmnet1")
        val interfaces = listOf(loopback, up("wlan1", "192.168.43.184")) + mobile

        assertTrue(isOnLocalNetwork(connectivity) { interfaces })
    }

    @Test
    fun `the phone only on the mobile network is not on a local network`() {
        activeNetwork(NetworkCapabilities.TRANSPORT_CELLULAR, "rmnet1")

        assertFalse(isOnLocalNetwork(connectivity) { listOf(loopback) + mobile })
    }

    @Test
    fun `a mobile network with a private address is not a local network`() {
        // Some operators give a private IPv4 address on the mobile interface
        activeNetwork(NetworkCapabilities.TRANSPORT_CELLULAR, "rmnet_data0")

        assertFalse(
            isOnLocalNetwork(connectivity) { listOf(loopback, up("rmnet_data0", "10.0.0.3")) }
        )
    }

    @Test
    fun `a VPN on the mobile network is not a local network`() {
        activeNetwork(NetworkCapabilities.TRANSPORT_CELLULAR, "rmnet1")
        val vpn = up("tun0", "10.8.0.2", pointToPoint = true)

        assertFalse(isOnLocalNetwork(connectivity) { listOf(loopback, vpn) + mobile })
    }

    @Test
    fun `a hotspot that is down is not a local network`() {
        activeNetwork(NetworkCapabilities.TRANSPORT_CELLULAR, "rmnet1")
        val down = up("wlan1", "192.168.43.184").copy(up = false)

        assertFalse(isOnLocalNetwork(connectivity) { listOf(loopback, down) + mobile })
    }

    @Test
    fun `the phone on Wi-Fi is on a local network`() {
        activeNetwork(NetworkCapabilities.TRANSPORT_WIFI, "wlan0")

        assertTrue(isOnLocalNetwork(connectivity) { listOf(loopback, up("wlan0", "192.168.43.7")) })
    }

    @Test
    fun `a network that can't be told counts as a local one`() {
        assertTrue(isOnLocalNetwork(null) { emptyList() })
    }
}
