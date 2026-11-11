package com.klaver.notes.data.sync.transport

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * The permissions the synchronisation needs to reach the other devices, and whether the user has to
 * give them:
 * - `INTERNET` to open a channel. Android gives it at installation. Some systems (GrapheneOS and
 *   its kin) let the user refuse it, or leave it off when an update of the app adds it; they tell
 *   the app that it has it anyway, and the network then looks down: nothing can be asked, see
 *   [DeviceDiscovery.start] for what the screen does.
 * - `ACCESS_LOCAL_NETWORK` to find and reach the devices of the local network, from Android 17 (API
 *   37). It doesn't exist before. On Android 17 the discovery of the system refuses to start
 *   without it, whatever API the app targets (seen on a Pixel 7): it is asked as soon as it exists.
 */
object NetworkPermissions {
    /** `Manifest.permission.ACCESS_LOCAL_NETWORK`, not in the SDK Notes is compiled with. */
    const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

    /** Android 17. */
    private const val LOCAL_NETWORK_SDK = 37

    /** What the app needs on this version of Android to reach the local network. */
    fun required(sdk: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdk >= LOCAL_NETWORK_SDK) {
            listOf(Manifest.permission.INTERNET, ACCESS_LOCAL_NETWORK)
        } else {
            listOf(Manifest.permission.INTERNET)
        }

    /** The permissions the user still has to give; empty when the network can be reached. */
    fun missing(context: Context): List<String> =
        required().filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
}
