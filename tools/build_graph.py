#!/usr/bin/env python3
"""گراف فشردهٔ جاده‌ها برای مسیریابی آفلاین داخل اپ (فاز D).

ورودی: PBF استان (OSM، Geofabrik). خروجی: فایل دودویی little-endian `<id>.graph` که اپ آن را
بدون کپی در حافظه map می‌کند (مناسب armeabi-v7a با ۲ گیگ رم). قالب (نسخهٔ ۱):

  header  : b"IRNG" + 13 × int32 = version, N, S, G, A, nameCount, nameBytes,
            minLatE6, minLonE6, cellE6, gridW, gridH, gridE
  nodes   : N × (latE6 int32, lonE6 int32)              گره‌ها فقط تقاطع‌ها و سرِ راه‌ها
  adjOff  : (N+1) × int32                               CSR
  adj     : A × (target int32, packed int32)            packed = seg | rev<<31 | car<<30 | foot<<29
  segs    : S × 24 بایت: from, to, lengthDm, nameIdx(-1), geomStart (int32) · geomCount uint16 ·
            speedKmh uint8 · flags uint8 (bit0 car, bit1 foot, bit2 oneway from→to, bit3 roundabout, bit4-7 class)
  geom    : G × (latE6, lonE6)                          نقاط میانی هر قطعه به ترتیب from→to
  gridOff : (gridW*gridH+1) × int32 ; grid : gridE × int32 (شمارهٔ قطعه‌ها در هر خانه)
  names   : (nameCount+1) × int32 آفست + بایت‌های UTF-8

یک‌طرفه‌ها: oneway=yes/1/true، junction=roundabout/circular و motorway(+link) یک‌طرفه‌اند؛ oneway=-1 با
جابه‌جایی from/to به from→to تبدیل می‌شود. جزیره‌های کوچکِ جدا (کمتر از --min-component گره) حذف می‌شوند.
"""
import argparse
import json
import math
import os
import struct
import sys

import osmium

# کلاس → (سرعت پیش‌فرض km/h، کد کلاس)
CAR = {
    "motorway": (100, 0), "motorway_link": (50, 9), "trunk": (80, 1), "trunk_link": (45, 9),
    "primary": (55, 2), "primary_link": (40, 9), "secondary": (45, 3), "secondary_link": (35, 9),
    "tertiary": (38, 4), "tertiary_link": (30, 9), "unclassified": (30, 5), "road": (30, 5),
    "residential": (25, 6), "living_street": (10, 7), "service": (15, 8),
}
FOOT_ONLY = {"footway": 10, "pedestrian": 10, "path": 10, "steps": 10, "track": 11, "cycleway": 10, "bridleway": 10}
NO_FOOT = {"motorway", "motorway_link"}
NO_VALUES = {"no", "private", "agricultural", "forestry", "delivery"}


def parse_speed(v):
    if not v:
        return None
    s = v.strip().lower().split(";")[0]
    mph = "mph" in s
    digits = "".join(ch for ch in s if ch.isdigit() or ch == ".")
    try:
        x = float(digits)
    except ValueError:
        return None
    if mph:
        x *= 1.609
    return x if 5 <= x <= 140 else None


def hav(a_lat, a_lon, b_lat, b_lon):
    r = 6371008.8
    p1, p2 = math.radians(a_lat), math.radians(b_lat)
    dp, dl = p2 - p1, math.radians(b_lon - a_lon)
    h = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(min(1.0, math.sqrt(h)))


class Ways(osmium.SimpleHandler):
    def __init__(self, bbox):
        super().__init__()
        self.bbox = bbox
        self.ways = []  # (refs, lats, lons, car, foot, oneway, roundabout, cls, speed, name)

    def way(self, w):
        t = w.tags
        hw = t.get("highway")
        if not hw or t.get("area") == "yes":
            return
        car = hw in CAR
        foot = (hw in CAR or hw in FOOT_ONLY) and hw not in NO_FOOT
        if not car and not foot:
            return
        acc = t.get("access", "")
        mv = t.get("motor_vehicle", t.get("motorcar", ""))
        if car and (acc in NO_VALUES and mv not in ("yes", "designated", "destination")):
            car = False
        if car and mv in NO_VALUES:
            car = False
        if foot and (t.get("foot") == "no" or (acc in NO_VALUES and t.get("foot") not in ("yes", "designated"))):
            foot = False
        if not car and not foot:
            return
        refs, lats, lons = [], [], []
        try:
            for n in w.nodes:
                if not n.location.valid():
                    return
                refs.append(n.ref)
                lats.append(n.location.lat)
                lons.append(n.location.lon)
        except osmium.InvalidLocationError:
            return
        if len(refs) < 2:
            return
        b = self.bbox
        if b and not any(b[0] <= lons[i] <= b[2] and b[1] <= lats[i] <= b[3] for i in range(len(refs))):
            return
        ow = t.get("oneway", "")
        junction = t.get("junction", "")
        roundabout = junction in ("roundabout", "circular")
        oneway = 0
        if ow in ("yes", "1", "true"):
            oneway = 1
        elif ow == "-1" or ow == "reverse":
            oneway = -1
        elif ow != "no" and (roundabout or hw in ("motorway", "motorway_link")):
            oneway = 1
        if oneway == -1:
            refs.reverse(); lats.reverse(); lons.reverse()
            oneway = 1
        if hw in CAR:
            speed, cls = CAR[hw]
        else:
            speed, cls = 5, FOOT_ONLY[hw]
        ms = parse_speed(t.get("maxspeed"))
        if car and ms:
            speed = min(speed * 1.4, ms * 0.9)
        name = t.get("name:fa") or t.get("name") or t.get("ref") or ""
        self.ways.append((refs, lats, lons, car, foot, oneway == 1, roundabout, cls, max(5, min(120, int(round(speed)))), name))


def build(args):
    bbox = [float(x) for x in args.bbox.split(",")] if args.bbox else None
    h = Ways(bbox)
    h.apply_file(args.pbf, locations=True, idx="flex_mem")
    ways = h.ways
    print("routable ways", len(ways), file=sys.stderr)

    use = {}
    for refs, *_ in ways:
        for r in refs:
            use[r] = use.get(r, 0) + 1
    for refs, *_ in ways:
        use[refs[0]] = use[refs[0]] + 2
        use[refs[-1]] = use[refs[-1]] + 2

    node_idx, node_lat, node_lon = {}, [], []

    def nid(ref, lat, lon):
        i = node_idx.get(ref)
        if i is None:
            i = len(node_lat)
            node_idx[ref] = i
            node_lat.append(lat)
            node_lon.append(lon)
        return i

    segs = []  # [from, to, lenM, name, geom(list of (lat,lon)), speed, flags]
    for refs, lats, lons, car, foot, oneway, rb, cls, speed, name in ways:
        start = 0
        for k in range(1, len(refs)):
            if use[refs[k]] >= 2 or k == len(refs) - 1:
                a = nid(refs[start], lats[start], lons[start])
                b = nid(refs[k], lats[k], lons[k])
                L = 0.0
                for j in range(start, k):
                    L += hav(lats[j], lons[j], lats[j + 1], lons[j + 1])
                geom = [(lats[j], lons[j]) for j in range(start + 1, k)]
                flags = (1 if car else 0) | (2 if foot else 0) | (4 if oneway else 0) | (8 if rb else 0) | (cls << 4)
                if L > 0.05 or a != b:
                    segs.append([a, b, L, name, geom, speed, flags])
                start = k

    # ---- حذف جزیره‌های کوچک (union-find بی‌جهت)
    n0 = len(node_lat)
    parent = list(range(n0))

    def find(x):
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    for s in segs:
        ra, rb_ = find(s[0]), find(s[1])
        if ra != rb_:
            parent[ra] = rb_
    size = {}
    for i in range(n0):
        r = find(i)
        size[r] = size.get(r, 0) + 1
    keep_root = {r for r, c in size.items() if c >= args.min_component}
    largest = max(size.values()) if size else 0
    remap, lat2, lon2 = {}, [], []
    for i in range(n0):
        if find(i) in keep_root:
            remap[i] = len(lat2)
            lat2.append(node_lat[i])
            lon2.append(node_lon[i])
    segs = [s for s in segs if s[0] in remap]
    for s in segs:
        s[0] = remap[s[0]]
        s[1] = remap[s[1]]
    N, S = len(lat2), len(segs)
    print(f"nodes {n0} -> {N} (largest component {largest}), segments {S}", file=sys.stderr)

    # ---- نام‌ها
    names, name_id = [], {}
    for s in segs:
        nm = s[3]
        if nm:
            if nm not in name_id:
                name_id[nm] = len(names)
                names.append(nm)
            s[3] = name_id[nm]
        else:
            s[3] = -1

    # ---- مجاورت
    adj = [[] for _ in range(N)]
    for i, (a, b, L, nm, g, sp, fl) in enumerate(segs):
        car, foot, oneway = bool(fl & 1), bool(fl & 2), bool(fl & 4)
        fwd_car, back_car = car, car and not oneway
        if fwd_car or foot:
            adj[a].append((b, i | (int(fwd_car) << 30) | (int(foot) << 29)))
        if a != b and (back_car or foot):
            adj[b].append((a, i | (1 << 31) | (int(back_car) << 30) | (int(foot) << 29)))
    A = sum(len(x) for x in adj)

    # ---- شبکهٔ مکانی
    e6 = lambda v: int(round(v * 1e6))
    cell = args.cell_e6
    all_lat = lat2 + [p[0] for s in segs for p in s[4]]
    all_lon = lon2 + [p[1] for s in segs for p in s[4]]
    min_lat, min_lon = e6(min(all_lat)) - 1, e6(min(all_lon)) - 1
    gw = (e6(max(all_lon)) - min_lon) // cell + 1
    gh = (e6(max(all_lat)) - min_lat) // cell + 1
    cells = {}
    for i, s in enumerate(segs):
        pts = [(lat2[s[0]], lon2[s[0]])] + s[4] + [(lat2[s[1]], lon2[s[1]])]
        la = [e6(p[0]) for p in pts]
        lo = [e6(p[1]) for p in pts]
        for cy in range((min(la) - min_lat) // cell, (max(la) - min_lat) // cell + 1):
            for cx in range((min(lo) - min_lon) // cell, (max(lo) - min_lon) // cell + 1):
                cells.setdefault(cy * gw + cx, []).append(i)
    grid_off, grid = [0], []
    for c in range(gw * gh):
        grid.extend(cells.get(c, ()))
        grid_off.append(len(grid))

    # ---- نوشتن
    name_blob, name_off = bytearray(), [0]
    for nm in names:
        name_blob += nm.encode("utf-8")
        name_off.append(len(name_blob))
    G = sum(len(s[4]) for s in segs)
    with open(args.out, "wb") as f:
        f.write(b"IRNG")
        f.write(struct.pack("<13i", 1, N, S, G, A, len(names), len(name_blob), min_lat, min_lon, cell, gw, gh, len(grid)))
        f.write(b"".join(struct.pack("<ii", e6(lat2[i]), e6(lon2[i])) for i in range(N)))
        off, offs = 0, [0]
        for lst in adj:
            off += len(lst)
            offs.append(off)
        f.write(struct.pack(f"<{N + 1}i", *offs))
        f.write(b"".join(struct.pack("<iI", t, p & 0xFFFFFFFF) for lst in adj for (t, p) in lst))
        gs = 0
        rec = bytearray()
        for a, b, L, nm, g, sp, fl in segs:
            if len(g) > 65535:
                raise SystemExit("segment geometry too long")
            rec += struct.pack("<iiiiiHBB", a, b, int(round(L * 10)), nm, gs, len(g), sp, fl)
            gs += len(g)
        f.write(rec)
        f.write(b"".join(struct.pack("<ii", e6(p[0]), e6(p[1])) for s in segs for p in s[4]))
        f.write(struct.pack(f"<{len(grid_off)}i", *grid_off))
        if grid:
            f.write(struct.pack(f"<{len(grid)}i", *grid))
        f.write(struct.pack(f"<{len(name_off)}i", *name_off))
        f.write(bytes(name_blob))
    stats = {"nodes": N, "segments": S, "geomPoints": G, "adjacency": A, "names": len(names),
             "grid": [gw, gh], "sizeBytes": os.path.getsize(args.out), "largestComponent": largest}
    print(json.dumps(stats, ensure_ascii=False))
    if args.stats:
        json.dump(stats, open(args.stats, "w"))
    return stats


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pbf", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--bbox", default="")
    ap.add_argument("--stats", default="")
    ap.add_argument("--cell-e6", type=int, default=5000)
    ap.add_argument("--min-component", type=int, default=60)
    build(ap.parse_args())


if __name__ == "__main__":
    main()
