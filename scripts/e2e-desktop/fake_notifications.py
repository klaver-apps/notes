"""Faux serveur org.freedesktop.Notifications sur un bus D-Bus privé (sous-étapes 17 et 18) : écrit chaque
appel dans un fichier JSON lines, pour vérifier les notifications de l'app PC sans le bureau. Jamais sur le
bus de la session : l'adresse du bus est un argument.

    python3 -I fake_notifications.py <adresse du bus> <journal.jsonl>
"""
import json
import sys

from gi.repository import Gio, GLib

ADDRESS, LOG = sys.argv[1], sys.argv[2]
XML = """<node><interface name="org.freedesktop.Notifications">
<method name="Notify"><arg type="s"/><arg type="u"/><arg type="s"/><arg type="s"/><arg type="s"/>
<arg type="as"/><arg type="a{sv}"/><arg type="i"/><arg type="u" direction="out"/></method>
<method name="CloseNotification"><arg type="u"/></method>
<method name="GetServerInformation"><arg type="s" direction="out"/><arg type="s" direction="out"/>
<arg type="s" direction="out"/><arg type="s" direction="out"/></method>
</interface></node>"""
counter = [0]


def write(entry):
    with open(LOG, "a") as f:
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")


def call(conn, sender, path, iface, method, params, invocation):
    if method == "Notify":
        app, replaces, icon, summary, body, actions, hints, timeout = params.unpack()
        counter[0] += 1
        image = hints.get("image-data")
        write({"method": "Notify", "app": app, "replaces": replaces, "summary": summary, "body": body,
               "actions": actions, "hints": sorted(hints.keys()),
               "image": list(image[:6]) if image else None, "id": counter[0]})
        invocation.return_value(GLib.Variant("(u)", (counter[0],)))
    elif method == "CloseNotification":
        write({"method": "CloseNotification", "id": params.unpack()[0]})
        invocation.return_value(None)
    else:
        invocation.return_value(GLib.Variant("(ssss)", ("fake", "test", "1", "1.2")))


conn = Gio.DBusConnection.new_for_address_sync(
    ADDRESS,
    Gio.DBusConnectionFlags.AUTHENTICATION_CLIENT | Gio.DBusConnectionFlags.MESSAGE_BUS_CONNECTION,
    None,
    None,
)
node = Gio.DBusNodeInfo.new_for_xml(XML)
conn.register_object("/org/freedesktop/Notifications", node.interfaces[0], call, None, None)
Gio.bus_own_name_on_connection(conn, "org.freedesktop.Notifications", Gio.BusNameOwnerFlags.NONE, None, None)
write({"ready": True})
GLib.MainLoop().run()
