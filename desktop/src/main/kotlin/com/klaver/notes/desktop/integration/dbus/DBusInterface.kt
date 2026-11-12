package com.klaver.notes.desktop.integration.dbus

/**
 * An object of the app on the bus with one interface of its own ([interfaceName]): its methods
 * ([methods]), its read-only properties ([properties], read when asked), and the standard
 * interfaces around them (`org.freedesktop.DBus.Properties`, `…Introspectable`).
 */
abstract class DBusInterfaceObject(val interfaceName: String) : DBusObject {
    /** A method: the D-Bus types of its arguments and of its answer, and what it does. */
    class Method(
        val inSignature: String,
        val outSignature: String,
        val handler: (List<Any>) -> List<Any>,
    )

    /** The methods of [interfaceName], by name. */
    protected abstract val methods: Map<String, Method>

    /** The properties of [interfaceName] now, by name. */
    protected abstract fun properties(): Map<String, Variant>

    /** The signals of [interfaceName] (for the introspection): name → D-Bus types. */
    protected open val signals: Map<String, String> = emptyMap()

    override fun handle(call: DBusMethodCall): DBusReply =
        when (call.interfaceName) {
            DBusConnection.PROPERTIES_INTERFACE -> properties(call)
            DBusConnection.INTROSPECTABLE_INTERFACE -> {
                if (call.member != "Introspect") {
                    throw DBusException(UNKNOWN_METHOD, "No method ${call.member}")
                }
                DBusReply("s", listOf(introspection()))
            }
            interfaceName,
            null -> {
                val method =
                    methods[call.member]
                        ?: throw DBusException(UNKNOWN_METHOD, "No method ${call.member}")
                if (call.signature != method.inSignature) {
                    throw DBusException(
                        INVALID_ARGS,
                        "${call.member} takes (${method.inSignature}), not (${call.signature})",
                    )
                }
                DBusReply(method.outSignature, method.handler(call.arguments))
            }
            else -> throw DBusException(UNKNOWN_INTERFACE, "No interface ${call.interfaceName}")
        }

    private fun properties(call: DBusMethodCall): DBusReply {
        fun checkInterface(name: Any?) {
            if (name != interfaceName && name != "") {
                throw DBusException(UNKNOWN_INTERFACE, "No interface $name")
            }
        }
        return when (call.member) {
            "Get" -> {
                checkInterface(call.arguments.getOrNull(0))
                val name = call.arguments.getOrNull(1)
                val value =
                    properties()[name] ?: throw DBusException(UNKNOWN_PROPERTY, "No property $name")
                DBusReply("v", listOf(value))
            }
            "GetAll" -> {
                checkInterface(call.arguments.getOrNull(0))
                DBusReply("a{sv}", listOf(properties()))
            }
            "Set" -> throw DBusException(PROPERTY_READ_ONLY, "The properties are read-only")
            else -> throw DBusException(UNKNOWN_METHOD, "No method ${call.member}")
        }
    }

    /** The XML that `Introspect` answers: the interface, its methods, properties and signals. */
    fun introspection(): String = buildString {
        appendLine(
            "<!DOCTYPE node PUBLIC \"-//freedesktop//DTD D-BUS Object Introspection 1.0//EN\" " +
                "\"http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd\">"
        )
        appendLine("<node>")
        appendLine("  <interface name=\"$interfaceName\">")
        methods.forEach { (name, method) ->
            appendLine("    <method name=\"$name\">")
            DBusTypes.split(method.inSignature).forEach {
                appendLine("      <arg type=\"$it\" direction=\"in\"/>")
            }
            DBusTypes.split(method.outSignature).forEach {
                appendLine("      <arg type=\"$it\" direction=\"out\"/>")
            }
            appendLine("    </method>")
        }
        signals.forEach { (name, signature) ->
            appendLine("    <signal name=\"$name\">")
            DBusTypes.split(signature).forEach { appendLine("      <arg type=\"$it\"/>") }
            appendLine("    </signal>")
        }
        properties().forEach { (name, value) ->
            appendLine("    <property name=\"$name\" type=\"${value.signature}\" access=\"read\"/>")
        }
        appendLine("  </interface>")
        appendLine("  <interface name=\"${DBusConnection.PROPERTIES_INTERFACE}\">")
        appendLine("    <method name=\"Get\"><arg type=\"s\" direction=\"in\"/>")
        appendLine("      <arg type=\"s\" direction=\"in\"/><arg type=\"v\" direction=\"out\"/>")
        appendLine("    </method>")
        appendLine("    <method name=\"GetAll\"><arg type=\"s\" direction=\"in\"/>")
        appendLine("      <arg type=\"a{sv}\" direction=\"out\"/></method>")
        appendLine("  </interface>")
        appendLine("  <interface name=\"${DBusConnection.INTROSPECTABLE_INTERFACE}\">")
        appendLine("    <method name=\"Introspect\"><arg type=\"s\" direction=\"out\"/></method>")
        appendLine("  </interface>")
        appendLine("</node>")
    }

    companion object {
        const val UNKNOWN_METHOD = "org.freedesktop.DBus.Error.UnknownMethod"
        const val UNKNOWN_INTERFACE = "org.freedesktop.DBus.Error.UnknownInterface"
        const val UNKNOWN_PROPERTY = "org.freedesktop.DBus.Error.UnknownProperty"
        const val PROPERTY_READ_ONLY = "org.freedesktop.DBus.Error.PropertyReadOnly"
        const val INVALID_ARGS = "org.freedesktop.DBus.Error.InvalidArgs"
    }
}
