package com.klaver.notes.shared.transport

/**
 * What a device that listens says about itself on the local network (the TXT record of its DNS-SD
 * service, type [SyncTransport.SERVICE_TYPE]). Anyone on the network can read it and anyone can
 * forge it: it only helps to find the device, the key checked when the channel is opened is what
 * tells who answers.
 *
 * @property id the identity of the device ([deviceIdOf]); also the name of the service instance
 * @property name the name of the device, for the lists
 * @property version the newest version of the transport protocol it speaks
 * @property oldest the oldest one it still speaks
 */
data class ServiceAdvert(
    val id: String,
    val name: String,
    val kind: DeviceKind = DeviceKind.DESKTOP,
    val version: Int = SyncTransport.VERSION,
    val oldest: Int = SyncTransport.OLDEST_VERSION,
) {
    /** The attributes of the TXT record, in the order they are written. */
    fun toAttributes(): Map<String, String> =
        linkedMapOf(
            KEY_ID to id,
            KEY_NAME to cleanDeviceName(name),
            KEY_KIND to kind.name,
            KEY_VERSION to version.toString(),
            KEY_OLDEST to oldest.toString(),
        )

    /** Whether this device and the one advertised have a version of the protocol in common. */
    val isCompatible: Boolean
        get() = SyncTransport.agreeOnVersion(version, oldest) != null

    companion object {
        const val KEY_ID = "id"
        const val KEY_NAME = "name"
        const val KEY_KIND = "kind"
        const val KEY_VERSION = "v"
        const val KEY_OLDEST = "min"

        /** `null` if the attributes are not those of a device of Notes. */
        fun fromAttributes(attributes: Map<String, ByteArray?>): ServiceAdvert? {
            fun text(key: String) = attributes[key]?.toString(Charsets.UTF_8)
            val id = text(KEY_ID)?.takeIf { it.matches(ID_PATTERN) } ?: return null
            val version = text(KEY_VERSION)?.toIntOrNull() ?: return null
            return ServiceAdvert(
                id = id,
                name = text(KEY_NAME)?.takeIf { it.isNotBlank() }?.let(::cleanDeviceName) ?: id,
                kind =
                    DeviceKind.entries.firstOrNull { it.name == text(KEY_KIND) }
                        ?: DeviceKind.DESKTOP,
                version = version,
                oldest = text(KEY_OLDEST)?.toIntOrNull() ?: version,
            )
        }

        private val ID_PATTERN = Regex("[0-9a-f]{32}")
    }
}
