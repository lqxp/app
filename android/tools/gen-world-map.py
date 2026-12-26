#!/usr/bin/env python3
"""Writes the Tor page's world map: country outlines, bundled in the app.

Input: world-atlas 2.0.2 countries-50m.json (Natural Earth 1:50m, public
domain; world-atlas ISC) and iso-codes' iso_3166-1.json (numeric to alpha-2).
Output: files/world.bin, read by WorldMap.kt. Antarctica and the Siachen
Glacier are left out. Rings are simplified (Douglas-Peucker, TOLERANCE degrees), and a
ring that crosses the antimeridian is unwrapped and also written shifted by
360 degrees; the map clips to its outline.

Format, big-endian: "QXW1", u16 countries; per country: 2 ASCII bytes
(alpha-2), i16 label lon, i16 label lat, u16 rings; per ring: u16 points,
then i16 lon, i16 lat per point. Degrees x 50.

  python3 android/tools/gen-world-map.py countries-50m.json iso_3166-1.json \
      android/ui/src/commonMain/composeResources/files/world.bin
"""
import json
import struct
import sys

TOLERANCE = 0.04
# Shapes world-atlas gives no ISO number; GeoIP databases file them so.
NO_ID = {"N. Cyprus": "CY", "Somaliland": "SO", "Kosovo": "XK", "Indian Ocean Ter.": "CX"}
# Left out: no relays (Antarctica), or disputed with no code of its own.
SKIP = {"Antarctica", "Siachen Glacier"}


def simplify(pts, tol):
    if len(pts) < 4:
        return pts
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        (ax, ay), (bx, by) = pts[a], pts[b]
        dx, dy = bx - ax, by - ay
        norm = (dx * dx + dy * dy) ** 0.5
        best, at = 0.0, -1
        for i in range(a + 1, b):
            px, py = pts[i]
            d = abs(dy * (px - ax) - dx * (py - ay)) / norm if norm else ((px - ax) ** 2 + (py - ay) ** 2) ** 0.5
            if d > best:
                best, at = d, i
        if best > tol:
            keep[at] = True
            stack += [(a, at), (at, b)]
    return [p for p, k in zip(pts, keep) if k]


def area(pts):
    return sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1])) / 2


def centroid(pts):
    a = area(pts)
    if abs(a) < 1e-6:
        return sum(x for x, _ in pts) / len(pts), sum(y for _, y in pts) / len(pts)
    cx = sum((x0 + x1) * (x0 * y1 - x1 * y0) for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]))
    cy = sum((y0 + y1) * (x0 * y1 - x1 * y0) for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]))
    return cx / (6 * a), cy / (6 * a)


def main(topo_path, iso_path, out_path):
    topo = json.load(open(topo_path))
    alpha2 = {c["numeric"]: c["alpha_2"] for c in json.load(open(iso_path))["3166-1"]}
    (sx, sy), (tx, ty) = topo["transform"]["scale"], topo["transform"]["translate"]
    arcs = []
    for arc in topo["arcs"]:
        x = y = 0
        pts = []
        for dx, dy in arc:
            x += dx
            y += dy
            pts.append((x * sx + tx, y * sy + ty))
        arcs.append(pts)

    def ring(indexes):
        out = []
        for i in indexes:
            pts = arcs[i] if i >= 0 else arcs[~i][::-1]
            out.extend(pts if not out else pts[1:])
        # Unwrap the antimeridian: no step wider than half the world.
        shift, prev, unwrapped = 0.0, None, []
        for x, y in out:
            if prev is not None and abs(x + shift - prev) > 180:
                shift += 360 if prev > x + shift else -360
            prev = x + shift
            unwrapped.append((prev, y))
        return unwrapped

    countries = {}
    for g in topo["objects"]["countries"]["geometries"]:
        name = g["properties"]["name"]
        if name in SKIP:
            continue
        code = alpha2.get(g.get("id")) or NO_ID.get(name)
        if code is None:
            sys.exit(f"no alpha-2 code for {name} ({g.get('id')})")
        polys = g["arcs"] if g["type"] == "MultiPolygon" else [g["arcs"]]
        rings = countries.setdefault(code, [])
        for poly in polys:
            for r in poly:
                full = ring(r)
                # A small island keeps every point rather than vanish.
                pts = simplify(full, TOLERANCE)
                if len(pts) < 4:
                    pts = full
                # Centred on the map, then copied over the edge it crosses.
                mid = (min(x for x, _ in pts) + max(x for x, _ in pts)) / 2
                k = round(mid / 360)
                pts = [(x - 360 * k, y) for x, y in pts]
                rings.append(pts)
                lo, hi = min(x for x, _ in pts), max(x for x, _ in pts)
                if hi > 180:
                    rings.append([(x - 360, y) for x, y in pts])
                if lo < -180:
                    rings.append([(x + 360, y) for x, y in pts])

    def i16(v):
        return round(v * 50)

    out = bytearray(b"QXW1")
    out += struct.pack(">H", len(countries))
    total = 0
    for code in sorted(countries):
        rings = countries[code]
        inside = [r for r in rings if all(-180 <= x <= 180 for x, _ in r)] or rings
        lon, lat = centroid(max(inside, key=lambda r: abs(area(r))))
        out += code.encode("ascii") + struct.pack(">hhH", i16(lon), i16(lat), len(rings))
        for r in rings:
            out += struct.pack(">H", len(r))
            for x, y in r:
                out += struct.pack(">hh", i16(x), i16(y))
            total += len(r)
    open(out_path, "wb").write(out)
    print(f"{len(countries)} countries, {total} points, {len(out)} bytes")


if __name__ == "__main__":
    main(*sys.argv[1:])
