package com.klaver.notes.data.sync.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.klaver.notes.shared.transport.ServiceAdvert
import com.klaver.notes.shared.transport.SyncTransport
import java.net.Inet4Address
import java.util.concurrent.Executor

/**
 * A device of Notes found on the local network. What it says about itself ([advert]) is not proved:
 * the key checked when a channel is opened tells who answers.
 */
data class DiscoveredDevice(val advert: ServiceAdvert, val host: String, val port: Int)

/** Looks for the devices of Notes that listen on the local network. */
interface DeviceDiscovery {
    /**
     * Starts looking. [onChange] gets the devices found each time one comes, changes or goes, on
     * any thread. Does nothing if it is already looking.
     *
     * @param onFailed called if the system refuses to look: no permission to reach the network (the
     *   one Android asks for, or the one of the systems that let the user cut the network of an
     *   app), or the discovery of the system is out of order
     */
    fun start(onChange: (List<DiscoveredDevice>) -> Unit, onFailed: () -> Unit = {})

    /** Stops looking; the listener isn't called any more. */
    fun stop()
}

/**
 * Discovery by mDNS / DNS-SD with the service of the system ([NsdManager]): no socket of the app,
 * no lock on the Wi-Fi to hold. It only runs while a screen or a synchronisation asks for it.
 */
class NsdDeviceDiscovery(context: Context) : DeviceDiscovery {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val executor = Executor { it.run() }

    private var onChange: ((List<DiscoveredDevice>) -> Unit)? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val callbacks = HashMap<String, NsdManager.ServiceInfoCallback>()
    private val found = LinkedHashMap<String, DiscoveredDevice>()

    @Synchronized
    override fun start(onChange: (List<DiscoveredDevice>) -> Unit, onFailed: () -> Unit) {
        if (discoveryListener != null) return
        if (nsd == null) return onFailed()
        this.onChange = onChange
        val listener =
            object : NsdManager.DiscoveryListener {
                override fun onServiceFound(service: NsdServiceInfo) = watch(service)

                override fun onServiceLost(service: NsdServiceInfo) = forget(service.serviceName)

                override fun onDiscoveryStarted(serviceType: String) = Unit

                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery not started: error $errorCode")
                    synchronized(this@NsdDeviceDiscovery) {
                        if (discoveryListener !== this) return
                        discoveryListener = null
                    }
                    onFailed()
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
        discoveryListener = listener
        try {
            nsd.discoverServices(SyncTransport.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Discovery not started", e)
            discoveryListener = null
            onFailed()
        }
    }

    @Synchronized
    override fun stop() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        onChange = null
        try {
            nsd?.stopServiceDiscovery(listener)
        } catch (_: IllegalArgumentException) {
            // Never started
        }
        callbacks.values.forEach(::unregister)
        callbacks.clear()
        found.clear()
    }

    /** Follows where the service listens and what it says about itself. */
    @Synchronized
    private fun watch(service: NsdServiceInfo) {
        val name = service.serviceName
        if (discoveryListener == null || name in callbacks) return
        val callback =
            object : NsdManager.ServiceInfoCallback {
                override fun onServiceUpdated(info: NsdServiceInfo) = update(name, info)

                override fun onServiceLost() = forget(name)

                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    Log.w(TAG, "Service not resolved: error $errorCode")
                    synchronized(this@NsdDeviceDiscovery) { callbacks.remove(name) }
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
        callbacks[name] = callback
        try {
            nsd?.registerServiceInfoCallback(service, executor, callback)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Service not resolved", e)
            callbacks.remove(name)
        }
    }

    private fun update(name: String, info: NsdServiceInfo) {
        val advert = ServiceAdvert.fromAttributes(info.attributes)
        val address =
            info.hostAddresses.firstOrNull { it is Inet4Address }
                ?: info.hostAddresses.firstOrNull()
        val host = address?.hostAddress
        notify {
            if (advert == null || host == null || info.port <= 0) {
                found.remove(name) != null
            } else {
                val device = DiscoveredDevice(advert, host, info.port)
                found.put(name, device) != device
            }
        }
    }

    private fun forget(name: String) {
        synchronized(this) { callbacks.remove(name)?.let(::unregister) }
        notify { found.remove(name) != null }
    }

    /** Applies [change] to the devices found and tells the listener if it changed something. */
    private fun notify(change: () -> Boolean) {
        val listener: (List<DiscoveredDevice>) -> Unit
        val devices: List<DiscoveredDevice>
        synchronized(this) {
            if (discoveryListener == null || !change()) return
            listener = onChange ?: return
            devices = found.values.toList()
        }
        listener(devices)
    }

    private fun unregister(callback: NsdManager.ServiceInfoCallback) {
        try {
            nsd?.unregisterServiceInfoCallback(callback)
        } catch (_: IllegalArgumentException) {
            // Not registered any more
        }
    }

    private companion object {
        const val TAG = "NotesSync"
    }
}
