#!/usr/bin/env python3
"""Stand-ins for the desktop services a headless session lacks.

Serves org.freedesktop.Notifications and org.kde.StatusNotifierWatcher on the session bus,
the way GNOME Shell (with the AppIndicator extension) and Plasma do, so the app's
notifications and tray icon can be checked and soaked without a visible desktop.
Every call is appended to the log file given as the first argument, one JSON object per line.

With --probe-tray, waits for an item to register, reads its properties and menu, clicks
"open" in the menu and exits 0 when all of that worked.
"""
import json
import sys
import time

import gi

gi.require_version("Gio", "2.0")
from gi.repository import Gio, GLib  # noqa: E402

NOTIFY_XML = """
<node><interface name="org.freedesktop.Notifications">
  <method name="Notify">
    <arg type="s" direction="in"/><arg type="u" direction="in"/><arg type="s" direction="in"/>
    <arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="as" direction="in"/>
    <arg type="a{sv}" direction="in"/><arg type="i" direction="in"/><arg type="u" direction="out"/>
  </method>
  <method name="CloseNotification"><arg type="u" direction="in"/></method>
  <method name="GetCapabilities"><arg type="as" direction="out"/></method>
  <method name="GetServerInformation">
    <arg type="s" direction="out"/><arg type="s" direction="out"/><arg type="s" direction="out"/><arg type="s" direction="out"/>
  </method>
  <signal name="ActionInvoked"><arg type="u"/><arg type="s"/></signal>
  <signal name="NotificationClosed"><arg type="u"/><arg type="u"/></signal>
</interface></node>"""

WATCHER_XML = """
<node><interface name="org.kde.StatusNotifierWatcher">
  <method name="RegisterStatusNotifierItem"><arg type="s" direction="in"/></method>
  <method name="RegisterStatusNotifierHost"><arg type="s" direction="in"/></method>
  <property name="RegisteredStatusNotifierItems" type="as" access="read"/>
  <property name="IsStatusNotifierHostRegistered" type="b" access="read"/>
  <property name="ProtocolVersion" type="i" access="read"/>
  <signal name="StatusNotifierItemRegistered"><arg type="s"/></signal>
</interface></node>"""


class Fixture:
    def __init__(self, log_path, probe_tray):
        self.log = open(log_path, "a", buffering=1)
        self.next_id = 0
        self.items = []
        self.probe_tray = probe_tray
        self.probe_ok = None
        self.bus = Gio.bus_get_sync(Gio.BusType.SESSION)
        self.loop = GLib.MainLoop()

    def record(self, **event):
        event["t"] = round(time.time(), 3)
        self.log.write(json.dumps(event) + "\n")

    def start(self):
        for xml, path, name in (
            (NOTIFY_XML, "/org/freedesktop/Notifications", "org.freedesktop.Notifications"),
            (WATCHER_XML, "/StatusNotifierWatcher", "org.kde.StatusNotifierWatcher"),
        ):
            info = Gio.DBusNodeInfo.new_for_xml(xml).interfaces[0]
            self.bus.register_object_with_closures2(path, info, self.on_call, self.on_property, None)
            Gio.bus_own_name_on_connection(self.bus, name, Gio.BusNameOwnerFlags.NONE, None, None)

    def on_call(self, conn, sender, path, iface, method, params, invocation):
        args = params.unpack()
        if method == "Notify":
            self.next_id += 1
            self.record(call="Notify", id=self.next_id, summary=args[3], body=args[4], actions=args[5],
                        hints=sorted(args[6].keys()))
            invocation.return_value(GLib.Variant("(u)", (self.next_id,)))
            # Closing each one keeps the sender's bookkeeping honest, as a real server does.
            GLib.timeout_add(50, self.close_notification, sender, self.next_id)
        elif method == "GetCapabilities":
            invocation.return_value(GLib.Variant("(as)", (["actions", "body", "body-markup"],)))
        elif method == "GetServerInformation":
            invocation.return_value(GLib.Variant("(ssss)", ("bus-fixture", "qxchat", "0", "1.2")))
        elif method == "CloseNotification":
            invocation.return_value(None)
        elif method == "RegisterStatusNotifierItem":
            service = args[0] if args[0].startswith(":") or "." in args[0] else sender
            self.items.append(service)
            self.record(call="RegisterStatusNotifierItem", service=service)
            invocation.return_value(None)
            conn.emit_signal(None, "/StatusNotifierWatcher", "org.kde.StatusNotifierWatcher",
                             "StatusNotifierItemRegistered", GLib.Variant("(s)", (service,)))
            if self.probe_tray:
                GLib.idle_add(self.probe, service)
        else:
            invocation.return_value(None)

    def on_property(self, conn, sender, path, iface, name):
        return {
            "RegisteredStatusNotifierItems": GLib.Variant("as", self.items),
            "IsStatusNotifierHostRegistered": GLib.Variant("b", True),
            "ProtocolVersion": GLib.Variant("i", 0),
        }.get(name)

    def close_notification(self, sender, nid):
        self.bus.emit_signal(sender, "/org/freedesktop/Notifications", "org.freedesktop.Notifications",
                             "NotificationClosed", GLib.Variant("(uu)", (nid, 2)))
        return False

    def probe(self, service):
        try:
            item = Gio.DBusProxy.new_sync(self.bus, Gio.DBusProxyFlags.NONE, None, service,
                                          "/StatusNotifierItem", "org.kde.StatusNotifierItem")
            props = {n: item.get_cached_property(n) for n in ("Id", "Title", "Status", "Category", "Menu", "IconPixmap")}
            pixmaps = props["IconPixmap"].unpack() if props["IconPixmap"] else []
            menu_path = props["Menu"].unpack()
            menu = Gio.DBusProxy.new_sync(self.bus, Gio.DBusProxyFlags.NONE, None, service, menu_path,
                                          "com.canonical.dbusmenu")
            revision, layout = menu.call_sync("GetLayout", GLib.Variant("(iias)", (0, -1, [])),
                                              Gio.DBusCallFlags.NONE, 2000, None).unpack()
            labels = [child[1].get("label") for child in layout[2]]
            menu.call_sync("Event", GLib.Variant("(isvu)", (1, "clicked", GLib.Variant("i", 0), 0)),
                           Gio.DBusCallFlags.NONE, 2000, None)
            item.call_sync("Activate", GLib.Variant("(ii)", (0, 0)), Gio.DBusCallFlags.NONE, 2000, None)
            self.record(probe="tray", id=props["Id"].unpack(), title=props["Title"].unpack(),
                        status=props["Status"].unpack(), pixmap_sizes=[p[0] for p in pixmaps],
                        pixmap_bytes=[len(p[2]) for p in pixmaps], menu=labels, revision=revision)
            self.probe_ok = (props["Id"].unpack() == "qxchat" and len(labels) == 2
                             and all(len(p[2]) == p[0] * p[1] * 4 for p in pixmaps) and len(pixmaps) > 0)
        except GLib.Error as e:
            self.record(probe="tray", error=e.message)
            self.probe_ok = False
        self.loop.quit()
        return False


def main():
    probe_tray = "--probe-tray" in sys.argv
    fixture = Fixture(sys.argv[1], probe_tray)
    fixture.start()
    if probe_tray:
        GLib.timeout_add_seconds(120, fixture.loop.quit)
    fixture.loop.run()
    if probe_tray:
        sys.exit(0 if fixture.probe_ok else 1)


if __name__ == "__main__":
    main()
