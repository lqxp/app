#!/usr/bin/env python3
"""A freedesktop Secret Service in memory, for the desktop key store test.

Serves the part of org.freedesktop.Secret that libsecret's password calls use (plain
sessions, the default collection, search, create, get, delete) under the bus name given as
the first argument, on the session bus of DBUS_SESSION_BUS_ADDRESS. The test runs it on a
private bus and points libsecret at it with SECRET_SERVICE_BUS_NAME, so the user's own
keyring is never touched. Prints "ready" once the name is owned.
"""
import sys

import gi

gi.require_version("Gio", "2.0")
from gi.repository import Gio, GLib  # noqa: E402

ROOT = "/org/freedesktop/secrets"
COLLECTION = ROOT + "/collection/login"
ALIAS = ROOT + "/aliases/default"
SESSION = ROOT + "/session/1"

XML = """
<node>
  <interface name="org.freedesktop.Secret.Service">
    <method name="OpenSession">
      <arg type="s" direction="in"/><arg type="v" direction="in"/>
      <arg type="v" direction="out"/><arg type="o" direction="out"/>
    </method>
    <method name="SearchItems">
      <arg type="a{ss}" direction="in"/><arg type="ao" direction="out"/><arg type="ao" direction="out"/>
    </method>
    <method name="Unlock">
      <arg type="ao" direction="in"/><arg type="ao" direction="out"/><arg type="o" direction="out"/>
    </method>
    <method name="GetSecrets">
      <arg type="ao" direction="in"/><arg type="o" direction="in"/><arg type="a{o(oayays)}" direction="out"/>
    </method>
    <method name="ReadAlias"><arg type="s" direction="in"/><arg type="o" direction="out"/></method>
    <property name="Collections" type="ao" access="read"/>
  </interface>
  <interface name="org.freedesktop.Secret.Collection">
    <method name="CreateItem">
      <arg type="a{sv}" direction="in"/><arg type="(oayays)" direction="in"/><arg type="b" direction="in"/>
      <arg type="o" direction="out"/><arg type="o" direction="out"/>
    </method>
    <property name="Items" type="ao" access="read"/>
    <property name="Label" type="s" access="read"/>
    <property name="Locked" type="b" access="read"/>
  </interface>
  <interface name="org.freedesktop.Secret.Item">
    <method name="Delete"><arg type="o" direction="out"/></method>
    <property name="Attributes" type="a{ss}" access="read"/>
    <property name="Label" type="s" access="read"/>
    <property name="Locked" type="b" access="read"/>
  </interface>
  <interface name="org.freedesktop.Secret.Session">
    <method name="Close"/>
  </interface>
</node>
"""


class SecretService:
    def __init__(self, name):
        self.name = name
        self.bus = Gio.bus_get_sync(Gio.BusType.SESSION)
        self.node = Gio.DBusNodeInfo.new_for_xml(XML)
        # path -> (attributes, label, secret bytes, content type, registration id)
        self.items = {}
        self.next_item = 0
        self.loop = GLib.MainLoop()

    def iface(self, name):
        return self.node.lookup_interface("org.freedesktop.Secret." + name)

    def register(self, path, iface):
        return self.bus.register_object_with_closures2(path, self.iface(iface), self.on_call, self.on_property, None)

    def start(self):
        self.register(ROOT, "Service")
        self.register(COLLECTION, "Collection")
        self.register(ALIAS, "Collection")
        self.register(SESSION, "Session")
        Gio.bus_own_name_on_connection(self.bus, self.name, Gio.BusNameOwnerFlags.NONE, self.on_acquired, self.on_lost)

    def on_acquired(self, conn, name):
        print("ready", flush=True)

    def on_lost(self, conn, name):
        print("name lost", file=sys.stderr, flush=True)
        self.loop.quit()

    def matching(self, attributes):
        return [p for p, item in self.items.items() if all(item[0].get(k) == v for k, v in attributes.items())]

    def on_call(self, conn, sender, path, iface, method, params, invocation):
        args = params.unpack()
        if method == "OpenSession":
            if args[0] != "plain":
                invocation.return_dbus_error("org.freedesktop.DBus.Error.NotSupported", "plain only")
                return
            invocation.return_value(GLib.Variant("(vo)", (GLib.Variant("s", ""), SESSION)))
        elif method == "ReadAlias":
            invocation.return_value(GLib.Variant("(o)", (COLLECTION if args[0] == "default" else "/",)))
        elif method == "SearchItems":
            invocation.return_value(GLib.Variant("(aoao)", (self.matching(args[0]), [])))
        elif method == "Unlock":
            invocation.return_value(GLib.Variant("(aoo)", (args[0], "/")))
        elif method == "GetSecrets":
            found = {p: (SESSION, b"", self.items[p][2], self.items[p][3]) for p in args[0] if p in self.items}
            invocation.return_value(GLib.Variant("(a{o(oayays)})", (found,)))
        elif method == "CreateItem":
            props, secret, replace = args
            attributes = props.get("org.freedesktop.Secret.Item.Attributes", {})
            label = props.get("org.freedesktop.Secret.Item.Label", "")
            old = self.matching(attributes) if replace else []
            if old:
                item_path = old[0]
                self.items[item_path] = (attributes, label, bytes(secret[2]), secret[3], self.items[item_path][4])
            else:
                self.next_item += 1
                item_path = "%s/%d" % (COLLECTION, self.next_item)
                self.items[item_path] = (attributes, label, bytes(secret[2]), secret[3], self.register(item_path, "Item"))
            invocation.return_value(GLib.Variant("(oo)", (item_path, "/")))
        elif method == "Delete" and path in self.items and self.items[path][2] == b"kept":
            invocation.return_dbus_error("org.freedesktop.DBus.Error.AccessDenied", "this one stays")
        elif method == "Delete":
            item = self.items.pop(path, None)
            if item is not None:
                self.bus.unregister_object(item[4])
            invocation.return_value(GLib.Variant("(o)", ("/",)))
        elif method == "Close":
            invocation.return_value(None)
        else:
            invocation.return_dbus_error("org.freedesktop.DBus.Error.UnknownMethod", method)

    def on_property(self, conn, sender, path, iface, name):
        if name == "Collections":
            return GLib.Variant("ao", [COLLECTION])
        if name == "Items":
            return GLib.Variant("ao", list(self.items))
        if name == "Locked":
            return GLib.Variant("b", False)
        if name == "Label":
            return GLib.Variant("s", self.items[path][1] if path in self.items else "Login")
        if name == "Attributes":
            return GLib.Variant("a{ss}", self.items[path][0])
        return None


def main():
    service = SecretService(sys.argv[1])
    service.start()
    service.loop.run()


if __name__ == "__main__":
    main()
