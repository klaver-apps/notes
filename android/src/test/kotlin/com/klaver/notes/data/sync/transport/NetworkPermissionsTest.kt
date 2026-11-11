package com.klaver.notes.data.sync.transport

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkPermissionsTest {
    @Test
    fun localNetworkIsAskedFromAndroid17() {
        assertEquals(listOf(Manifest.permission.INTERNET), NetworkPermissions.required(sdk = 36))
        assertEquals(
            listOf(Manifest.permission.INTERNET, "android.permission.ACCESS_LOCAL_NETWORK"),
            NetworkPermissions.required(sdk = 37),
        )
        assertEquals(2, NetworkPermissions.required(sdk = 40).size)
    }
}
