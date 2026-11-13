"""Faux Plasma sur un bus D-Bus privé (sous-étape 17b ; repris par scripts/sync-e2e.sh --window) :
StatusNotifierWatcher (rôle de kded) et hôte de la barre système (rôle de plasmashell), qui se comporte
comme Plasma 6.3.6 :

- statusnotifieritemsource.cpp : chaque signal New* relance un GetAll asynchrone après 10 ms (un seul à la
  fois, un autre derrière s'il en arrive pendant) ;
- dbusmenuimporter.cpp : LayoutUpdated → GetLayout(id, 1, []) asynchrone (minuterie 0 ms, regroupé) ;
  ouverture du menu : AboutToShow(0) puis Event(0, "opened"), fermeture : Event(0, "closed").

Il appelle aussi tout le reste de l'interface (Introspect, Get, GetGroupProperties, GetProperty,
EventGroup, AboutToShowGroup, ContextMenu, Scroll, SecondaryActivate, ProvideXdgActivationToken, Ping),
vérifie le type de chaque réponse (GLib refuse une réponse au mauvais type) et note dans un fichier JSON
lines chaque appel (durée, taille de la réponse, erreur) et chaque signal reçu. Jamais sur le bus de la
session : l'adresse du bus est un argument.

    python3 -I fake_plasma.py <adresse du bus> <journal.jsonl> [secondes entre deux ouvertures du menu]
"""
import json
import signal
import sys
import time

from gi.repository import Gio, GLib

ADDRESS, LOG = sys.argv[1], sys.argv[2]
MENU_EVERY = float(sys.argv[3]) if len(sys.argv) > 3 else 5.0
WATCHER = "org.kde.StatusNotifierWatcher"
SNI = "org.kde.StatusNotifierItem"
MENU = "com.canonical.dbusmenu"
PROPS = "org.freedesktop.DBus.Properties"
T0 = time.monotonic()
log_file = open(LOG, "a", buffering=1)


def write(entry):
    entry["t"] = round(time.monotonic() - T0, 3)
    log_file.write(json.dumps(entry, ensure_ascii=False) + "\n")


conn = Gio.DBusConnection.new_for_address_sync(
    ADDRESS,
    Gio.DBusConnectionFlags.AUTHENTICATION_CLIENT | Gio.DBusConnectionFlags.MESSAGE_BUS_CONNECTION,
    None,
    None,
)

# --- Watcher ---

WATCHER_XML = """<node><interface name="org.kde.StatusNotifierWatcher">
<method name="RegisterStatusNotifierItem"><arg type="s" direction="in"/></method>
<method name="RegisterStatusNotifierHost"><arg type="s" direction="in"/></method>
<property name="RegisteredStatusNotifierItems" type="as" access="read"/>
<property name="IsStatusNotifierHostRegistered" type="b" access="read"/>
<property name="ProtocolVersion" type="i" access="read"/>
<signal name="StatusNotifierItemRegistered"><arg type="s"/></signal>
<signal name="StatusNotifierItemUnregistered"><arg type="s"/></signal>
<signal name="StatusNotifierHostRegistered"/>
</interface></node>"""

items = {}  # service → état de l'hôte pour cet item


def watcher_call(c, sender, path, iface, method, params, invocation):
    if method == "RegisterStatusNotifierItem":
        service = params.unpack()[0]
        item_path = "/StatusNotifierItem"
        if service.startswith("/"):
            service, item_path = sender, service
        invocation.return_value(None)
        write({"ev": "register", "service": service})
        conn.emit_signal(None, "/StatusNotifierWatcher", WATCHER, "StatusNotifierItemRegistered",
                         GLib.Variant("(s)", (service + item_path,)))
        GLib.idle_add(lambda: add_item(service, item_path) and False)
    elif method == "RegisterStatusNotifierHost":
        invocation.return_value(None)


def watcher_get(c, sender, path, iface, prop):
    if prop == "RegisteredStatusNotifierItems":
        return GLib.Variant("as", [s + "/StatusNotifierItem" for s in items])
    if prop == "IsStatusNotifierHostRegistered":
        return GLib.Variant("b", True)
    return GLib.Variant("i", 0)


node = Gio.DBusNodeInfo.new_for_xml(WATCHER_XML)
conn.register_object("/StatusNotifierWatcher", node.interfaces[0], watcher_call, watcher_get, None)
Gio.bus_own_name_on_connection(conn, WATCHER, Gio.BusNameOwnerFlags.NONE, None, None)
Gio.bus_own_name_on_connection(conn, "org.kde.StatusNotifierHost-fake", Gio.BusNameOwnerFlags.NONE, None, None)

# --- Appels vers l'app ---

stats = {"calls": {}, "signals": {}, "errors": 0}


def call(service, path, iface, member, params, reply_type, done=None, timeout=10000):
    started = time.monotonic()

    def finished(c, result):
        ms = round((time.monotonic() - started) * 1000, 1)
        entry = {"ev": "call", "member": member, "ms": ms}
        s = stats["calls"].setdefault(member, {"n": 0, "max_ms": 0, "bytes": 0, "err": 0})
        s["n"] += 1
        s["max_ms"] = max(s["max_ms"], ms)
        try:
            value = c.call_finish(result)
            entry["bytes"] = value.get_size()
            s["bytes"] += entry["bytes"]
            if done:
                done(value)
        except GLib.Error as e:
            entry["error"] = e.message
            s["err"] += 1
            stats["errors"] += 1
        write(entry)

    conn.call(service, path, iface, member, params,
              GLib.VariantType.new(reply_type) if reply_type else None,
              Gio.DBusCallFlags.NONE, timeout, None, finished)


class Item:
    def __init__(self, service, path):
        self.service, self.path = service, path
        self.menu_path = None
        self.refreshing = False
        self.again = False
        self.refresh_timer = 0
        self.layout_timer = 0
        self.pending_layouts = set()

    # statusnotifieritemsource.cpp : refresh() → minuterie de 10 ms → performRefresh()
    def refresh(self):
        if not self.refresh_timer:
            self.refresh_timer = GLib.timeout_add(10, self.perform_refresh)

    def perform_refresh(self):
        self.refresh_timer = 0
        if self.refreshing:
            self.again = True
            return False
        self.refreshing = True
        call(self.service, self.path, PROPS, "GetAll", GLib.Variant("(s)", (SNI,)), "(a{sv})", self.refreshed)
        return False

    def refreshed(self, value):
        self.refreshing = False
        if self.again:
            self.again = False
            self.perform_refresh()
            return
        props = value.unpack()[0]
        if self.menu_path is None and props.get("Menu"):
            self.menu_path = props["Menu"]
            subscribe(self.service, self.menu_path, MENU, self.on_menu_signal)
            self.get_layout(0)

    def on_item_signal(self, member, params):
        if member in ("NewTitle", "NewIcon", "NewAttentionIcon", "NewOverlayIcon", "NewToolTip"):
            self.refresh()

    # dbusmenuimporter.cpp : LayoutUpdated → minuterie 0 ms → GetLayout(id, 1, [])
    def on_menu_signal(self, member, params):
        if member == "LayoutUpdated":
            self.pending_layouts.add(params.unpack()[1])
            if not self.layout_timer:
                self.layout_timer = GLib.timeout_add(0, self.process_layouts)

    def process_layouts(self):
        self.layout_timer = 0
        ids, self.pending_layouts = self.pending_layouts, set()
        for i in ids:
            self.get_layout(i)
        return False

    def get_layout(self, parent):
        call(self.service, self.menu_path, MENU, "GetLayout", GLib.Variant("(iias)", (parent, 1, [])),
             "(u(ia{sv}av))", check_layout)

    def open_menu(self):
        if not self.menu_path:
            return True
        call(self.service, self.menu_path, MENU, "AboutToShow", GLib.Variant("(i)", (0,)), "(b)")
        call(self.service, self.menu_path, MENU, "Event",
             GLib.Variant("(isvu)", (0, "opened", GLib.Variant("s", ""), 0)), "()")
        GLib.timeout_add(500, lambda: call(self.service, self.menu_path, MENU, "Event", GLib.Variant(
            "(isvu)", (0, "closed", GLib.Variant("s", ""), 0)), "()") and False)
        return True

    def everything_else(self):
        """Une fois : tout ce que Plasma ou un autre hôte peut appeler, réponses vérifiées."""
        s, p, m = self.service, self.path, self.menu_path
        call(s, p, "org.freedesktop.DBus.Introspectable", "Introspect", None, "(s)")
        call(s, m, "org.freedesktop.DBus.Introspectable", "Introspect", None, "(s)")
        for prop in ("Category", "Id", "Title", "Status", "WindowId", "IconName", "IconPixmap", "ToolTip",
                     "ItemIsMenu", "Menu", "IconThemePath", "AttentionIconPixmap", "OverlayIconPixmap"):
            call(s, p, PROPS, "Get", GLib.Variant("(ss)", (SNI, prop)), "(v)")
        call(s, m, PROPS, "GetAll", GLib.Variant("(s)", (MENU,)), "(a{sv})")
        call(s, m, MENU, "GetLayout", GLib.Variant("(iias)", (0, -1, [])), "(u(ia{sv}av))", check_layout)
        call(s, m, MENU, "GetGroupProperties", GLib.Variant("(aias)", ([1, 2, 3, 4, 100], [])), "(a(ia{sv}))")
        call(s, m, MENU, "GetProperty", GLib.Variant("(is)", (1, "label")), "(v)")
        call(s, m, MENU, "AboutToShowGroup", GLib.Variant("(ai)", ([0, 1],)), "(aiai)")
        call(s, m, MENU, "EventGroup", GLib.Variant("(a(isvu))", ([(100, "hovered", GLib.Variant("s", ""), 0)],)),
             "(ai)")
        call(s, p, SNI, "ContextMenu", GLib.Variant("(ii)", (10, 10)), "()")
        call(s, p, SNI, "Scroll", GLib.Variant("(is)", (120, "vertical")), "()")
        call(s, p, SNI, "SecondaryActivate", GLib.Variant("(ii)", (10, 10)), "()")
        call(s, p, SNI, "ProvideXdgActivationToken", GLib.Variant("(s)", ("fake-token",)), "()")
        # Erreurs attendues, mais une réponse quand même
        call(s, m, MENU, "GetProperty", GLib.Variant("(is)", (9999, "label")), "(v)")
        call(s, p, SNI, "NoSuchMethod", None, None)
        call(s, "/nowhere", SNI, "Activate", GLib.Variant("(ii)", (0, 0)), None)
        return False

    def ping(self):
        call(self.service, "/", "org.freedesktop.DBus.Peer", "Ping", None, "()")
        return True


def check_layout(value):
    revision, (root, props, children) = value.unpack()
    ids = [c[0] for c in children]
    if len(set(ids)) != len(ids) or 0 in ids:
        write({"ev": "bad-layout", "ids": ids})
        stats["errors"] += 1


def subscribe(service, path, iface, handler):
    def received(c, sender, p, i, member, params):
        size = params.get_size() if params is not None else 0
        s = stats["signals"].setdefault(member, {"n": 0, "bytes": 0})
        s["n"] += 1
        s["bytes"] += size
        write({"ev": "signal", "member": member, "bytes": size})
        handler(member, params)

    # Plasma s'abonne par le nom connu de l'item ; GLib traduit vers le nom unique
    conn.signal_subscribe(service, iface, None, path, None, Gio.DBusSignalFlags.NONE, received)


def add_item(service, path):
    item = Item(service, path)
    items[service] = item
    subscribe(service, path, SNI, item.on_item_signal)
    item.refresh()
    GLib.timeout_add(1500, item.everything_else)
    GLib.timeout_add(int(MENU_EVERY * 1000), item.open_menu)
    GLib.timeout_add(2000, item.ping)


loop = GLib.MainLoop()


def stop(*_):
    write({"ev": "summary", "stats": stats})
    loop.quit()


signal.signal(signal.SIGTERM, stop)
signal.signal(signal.SIGINT, stop)
GLib.timeout_add(200, lambda: True)  # laisse Python voir les signaux Unix
write({"ev": "ready"})
loop.run()
